package app.tsundoku.book.reader.data.repo

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.tsundoku.book.reader.data.local.database.joinForStorage
import app.tsundoku.book.reader.data.local.database.moodsForStorage
import app.tsundoku.book.reader.data.local.database.toDomain
import app.tsundoku.book.reader.data.importer.ImportedBook
import app.tsundoku.book.reader.data.local.cover.CoverStorage
import app.tsundoku.book.reader.data.local.cover.DeviceCoverStorage
import app.tsundoku.book.reader.data.local.cover.isLocalCover
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.database.BookTrackerDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * The personal library. Everything here is local, so it works offline, and
 * reads are exposed as flows so a change made on one screen shows up on every
 * other without a manual refresh.
 */
class LibraryRepository(
    private val database: BookTrackerDatabase,
    private val clock: Clock = Clock.System,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val coverStorage: CoverStorage = DeviceCoverStorage
) {

    private val bookQueries = database.bookQueries
    private val userBookQueries = database.userBookQueries
    private val progressQueries = database.readingProgressQueries
    private val readQueries = database.finishedReadQueries
    private val editionQueries = database.chosenEditionQueries

    fun observeLibrary(): Flow<List<LibraryEntry>> =
        userBookQueries.selectAllEntries().asFlow().mapToList(dispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeEntry(workKey: String): Flow<LibraryEntry?> =
        userBookQueries.selectEntryByKey(workKey).asFlow().mapToOneOrNull(dispatcher)
            .map { it?.toDomain() }

    /** Every progress update across the library, newest first: the reading journal. */
    fun observeAllProgress(): Flow<List<ProgressEntry>> =
        progressQueries.selectAll().asFlow().mapToList(dispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeProgress(workKey: String): Flow<List<ProgressEntry>> =
        progressQueries.selectByKey(workKey).asFlow().mapToList(dispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    /** Every finish, newest first; a book read twice appears twice. */
    fun observeReads(): Flow<List<FinishedRead>> =
        readQueries.selectAll().asFlow().mapToList(dispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    suspend fun getEntry(workKey: String): LibraryEntry? = withContext(dispatcher) {
        userBookQueries.selectEntryByKey(workKey).executeAsOneOrNull()?.toDomain()
    }

    /** Cached metadata for a book, present once it has been added to the library. */
    suspend fun getCachedBook(workKey: String): Book? = withContext(dispatcher) {
        bookQueries.selectByKey(workKey).executeAsOneOrNull()?.toDomain()
    }

    /**
     * Adds a book with the given starting status. Returns false and changes
     * nothing when the work is already in the library, which is what keeps a
     * book from appearing twice however it was found.
     */
    suspend fun add(book: Book, status: ReadingStatus): Boolean = withContext(dispatcher) {
        val now = clock.now()
        database.transactionWithResult {
            if (userBookQueries.selectEntryByKey(book.workKey).executeAsOneOrNull() != null) {
                return@transactionWithResult false
            }
            writeBook(mergeWithCached(book))
            val entry = LibraryEntry.create(book, status, now)
            userBookQueries.insertIfAbsent(
                work_key = entry.workKey,
                status = entry.status.name,
                date_added = entry.dateAdded.toEpochMilliseconds(),
                date_started = entry.dateStarted?.toEpochMilliseconds(),
                date_finished = entry.dateFinished?.toEpochMilliseconds(),
                current_page = entry.currentPage.toLong(),
                total_pages = null,
                rating_quarters = null,
                notes = null,
                last_updated = entry.lastUpdated.toEpochMilliseconds()
            )
            if (status == ReadingStatus.FINISHED) {
                recordRead(entry)
                if (entry.totalPages != null) logProgress(entry.workKey, entry.currentPage, note = null)
            }
            true
        }
    }

    /**
     * Saves a book brought over from another app with the history it had
     * there: shelf, dates, rating, notes and, from StoryGraph, moods and pace.
     * Returns false, changing nothing, when the work is already in the library.
     */
    suspend fun importBook(book: Book, imported: ImportedBook): Boolean = withContext(dispatcher) {
        val now = clock.now()
        database.transactionWithResult {
            if (userBookQueries.selectEntryByKey(book.workKey).executeAsOneOrNull() != null) {
                return@transactionWithResult false
            }
            writeBook(mergeWithCached(book))
            val added = imported.dateAdded ?: now
            val isFinished = imported.status == ReadingStatus.FINISHED
            // A finished book with no date read is dated when it was added, so it lands in a sensible year
            val finished = if (isFinished) imported.dateFinished ?: added else null
            // An audiobook's length is in minutes, which no export gives
            val total = if (imported.format.isAudio) null else imported.pageCount ?: book.pageCount
            val entry = LibraryEntry(
                book = book,
                status = imported.status,
                dateAdded = added,
                dateStarted = if (imported.status == ReadingStatus.WANT_TO_READ) null else added,
                dateFinished = finished,
                currentPage = if (isFinished) total ?: 0 else 0,
                // The export's page count is the reader's own edition
                totalPagesOverride = imported.pageCount.takeUnless { imported.format.isAudio },
                lastUpdated = now,
                isOwned = imported.isOwned,
                moods = imported.moods,
                customMoods = LibraryEntry.cleanCustomMoods(imported.customMoods),
                pace = imported.pace,
                format = imported.format,
                contentWarnings = imported.contentWarnings
            ).withRating(imported.rating, now).withTags(imported.tags, now).let { entry -> imported.notes?.let { entry.withNotes(it, now) } ?: entry }
            userBookQueries.insertIfAbsent(
                work_key = entry.workKey,
                status = entry.status.name,
                date_added = entry.dateAdded.toEpochMilliseconds(),
                date_started = entry.dateStarted?.toEpochMilliseconds(),
                date_finished = entry.dateFinished?.toEpochMilliseconds(),
                current_page = entry.currentPage.toLong(),
                total_pages = null,
                rating_quarters = null,
                notes = null,
                last_updated = entry.lastUpdated.toEpochMilliseconds()
            )
            writeEntry(entry)
            if (isFinished) recordRead(entry)
            true
        }
    }

    /** Refreshes cached metadata for a saved book, never replacing known values with gaps. */
    suspend fun refreshMetadata(book: Book) = withContext(dispatcher) {
        database.transaction {
            if (bookQueries.selectByKey(book.workKey).executeAsOneOrNull() != null) {
                writeBook(mergeWithCached(book))
            }
        }
    }

    /**
     * Saves the reader's corrections to a book they typed in. Unlike
     * [refreshMetadata], a field left blank is cleared: the reader meant it.
     * The cover is the form's own (kept, replaced or removed there); the
     * edition and subjects aren't on the form, so they're kept; a value
     * left as it was keeps its credit (a page count Google filled, say).
     */
    suspend fun updateDetails(book: Book) = withContext(dispatcher) {
        database.transaction {
            val cached = bookQueries.selectByKey(book.workKey).executeAsOneOrNull()?.toDomain() ?: return@transaction
            writeBook(
                book.copy(
                    coverId = cached.coverId,
                    editionKey = cached.editionKey,
                    subjects = cached.subjects,
                    descriptionSource = if (book.description == cached.description) cached.descriptionSource else book.descriptionSource,
                    pageCountSource = if (book.pageCount == cached.pageCount) cached.pageCountSource else book.pageCountSource
                )
            )
        }
    }

    suspend fun setStatus(workKey: String, status: ReadingStatus) = updateEntry(workKey) { entry, now ->
        val updated = entry.movedTo(status, now)
        if (status == ReadingStatus.FINISHED && updated.currentPage != entry.currentPage) {
            logProgress(workKey, updated.currentPage, note = null)
        }
        updated
    }

    /** Moves the bookmark and records the update in the reading history. */
    suspend fun updateProgress(workKey: String, page: Int, note: String? = null) =
        updateEntry(workKey) { entry, now ->
            val updated = entry.withProgress(page, now)
            logProgress(workKey, updated.currentPage, note?.trim()?.ifEmpty { null })
            updated
        }

    suspend fun setTotalPages(workKey: String, pages: Int?) =
        updateEntry(workKey) { entry, now -> entry.withTotalPages(pages, now) }

    suspend fun setRating(workKey: String, rating: Double?) =
        updateEntry(workKey) { entry, now -> entry.withRating(rating, now) }

    suspend fun setOwned(workKey: String, owned: Boolean) =
        updateEntry(workKey) { entry, now -> entry.withOwned(owned, now) }

    suspend fun setFavorite(workKey: String, favorite: Boolean) =
        updateEntry(workKey) { entry, now -> entry.withFavorite(favorite, now) }

    suspend fun setMoods(workKey: String, moods: Set<Mood>) =
        updateEntry(workKey) { entry, now -> entry.withMoods(moods, now) }

    suspend fun setCustomMoods(workKey: String, moods: List<String>) =
        updateEntry(workKey) { entry, now -> entry.withCustomMoods(moods, now) }

    suspend fun setTags(workKey: String, tags: List<String>) =
        updateEntry(workKey) { entry, now -> entry.withTags(tags, now) }

    suspend fun setFormat(workKey: String, format: BookFormat) =
        updateEntry(workKey) { entry, now -> entry.withFormat(format, now) }

    suspend fun setContentWarnings(workKey: String, warnings: List<String>) =
        updateEntry(workKey) { entry, now -> entry.withContentWarnings(warnings, now) }

    suspend fun setPace(workKey: String, pace: Pace?) =
        updateEntry(workKey) { entry, now -> entry.withPace(pace, now) }

    /**
     * Adds a book to or takes it off Up next. Returns false, changing nothing,
     * when the list already holds [LibraryEntry.UP_NEXT_LIMIT] books.
     */
    suspend fun setUpNext(workKey: String, queued: Boolean): Boolean = withContext(dispatcher) {
        val isFull = userBookQueries.countUpNext().executeAsOne() >= LibraryEntry.UP_NEXT_LIMIT
        val entry = getEntry(workKey) ?: return@withContext false
        if (queued && !entry.isUpNext && isFull) return@withContext false
        updateEntry(workKey) { current, now -> current.withUpNext(queued, now) }
        true
    }

    suspend fun setNotes(workKey: String, notes: String) =
        updateEntry(workKey) { entry, now -> entry.withNotes(notes, now) }

    suspend fun remove(workKey: String) = withContext(dispatcher) {
        val photo = bookQueries.selectByKey(workKey).executeAsOneOrNull()?.cover_url?.takeIf { it.isLocalCover() }
        database.transaction {
            progressQueries.deleteByKey(workKey)
            readQueries.deleteByKey(workKey)
            editionQueries.deleteByKey(workKey)
            userBookQueries.deleteByKey(workKey)
            bookQueries.deleteByKey(workKey)
        }
        // A picked photo belongs to this book alone, so it goes with it
        photo?.let { coverStorage.delete(it) }
    }

    suspend fun clearAll() = withContext(dispatcher) {
        val photos = database.backupQueries.libraryBooks().executeAsList().mapNotNull { it.cover_url?.takeIf { url -> url.isLocalCover() } }
        database.transaction {
            progressQueries.deleteAll()
            readQueries.deleteAll()
            editionQueries.deleteAll()
            userBookQueries.deleteAll()
            bookQueries.deleteAll()
        }
        photos.forEach { coverStorage.delete(it) }
    }

    private suspend fun updateEntry(
        workKey: String,
        transform: (LibraryEntry, kotlin.time.Instant) -> LibraryEntry
    ) = withContext(dispatcher) {
        val now = clock.now()
        database.transaction {
            val entry = userBookQueries.selectEntryByKey(workKey).executeAsOneOrNull()?.toDomain()
                ?: return@transaction
            val updated = transform(entry, now)
            if (updated == entry) return@transaction
            recordFinishChange(entry, updated)
            writeEntry(updated)
        }
    }

    /**
     * Makes [edition] the reader's copy. Its page count takes over from any
     * count the reader typed, since choosing an edition is the better answer
     * to the same question; the bookmark is kept within the new length.
     */
    suspend fun chooseEdition(workKey: String, edition: Edition) = withContext(dispatcher) {
        val now = clock.now()
        database.transaction {
            if (userBookQueries.selectEntryByKey(workKey).executeAsOneOrNull() == null) return@transaction
            editionQueries.upsert(
                work_key = workKey,
                edition_key = edition.key,
                title = edition.title,
                publisher = edition.publisher,
                publication_year = edition.publicationYear?.toLong(),
                page_count = edition.pageCount?.toLong(),
                isbn = edition.isbn,
                cover_id = edition.coverId,
                language = edition.languageCode,
                format = edition.format
            )
            val entry = userBookQueries.selectEntryByKey(workKey).executeAsOne().toDomain()
            val total = if (edition.pageCount != null) entry.book.pageCount else entry.totalPages
            writeEntry(
                entry.copy(
                    // Only an edition that knows its length replaces the count the reader typed
                    totalPagesOverride = if (edition.pageCount != null) null else entry.totalPagesOverride,
                    currentPage = total?.let { entry.currentPage.coerceAtMost(it) } ?: entry.currentPage,
                    lastUpdated = now
                )
            )
        }
    }

    /** Goes back to Open Library's default edition for the work. */
    suspend fun clearEdition(workKey: String) = withContext(dispatcher) {
        editionQueries.deleteByKey(workKey)
    }

    private fun writeEntry(updated: LibraryEntry) {
        userBookQueries.update(
            status = updated.status.name,
            date_started = updated.dateStarted?.toEpochMilliseconds(),
            date_finished = updated.dateFinished?.toEpochMilliseconds(),
            current_page = updated.currentPage.toLong(),
            total_pages = updated.totalPagesOverride?.toLong(),
            rating_quarters = updated.rating?.let { kotlin.math.round(it * 4).toLong() },
            notes = updated.notes,
            last_updated = updated.lastUpdated.toEpochMilliseconds(),
            is_owned = if (updated.isOwned) 1L else 0L,
            is_favorite = if (updated.isFavorite) 1L else 0L,
            up_next_since = updated.upNextSince?.toEpochMilliseconds(),
            moods = updated.moodsForStorage(),
            pace = updated.pace?.name,
            tags = updated.tags.joinForStorage(),
            format = updated.format.takeIf { it != BookFormat.PRINT }?.name,
            content_warnings = updated.contentWarnings.joinForStorage(),
            work_key = updated.workKey
        )
    }

    /**
     * Finishing adds a read. Leaving Finished for Currently Reading is a re-read,
     * so the earlier finish stays; leaving it for any other shelf means Finished
     * was set by mistake, so that finish is taken back.
     */
    private fun recordFinishChange(before: LibraryEntry, after: LibraryEntry) {
        val wasFinished = before.status == ReadingStatus.FINISHED
        val isFinished = after.status == ReadingStatus.FINISHED
        when {
            !wasFinished && isFinished -> recordRead(after)
            wasFinished && !isFinished && after.status != ReadingStatus.READING ->
                readQueries.deleteLatestForKey(after.workKey)
        }
    }

    private fun recordRead(entry: LibraryEntry) {
        val finished = entry.dateFinished ?: return
        readQueries.insert(
            work_key = entry.workKey,
            date_started = entry.dateStarted?.toEpochMilliseconds(),
            date_finished = finished.toEpochMilliseconds()
        )
    }

    private fun logProgress(workKey: String, page: Int, note: String?) {
        progressQueries.insert(
            work_key = workKey,
            page = page.toLong(),
            recorded_at = clock.now().toEpochMilliseconds(),
            note = note
        )
    }

    private fun mergeWithCached(book: Book): Book {
        val cached = bookQueries.selectByKey(book.workKey).executeAsOneOrNull()?.toDomain() ?: return book
        return Book(
            workKey = book.workKey,
            title = book.title.ifBlank { cached.title },
            authors = book.authors.ifEmpty { cached.authors },
            coverId = book.coverId ?: cached.coverId,
            coverUrl = book.coverUrl ?: cached.coverUrl,
            description = book.description ?: cached.description,
            descriptionSource = if (book.description != null) book.descriptionSource else cached.descriptionSource,
            isbn = book.isbn ?: cached.isbn,
            publisher = book.publisher ?: cached.publisher,
            publicationYear = book.publicationYear ?: cached.publicationYear,
            pageCount = book.pageCount ?: cached.pageCount,
            pageCountSource = if (book.pageCount != null) book.pageCountSource else cached.pageCountSource,
            subjects = book.subjects.ifEmpty { cached.subjects },
            editionKey = book.editionKey ?: cached.editionKey
        )
    }

    private fun writeBook(book: Book) {
        bookQueries.upsert(
            work_key = book.workKey,
            title = book.title,
            authors = book.authors.joinForStorage(),
            cover_id = book.coverId,
            description = book.description,
            isbn = book.isbn,
            publisher = book.publisher,
            publication_year = book.publicationYear?.toLong(),
            page_count = book.pageCount?.toLong(),
            subjects = book.subjects.joinForStorage(),
            edition_key = book.editionKey,
            cached_at = clock.now().toEpochMilliseconds(),
            // Null for Open Library, the usual source, so older rows need no backfill
            description_source = book.descriptionSource.takeIf { it != DataSource.OPEN_LIBRARY }?.name,
            page_count_source = book.pageCountSource.takeIf { it != DataSource.OPEN_LIBRARY }?.name,
            cover_url = book.coverUrl
        )
    }
}
