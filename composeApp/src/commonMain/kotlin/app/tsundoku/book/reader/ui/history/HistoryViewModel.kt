package app.tsundoku.book.reader.ui.history

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.bookParams
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class HistoryViewModel(
    private val libraryRepository: LibraryRepository,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    /** One finished read, with the book as it is in the library now (rating, notes). */
    data class HistoryItem(val read: FinishedRead, val entry: LibraryEntry)

    data class YearGroup(val year: Int, val items: List<HistoryItem>)

    data class HistoryUiState(
        val isLoading: Boolean = true,
        val years: List<YearGroup> = emptyList()
    ) {
        val isEmpty: Boolean get() = !isLoading && years.isEmpty()
    }

    var uiState = mutableStateOf(HistoryUiState())
        private set

    init {
        viewModelScope.launch {
            combine(libraryRepository.observeLibrary(), libraryRepository.observeReads(), ::Pair)
                .collect { (entries, reads) ->
                    uiState.value = HistoryUiState(isLoading = false, years = groupReadsByYear(reads, entries))
                }
        }
    }

    fun setRating(workKey: String, rating: Double?) {
        analytics.log(
            if (rating == null) Events.RATING_CLEARED else Events.RATING_SET,
            Params.RATING to rating, Params.SOURCE to Sources.HISTORY, *bookParams(workKey)
        )
        viewModelScope.launch { libraryRepository.setRating(workKey, rating) }
    }

    fun saveNotes(workKey: String, notes: String) {
        analytics.log(Events.NOTES_SAVED, Params.LENGTH to notes.trim().length, Params.SOURCE to Sources.HISTORY, *bookParams(workKey))
        viewModelScope.launch { libraryRepository.setNotes(workKey, notes) }
    }
}

/** Every finished read, newest first, grouped by the year it was finished. A re-read appears once per finish. */
internal fun groupReadsByYear(
    reads: List<FinishedRead>,
    entries: List<LibraryEntry>,
    timeZone: TimeZone = TimeZone.currentSystemDefault()
): List<HistoryViewModel.YearGroup> {
    val byKey = entries.associateBy { it.workKey }
    return reads
        .mapNotNull { read -> byKey[read.workKey]?.let { HistoryViewModel.HistoryItem(read, it) } }
        .sortedByDescending { it.read.dateFinished }
        .groupBy { it.read.dateFinished.toLocalDateTime(timeZone).year }
        .map { (year, items) -> HistoryViewModel.YearGroup(year, items) }
}
