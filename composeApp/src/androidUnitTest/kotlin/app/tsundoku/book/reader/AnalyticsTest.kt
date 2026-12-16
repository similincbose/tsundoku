package app.tsundoku.book.reader

import java.io.IOException
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.http.headersOf
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpHeaders
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.MockRequestHandler
import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.ui.backup.logDriveError
import app.tsundoku.book.reader.ui.backup.logDriveAccess
import app.tsundoku.book.reader.ui.backup.DriveAccess
import app.tsundoku.book.reader.di.retryingReads
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.analytics.networkReports
import app.tsundoku.book.reader.analytics.Dialogs
import app.tsundoku.book.reader.analytics.CrashKeys
import app.tsundoku.book.reader.analytics.Actions
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.UserProperties
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.backup.BackupRepository
import app.tsundoku.book.reader.data.backup.DriveBackup
import app.tsundoku.book.reader.data.backup.GoogleDriveApis
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import app.tsundoku.book.reader.ui.addbook.AddBookViewModel
import app.tsundoku.book.reader.ui.bookdetails.BookDetailsViewModel
import app.tsundoku.book.reader.ui.library.LibraryFilter
import app.tsundoku.book.reader.ui.main.BookTrackerRoutes
import app.tsundoku.book.reader.ui.search.SearchViewModel
import app.tsundoku.book.reader.ui.settings.SettingsViewModel
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Records what would be sent, and fails on anything Firebase would drop. */
class RecordingAnalytics : Analytics {
    data class Event(val name: String, val params: Map<String, Any>)

    val events = mutableListOf<Event>()
    val userProperties = mutableMapOf<String, String?>()
    var enabled = true

    /** [events] as they stood each time collection was switched. */
    val switches = mutableListOf<Pair<Boolean, Int>>()

    override fun logEvent(name: String, params: Map<String, Any>) {
        assertTrue(enabled, "$name was logged while collection was off")
        assertTrue(params.size <= 25, "$name has ${params.size} parameters")
        params.forEach { (key, value) ->
            assertTrue(VALID_NAME.matches(key), key)
            assertTrue(value is Long || value is Double || (value is String && value.length <= 100), "$name.$key = $value")
        }
        events += Event(name, params)
    }

    override fun setUserProperty(name: String, value: String?) {
        assertTrue(name.length <= 24 && (value?.length ?: 0) <= 36, "$name = $value")
        userProperties[name] = value
    }

    val errors = mutableListOf<Pair<String, Throwable>>()
    val crashKeys = mutableMapOf<String, String>()

    override fun recordError(area: String, error: Throwable) {
        errors += area to error
    }

    override fun setCrashKey(name: String, value: String) {
        crashKeys[name] = value
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        this.enabled = enabled
        switches += enabled to events.size
    }

    fun named(name: String) = events.filter { it.name == name }

    companion object {
        val VALID_NAME = Regex("[a-z][a-z0-9_]{0,39}")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsTest {

    private val dispatcher = StandardTestDispatcher()
    private val server = FakeOpenLibrary(dispatcher)
    private val prefs = AppPreference(MapSettings())
    private val analytics = RecordingAnalytics()
    private val database = testDatabase()
    private lateinit var library: LibraryRepository

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        library = LibraryRepository(database, TestClock(), dispatcher)
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun details(key: String): BookDetailsViewModel {
        val books = BookRepository(server.apis)
        val recommendations = RecommendationRepository(server.recommend, books, PageCache(database, FakeOpenLibrary.testJson), FakeOpenLibrary.testJson)
        return BookDetailsViewModel(key, books, library, recommendations, analytics = analytics)
    }

    @Test
    fun every_name_is_one_firebase_accepts_and_matches_its_constant() {
        listOf(Events, Params, Sources, Results, Actions, Dialogs).forEach { names ->
            val fields = names::class.java.declaredFields.filter { it.type == String::class.java }
            assertTrue(fields.isNotEmpty())
            fields.forEach { field ->
                field.isAccessible = true
                val name = field.get(null) as String
                assertEquals(field.name.lowercase(), name)
                assertTrue(RecordingAnalytics.VALID_NAME.matches(name), name)
            }
        }
    }

    @Test
    fun values_are_made_safe_before_they_are_sent() {
        analytics.log(
            "test",
            Params.ENABLED to true, Params.COUNT to 3, Params.RATING to 4.5, Params.SHELF to ReadingStatus.ON_HOLD,
            Params.PACE to null, Params.SUBJECT to "x".repeat(300)
        )
        assertEquals(
            mapOf("enabled" to "yes", "count" to 3L, "rating" to 4.5, "shelf" to "on_hold", "subject" to "x".repeat(100)),
            analytics.events.single().params
        )
    }

    @Test
    fun a_book_page_logs_the_readers_choices_but_not_their_words() = runTest(dispatcher) {
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_BY_KEY)
        val viewModel = details("OL893414W")
        advanceUntilIdle()
        viewModel.setStatus(ReadingStatus.WANT_TO_READ)
        advanceUntilIdle()
        viewModel.setStatus(ReadingStatus.READING)
        viewModel.setRating(4.5)
        viewModel.addTag("zzsecret tag")
        viewModel.addWarning("zzsecret warning")
        viewModel.addCustomMood("zzsecret mood")
        viewModel.saveNotes("zzsecret notes")
        advanceUntilIdle()
        viewModel.load()
        advanceUntilIdle()

        val viewed = analytics.named(Events.BOOK_VIEWED).single().params
        assertEquals("OL893414W", viewed["book_id"])
        assertEquals("Dune", viewed["book_title"])
        assertEquals("no", viewed["in_library"])
        assertEquals("want_to_read", analytics.named(Events.BOOK_ADDED).single().params["shelf"])
        val moved = analytics.named(Events.SHELF_CHANGED).single().params
        assertEquals("want_to_read" to "reading", moved["from"] to moved["to"])
        assertEquals(4.5, analytics.named(Events.RATING_SET).single().params["rating"])
        assertEquals(14L, analytics.named(Events.NOTES_SAVED).single().params["length"])
        assertEquals("custom", analytics.named(Events.MOOD_CHANGED).single().params["mood"])
        assertNothingSays("zzsecret")
    }

    @Test
    fun a_book_typed_in_is_only_ever_called_manual() = runTest(dispatcher) {
        val adding = AddBookViewModel(AddBookViewModel.Prefill(title = "zzsecret diary"), library, analytics = analytics)
        adding.save()
        advanceUntilIdle()
        val key = adding.uiState.value.savedKey!!
        val viewModel = details(key)
        advanceUntilIdle()
        viewModel.toggleFavorite()
        advanceUntilIdle()

        assertEquals("manual", analytics.named(Events.BOOK_VIEWED).single().params["book_source"])
        assertEquals("manual", analytics.crashKeys[CrashKeys.BOOK])
        assertEquals("manual", analytics.named(Events.FAVORITE_CHANGED).single().params["book_source"])
        assertNothingSays("zzsecret")
        assertNothingSays(key)
    }

    @Test
    fun searches_are_counted_without_their_text() = runTest(dispatcher) {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        val viewModel = SearchViewModel(BookRepository(server.apis), library, prefs, analytics)
        viewModel.onQueryChanged("zzsecret")
        advanceUntilIdle()
        viewModel.onResultOpened("OL893415W")

        val search = analytics.named(Events.SEARCH_PERFORMED).single().params
        assertEquals("typed", search["trigger"])
        assertEquals(8L, search["length"])
        assertEquals(3L, search["count"])
        assertEquals(2L, analytics.named(Events.BOOK_OPENED).single().params["position"])
        assertNothingSays("zzsecret")
    }

    private fun reportingClient(answer: MockRequestHandler) = HttpClient(MockEngine(answer)) {
        expectSuccess = false
        install(ContentNegotiation) { json(FakeOpenLibrary.testJson) }
        retryingReads()
        networkReports(analytics)
    }

    @Test
    fun a_failed_request_is_logged_once_without_what_was_searched() = runTest {
        var requests = 0
        val client = reportingClient {
            requests++
            respondError(HttpStatusCode.ServiceUnavailable)
        }
        BookRepository(OpenLibraryApis(client)).search("zzsecret", SearchField.ALL, page = 1)

        assertEquals(2, requests)
        val failed = analytics.named(Events.REQUEST_FAILED).single().params
        assertEquals(listOf<Any?>("open_library", "search", "503"), listOf(failed["service"], failed["endpoint"], failed["status"]))
        assertTrue(analytics.errors.isEmpty())
        assertNothingSays("zzsecret")
    }

    @Test
    fun an_answer_the_app_cannot_read_is_reported_as_a_bug() = runTest {
        val client = reportingClient { respond("not json", headers = headersOf(HttpHeaders.ContentType, "application/json")) }
        assertTrue(BookRepository(OpenLibraryApis(client)).search("zzsecret", SearchField.ALL, page = 1) is ApiResponse.Failure)

        assertEquals("unknown", analytics.named(Events.REQUEST_FAILED).single().params["error"])
        assertEquals(Sources.NETWORK, analytics.errors.single().first)
        assertNothingSays("zzsecret")
    }

    @Test
    fun being_offline_or_slow_is_counted_but_is_not_a_bug() = runTest {
        BookRepository(OpenLibraryApis(reportingClient { throw IOException("Unable to resolve host zzsecret") })).search("zzsecret", SearchField.ALL, page = 1)
        assertEquals("network", analytics.named(Events.REQUEST_FAILED).single().params["error"])

        BookRepository(OpenLibraryApis(reportingClient { delay(60_000); respondOk() })).search("zzsecret", SearchField.ALL, page = 1)
        assertEquals("slow", analytics.named(Events.REQUEST_FAILED).last().params["error"])
        assertEquals(2, analytics.named(Events.REQUEST_FAILED).size)
        assertTrue(analytics.errors.isEmpty())
        assertNothingSays("zzsecret")
    }

    @Test
    fun typing_on_is_not_a_failed_request() = runTest {
        val apis = BookRepository(OpenLibraryApis(reportingClient { delay(5_000); respondOk() }))
        val search = launch { apis.search("zzsecret", SearchField.ALL, page = 1) }
        runCurrent()
        search.cancelAndJoin()
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun saved_data_that_cannot_be_read_is_reported() = runTest(dispatcher) {
        val cache = PageCache(database, FakeOpenLibrary.testJson, dispatcher = dispatcher, analytics = analytics)
        cache.putText("trending", "zzsecret")
        assertEquals(null, cache.get("trending"))
        assertEquals(Sources.PAGE_CACHE, analytics.named(Events.SAVED_DATA_UNREADABLE).single().params["source"])
        assertEquals(Sources.PAGE_CACHE, analytics.errors.single().first)
    }

    @Test
    fun a_drive_failure_says_why() {
        analytics.logDriveAccess(Events.DRIVE_BACKUP, DriveAccess.Unavailable("Not set up", code = 10, cause = IllegalStateException()), Sources.DAILY)
        analytics.logDriveError(Events.DRIVE_BACKUP, GoogleDriveApis.DriveException(403, "zzsecret"), Sources.DAILY)
        analytics.logDriveError(Events.DRIVE_BACKUP, IOException("Unable to resolve host"), Sources.DAILY)

        val logged = analytics.named(Events.DRIVE_BACKUP).map { it.params }
        assertEquals(listOf<Any?>("sign_in_unavailable", "drive_error", "unreachable"), logged.map { it["result"] })
        assertEquals("10", logged[0]["code"])
        assertEquals("403", logged[1]["status"])
        assertEquals(listOf(Sources.DRIVE_SIGN_IN, Sources.BACKUP), analytics.errors.map { it.first })
        assertNothingSays("zzsecret")
    }

    @Test
    fun turning_sharing_off_stops_everything_after_saying_so() = runTest(dispatcher) {
        val client = HttpClient(MockEngine { respondOk() })
        val backup = DriveBackup(
            BackupRepository(database, prefs, FakeOpenLibrary.testJson), GoogleDriveApis(client, FakeOpenLibrary.testJson), prefs
        )
        val viewModel = SettingsViewModel(prefs, library, backup, analytics)
        advanceUntilIdle()
        assertEquals("0", analytics.userProperties[UserProperties.LIBRARY_SIZE])
        assertTrue(viewModel.uiState.value.shareUsageData)

        viewModel.setShareUsageData(false)
        assertFalse(prefs.shareUsageData)
        assertEquals("off", analytics.events.last().params["value"])
        assertEquals(listOf(true to 0, false to 1), analytics.switches)

        viewModel.setShareUsageData(true)
        assertEquals("on", analytics.events.last().params["value"])
        assertEquals(true to 1, analytics.switches.last())

        // The next launch applies the saved choice, whatever build ran before it
        viewModel.setShareUsageData(false)
        SettingsViewModel(prefs, library, backup, analytics)
        assertFalse(analytics.enabled)
    }

    @Test
    fun screens_and_filters_have_plain_names() {
        assertEquals("book", BookTrackerRoutes.screenName(BookTrackerRoutes.BOOK_DETAILS))
        assertEquals("library", BookTrackerRoutes.screenName(BookTrackerRoutes.LIBRARY))
        assertEquals("home", BookTrackerRoutes.screenName(BookTrackerRoutes.HOME))
        assertEquals("tag", LibraryFilter.Tag("zzsecret").eventName)
        assertEquals("five_stars", LibraryFilter.FiveStars.eventName)
        assertEquals(listOf("0", "1-9", "10-49", "50-199", "200+"), listOf(0, 9, 10, 199, 200).map(UserProperties::librarySize))
    }

    private fun assertNothingSays(text: String) =
        analytics.events.forEach { assertFalse(text in it.toString(), "$text leaked in $it") }
}
