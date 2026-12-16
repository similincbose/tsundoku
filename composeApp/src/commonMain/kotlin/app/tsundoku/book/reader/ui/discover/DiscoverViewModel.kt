package app.tsundoku.book.reader.ui.discover

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.Subject
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.BookRepository.TrendingPeriod
import app.tsundoku.book.reader.utils.ApiErrorMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Discovery uses only what Open Library actually publishes: trending works by
 * reader activity, and subject listings. There is no recommendation endpoint,
 * so the screen does not pretend to have one.
 */
class DiscoverViewModel(
    private val bookRepository: BookRepository,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class SectionState(
        val books: List<BookSummary> = emptyList(),
        val isLoading: Boolean = true,
        val error: BookError? = null,
        /** Set when offline and these are books saved earlier (epoch millis). */
        val savedAtMillis: Long? = null
    )

    data class DiscoverUiState(
        val trendingPeriod: TrendingPeriod = TrendingPeriod.WEEKLY,
        val trending: SectionState = SectionState(),
        val subjects: List<Subject> = Subject.featured,
        val selectedSubject: Subject = Subject.featured.first(),
        val subjectBooks: SectionState = SectionState(),
        val subjectOffset: Int = 0,
        val subjectHasMore: Boolean = false,
        val isLoadingMoreSubject: Boolean = false
    )

    var uiState = mutableStateOf(DiscoverUiState())
        private set

    private var trendingJob: Job? = null
    private var subjectJob: Job? = null

    init {
        loadTrending()
        loadSubject(reset = true)
    }

    fun onTrendingPeriodSelected(period: TrendingPeriod) {
        if (period == uiState.value.trendingPeriod) return
        analytics.log(Events.TRENDING_PERIOD_SELECTED, Params.PERIOD to period)
        uiState.value = uiState.value.copy(trendingPeriod = period)
        loadTrending()
    }

    fun onSubjectSelected(subject: Subject) {
        if (subject == uiState.value.selectedSubject) return
        analytics.log(Events.SUBJECT_SELECTED, Params.SUBJECT to subject.slug)
        uiState.value = uiState.value.copy(selectedSubject = subject)
        loadSubject(reset = true)
    }

    fun retryTrending() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.DISCOVER_TRENDING)
        loadTrending()
    }

    fun retrySubject() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.DISCOVER_SUBJECT)
        loadSubject(reset = true)
    }

    /** Open Library couldn't be reached, so a list kept from an earlier visit is showing instead. */
    private fun trackSavedList(source: String, savedAtMillis: Long?) {
        if (savedAtMillis != null) analytics.log(Events.SAVED_LIST_SHOWN, Params.SOURCE to source)
    }

    fun loadMoreSubject() {
        val state = uiState.value
        if (!state.subjectHasMore || state.isLoadingMoreSubject || state.subjectBooks.isLoading) return
        loadSubject(reset = false)
    }

    private fun loadTrending() {
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            uiState.value = uiState.value.copy(trending = uiState.value.trending.copy(isLoading = true, error = null))
            val section = when (val response = bookRepository.getTrending(uiState.value.trendingPeriod)) {
                is ApiResponse.Success -> SectionState(
                    books = response.data.books,
                    isLoading = false,
                    savedAtMillis = response.data.savedAtMillis
                ).also { trackSavedList(Sources.DISCOVER_TRENDING, it.savedAtMillis) }
                is ApiResponse.Failure -> {
                    val error = ApiErrorMapper.map(response)
                    analytics.log(Events.LOAD_FAILED, Params.SOURCE to Sources.DISCOVER_TRENDING, Params.ERROR to error)
                    SectionState(isLoading = false, error = error)
                }
            }
            uiState.value = uiState.value.copy(trending = section)
        }
    }

    private fun loadSubject(reset: Boolean) {
        subjectJob?.cancel()
        subjectJob = viewModelScope.launch {
            val state = uiState.value
            val offset = if (reset) 0 else state.subjectOffset
            uiState.value = if (reset) {
                state.copy(
                    subjectBooks = SectionState(isLoading = true),
                    subjectOffset = 0,
                    subjectHasMore = false,
                    // A page load for the previous subject may have been cancelled mid-flight
                    isLoadingMoreSubject = false
                )
            } else {
                state.copy(isLoadingMoreSubject = true)
            }

            when (val response = bookRepository.getSubject(state.selectedSubject.slug, offset)) {
                is ApiResponse.Success -> {
                    if (!reset) analytics.log(Events.SUBJECT_MORE_LOADED, Params.SUBJECT to state.selectedSubject.slug, Params.OFFSET to offset)
                    trackSavedList(Sources.DISCOVER_SUBJECT, response.data.savedAtMillis)
                    val existing = if (reset) emptyList() else uiState.value.subjectBooks.books
                    val known = existing.mapTo(HashSet()) { it.workKey }
                    uiState.value = uiState.value.copy(
                        subjectBooks = SectionState(
                            books = existing + response.data.books.filterNot { it.workKey in known },
                            isLoading = false,
                            savedAtMillis = response.data.savedAtMillis ?: uiState.value.subjectBooks.savedAtMillis.takeIf { !reset }
                        ),
                        subjectOffset = offset + response.data.books.size,
                        subjectHasMore = response.data.hasMore,
                        isLoadingMoreSubject = false
                    )
                }

                is ApiResponse.Failure -> {
                    val error = ApiErrorMapper.map(response)
                    analytics.log(Events.LOAD_FAILED, Params.SOURCE to Sources.DISCOVER_SUBJECT, Params.ERROR to error)
                    uiState.value = if (reset) {
                        uiState.value.copy(subjectBooks = SectionState(isLoading = false, error = error))
                    } else {
                        uiState.value.copy(isLoadingMoreSubject = false)
                    }
                }
            }
        }
    }
}
