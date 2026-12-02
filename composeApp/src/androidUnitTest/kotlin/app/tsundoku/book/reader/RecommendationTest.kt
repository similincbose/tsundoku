package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import app.tsundoku.book.reader.data.repo.RecommendationRepository.Result
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.days

@OptIn(ExperimentalCoroutinesApi::class)
class RecommendationTest {

    private val server = FakeOpenLibrary()
    private val clock = TestClock()
    private val cache = PageCache(testDatabase(), FakeOpenLibrary.testJson, clock, UnconfinedTestDispatcher())
    private val repository = RecommendationRepository(
        apis = server.recommend,
        bookRepository = BookRepository(server.apis, pageCache = cache, clock = clock),
        pageCache = cache,
        json = FakeOpenLibrary.testJson,
        clock = clock
    )

    private val finished = LibraryEntry.create(
        Book(workKey = "OL1W", title = "The Hobbit", authors = listOf("J.R.R. Tolkien")),
        ReadingStatus.FINISHED,
        clock.current
    ).withRating(5.0, clock.current)

    @Test
    fun a_book_open_library_cannot_find_is_dropped() = runTest {
        server.on("/v1/recommendations", PROXY_ANSWER)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)

        val result = assertIs<Result.Ready>(repository.recommendations(listOf(finished)))

        // "Dune" is on Open Library; the invented book matches nothing there
        assertEquals(listOf("Dune"), result.items.map { it.book.title })
        assertEquals("You loved a vast invented world.", result.items.single().reason)
    }

    @Test
    fun only_finishing_or_dropping_a_book_or_a_week_passing_asks_again() = runTest {
        server.on("/v1/recommendations", PROXY_ANSWER)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        repository.recommendations(listOf(finished))
        repository.recommendations(listOf(finished))
        assertEquals(1, server.requestsTo("/v1/recommendations"))

        // Rating, moods and tags alone don't spend a request
        val retagged = finished.withRating(3.0, clock.current).withMoods(setOf(Mood.DARK), clock.current)
            .withTags(listOf("classics"), clock.current)
        repository.recommendations(listOf(retagged))
        assertEquals(1, server.requestsTo("/v1/recommendations"))

        // Finishing another book does
        val another = LibraryEntry.create(Book(workKey = "OL2W", title = "Emma"), ReadingStatus.FINISHED, clock.current)
        repository.recommendations(listOf(retagged, another))
        assertEquals(2, server.requestsTo("/v1/recommendations"))

        // Dropping one does too
        val dropped = LibraryEntry.create(Book(workKey = "OL3W", title = "Ulysses"), ReadingStatus.DROPPED, clock.current)
        repository.recommendations(listOf(retagged, another, dropped))
        assertEquals(3, server.requestsTo("/v1/recommendations"))

        clock.current += 8.days
        repository.recommendations(listOf(retagged, another, dropped))
        assertEquals(4, server.requestsTo("/v1/recommendations"))

        // Refresh always asks
        repository.recommendations(listOf(retagged, another, dropped), refresh = true)
        assertEquals(5, server.requestsTo("/v1/recommendations"))
    }

    @Test
    fun a_failure_falls_back_to_the_last_list_and_nothing_read_asks_nothing() = runTest {
        assertIs<Result.NeedsHistory>(repository.recommendations(emptyList()))
        assertEquals(0, server.requestsTo("/v1/recommendations"))

        server.on("/v1/recommendations", PROXY_ANSWER)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        repository.recommendations(listOf(finished))
        server.on("/v1/recommendations", "{}", HttpStatusCode.BadGateway)

        val failed = assertIs<Result.Failed>(repository.recommendations(listOf(finished), refresh = true))
        assertEquals(listOf("Dune"), failed.fallback.map { it.book.title })
        // The service failing isn't the reader's connection: the screen must not say "offline"
        assertFalse(failed.offline)
    }

    @Test
    fun mood_suggestions_keep_only_known_moods() = runTest {
        server.on("/v1/moods", """{"moods":["DARK","SPOOKY","TENSE"],"pace":"FAST"}""")
        val suggestion = repository.suggestMoods(finished)!!
        assertEquals(setOf(Mood.DARK, Mood.TENSE), suggestion.moods)
        assertEquals(Pace.FAST, suggestion.pace)
    }

    private companion object {
        const val PROXY_ANSWER = """{"recommendations":[
            {"title":"Dune","author":"Frank Herbert","reason":"You loved a vast invented world."},
            {"title":"The Sands of Nowhere","author":"Nobody Real","reason":"Made up."}
        ]}"""
    }
}
