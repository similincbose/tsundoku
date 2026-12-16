package app.tsundoku.book.reader.ui.bookdetails

import app.tsundoku.book.reader.ui.components.LINK_FAILED_MESSAGE
import app.tsundoku.book.reader.analytics.Dialogs
import app.tsundoku.book.reader.analytics.CrashKeys
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Actions
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Param
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.eventParams
import app.tsundoku.book.reader.analytics.log
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.ContentWarnings
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.Genres
import app.tsundoku.book.reader.data.models.isManualKey
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.SeriesLabel
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.StoreInfo
import app.tsundoku.book.reader.data.models.StoreLink
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.repo.MoodSuggestion
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import app.tsundoku.book.reader.utils.ApiErrorMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

/**
 * Shows a book from whichever source is available: the saved copy first, so a
 * library book opens instantly and offline, then Open Library's current record,
 * which also refreshes the saved copy.
 */
class BookDetailsViewModel(
    requestedKey: String,
    private val bookRepository: BookRepository,
    private val libraryRepository: LibraryRepository,
    private val recommendationRepository: RecommendationRepository,
    /** Two letters, e.g. "en": which ebook to offer when a title is sold in several languages. */
    private val preferredLanguage: String? = null,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class BookDetailsUiState(
        val isLoading: Boolean = true,
        val book: Book? = null,
        val entry: LibraryEntry? = null,
        val error: BookError? = null,
        /** True when the remote fetch failed but a saved copy is on screen. */
        val isShowingSavedCopy: Boolean = false,
        val message: String? = null,
        /** The genre "More like this" was drawn from, and the books in it. */
        val similarGenre: String? = null,
        val similarBooks: List<BookSummary> = emptyList(),
        val series: SeriesLabel? = null,
        /** The ebook's price, once Google has answered; the page links to shops without it. */
        val storeInfo: StoreInfo? = null,
        /** Every tag used anywhere in the library, for suggestions. */
        val allTags: List<String> = emptyList(),
        /** Warnings used on other books first, then the common list, for suggestions. */
        val allWarnings: List<String> = ContentWarnings.suggestions,
        /** The reader's own moods from every book, for suggestions. */
        val allCustomMoods: List<String> = emptyList(),
        /** Whether the AI mood suggestion is available at all (the proxy is configured). */
        val canSuggestMoods: Boolean = false,
        val isSuggestingMoods: Boolean = false,
        val moodSuggestion: MoodSuggestion? = null
    ) {
        val isInLibrary: Boolean get() = entry != null
    }

    companion object {
        private const val MAX_SIMILAR_GENRES_TRIED = 2
        private const val MIN_SIMILAR_BOOKS = 4
        private const val MAX_SIMILAR_BOOKS = 12
    }

    var uiState = mutableStateOf(BookDetailsUiState(canSuggestMoods = recommendationRepository.isEnabled))
        private set

    /**
     * The work this screen reads and writes. It starts as the key that was opened
     * and switches to the surviving work when Open Library has merged that one
     * away, because the library saves books under the surviving key.
     */
    private var workKey = requestedKey
    private var entryJob: Job? = null
    private var viewLogged = false

    /** An event about the book on this page. */
    private fun track(name: String, vararg params: Pair<Param, Any?>) {
        analytics.log(name, *params, *uiState.value.book?.eventParams().orEmpty())
    }

    /** Once per page, when there's a book to show; retries and refreshes aren't new views. */
    private suspend fun trackView(savedCopy: Boolean) {
        if (viewLogged) return
        viewLogged = true
        val entry = libraryRepository.getEntry(workKey)
        analytics.setCrashKey(CrashKeys.BOOK, if (workKey.isManualKey) Sources.MANUAL else workKey)
        track(
            Events.BOOK_VIEWED,
            Params.IN_LIBRARY to (entry != null), Params.SHELF to entry?.status, Params.FORMAT to entry?.format, Params.OFFLINE_COPY to savedCopy
        )
    }

    init {
        observeEntry()
        load()
        viewModelScope.launch {
            libraryRepository.observeLibrary().collect { entries ->
                val tags = entries.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
                val warnings = (entries.flatMap { it.contentWarnings } + ContentWarnings.suggestions)
                    .distinctBy { it.lowercase() }
                val customMoods = entries.flatMap { it.customMoods }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
                uiState.value = uiState.value.copy(allTags = tags, allWarnings = warnings, allCustomMoods = customMoods)
            }
        }
    }

    private fun observeEntry() {
        entryJob?.cancel()
        entryJob = viewModelScope.launch {
            libraryRepository.observeEntry(workKey).collect { entry ->
                val state = uiState.value
                uiState.value = state.copy(
                    entry = entry,
                    // A hand-added book's saved copy is the only copy, so edits to it show at once
                    book = if (workKey.isManualKey && entry != null) entry.book else state.book ?: entry?.book,
                    isLoading = state.isLoading && entry == null
                )
            }
        }
    }

    fun retry() {
        analytics.log(Events.RETRY_TAPPED, Params.SOURCE to Sources.BOOK)
        load()
    }

    fun load() {
        if (workKey.isManualKey) return loadManual()
        viewModelScope.launch {
            uiState.value = uiState.value.copy(isLoading = uiState.value.book == null, error = null)
            when (val response = bookRepository.getDetails(workKey)) {
                is ApiResponse.Success -> {
                    // A copy saved before the merge stays under the key it was saved with
                    val savedUnderRequestedKey = libraryRepository.getEntry(workKey) != null
                    val book = if (savedUnderRequestedKey) response.data.copy(workKey = workKey) else response.data
                    if (book.workKey != workKey) {
                        workKey = book.workKey
                        observeEntry()
                    }
                    uiState.value = uiState.value.copy(
                        isLoading = false,
                        book = book,
                        isShowingSavedCopy = false
                    )
                    trackView(savedCopy = false)
                    libraryRepository.refreshMetadata(book)
                    launch {
                        // Read the state only after the lookup, so other updates made meanwhile aren't lost
                        val series = bookRepository.getSeries(book.workKey)
                        uiState.value = uiState.value.copy(series = series)
                    }
                    launch { fillGaps(book) }
                    launch { loadStoreInfo(book) }
                    loadSimilar(book)
                }

                is ApiResponse.Failure -> {
                    val saved = uiState.value.book ?: libraryRepository.getCachedBook(workKey)
                    val error = ApiErrorMapper.map(response)
                    uiState.value = uiState.value.copy(
                        isLoading = false,
                        book = saved,
                        error = if (saved == null) error else null,
                        isShowingSavedCopy = saved != null
                    )
                    analytics.log(Events.LOAD_FAILED, Params.SOURCE to Sources.BOOK, Params.ERROR to error, Params.HAS_SAVED_COPY to (saved != null))
                    if (saved != null) trackView(savedCopy = true)
                }
            }
        }
    }

    /**
     * A book the reader typed in lives only in their library, so it's read from
     * there and nothing is fetched. With an ISBN, Google may still fill in a
     * page count or description they left blank.
     */
    private fun loadManual() {
        viewModelScope.launch {
            val saved = libraryRepository.getCachedBook(workKey)
            uiState.value = uiState.value.copy(
                isLoading = false,
                book = saved,
                error = if (saved == null) BookError.NOT_FOUND else null,
                isShowingSavedCopy = false
            )
            if (saved != null) {
                trackView(savedCopy = false)
                launch { fillGaps(saved) }
                launch { loadStoreInfo(saved) }
            }
        }
    }

    private suspend fun loadStoreInfo(book: Book) {
        val info = bookRepository.getStoreInfo(book, preferredLanguage) ?: return
        uiState.value = uiState.value.copy(storeInfo = info)
    }

    /**
     * Fills a missing page count or description, after the page is already
     * showing. A saved copy may hold values Google gave before, so only what is
     * still missing is asked for.
     */
    private suspend fun fillGaps(book: Book) {
        val saved = libraryRepository.getCachedBook(book.workKey)
        val known = if (saved == null) book else book.copy(
            description = book.description ?: saved.description,
            descriptionSource = if (book.description != null) book.descriptionSource else saved.descriptionSource,
            pageCount = book.pageCount ?: saved.pageCount,
            pageCountSource = if (book.pageCount != null) book.pageCountSource else saved.pageCountSource
        )
        val filled = bookRepository.fillGaps(known)
        if (filled == book) return
        // A chosen edition still wins on screen; the page applies it over this
        uiState.value = uiState.value.copy(book = filled)
        libraryRepository.refreshMetadata(filled)
    }

    /**
     * Fills "More like this" from the book's first genre that Open Library has
     * enough other books in. Only a couple are tried, to keep requests modest.
     */
    private suspend fun loadSimilar(book: Book) {
        if (uiState.value.similarBooks.isNotEmpty()) return
        for (genre in Genres.of(book).take(MAX_SIMILAR_GENRES_TRIED)) {
            val page = (bookRepository.getSubject(Genres.slug(genre), offset = 0) as? ApiResponse.Success)?.data ?: continue
            val others = page.books.filter { it.workKey != book.workKey }
            if (others.size >= MIN_SIMILAR_BOOKS) {
                uiState.value = uiState.value.copy(similarGenre = genre, similarBooks = others.take(MAX_SIMILAR_BOOKS))
                return
            }
        }
    }

    fun addToLibrary(status: ReadingStatus) {
        val book = uiState.value.book ?: return
        viewModelScope.launch {
            val added = libraryRepository.add(book, status)
            if (added) track(Events.BOOK_ADDED, Params.SHELF to status, Params.SOURCE to Sources.BOOK_PAGE)
            showMessage(if (added) "Added to ${status.label}" else "Already in your library")
        }
    }

    fun setStatus(status: ReadingStatus) {
        if (uiState.value.entry == null) {
            addToLibrary(status)
            return
        }
        val from = uiState.value.entry?.status
        if (from != status) track(Events.SHELF_CHANGED, Params.FROM to from, Params.TO to status, Params.SOURCE to Sources.BOOK_PAGE)
        viewModelScope.launch {
            libraryRepository.setStatus(workKey, status)
            showMessage("Moved to ${status.label}")
        }
    }

    fun setRating(rating: Double?) {
        track(if (rating == null) Events.RATING_CLEARED else Events.RATING_SET, Params.RATING to rating, Params.SOURCE to Sources.BOOK_PAGE)
        viewModelScope.launch { libraryRepository.setRating(workKey, rating) }
    }

    fun addTag(tag: String) {
        val entry = uiState.value.entry ?: return
        // Reuse an existing tag's spelling, so "Book club" and "book club" stay one tag
        val spelling = uiState.value.allTags.firstOrNull { it.equals(tag.trim(), ignoreCase = true) } ?: tag
        track(Events.TAG_CHANGED, Params.ACTION to Actions.ADDED, Params.COUNT to entry.tags.size + 1)
        viewModelScope.launch { libraryRepository.setTags(workKey, entry.tags + spelling) }
    }

    fun removeTag(tag: String) {
        val entry = uiState.value.entry ?: return
        track(Events.TAG_CHANGED, Params.ACTION to Actions.REMOVED, Params.COUNT to entry.tags.size - 1)
        viewModelScope.launch { libraryRepository.setTags(workKey, entry.tags - tag) }
    }

    fun addWarning(warning: String) {
        val entry = uiState.value.entry ?: return
        val spelling = uiState.value.allWarnings.firstOrNull { it.equals(warning.trim(), ignoreCase = true) } ?: warning
        track(Events.WARNING_CHANGED, Params.ACTION to Actions.ADDED, Params.COUNT to entry.contentWarnings.size + 1)
        viewModelScope.launch { libraryRepository.setContentWarnings(workKey, entry.contentWarnings + spelling) }
    }

    fun removeWarning(warning: String) {
        val entry = uiState.value.entry ?: return
        track(Events.WARNING_CHANGED, Params.ACTION to Actions.REMOVED, Params.COUNT to entry.contentWarnings.size - 1)
        viewModelScope.launch { libraryRepository.setContentWarnings(workKey, entry.contentWarnings - warning) }
    }

    fun setFormat(format: BookFormat) {
        val entry = uiState.value.entry ?: return
        if (entry.format == format) return
        track(Events.FORMAT_CHANGED, Params.FROM to entry.format, Params.TO to format)
        viewModelScope.launch {
            libraryRepository.setFormat(workKey, format)
            if (format.isAudio != entry.format.isAudio && entry.status == ReadingStatus.READING) {
                uiState.value = uiState.value.copy(
                    message = if (format.isAudio) "Now tracking minutes. Set the length in Update progress." else "Now tracking pages"
                )
            }
        }
    }

    fun toggleOwned() {
        val entry = uiState.value.entry ?: return
        track(Events.OWNED_CHANGED, Params.ENABLED to !entry.isOwned)
        viewModelScope.launch { libraryRepository.setOwned(workKey, !entry.isOwned) }
    }

    fun toggleFavorite() {
        val entry = uiState.value.entry ?: return
        track(Events.FAVORITE_CHANGED, Params.ENABLED to !entry.isFavorite)
        viewModelScope.launch { libraryRepository.setFavorite(workKey, !entry.isFavorite) }
    }

    fun toggleUpNext() {
        val entry = uiState.value.entry ?: return
        viewModelScope.launch {
            val changed = libraryRepository.setUpNext(workKey, !entry.isUpNext)
            track(Events.UP_NEXT_CHANGED, Params.ENABLED to !entry.isUpNext, Params.RESULT to if (changed) Results.OK else Results.FULL)
            when {
                !changed -> showMessage("Up next holds ${LibraryEntry.UP_NEXT_LIMIT} books. Start or remove one first.")
                entry.isUpNext -> showMessage("Removed from Up next")
                else -> showMessage("Added to Up next")
            }
        }
    }

    fun toggleMood(mood: Mood) {
        val entry = uiState.value.entry ?: return
        val moods = if (mood in entry.moods) entry.moods - mood else entry.moods + mood
        trackMood(mood, added = mood !in entry.moods)
        viewModelScope.launch { libraryRepository.setMoods(workKey, moods) }
    }

    /** [mood] is null for one the reader named, whose words stay on the device. */
    private fun trackMood(mood: Mood?, added: Boolean) =
        track(Events.MOOD_CHANGED, Params.MOOD to (mood ?: "custom"), Params.ACTION to if (added) Actions.ADDED else Actions.REMOVED)

    /** A mood the reader names; one that matches a listed mood switches that on instead. */
    fun addCustomMood(text: String) {
        val entry = uiState.value.entry ?: return
        val listed = Mood.matching(text)
        if (listed != null) {
            if (listed !in entry.moods) {
                trackMood(listed, added = true)
                viewModelScope.launch { libraryRepository.setMoods(workKey, entry.moods + listed) }
            }
            return
        }
        // Reuse the spelling from another book, so "Cosy" and "cosy" stay one mood in Stats
        val spelling = uiState.value.allCustomMoods.firstOrNull { it.equals(text.trim(), ignoreCase = true) } ?: text
        trackMood(null, added = true)
        viewModelScope.launch { libraryRepository.setCustomMoods(workKey, entry.customMoods + spelling) }
    }

    fun removeCustomMood(mood: String) {
        val entry = uiState.value.entry ?: return
        trackMood(null, added = false)
        viewModelScope.launch { libraryRepository.setCustomMoods(workKey, entry.customMoods - mood) }
    }

    fun suggestMoods() {
        val entry = uiState.value.entry ?: return
        if (uiState.value.isSuggestingMoods) return
        uiState.value = uiState.value.copy(isSuggestingMoods = true, moodSuggestion = null)
        track(Events.MOOD_SUGGESTION, Params.ACTION to Actions.REQUESTED)
        viewModelScope.launch {
            val suggestion = recommendationRepository.suggestMoods(entry)
            track(Events.MOOD_SUGGESTION, Params.ACTION to if (suggestion == null) Actions.NONE else Actions.SHOWN)
            uiState.value = uiState.value.copy(
                isSuggestingMoods = false,
                moodSuggestion = suggestion,
                message = if (suggestion == null) "No suggestion for this book right now" else uiState.value.message
            )
        }
    }

    /** Adds the suggested moods to the reader's own, and the pace if they haven't chosen one. */
    fun acceptMoodSuggestion() {
        val entry = uiState.value.entry ?: return
        val suggestion = uiState.value.moodSuggestion ?: return
        track(Events.MOOD_SUGGESTION, Params.ACTION to Actions.ACCEPTED)
        uiState.value = uiState.value.copy(moodSuggestion = null)
        viewModelScope.launch {
            libraryRepository.setMoods(workKey, entry.moods + suggestion.moods)
            if (entry.pace == null && suggestion.pace != null) libraryRepository.setPace(workKey, suggestion.pace)
        }
    }

    fun dismissMoodSuggestion() {
        track(Events.MOOD_SUGGESTION, Params.ACTION to Actions.DISMISSED)
        uiState.value = uiState.value.copy(moodSuggestion = null)
    }

    /** Choosing the current pace again clears it. */
    fun selectPace(pace: Pace) {
        val entry = uiState.value.entry ?: return
        track(Events.PACE_CHANGED, Params.PACE to (pace.takeIf { it != entry.pace } ?: "cleared"))
        viewModelScope.launch { libraryRepository.setPace(workKey, pace.takeIf { it != entry.pace }) }
    }

    fun saveNotes(notes: String) {
        track(Events.NOTES_SAVED, Params.LENGTH to notes.trim().length, Params.SOURCE to Sources.BOOK_PAGE)
        viewModelScope.launch {
            libraryRepository.setNotes(workKey, notes)
            showMessage("Notes saved")
        }
    }

    fun onBuyLinkOpened(link: StoreLink) {
        val price = uiState.value.storeInfo?.ebook?.price?.takeIf { link.isEbook }
        track(
            Events.BUY_LINK_OPENED,
            Params.STORE to link.store, Params.LINK_TYPE to if (link.isEbook) "ebook" else "search",
            Params.PRICE to price?.amount, Params.CURRENCY to price?.currencyCode
        )
    }

    fun remove() {
        track(Events.BOOK_REMOVED, Params.SHELF to uiState.value.entry?.status)
        viewModelScope.launch {
            // Finishes even if the page closes straight after (as it does for a
            // hand-added book), which cancels this ViewModel's scope
            withContext(NonCancellable) { libraryRepository.remove(workKey) }
            showMessage("Removed from your library")
        }
    }

    fun onLinkFailed() = showMessage(LINK_FAILED_MESSAGE)

    fun onRemoveAsked() = track(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.REMOVE_BOOK)

    fun onRemoveDismissed() = track(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.REMOVE_BOOK)

    fun onShelfSheetOpened() = track(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.SHELF)

    fun onShelfSheetDismissed() = track(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.SHELF)

    fun consumeMessage() {
        uiState.value = uiState.value.copy(message = null)
    }

    private fun showMessage(text: String) {
        uiState.value = uiState.value.copy(message = text)
    }
}
