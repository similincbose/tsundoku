package app.tsundoku.book.reader.data.repo

import app.tsundoku.book.reader.analytics.unreadable
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.utils.ApiErrorMapper
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.TitleHint
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.remote.apis.RecommendApis
import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.api.MoodRequest
import app.tsundoku.book.reader.api.ReadBook
import app.tsundoku.book.reader.api.RecommendRequest
import app.tsundoku.book.reader.api.RecommendedBook
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** A book the model suggested, found on Open Library, with why it suits the reader. */
@Serializable
data class Recommendation(val book: BookSummary, val reason: String)

/** A mood and pace guess for one book; the reader decides whether to keep it. */
data class MoodSuggestion(val moods: Set<Mood>, val pace: Pace?)

/**
 * Recommendations from the reader's history, asked of an LLM through the
 * Tsundoku server. Only titles, authors, shelves, ratings, moods, pace and
 * tags are sent: no notes, dates or ids. Every suggestion is looked up on Open
 * Library and dropped if it isn't there, so a book the model made up never shows.
 */
class RecommendationRepository(
    private val apis: RecommendApis,
    private val bookRepository: BookRepository,
    private val pageCache: PageCache,
    private val json: Json,
    private val clock: Clock = Clock.System,
    private val analytics: Analytics = NoAnalytics
) {

    companion object {
        private const val CACHE_KEY = "ai:recommendations"
        private const val ASK_FOR = BookTrackerApi.MAX_RECOMMENDATIONS
        private const val MAX_HISTORY = BookTrackerApi.MAX_HISTORY
        private const val PARALLEL_LOOKUPS = 3
        /** Recommendations don't go stale quickly; finishing a book refreshes them sooner. */
        private val FRESH_FOR = 7.days
    }

    @Serializable
    private data class Saved(val fingerprint: String, val items: List<Recommendation>)

    sealed interface Result {
        data class Ready(val items: List<Recommendation>, val savedAt: Instant) : Result
        /** Nothing read yet to base suggestions on. */
        data object NeedsHistory : Result
        /** [offline]: the phone couldn't reach the service, as opposed to the service failing. */
        data class Failed(val fallback: List<Recommendation>, val offline: Boolean = false) : Result
    }

    val isEnabled: Boolean get() = apis.isEnabled

    /**
     * The saved list while it is fresh and the library's reading hasn't changed
     * since; otherwise a new one. [refresh] always asks again.
     */
    suspend fun recommendations(entries: List<LibraryEntry>, refresh: Boolean = false): Result {
        val history = history(entries)
        if (history.isEmpty()) return Result.NeedsHistory
        val fingerprint = fingerprint(entries)
        val saved = pageCache.getText(CACHE_KEY)?.let { (body, at) ->
            runCatching { json.decodeFromString<Saved>(body) }
                .onFailure { analytics.unreadable(Sources.FOR_YOU_CACHE, it) }
                .getOrNull()?.let { it to at }
        }
        val inLibrary = entries.mapTo(HashSet()) { it.workKey }
        if (!refresh && saved != null && saved.first.fingerprint == fingerprint && clock.now() - saved.second < FRESH_FOR) {
            return Result.Ready(saved.first.items.filter { it.book.workKey !in inLibrary }, saved.second)
        }

        val request = RecommendRequest(
            books = history,
            exclude = entries.map { it.book.title },
            count = ASK_FOR
        )
        return when (val response = apis.recommend(request)) {
            is ApiResponse.Success -> {
                val items = resolve(response.data.recommendations, inLibrary)
                pageCache.putText(CACHE_KEY, json.encodeToString(Saved(fingerprint, items)))
                Result.Ready(items, clock.now())
            }
            is ApiResponse.Failure -> Result.Failed(
                fallback = saved?.first?.items?.filter { it.book.workKey !in inLibrary }.orEmpty(),
                offline = ApiErrorMapper.map(response) == BookError.NETWORK
            )
        }
    }

    /** Asks how a book is likely to feel; null when the proxy couldn't say. */
    suspend fun suggestMoods(entry: LibraryEntry): MoodSuggestion? {
        val book = entry.book
        val request = MoodRequest(
            title = book.title,
            authors = book.authors,
            description = book.description?.take(3000),
            subjects = book.subjects.take(15)
        )
        val data = (apis.moods(request) as? ApiResponse.Success)?.data ?: return null
        val moods = data.moods.mapNotNullTo(LinkedHashSet()) { Mood.fromName(it) }
        val pace = Pace.fromName(data.pace)
        return if (moods.isEmpty() && pace == null) null else MoodSuggestion(moods, pace)
    }

    /** Finished, rated and abandoned books say most about taste; the newest first. */
    private fun history(entries: List<LibraryEntry>): List<ReadBook> =
        entries
            .filter { it.status != ReadingStatus.WANT_TO_READ || it.rating != null }
            .sortedWith(compareByDescending<LibraryEntry> { it.rating ?: 0.0 }.thenByDescending { it.lastUpdated })
            .take(MAX_HISTORY)
            .map { entry ->
                ReadBook(
                    title = entry.book.title,
                    authors = entry.book.authors.take(3),
                    status = entry.status.name,
                    rating = entry.rating,
                    moods = entry.moods.map { it.name } + entry.customMoods,
                    pace = entry.pace?.name,
                    tags = entry.tags
                )
            }

    /**
     * Changes only when a book is finished or dropped: the moments the reader's
     * taste has news. Ratings, moods and tags still shape the next list, but
     * changing them alone doesn't spend a request; Refresh always asks again.
     */
    private fun fingerprint(entries: List<LibraryEntry>): String =
        entries.filter { it.status == ReadingStatus.FINISHED || it.status == ReadingStatus.DROPPED }
            .map { "${it.workKey}:${it.status.name}" }
            .sorted()
            .joinToString("|")
            .hashCode()
            .toString()

    private suspend fun resolve(suggested: List<RecommendedBook>, inLibrary: Set<String>): List<Recommendation> = coroutineScope {
        val permits = Semaphore(PARALLEL_LOOKUPS)
        suggested.map { pick ->
            async {
                permits.withPermit {
                    val hint = TitleHint(pick.title, listOf(pick.author))
                    val results = (bookRepository.search(hint.searchText, SearchField.ALL, page = 1) as? ApiResponse.Success)
                        ?.data?.books.orEmpty()
                    val match = results.firstOrNull(hint::matches)
                        ?: results.firstOrNull { TitleHint(pick.title.substringBefore(':').trim(), listOf(pick.author)).matches(it) }
                    match?.let { Recommendation(it, pick.reason) }
                }
            }
        }.awaitAll()
            .filterNotNull()
            .filter { it.book.workKey !in inLibrary }
            .distinctBy { it.book.workKey }
    }
}
