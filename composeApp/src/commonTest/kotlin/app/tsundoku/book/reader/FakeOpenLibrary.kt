package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.remote.apis.GoogleBooksApis
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis
import app.tsundoku.book.reader.data.remote.apis.RecommendApis
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

/**
 * An Open Library stand-in for tests. Responses are keyed by path; every
 * request is recorded so tests can assert what was (and wasn't) sent.
 */
class FakeOpenLibrary(private val dispatcher: CoroutineDispatcher? = null) {

    val requests = mutableListOf<Url>()

    /** Holds every response this long, so a test can act while a request is in flight. */
    var responseDelayMillis = 0L
    private val routes = mutableMapOf<String, Pair<HttpStatusCode, String>>()

    private val parameterRoutes = mutableMapOf<Triple<String, String, String>, String>()

    fun on(path: String, body: String, status: HttpStatusCode = HttpStatusCode.OK) {
        routes[path] = status to body
    }

    /** Answers [path] with [body] only when query parameter [name] is [value]; takes precedence over [on]. */
    fun on(path: String, name: String, value: String, body: String) {
        parameterRoutes[Triple(path, name, value)] = body
    }

    fun requestsTo(path: String) = requests.count { it.encodedPath == path }

    /** Google Books on the same fake server; its path, /books/v1/volumes, can't clash with Open Library's. */
    val googleBooks: GoogleBooksApis by lazy { GoogleBooksApis(client, apiKey = "test-key") }

    val apis: OpenLibraryApis by lazy { OpenLibraryApis(client) }

    /** The recommendation proxy on the same fake server, under /v1. */
    val recommend: RecommendApis by lazy { RecommendApis(client, baseUrl = "https://proxy.test", token = "test-token") }

    private val client: HttpClient by lazy {
        val config = MockEngineConfig().apply {
            // On a test dispatcher, virtual time covers the request too
            this@FakeOpenLibrary.dispatcher?.let { dispatcher = it }
            addHandler { request ->
                requests += request.url
                if (responseDelayMillis > 0) delay(responseDelayMillis)
                val byParameter = parameterRoutes.entries.firstOrNull { (route, _) ->
                    route.first == request.url.encodedPath && request.url.parameters[route.second] == route.third
                }?.let { HttpStatusCode.OK to it.value }
                val (status, body) = byParameter ?: routes[request.url.encodedPath]
                    ?: (HttpStatusCode.NotFound to """{"error":"notfound"}""")
                respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        }
        val engine = MockEngine(config)
        HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) { json(testJson) }
            install(HttpTimeout)
        }
    }

    companion object {
        val testJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

        // Trimmed from real responses, keeping their shapes and quirks
        const val SEARCH_DUNE_PAGE_1 = """
            {"numFound":3,"start":0,"numFoundExact":true,"docs":[
              {"key":"/works/OL893414W","title":"Dune","author_name":["Frank Herbert"],"first_publish_year":1965,
               "cover_i":11481354,"isbn":["9780441172719"],"cover_edition_key":"OL32848840M",
               "number_of_pages_median":604,"edition_count":155},
              {"key":"/works/OL893415W","title":"Dune Messiah","author_name":["Frank Herbert"],"first_publish_year":1969},
              {"key":"/works/OL0000000W"}
            ]}
        """

        const val WORK_DUNE = """
            {"key":"/works/OL893414W","title":"Dune","type":{"key":"/type/work"},
             "description":{"type":"/type/text","value":"Set on the desert planet Arrakis.\r\n----------\nSee also [Wikipedia](https://en.wikipedia.org)"},
             "covers":[11481354,12375564],"subjects":["Science fiction","Arrakis","Science fiction"]}
        """

        const val WORK_REDIRECT = """
            {"key":"/works/OL893415W","type":{"key":"/type/redirect"},"location":"/works/OL893414W"}
        """

        const val SEARCH_DUNE_BY_KEY = """
            {"numFound":1,"docs":[{"key":"/works/OL893414W","title":"Dune","author_name":["Frank Herbert"],
             "first_publish_year":1965,"cover_edition_key":"OL32848840M","number_of_pages_median":604,"edition_count":155}]}
        """

        /** number_of_pages arrives as a string on some editions. */
        const val EDITION_DUNE = """
            {"key":"/books/OL32848840M","publishers":["Hodder","Hodder Paperback"],"publish_date":"Jul 22, 2006",
             "number_of_pages":"604","isbn_10":["1444738208"],"isbn_13":["9781444738209"]}
        """

        const val TRENDING = """
            {"query":"/trending/weekly","works":[{"key":"/works/OL17930368W","title":"Atomic Habits",
             "author_name":["James Clear"],"cover_i":12539702,"first_publish_year":2016}],"days":7,"hours":0}
        """

        const val SUBJECT_FANTASY = """
            {"key":"/subjects/fantasy","name":"fantasy","work_count":2,"works":[
              {"key":"/works/OL138052W","title":"Alice's Adventures in Wonderland","cover_id":10527843,
               "first_publish_year":1865,"authors":[{"key":"/authors/OL22098A","name":"Lewis Carroll"}]}]}
        """
    }
}
