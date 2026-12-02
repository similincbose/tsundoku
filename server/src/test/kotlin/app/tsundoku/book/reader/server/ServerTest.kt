package app.tsundoku.book.reader.server

import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.api.MoodRequest
import app.tsundoku.book.reader.api.MoodResponse
import app.tsundoku.book.reader.api.ReadBook
import app.tsundoku.book.reader.api.RecommendRequest
import app.tsundoku.book.reader.api.RecommendResponse
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val token = "t".repeat(40)

    /** A model that answers from a script and counts how often it was asked. */
    private class FakeModel(private val reply: String) : ModelClient {
        var calls = 0
        var lastSystem = ""
        override suspend fun ask(system: String, user: String, maxTokens: Int): JsonObject {
            calls++
            lastSystem = system
            return parseObject(reply, Json)
        }
    }

    private fun advisor(model: ModelClient, cache: MoodCache = MoodCache(null, json)) = Advisor(model, cache, "test-model", json)

    private val dune = ReadBook(title = "Dune", authors = listOf("Frank Herbert"), status = "FINISHED", rating = 5.0)

    @Test
    fun recommendations_drop_owned_books_and_false_citations_and_cap_at_eight() = runTest {
        val picks = (1..10).joinToString(",") { """{"title":"Book $it","author":"A","reason":"Like 'Dune', grand."}""" }
        val model = FakeModel(
            """```json
            {"recommendations":[
              {"title":"Dune","author":"Frank Herbert","reason":"Again."},
              {"title":"Sapiens","author":"Yuval Noah Harari","reason":"You enjoyed 'Atomic Habits'."},
              {"title":"Foundation","author":"Isaac Asimov","reason":"Like 'Dune', with 'Foundation' politics."},
              $picks
            ]}
            ```"""
        )
        val answer = advisor(model).recommend(RecommendRequest(listOf(dune), exclude = listOf("Dune"), count = 12))

        assertEquals(BookTrackerApi.MAX_RECOMMENDATIONS, answer.recommendations.size)
        assertEquals("Foundation", answer.recommendations.first().title)
        assertTrue(answer.recommendations.none { it.title == "Dune" || it.title == "Sapiens" })
        assertTrue("exactly 8" in model.lastSystem, "the prompt asks for the capped count")
    }

    @Test
    fun citations_allow_read_titles_and_apostrophes() {
        val read = listOf("dune", "the hitchhiker's guide to the galaxy")
        assertTrue(citesOnly("If you liked 'Dune', try this.", read))
        assertFalse(citesOnly("You enjoyed 'Atomic Habits'.", read))
        assertTrue(citesOnly("You'll love it, it's grand.", read))
        assertTrue(citesOnly("Dune's politics meet Herbert's ecology.", read))
        assertTrue(citesOnly("As with 'The Hitchhiker's Guide to the Galaxy', it's absurd.", read))
        assertFalse(citesOnly("Like ‘Dune’ and \"Sapiens\" together.", read))
    }

    @Test
    fun moods_are_asked_once_per_book_then_served_from_the_cache() = runTest {
        val model = FakeModel("""{"moods":["dark","SPOOKY","TENSE"],"pace":"fast"}""")
        val advisor = advisor(model)

        val first = advisor.moods(MoodRequest("Dune", listOf("Frank Herbert")))
        val again = advisor.moods(MoodRequest("  DUNE: Deluxe Edition ", listOf("frank herbert")))

        assertEquals(listOf("DARK", "TENSE"), first.moods)
        assertEquals("FAST", first.pace)
        assertFalse(first.cached)
        assertEquals(1, model.calls, "the second request, typed differently, hit the cache")
        assertTrue(again.cached)
        assertEquals(first.moods, again.moods)
    }

    @Test
    fun an_unknown_book_is_not_cached() = runTest {
        val model = FakeModel("""{"moods":[],"pace":""}""")
        val advisor = advisor(model)
        advisor.moods(MoodRequest("Nothing Real", listOf("Nobody")))
        advisor.moods(MoodRequest("Nothing Real", listOf("Nobody")))
        assertEquals(2, model.calls)
    }

    @Test
    fun the_mood_cache_survives_a_restart_and_expires() {
        val dir = Files.createTempDirectory("moods").toFile()
        val clock = object : kotlin.time.Clock {
            var now = kotlin.time.Instant.parse("2026-11-29T00:00:00Z")
            override fun now() = now
        }
        val first = MoodCache(java.io.File(dir, "moods.json"), json, clock)
        val key = first.key("Dune", listOf("Frank Herbert"))
        first.put(key, MoodResponse(moods = listOf("DARK"), pace = "SLOW"))

        val restarted = MoodCache(java.io.File(dir, "moods.json"), json, clock)
        assertEquals(listOf("DARK"), restarted.get(key)?.moods)

        clock.now = clock.now + kotlin.time.Duration.parse("31d")
        assertNull(restarted.get(key))
    }

    @Test
    fun http_needs_the_token_limits_callers_and_answers_json() = testApplication {
        val model = FakeModel("""{"moods":["DARK"],"pace":"SLOW"}""")
        application { bookTracker(advisor(model), token, RateLimiter(perHour = 2), json) }

        assertEquals("""{"ok":true}""", client.get("/health").bodyAsText())

        val noToken = client.post(BookTrackerApi.MOODS) { setBody("{}") }
        assertEquals(HttpStatusCode.Unauthorized, noToken.status)
        val wrongToken = client.post(BookTrackerApi.MOODS) { bearerAuth("x".repeat(40)); setBody("{}") }
        assertEquals(HttpStatusCode.Unauthorized, wrongToken.status)

        val ok = client.post(BookTrackerApi.MOODS) {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MoodRequest("Dune", listOf("Frank Herbert"))))
        }
        assertEquals(HttpStatusCode.OK, ok.status)
        assertEquals(listOf("DARK"), json.decodeFromString<MoodResponse>(ok.bodyAsText()).moods)

        val bad = client.post(BookTrackerApi.MOODS) { bearerAuth(token); setBody("not json") }
        assertEquals(HttpStatusCode.BadRequest, bad.status)

        // Two allowed an hour in this test; the third is refused
        val limited = client.post(BookTrackerApi.MOODS) { bearerAuth(token); setBody("{}") }
        assertEquals(HttpStatusCode.TooManyRequests, limited.status)

        // Another caller behind the proxy has their own allowance
        val other = client.post(BookTrackerApi.RECOMMENDATIONS) {
            bearerAuth(token)
            header("X-Forwarded-For", "203.0.113.9")
            setBody(json.encodeToString(RecommendRequest(emptyList(), emptyList(), 8)))
        }
        assertEquals(HttpStatusCode.OK, other.status)
        assertEquals(RecommendResponse(), json.decodeFromString<RecommendResponse>(other.bodyAsText()))
    }

    @Test
    fun a_model_failure_is_a_bad_gateway() = testApplication {
        val failing = ModelClient { _, _, _ -> throw ModelException("OpenRouter 500") }
        application { bookTracker(advisor(failing), token, RateLimiter(perHour = 10), json) }
        val response = client.post(BookTrackerApi.MOODS) {
            bearerAuth(token)
            setBody(json.encodeToString(MoodRequest("Dune", listOf("Frank Herbert"))))
        }
        assertEquals(HttpStatusCode.BadGateway, response.status)
    }

    @Test
    fun a_caller_cannot_dodge_the_limit_by_inventing_an_address() = testApplication {
        val model = FakeModel("""{"moods":["DARK"],"pace":"SLOW"}""")
        application { bookTracker(advisor(model), token, RateLimiter(perHour = 2), json) }
        val body = json.encodeToString(MoodRequest("Dune", listOf("Frank Herbert")))

        // Nginx sets X-Real-IP to the true address and appends it to whatever X-Forwarded-For the client sent
        suspend fun ask(forged: String) = client.post(BookTrackerApi.MOODS) {
            bearerAuth(token)
            header("X-Real-IP", "198.51.100.7")
            header("X-Forwarded-For", "$forged, 198.51.100.7")
            setBody(body)
        }.status

        assertEquals(HttpStatusCode.OK, ask("1.1.1.1"))
        assertEquals(HttpStatusCode.OK, ask("2.2.2.2"))
        // A new made-up first address must not earn a fresh allowance
        assertEquals(HttpStatusCode.TooManyRequests, ask("3.3.3.3"))
    }

    @Test
    fun the_forwarded_for_fallback_trusts_only_the_last_entry() {
        assertEquals("198.51.100.7", callerAddress(realIp = "198.51.100.7", forwardedFor = "9.9.9.9", peer = "172.18.0.2"))
        assertEquals("198.51.100.7", callerAddress(realIp = null, forwardedFor = "9.9.9.9, 8.8.8.8, 198.51.100.7", peer = "172.18.0.2"))
        assertEquals("172.18.0.2", callerAddress(realIp = " ", forwardedFor = null, peer = "172.18.0.2"))
    }

    @Test
    fun everyone_together_is_capped_whatever_their_addresses() = testApplication {
        val model = FakeModel("""{"moods":["DARK"],"pace":"SLOW"}""")
        application {
            bookTracker(advisor(model), token, RateLimiter(perHour = 100), json, globalLimiter = RateLimiter(perHour = 3))
        }
        val body = json.encodeToString(MoodRequest("Dune", listOf("Frank Herbert")))
        val statuses = (1..5).map { n ->
            client.post(BookTrackerApi.MOODS) { bearerAuth(token); header("X-Real-IP", "203.0.113.$n"); setBody(body) }.status
        }
        assertEquals(List(3) { HttpStatusCode.OK } + List(2) { HttpStatusCode.TooManyRequests }, statuses)
    }

    @Test
    fun a_streamed_body_over_the_limit_is_refused_without_reading_it_all() = testApplication {
        val model = FakeModel("""{"moods":["DARK"],"pace":"SLOW"}""")
        application { bookTracker(advisor(model), token, RateLimiter(perHour = 10), json) }

        // No Content-Length: the size can only be known by reading
        val streamed = client.post(BookTrackerApi.MOODS) {
            bearerAuth(token)
            setBody(io.ktor.utils.io.ByteReadChannel("x".repeat(200 * 1024).encodeToByteArray()))
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, streamed.status)
        assertEquals(0, model.calls)

        val declared = client.post(BookTrackerApi.MOODS) { bearerAuth(token); setBody("y".repeat(70 * 1024)) }
        assertEquals(HttpStatusCode.PayloadTooLarge, declared.status)
    }

    @Test
    fun the_limiter_forgets_idle_callers() {
        val clock = object : kotlin.time.Clock {
            var now = kotlin.time.Instant.parse("2026-12-02T00:00:00Z")
            override fun now() = now
        }
        val limiter = RateLimiter(perHour = 1, clock = clock)
        assertTrue(limiter.allow("a"))
        assertFalse(limiter.allow("a"))
        clock.now = clock.now + kotlin.time.Duration.parse("61m")
        assertTrue(limiter.allow("a"), "an hour later the caller is welcome again")
        // Thousands of one-off callers don't pile up forever
        repeat(3_000) { limiter.allow("caller-$it") }
        clock.now = clock.now + kotlin.time.Duration.parse("2h")
        assertTrue(limiter.allow("fresh"))
    }
}
