package app.tsundoku.book.reader.data.backup

import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.data.local.cover.CoverStorage
import app.tsundoku.book.reader.data.local.cover.DeviceCoverStorage
import app.tsundoku.book.reader.data.local.cover.isLocalCover
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.database.BookTrackerDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.time.Clock

/**
 * The whole library as one JSON file: books, shelves, progress, reads, chosen
 * editions, goals, and the cover photos the reader picked (base64 JPEGs). Restoring replaces what is on the phone with
 * exactly what was saved, ids included, so everything links up as it did.
 */
class BackupRepository(
    private val database: BookTrackerDatabase,
    private val prefs: AppPreference,
    private val json: Json,
    private val clock: Clock = Clock.System,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val coverStorage: CoverStorage = DeviceCoverStorage,
    private val analytics: Analytics = NoAnalytics
) {

    companion object {
        /** Raised when the file layout changes in a way older apps can't read. */
        const val FORMAT_VERSION = 1
        const val APP_ID = "app.tsundoku.book.reader"
    }

    class UnreadableBackupException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

    suspend fun export(): String = withContext(dispatcher) {
        val q = database.backupQueries
        val books = q.libraryBooks().executeAsList()
        // A photo whose file has gone (an earlier reinstall) is left out; the book falls back to its binding
        val photos = books.mapNotNull { it.cover_url?.takeIf(String::isLocalCover) }
        val covers = photos
            .mapNotNull { url -> coverStorage.read(url)?.let { url to Base64.encode(it) } }
            .toMap()
        val missing = photos.toSet().size - covers.size
        if (missing > 0) analytics.log(Events.SAVED_DATA_UNREADABLE, Params.SOURCE to Sources.COVER_PHOTO, Params.COUNT to missing)
        val file = BackupFile(
            app = APP_ID,
            formatVersion = FORMAT_VERSION,
            createdAtMillis = clock.now().toEpochMilliseconds(),
            covers = covers,
            books = books.map {
                BookRow(
                    it.work_key, it.title, it.authors, it.cover_id, it.description, it.isbn, it.publisher,
                    it.publication_year, it.page_count, it.subjects, it.edition_key, it.cached_at,
                    it.description_source, it.page_count_source, it.cover_url
                )
            },
            userBooks = q.userBooks().executeAsList().map {
                UserBookRow(
                    it.work_key, it.status, it.date_added, it.date_started, it.date_finished, it.current_page,
                    it.total_pages, it.rating_quarters, it.notes, it.last_updated, it.is_owned, it.is_favorite,
                    it.up_next_since, it.moods, it.pace, it.tags, it.format, it.content_warnings
                )
            },
            editions = q.editions().executeAsList().map {
                EditionRow(
                    it.work_key, it.edition_key, it.title, it.publisher, it.publication_year, it.page_count,
                    it.isbn, it.cover_id, it.language, it.format
                )
            },
            progress = q.progress().executeAsList().map { ProgressRow(it.id, it.work_key, it.page, it.recorded_at, it.note) },
            reads = q.reads().executeAsList().map { ReadRow(it.id, it.work_key, it.date_started, it.date_finished) },
            readingGoals = prefs.readingGoals.value.mapKeys { it.key.toString() },
            pageGoals = prefs.pageGoals.value.mapKeys { it.key.toString() }
        )
        json.encodeToString(file)
    }

    /** What a backup holds, read before restoring so the reader can confirm. */
    fun summary(text: String): BackupSummary {
        val file = parse(text)
        return BackupSummary(books = file.userBooks.size, createdAtMillis = file.createdAtMillis)
    }

    /** Replaces the library on this phone with the backup's. Nothing changes if the file can't be read. */
    suspend fun restore(text: String) = withContext(dispatcher) {
        val file = parse(text)
        // Decoded up front, so a damaged photo stops the restore before anything changes
        val covers = runCatching { file.covers.mapValues { Base64.decode(it.value) } }
            .getOrElse { throw UnreadableBackupException("This backup's cover photos are damaged.", it) }
        val oldCovers = database.backupQueries.libraryBooks().executeAsList()
            .mapNotNull { it.cover_url?.takeIf(String::isLocalCover) }
        val q = database.backupQueries
        database.transaction {
            database.readingProgressQueries.deleteAll()
            database.finishedReadQueries.deleteAll()
            database.chosenEditionQueries.deleteAll()
            database.userBookQueries.deleteAll()
            database.bookQueries.deleteAll()

            file.books.forEach {
                database.bookQueries.upsert(
                    it.workKey, it.title, it.authors, it.coverId, it.description, it.isbn, it.publisher,
                    it.publicationYear, it.pageCount, it.subjects, it.editionKey, it.cachedAt,
                    it.descriptionSource, it.pageCountSource, it.coverUrl
                )
            }
            file.userBooks.forEach {
                q.insertUserBook(
                    it.workKey, it.status, it.dateAdded, it.dateStarted, it.dateFinished, it.currentPage,
                    it.totalPages, it.ratingQuarters, it.notes, it.lastUpdated, it.isOwned, it.isFavorite,
                    it.upNextSince, it.moods, it.pace, it.tags, it.format, it.contentWarnings
                )
            }
            file.editions.forEach {
                database.chosenEditionQueries.upsert(
                    it.workKey, it.editionKey, it.title, it.publisher, it.publicationYear, it.pageCount,
                    it.isbn, it.coverId, it.language, it.format
                )
            }
            file.progress.forEach { q.insertProgress(it.id, it.workKey, it.page, it.recordedAt, it.note) }
            file.reads.forEach { q.insertRead(it.id, it.workKey, it.dateStarted, it.dateFinished) }
        }
        covers.forEach { (url, jpeg) ->
            runCatching { coverStorage.restore(url, jpeg) }.onFailure { analytics.recordError(Sources.COVER_PHOTO, it) }
        }
        // This phone's own photos went with its library, unless the backup has the same one
        (oldCovers - covers.keys).forEach { coverStorage.delete(it) }
        // Goals live in preferences, outside the transaction; the backup's replace this phone's
        (prefs.readingGoals.value.keys - file.readingGoals.keys.mapNotNull { it.toIntOrNull() }.toSet())
            .forEach { prefs.setReadingGoal(it, null) }
        (prefs.pageGoals.value.keys - file.pageGoals.keys.mapNotNull { it.toIntOrNull() }.toSet())
            .forEach { prefs.setPageGoal(it, null) }
        file.readingGoals.forEach { (year, goal) -> year.toIntOrNull()?.let { prefs.setReadingGoal(it, goal) } }
        file.pageGoals.forEach { (year, goal) -> year.toIntOrNull()?.let { prefs.setPageGoal(it, goal) } }
    }

    private fun parse(text: String): BackupFile {
        val file = runCatching { json.decodeFromString<BackupFile>(text) }
            .getOrElse { throw UnreadableBackupException("This isn't a Tsundoku backup.", it) }
        if (file.app != APP_ID) throw UnreadableBackupException("This isn't a Tsundoku backup.")
        if (file.formatVersion > FORMAT_VERSION) {
            throw UnreadableBackupException("This backup is from a newer version of Tsundoku. Update the app first.")
        }
        return file
    }
}

data class BackupSummary(val books: Int, val createdAtMillis: Long)

@Serializable
private data class BackupFile(
    val app: String,
    val formatVersion: Int,
    val createdAtMillis: Long,
    val books: List<BookRow>,
    val userBooks: List<UserBookRow>,
    val editions: List<EditionRow> = emptyList(),
    val progress: List<ProgressRow> = emptyList(),
    val reads: List<ReadRow> = emptyList(),
    val readingGoals: Map<String, Int> = emptyMap(),
    val pageGoals: Map<String, Int> = emptyMap(),
    /** "localcover:<name>" to the photo as base64. Absent from backups made before cover photos. */
    val covers: Map<String, String> = emptyMap()
)

@Serializable
private data class BookRow(
    val workKey: String, val title: String, val authors: String, val coverId: Long?, val description: String?,
    val isbn: String?, val publisher: String?, val publicationYear: Long?, val pageCount: Long?, val subjects: String,
    val editionKey: String?, val cachedAt: Long, val descriptionSource: String?, val pageCountSource: String?,
    // Defaulted so backups made before Google Books covers still restore
    val coverUrl: String? = null
)

@Serializable
private data class UserBookRow(
    val workKey: String, val status: String, val dateAdded: Long, val dateStarted: Long?, val dateFinished: Long?,
    val currentPage: Long, val totalPages: Long?, val ratingQuarters: Long?, val notes: String?, val lastUpdated: Long,
    val isOwned: Long, val isFavorite: Long, val upNextSince: Long?, val moods: String, val pace: String?,
    val tags: String = "", val format: String? = null, val contentWarnings: String = ""
)

@Serializable
private data class EditionRow(
    val workKey: String, val editionKey: String, val title: String?, val publisher: String?, val publicationYear: Long?,
    val pageCount: Long?, val isbn: String?, val coverId: Long?, val language: String?, val format: String?
)

@Serializable
private data class ProgressRow(val id: Long, val workKey: String, val page: Long, val recordedAt: Long, val note: String?)

@Serializable
private data class ReadRow(val id: Long, val workKey: String, val dateStarted: Long?, val dateFinished: Long)


