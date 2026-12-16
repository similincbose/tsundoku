package app.tsundoku.book.reader.ui.importer

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.importer.ExportReader
import app.tsundoku.book.reader.data.importer.ImportSource
import app.tsundoku.book.reader.data.importer.ImportedBook
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.TitleHint
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Brings a Goodreads or StoryGraph library across: read the export, find each
 * book on Open Library, let the reader review the matches, then save.
 */
class ImportViewModel(
    private val bookRepository: BookRepository,
    private val libraryRepository: LibraryRepository,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    companion object {
        /** Requests in flight at once: quick enough for a few hundred books, gentle on Open Library. */
        private const val PARALLEL_LOOKUPS = 3

        /** A failed lookup is tried again once before the row is marked as failed. */
        private const val ATTEMPTS = 2
    }

    enum class MatchState { PENDING, FOUND, IN_LIBRARY, NOT_FOUND, FAILED, DUPLICATE }

    /** One lookup's outcome: a match, a definite miss, or no answer from Open Library. */
    private sealed interface Lookup {
        data class Found(val book: BookSummary) : Lookup
        data object Missing : Lookup
        data object Failed : Lookup
    }

    data class ImportRow(
        val id: Int,
        val book: ImportedBook,
        val match: BookSummary? = null,
        val state: MatchState = MatchState.PENDING,
        val isSelected: Boolean = false
    )

    enum class Phase { CHOOSE_FILE, MATCHING, REVIEW, IMPORTING, DONE }

    data class ImportUiState(
        val phase: Phase = Phase.CHOOSE_FILE,
        val source: ImportSource? = null,
        val rows: List<ImportRow> = emptyList(),
        val importedCount: Int = 0,
        val message: String? = null
    ) {
        val matchedCount: Int get() = rows.count { it.state != MatchState.PENDING }
        val selectedCount: Int get() = rows.count { it.isSelected }
        fun count(state: MatchState): Int = rows.count { it.state == state }
    }

    var uiState = mutableStateOf(ImportUiState())
        private set

    fun onFilePicked(result: TextFileResult) {
        when (result) {
            TextFileResult.Cancelled -> analytics.log(Events.IMPORT_FILE_PICKED, Params.RESULT to Results.CANCELLED)
            is TextFileResult.Failed -> {
                analytics.log(Events.IMPORT_FILE_PICKED, Params.RESULT to Results.UNREADABLE)
                result.cause?.let { analytics.recordError(Sources.IMPORT_FILE, it) }
                uiState.value = uiState.value.copy(message = result.message)
            }
            is TextFileResult.Picked -> start(result.text)
        }
    }

    fun consumeMessage() {
        uiState.value = uiState.value.copy(message = null)
    }

    private fun start(text: String) {
        val file = try {
            ExportReader.read(text)
        } catch (_: ExportReader.UnknownFormatException) {
            analytics.log(Events.IMPORT_FILE_PICKED, Params.RESULT to Results.UNKNOWN_FORMAT)
            uiState.value = uiState.value.copy(message = "That file isn't a Goodreads or StoryGraph export.")
            return
        }
        analytics.log(
            Events.IMPORT_FILE_PICKED,
            Params.RESULT to if (file.books.isEmpty()) Results.EMPTY else Results.OK, Params.SOURCE to file.source, Params.COUNT to file.books.size
        )
        if (file.books.isEmpty()) {
            uiState.value = uiState.value.copy(message = "That export has no books in it.")
            return
        }
        uiState.value = ImportUiState(
            phase = Phase.MATCHING,
            source = file.source,
            rows = file.books.mapIndexed { index, book -> ImportRow(id = index, book = book) }
        )
        viewModelScope.launch { matchAll() }
    }

    private fun trackMatches() {
        val state = uiState.value
        analytics.log(
            Events.IMPORT_MATCHED,
            Params.SOURCE to state.source, Params.COUNT to state.rows.size,
            *MatchState.entries.map { Params.matched(it.name) to state.count(it) }.toTypedArray()
        )
    }

    private suspend fun matchAll() {
        match(uiState.value.rows)
        markDuplicates()
        trackMatches()
        uiState.value = uiState.value.copy(phase = Phase.REVIEW)
    }

    /** Two rows that found the same book (an edition listed twice) import once: the first stays. */
    private fun markDuplicates() {
        val seen = HashSet<String>()
        uiState.value = uiState.value.copy(
            rows = uiState.value.rows.sortedBy { it.id }.map { row ->
                val key = row.match?.workKey
                when {
                    row.state != MatchState.FOUND || key == null -> row
                    seen.add(key) -> row
                    else -> row.copy(state = MatchState.DUPLICATE, isSelected = false)
                }
            }
        )
    }

    /** Tries again for rows whose lookups failed, e.g. while Open Library was slow. */
    fun retryFailed() {
        val failed = uiState.value.rows.filter { it.state == MatchState.FAILED }
        if (failed.isEmpty()) return
        analytics.log(Events.IMPORT_RETRIED, Params.COUNT to failed.size)
        failed.forEach { row -> update(row.id) { it.copy(state = MatchState.PENDING) } }
        uiState.value = uiState.value.copy(phase = Phase.MATCHING)
        viewModelScope.launch {
            match(failed)
            markDuplicates()
            trackMatches()
            uiState.value = uiState.value.copy(phase = Phase.REVIEW)
        }
    }

    private suspend fun match(rows: List<ImportRow>) {
        val inLibrary = libraryRepository.observeLibrary().first().mapTo(HashSet()) { it.workKey }
        val permits = Semaphore(PARALLEL_LOOKUPS)
        rows.map { row ->
            viewModelScope.async {
                val lookup = permits.withPermit { lookUpWithRetry(row.book) }
                val match = (lookup as? Lookup.Found)?.book
                val state = when {
                    lookup is Lookup.Failed -> MatchState.FAILED
                    match == null -> MatchState.NOT_FOUND
                    match.workKey in inLibrary -> MatchState.IN_LIBRARY
                    else -> MatchState.FOUND
                }
                update(row.id) { it.copy(match = match, state = state, isSelected = state == MatchState.FOUND) }
            }
        }.awaitAll()
    }

    private suspend fun lookUpWithRetry(book: ImportedBook): Lookup {
        repeat(ATTEMPTS - 1) {
            val result = findOnOpenLibrary(book)
            if (result !is Lookup.Failed) return result
        }
        return findOnOpenLibrary(book)
    }

    /**
     * By ISBN when the export has one, which pins the exact book; otherwise,
     * or when Open Library lacks that edition, by title and author, accepting
     * only a result with the same title and an author in common.
     */
    private suspend fun findOnOpenLibrary(book: ImportedBook): Lookup {
        var isbnFailed = false
        book.isbn?.let { isbn ->
            when (val response = bookRepository.search(isbn, SearchField.ISBN, page = 1)) {
                is ApiResponse.Success -> response.data.books.firstOrNull()?.let { return Lookup.Found(it) }
                is ApiResponse.Failure -> isbnFailed = true
            }
        }
        val title = cleanTitle(book.title)
        val hint = TitleHint(title = title, authors = book.authors)
        val results = when (val response = bookRepository.search(hint.searchText, SearchField.ALL, page = 1)) {
            is ApiResponse.Success -> response.data.books
            // No answer means we can't say the book is missing
            is ApiResponse.Failure -> return Lookup.Failed
        }
        val match = results.firstOrNull(hint::matches)
            // "Dune: Deluxe Edition" on one side and "Dune" on the other
            ?: results.firstOrNull { TitleHint(title.substringBefore(':').trim(), book.authors).matches(it) }
        return when {
            match != null -> Lookup.Found(match)
            // The ISBN lookup failed and the title search found nothing certain: worth another try
            isbnFailed -> Lookup.Failed
            else -> Lookup.Missing
        }
    }

    /** Goodreads appends the series: "The Final Empire (Mistborn, #1)". */
    private fun cleanTitle(title: String): String = title.replace(Regex("""\s*\([^()]*#\s*\d+[^()]*\)\s*$"""), "").trim()

    fun toggle(id: Int) {
        update(id) { row -> if (row.state == MatchState.FOUND) row.copy(isSelected = !row.isSelected) else row }
    }

    fun setAllSelected(selected: Boolean) {
        analytics.log(Events.IMPORT_SELECT_ALL, Params.ENABLED to selected, Params.COUNT to uiState.value.count(MatchState.FOUND))
        uiState.value = uiState.value.copy(
            rows = uiState.value.rows.map { if (it.state == MatchState.FOUND) it.copy(isSelected = selected) else it }
        )
    }

    fun importSelected() {
        val chosen = uiState.value.rows.filter { it.isSelected && it.match != null }
        if (chosen.isEmpty()) return
        uiState.value = uiState.value.copy(phase = Phase.IMPORTING)
        viewModelScope.launch {
            var imported = 0
            chosen.forEach { row ->
                if (libraryRepository.importBook(row.match!!.toBook(), row.book)) imported++
            }
            analytics.log(
                Events.IMPORT_COMPLETED,
                Params.SOURCE to uiState.value.source, Params.COUNT to imported, Params.OFFERED to uiState.value.count(MatchState.FOUND)
            )
            uiState.value = uiState.value.copy(phase = Phase.DONE, importedCount = imported)
        }
    }

    /** Leaving before the end says where an import goes wrong or takes too long. */
    override fun onCleared() {
        val state = uiState.value
        if (state.phase != Phase.CHOOSE_FILE && state.phase != Phase.DONE) {
            analytics.log(
                Events.IMPORT_ABANDONED,
                Params.PHASE to state.phase, Params.SOURCE to state.source, Params.COUNT to state.rows.size, Params.FOUND to (state.count(MatchState.FOUND) > 0)
            )
        }
    }

    private fun update(id: Int, change: (ImportRow) -> ImportRow) {
        uiState.value = uiState.value.copy(rows = uiState.value.rows.map { if (it.id == id) change(it) else it })
    }
}
