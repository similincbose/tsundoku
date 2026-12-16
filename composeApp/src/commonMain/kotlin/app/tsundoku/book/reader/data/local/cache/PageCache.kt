package app.tsundoku.book.reader.data.local.cache

import app.tsundoku.book.reader.analytics.unreadable
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.data.models.BookPage
import app.tsundoku.book.reader.database.BookTrackerDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Pages of Open Library results kept on the device between launches. The
 * repository decides how long each kind stays fresh; this only stores them
 * and drops anything too old to be worth showing even offline.
 */
class PageCache(
    private val database: BookTrackerDatabase,
    private val json: Json,
    private val clock: Clock = Clock.System,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val analytics: Analytics = NoAnalytics
) {

    companion object {
        /** Past this, a list is too out of date to show even as an offline fallback. */
        private val KEEP_FOR = 14.days
    }

    data class Saved(val page: BookPage, val storedAt: Instant)

    private val queries = database.apiCacheQueries

    suspend fun get(key: String): Saved? = withContext(dispatcher) {
        val row = queries.selectByKey(key).executeAsOneOrNull() ?: return@withContext null
        // A body written by an older version of the app that no longer reads is simply ignored
        runCatching { Saved(json.decodeFromString<BookPage>(row.body), Instant.fromEpochMilliseconds(row.stored_at)) }
            .onFailure { analytics.unreadable(Sources.PAGE_CACHE, it) }
            .getOrNull()
    }

    suspend fun put(key: String, page: BookPage) = putText(key, json.encodeToString(page))

    /** Any other JSON the app keeps between launches, such as recommendations. */
    suspend fun getText(key: String): Pair<String, Instant>? = withContext(dispatcher) {
        queries.selectByKey(key).executeAsOneOrNull()?.let { it.body to Instant.fromEpochMilliseconds(it.stored_at) }
    }

    suspend fun putText(key: String, body: String) = withContext(dispatcher) {
        val now = clock.now()
        database.transaction {
            queries.upsert(cache_key = key, body = body, stored_at = now.toEpochMilliseconds())
            queries.deleteOlderThan((now - KEEP_FOR).toEpochMilliseconds())
        }
    }
}
