package app.tsundoku.book.reader

import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.BookRepository.TrendingPeriod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverCacheTest {

    private val server = FakeOpenLibrary()
    private val clock = TestClock()
    private val cache = PageCache(testDatabase(), FakeOpenLibrary.testJson, clock, UnconfinedTestDispatcher())

    /** A fresh repository has an empty memory cache, like the app after a restart. */
    private fun restartedRepository() = BookRepository(server.apis, pageCache = cache, clock = clock)

    @Test
    fun a_saved_list_is_reused_after_a_restart_until_it_goes_stale() = runTest {
        server.on("/trending/daily.json", FakeOpenLibrary.TRENDING)
        restartedRepository().getTrending(TrendingPeriod.DAILY)
        assertEquals(1, server.requestsTo("/trending/daily.json"))

        clock.current += 50.minutes
        val reused = assertIs<ApiResponse.Success<*>>(restartedRepository().getTrending(TrendingPeriod.DAILY))
        assertEquals(1, server.requestsTo("/trending/daily.json"))
        assertNull((reused.data as app.tsundoku.book.reader.data.models.BookPage).savedAtMillis)

        // Today's list is fresh for an hour
        clock.current += 20.minutes
        restartedRepository().getTrending(TrendingPeriod.DAILY)
        assertEquals(2, server.requestsTo("/trending/daily.json"))
    }

    @Test
    fun offline_the_last_saved_list_is_shown_with_its_age() = runTest {
        server.on("/subjects/fantasy.json", FakeOpenLibrary.SUBJECT_FANTASY)
        restartedRepository().getSubject("fantasy", offset = 0)
        val savedAt = clock.current

        clock.current += 30.hours
        server.on("/subjects/fantasy.json", "{}", HttpStatusCode.ServiceUnavailable)
        val page = assertIs<ApiResponse.Success<app.tsundoku.book.reader.data.models.BookPage>>(
            restartedRepository().getSubject("fantasy", offset = 0)
        ).data

        assertEquals("Alice's Adventures in Wonderland", page.books.single().title)
        assertEquals(savedAt.toEpochMilliseconds(), page.savedAtMillis)
    }

    @Test
    fun with_nothing_saved_a_failure_is_still_a_failure() = runTest {
        server.on("/trending/weekly.json", "{}", HttpStatusCode.ServiceUnavailable)
        assertIs<ApiResponse.Failure<*>>(restartedRepository().getTrending(TrendingPeriod.WEEKLY))
    }
}
