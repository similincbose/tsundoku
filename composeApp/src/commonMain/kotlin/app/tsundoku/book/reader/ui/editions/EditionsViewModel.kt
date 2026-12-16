package app.tsundoku.book.reader.ui.editions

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
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.utils.ApiErrorMapper
import androidx.compose.ui.text.intl.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class EditionsViewModel(
    private val workKey: String,
    private val bookRepository: BookRepository,
    private val libraryRepository: LibraryRepository,
    /** Open Library's code for the reader's language, e.g. "eng"; the list opens filtered to it. */
    private val preferredLanguage: String? = Edition.openLibraryLanguage(Locale.current.language),
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    companion object {
        private const val LANGUAGE_CHIPS = 6
    }

    data class EditionsUiState(
        val isLoading: Boolean = true,
        val error: BookError? = null,
        val bookTitle: String = "",
        val editions: List<Edition> = emptyList(),
        /** Language codes with the most editions, for the filter chips. */
        val languages: List<String> = emptyList(),
        val languageFilter: String? = null,
        val chosenKey: String? = null,
        /** Set once a choice is saved, so the screen can close. */
        val isDone: Boolean = false
    ) {
        /**
         * Editions in a useful order: the reader's own first, then ones with a
         * cover and page count (the ones worth choosing), newest first.
         */
        val visible: List<Edition>
            get() = editions
                .filter { languageFilter == null || it.languageCode == languageFilter }
                .sortedWith(
                    compareByDescending<Edition> { it.key == chosenKey }
                        .thenByDescending { it.coverId != null && it.pageCount != null }
                        .thenByDescending { it.publicationYear ?: 0 }
                )
    }

    var uiState = mutableStateOf(EditionsUiState())
        private set

    init {
        load()
    }

    fun retry() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.EDITIONS)
        load()
    }

    private fun load() {
        viewModelScope.launch {
            uiState.value = uiState.value.copy(isLoading = true, error = null)
            val entry = libraryRepository.observeEntry(workKey).first()
            uiState.value = uiState.value.copy(
                bookTitle = entry?.book?.title.orEmpty(),
                // Open Library's default edition isn't the reader's until they choose it
                chosenKey = entry?.edition?.key
            )
            when (val response = bookRepository.getEditions(workKey)) {
                is ApiResponse.Success -> {
                    val editions = response.data
                    analytics.log(Events.EDITIONS_LOADED, Params.COUNT to editions.size, *bookParams(workKey))
                    val languages = editions.mapNotNull { it.languageCode }
                        .groupingBy { it }.eachCount()
                        .entries.sortedByDescending { it.value }
                        .take(LANGUAGE_CHIPS)
                        .map { it.key }
                    uiState.value = uiState.value.copy(
                        isLoading = false,
                        editions = editions,
                        languages = languages,
                        // Most works have far more editions abroad than in the reader's language
                        languageFilter = uiState.value.languageFilter ?: preferredLanguage?.takeIf { it in languages }
                    )
                }

                is ApiResponse.Failure -> {
                    val error = ApiErrorMapper.map(response)
                    analytics.log(Events.LOAD_FAILED, Params.SOURCE to Sources.EDITIONS, Params.ERROR to error)
                    uiState.value = uiState.value.copy(isLoading = false, error = error)
                }
            }
        }
    }

    fun onLanguageSelected(code: String?) {
        analytics.log(Events.EDITION_LANGUAGE_SELECTED, Params.LANGUAGE to (code ?: "all"))
        uiState.value = uiState.value.copy(languageFilter = code)
    }

    fun choose(edition: Edition) {
        analytics.log(
            Events.EDITION_CHOSEN,
            Params.EDITION_ID to edition.key, Params.LANGUAGE to edition.languageCode, Params.FORMAT to edition.format?.lowercase(), *bookParams(workKey)
        )
        viewModelScope.launch {
            libraryRepository.chooseEdition(workKey, edition)
            uiState.value = uiState.value.copy(chosenKey = edition.key, isDone = true)
        }
    }
}
