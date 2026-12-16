package app.tsundoku.book.reader.ui.search

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.bookParams
import app.tsundoku.book.reader.analytics.log
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.TitleHint
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.ui.scanner.ScanResult
import app.tsundoku.book.reader.utils.ApiErrorMapper
import app.tsundoku.book.reader.utils.Isbn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchViewModel(
    private val bookRepository: BookRepository,
    private val libraryRepository: LibraryRepository,
    private val prefs: AppPreference,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    companion object {
        private const val SEARCH_DEBOUNCE_MILLIS = 450L
        private const val MIN_QUERY_LENGTH = 2
        private val ISBN_LENGTHS = setOf(10, 13)

        /** Normalises what the reader typed into what Open Library expects for the field. */
        fun normalise(query: String, field: SearchField): String = when (field) {
            SearchField.ISBN -> query.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
            else -> query.trim().replace(Regex("\\s+"), " ")
        }

        /** Below these thresholds a request would only return noise, so none is made. */
        fun isSearchable(normalised: String, field: SearchField): Boolean = when (field) {
            SearchField.ISBN -> normalised.length in ISBN_LENGTHS
            else -> normalised.length >= MIN_QUERY_LENGTH
        }
    }

    /** The ISBN that Open Library didn't know, and the title Google Books gave for it. */
    data class TitleFallback(val isbn: String, val hint: TitleHint)

    data class SearchUiState(
        val query: String = "",
        val field: SearchField = SearchField.ALL,
        val results: List<BookSummary> = emptyList(),
        val totalCount: Int = 0,
        val page: Int = 0,
        val hasMore: Boolean = false,
        val isLoading: Boolean = false,
        val isLoadingMore: Boolean = false,
        val error: BookError? = null,
        val loadMoreFailed: Boolean = false,
        val hasSearched: Boolean = false,
        val recentSearches: List<String> = emptyList(),
        val libraryKeys: Set<String> = emptySet(),
        val isScanning: Boolean = false,
        /** A problem with a scan, shown briefly. */
        val scanMessage: String? = null,
        /** Set when a scanned ISBN matched exactly one book, so the screen opens it. */
        val openWorkKey: String? = null,
        /** Bumped to move the keyboard into the search box. */
        val focusRequest: Int = 0,
        /** Set when an ISBN wasn't on Open Library and Google Books named the book instead. */
        val titleFallback: TitleFallback? = null
    ) {
        val showSuggestions: Boolean get() = query.isBlank()
        val isEmptyResult: Boolean get() = hasSearched && !isLoading && error == null && results.isEmpty()
    }

    var uiState = mutableStateOf(SearchUiState(recentSearches = prefs.recentSearches))
        private set

    private var searchJob: Job? = null

    /** The query and field the current results belong to, so the same search is never sent twice. */
    private var loadedRequest: Pair<String, SearchField>? = null

    /** A scan's search is running; if it finds exactly one book, open it. */
    private var openSingleMatch = false

    /** What led to the next search, for analytics. The search text itself is never logged. */
    private var searchTrigger = "typed"

    init {
        viewModelScope.launch {
            prefs.recentSearchesFlow.collect { uiState.value = uiState.value.copy(recentSearches = it) }
        }
        viewModelScope.launch {
            libraryRepository.observeLibrary().collect { entries ->
                uiState.value = uiState.value.copy(libraryKeys = entries.mapTo(HashSet()) { it.workKey })
            }
        }
    }

    fun onQueryChanged(value: String) {
        searchTrigger = "typed"
        uiState.value = uiState.value.copy(query = value, titleFallback = null)
        scheduleSearch(debounce = true)
    }

    fun onFieldChanged(field: SearchField) {
        if (field == uiState.value.field) return
        searchTrigger = "field_changed"
        analytics.log(Events.SEARCH_FIELD_CHANGED, Params.FIELD to field)
        uiState.value = uiState.value.copy(field = field, titleFallback = null)
        scheduleSearch(debounce = false)
    }

    /** The keyboard's search action: skip the debounce and remember the query. */
    fun onSubmit() {
        val state = uiState.value
        if (isSearchable(normalise(state.query, state.field), state.field)) {
            prefs.addRecentSearch(state.query)
        }
        scheduleSearch(debounce = false)
    }

    fun onRecentSearchClick(query: String) {
        searchTrigger = "recent"
        analytics.log(Events.SEARCH_SUGGESTION_USED, Params.TYPE to "recent")
        uiState.value = uiState.value.copy(query = query, field = SearchField.ALL)
        onSubmit()
    }

    fun onSubjectSuggestionClick(subject: String) {
        searchTrigger = "subject"
        analytics.log(Events.SEARCH_SUGGESTION_USED, Params.TYPE to "subject", Params.SUBJECT to subject)
        uiState.value = uiState.value.copy(query = subject, field = SearchField.ALL)
        scheduleSearch(debounce = false)
    }

    /** Opening a result is the clearest sign the query was worth keeping. */
    fun onResultOpened(workKey: String) {
        val state = uiState.value
        analytics.log(
            Events.BOOK_OPENED,
            Params.SOURCE to Sources.SEARCH,
            Params.POSITION to state.results.indexOfFirst { it.workKey == workKey } + 1,
            Params.FIELD to state.field,
            Params.IN_LIBRARY to (workKey in state.libraryKeys),
            *bookParams(workKey)
        )
        prefs.addRecentSearch(uiState.value.query)
    }

    fun startScan() {
        analytics.log(Events.SCAN_STARTED)
        uiState.value = uiState.value.copy(isScanning = true, scanMessage = null)
    }

    /** A scanned ISBN searches by ISBN; the book's barcode is the one with a 978 or 979 prefix. */
    fun onScanResult(result: ScanResult) {
        uiState.value = uiState.value.copy(isScanning = false)
        when (result) {
            ScanResult.Cancelled -> analytics.log(Events.SCAN_FINISHED, Params.RESULT to Results.CANCELLED)
            is ScanResult.Unavailable -> {
                analytics.log(Events.SCAN_FINISHED, Params.RESULT to Results.UNAVAILABLE)
                result.cause?.let { analytics.recordError(Sources.BARCODE, it) }
                uiState.value = uiState.value.copy(scanMessage = result.message)
            }
            is ScanResult.Scanned -> {
                val isbn = Isbn.fromBarcode(result.rawValue)
                analytics.log(Events.SCAN_FINISHED, Params.RESULT to if (isbn == null) Results.NOT_AN_ISBN else Results.ISBN)
                if (isbn == null) {
                    uiState.value = uiState.value.copy(
                        scanMessage = "That barcode isn't an ISBN. Try the one on the back cover that starts with 978."
                    )
                    return
                }
                openSingleMatch = true
                searchTrigger = "scan"
                uiState.value = uiState.value.copy(query = isbn, field = SearchField.ISBN)
                scheduleSearch(debounce = false)
            }
        }
    }

    /** [openMatch]: a scan goes straight to the book; a typed ISBN shows the matches to pick from. */
    private fun searchByTitleFrom(isbn: String, hint: TitleHint, openMatch: Boolean) {
        openSingleMatch = openMatch
        uiState.value = uiState.value.copy(
            query = hint.searchText,
            field = SearchField.ALL,
            titleFallback = TitleFallback(isbn = isbn, hint = hint)
        )
        scheduleSearch(debounce = false)
    }

    /**
     * Open Library often lacks regional editions, so an unknown ISBN usually
     * still has its book under another edition: switch to searching by title.
     */
    fun searchByTitleInstead() {
        analytics.log(Events.SEARCH_BY_TITLE_USED)
        searchJob?.cancel()
        loadedRequest = null
        val state = uiState.value
        uiState.value = SearchUiState(
            field = SearchField.TITLE,
            recentSearches = state.recentSearches,
            libraryKeys = state.libraryKeys,
            focusRequest = state.focusRequest + 1
        )
    }

    fun consumeScanMessage() {
        uiState.value = uiState.value.copy(scanMessage = null)
    }

    fun consumeOpenWorkKey() {
        uiState.value = uiState.value.copy(openWorkKey = null)
    }

    fun clearRecentSearches() {
        analytics.log(Events.SEARCH_HISTORY_CLEARED, Params.SOURCE to Sources.SEARCH)
        prefs.clearRecentSearches()
    }

    fun clearQuery() {
        analytics.log(Events.SEARCH_CLEARED, Params.COUNT to uiState.value.results.size)
        searchJob?.cancel()
        loadedRequest = null
        uiState.value = SearchUiState(
            field = uiState.value.field,
            recentSearches = uiState.value.recentSearches,
            libraryKeys = uiState.value.libraryKeys
        )
    }

    fun retry() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.SEARCH)
        loadedRequest = null
        scheduleSearch(debounce = false)
    }

    fun retryLoadMore() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.SEARCH_MORE)
        loadMore()
    }

    fun loadMore() {
        val state = uiState.value
        if (!state.hasMore || state.isLoadingMore || state.isLoading) return
        val request = loadedRequest ?: return

        searchJob = viewModelScope.launch {
            uiState.value = uiState.value.copy(isLoadingMore = true, loadMoreFailed = false)
            val nextPage = state.page + 1
            when (val response = bookRepository.search(request.first, request.second, nextPage)) {
                is ApiResponse.Success -> {
                    analytics.log(Events.SEARCH_MORE_LOADED, Params.PAGE to nextPage, Params.FIELD to request.second)
                    val known = uiState.value.results.mapTo(HashSet()) { it.workKey }
                    uiState.value = uiState.value.copy(
                        results = uiState.value.results + response.data.books.filterNot { it.workKey in known },
                        page = nextPage,
                        hasMore = response.data.hasMore,
                        isLoadingMore = false
                    )
                }

                is ApiResponse.Failure -> {
                    analytics.log(
                        Events.LOAD_FAILED,
                        Params.SOURCE to Sources.SEARCH_MORE, Params.ERROR to ApiErrorMapper.map(response), Params.PAGE to nextPage
                    )
                    uiState.value = uiState.value.copy(isLoadingMore = false, loadMoreFailed = true)
                }
            }
        }
    }

    private fun scheduleSearch(debounce: Boolean) {
        searchJob?.cancel()
        // The cancelled job may have been a page load that never got to clear its flag
        uiState.value = uiState.value.copy(isLoadingMore = false)
        val state = uiState.value
        val normalised = normalise(state.query, state.field)

        if (!isSearchable(normalised, state.field)) {
            loadedRequest = null
            uiState.value = state.copy(
                results = emptyList(),
                hasSearched = false,
                isLoading = false,
                error = null,
                hasMore = false
            )
            return
        }
        if (loadedRequest == normalised to state.field && state.error == null) return

        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
            uiState.value = uiState.value.copy(isLoading = true, error = null, loadMoreFailed = false)

            // Cancelling searchJob drops this response if the reader has typed on
            when (val response = bookRepository.search(normalised, state.field, page = 1)) {
                is ApiResponse.Success -> {
                    loadedRequest = normalised to state.field
                    val books = response.data.books
                    val fromScan = openSingleMatch
                    openSingleMatch = false

                    // An ISBN Open Library doesn't know: name the book through Google
                    // Books, then look for it on Open Library by title instead
                    if (books.isEmpty() && state.field == SearchField.ISBN) {
                        val hint = bookRepository.findTitleForIsbn(normalised)
                        if (hint != null) {
                            searchByTitleFrom(isbn = normalised, hint = hint, openMatch = fromScan)
                            return@launch
                        }
                    }

                    val fallback = uiState.value.titleFallback
                    analytics.log(
                        Events.SEARCH_PERFORMED,
                        Params.FIELD to state.field, Params.TRIGGER to searchTrigger, Params.LENGTH to normalised.length,
                        Params.COUNT to response.data.totalCount, Params.FOUND to books.isNotEmpty(), Params.ISBN_BY_TITLE to (fallback != null)
                    )
                    uiState.value = uiState.value.copy(
                        results = books,
                        totalCount = response.data.totalCount,
                        page = 1,
                        hasMore = response.data.hasMore,
                        isLoading = false,
                        hasSearched = true,
                        openWorkKey = when {
                            !fromScan -> null
                            // A title search also finds omnibuses and study guides; open the one that is this book
                            fallback != null -> (books.firstOrNull(fallback.hint::matches) ?: books.singleOrNull())?.workKey
                            else -> books.singleOrNull()?.workKey
                        }
                    )
                }

                is ApiResponse.Failure -> {
                    loadedRequest = null
                    openSingleMatch = false
                    val error = ApiErrorMapper.map(response)
                    analytics.log(Events.LOAD_FAILED, Params.SOURCE to Sources.SEARCH, Params.ERROR to error)
                    uiState.value = uiState.value.copy(
                        results = emptyList(),
                        isLoading = false,
                        hasSearched = true,
                        error = error
                    )
                }
            }
        }
    }
}
