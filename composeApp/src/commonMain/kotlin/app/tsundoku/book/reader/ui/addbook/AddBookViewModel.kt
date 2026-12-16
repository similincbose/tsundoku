package app.tsundoku.book.reader.ui.addbook

import app.tsundoku.book.reader.analytics.Dialogs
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
import app.tsundoku.book.reader.data.local.cover.CoverStorage
import app.tsundoku.book.reader.data.local.cover.DeviceCoverStorage
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.newManualKey
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.utils.Isbn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * A book typed in by hand, for one no catalogue has. Opened from search, so
 * whatever the reader searched for starts in the title (or ISBN) field; or
 * opened from a hand-added book's page to correct it ([Prefill.editKey]).
 */
class AddBookViewModel(
    prefill: Prefill,
    private val libraryRepository: LibraryRepository,
    private val coverStorage: CoverStorage = DeviceCoverStorage,
    private val clock: Clock = Clock.System,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class Prefill(val title: String = "", val isbn: String = "", val editKey: String? = null)

    data class AddBookUiState(
        val title: String = "",
        val authors: String = "",
        val pageCount: String = "",
        val year: String = "",
        val isbn: String = "",
        val publisher: String = "",
        val description: String = "",
        val status: ReadingStatus = ReadingStatus.WANT_TO_READ,
        /** The saved cover, as stored (a "localcover:" photo or a Google address). */
        val coverUrl: String? = null,
        /** A photo picked but not yet saved; shown in place of [coverUrl]. */
        val newCover: ByteArray? = null,
        val coverError: String? = null,
        /** The book being corrected, or null when adding a new one. */
        val editKey: String? = null,
        val isLoading: Boolean = false,
        /** Errors show only after a save is tried, so an empty form doesn't open in red. */
        val triedToSave: Boolean = false,
        val isSaving: Boolean = false,
        /** Set once saved: the screen opens this book's page. */
        val savedKey: String? = null,
        /** The form as it opened (or as loaded for editing), to tell whether anything was changed. */
        val baseline: Form? = null
    ) {
        val form: Form get() = Form(title, authors, pageCount, year, isbn, publisher, description, status, coverUrl)

        /** True once the reader has typed, chosen or removed anything, so leaving would lose it. */
        val hasUnsavedChanges: Boolean get() = savedKey == null && (newCover != null || form != baseline)

        val titleError: String? get() = if (title.isBlank()) "A title is needed" else null
        val pageError: String? get() = if (pageCount.isNotBlank() && pages == null) "Enter a whole number of pages" else null
        val yearError: String? get() = if (year.isNotBlank() && yearValue == null) "Enter a year, like 1944" else null
        val isbnError: String? get() = if (isbn.isNotBlank() && Isbn.fromBarcode(isbn) == null) "This isn't a valid ISBN" else null
        val isValid: Boolean get() = listOf(titleError, pageError, yearError, isbnError).all { it == null }

        val pages: Int? get() = pageCount.trim().toIntOrNull()?.takeIf { it in 1..20_000 }

        val yearValue: Int? get() = year.trim().toIntOrNull()?.takeIf { it in 1..currentYear() + 1 }
    }

    /** The fields the reader can change, compared as a whole. */
    data class Form(
        val title: String, val authors: String, val pageCount: String, val year: String, val isbn: String,
        val publisher: String, val description: String, val status: ReadingStatus, val coverUrl: String?
    )

    var uiState = mutableStateOf(
        AddBookUiState(title = prefill.title.trim(), isbn = prefill.isbn.trim(), editKey = prefill.editKey, isLoading = prefill.editKey != null)
            .let { it.copy(baseline = it.form) }
    )
        private set

    init {
        prefill.editKey?.let { key ->
            viewModelScope.launch {
                val book = libraryRepository.getCachedBook(key)
                uiState.value = if (book == null) uiState.value.copy(isLoading = false) else uiState.value.copy(
                    isLoading = false,
                    title = book.title,
                    authors = book.authors.joinToString(", "),
                    pageCount = book.pageCount?.toString().orEmpty(),
                    year = book.publicationYear?.toString().orEmpty(),
                    isbn = book.isbn.orEmpty(),
                    publisher = book.publisher.orEmpty(),
                    description = book.description.orEmpty(),
                    coverUrl = book.coverUrl
                ).let { it.copy(baseline = it.form) }
            }
        }
    }

    fun update(transform: AddBookUiState.() -> AddBookUiState) {
        uiState.value = uiState.value.transform()
    }

    fun onCoverPicked(result: CoverPhotoResult) {
        val outcome = when (result) {
            is CoverPhotoResult.Picked -> Results.PICKED
            is CoverPhotoResult.Failed -> Results.FAILED
            CoverPhotoResult.Cancelled -> Results.CANCELLED
        }
        analytics.log(Events.COVER_PHOTO_PICKED, Params.RESULT to outcome)
        (result as? CoverPhotoResult.Failed)?.cause?.let { analytics.recordError(Sources.COVER_PHOTO, it) }
        uiState.value = when (result) {
            is CoverPhotoResult.Picked -> uiState.value.copy(newCover = result.jpeg, coverError = null)
            is CoverPhotoResult.Failed -> uiState.value.copy(coverError = result.message)
            CoverPhotoResult.Cancelled -> uiState.value
        }
    }

    /** Drops the picked photo, or the saved one when none is picked; the change is kept only on save. */
    fun removeCover() {
        analytics.log(Events.COVER_PHOTO_REMOVED)
        val state = uiState.value
        uiState.value = if (state.newCover != null) state.copy(newCover = null) else state.copy(coverUrl = null)
    }

    fun save() {
        val state = uiState.value
        if (state.isSaving || state.isLoading) return
        if (!state.isValid) {
            val fields = listOfNotNull(
                state.titleError?.let { "title" }, state.pageError?.let { "pages" }, state.yearError?.let { "year" }, state.isbnError?.let { "isbn" }
            )
            analytics.log(Events.MANUAL_BOOK_REJECTED, Params.FIELDS to fields.joinToString(","))
            uiState.value = state.copy(triedToSave = true)
            return
        }
        uiState.value = state.copy(isSaving = true, triedToSave = true)
        viewModelScope.launch {
            var book = state.toBook()
            // A photo is a few hundred KB written to disk: never on the main thread
            state.newCover?.let { jpeg ->
                val url = withContext(ioDispatcher) { coverStorage.save(book.workKey, jpeg, clock.now().toEpochMilliseconds()) }
                book = book.copy(coverUrl = url)
            }
            val previous = state.editKey?.let { libraryRepository.getCachedBook(it)?.coverUrl }
            if (state.editKey != null) libraryRepository.updateDetails(book) else libraryRepository.add(book, state.status)
            val isNew = state.editKey == null
            if (isNew) analytics.log(Events.BOOK_ADDED, Params.SHELF to state.status, Params.SOURCE to Sources.TYPED_IN, Params.BOOK_SOURCE to Sources.MANUAL)
            analytics.log(
                Events.MANUAL_BOOK_SAVED,
                Params.IS_NEW to isNew,
                Params.HAS_COVER to (book.coverUrl != null),
                Params.HAS_AUTHOR to book.authors.isNotEmpty(),
                Params.HAS_PAGES to (book.pageCount != null),
                Params.HAS_ISBN to (book.isbn != null),
                Params.HAS_DESCRIPTION to (book.description != null)
            )
            // A replaced or removed photo is no longer anyone's cover
            if (previous != null && previous != book.coverUrl) withContext(ioDispatcher) { coverStorage.delete(previous) }
            uiState.value = uiState.value.copy(isSaving = false, savedKey = book.workKey)
        }
    }

    fun onDiscardAsked() = analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.DISCARD_BOOK)

    fun onDiscardDismissed() = analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.DISCARD_BOOK)

    fun onDiscarded() = analytics.log(Events.MANUAL_BOOK_DISCARDED, Params.IS_NEW to (uiState.value.editKey == null))

    fun consumeSaved() {
        uiState.value = uiState.value.copy(savedKey = null)
    }
}

internal fun AddBookViewModel.AddBookUiState.toBook(): Book = Book(
    workKey = editKey ?: newManualKey(),
    title = title.trim(),
    // "A, B" or one name per line: both are common ways to type several authors
    authors = authors.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
    isbn = isbn.takeIf { it.isNotBlank() }?.let(Isbn::fromBarcode),
    publisher = publisher.trim().ifEmpty { null },
    publicationYear = yearValue,
    pageCount = pages,
    description = description.trim().ifEmpty { null },
    coverUrl = coverUrl,
    descriptionSource = DataSource.MANUAL,
    pageCountSource = DataSource.MANUAL
)

private fun currentYear(): Int = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
