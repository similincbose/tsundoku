package app.tsundoku.book.reader.di

import app.tsundoku.book.reader.analytics.networkReports
import app.tsundoku.book.reader.config.ApiKeys
import app.tsundoku.book.reader.data.remote.apis.GoogleBooksApis
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis
import app.tsundoku.book.reader.data.remote.apis.RecommendApis
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.dsl.module

val networkModule = module {

    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }
    }

    single {
        HttpClient {
            expectSuccess = false

            install(ContentNegotiation) {
                json(get<Json>())
            }

            retryingReads()
            networkReports(get())

            // Open Library asks API clients to identify themselves
            install(UserAgent) {
                agent = OpenLibraryApis.USER_AGENT
            }
        }
    }

    single { OpenLibraryApis(client = get()) }

    single { GoogleBooksApis(client = get(), apiKey = ApiKeys.GOOGLE_BOOKS) }

    single { RecommendApis(client = get(), baseUrl = ApiKeys.RECOMMEND_PROXY_URL, token = ApiKeys.RECOMMEND_PROXY_TOKEN) }
}

/**
 * Open Library sometimes stalls on one request and answers the next at once,
 * so a read that fails or times out is tried once more before the reader sees
 * an error. Only GETs are retried: posting twice could double an action. A
 * shorter limit per attempt keeps the worst case near the old 30 seconds.
 */
fun HttpClientConfig<*>.retryingReads() {
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 15_000
        socketTimeoutMillis = 15_000
    }
    install(HttpRequestRetry) {
        maxRetries = 1
        retryIf { request, response -> request.method == HttpMethod.Get && response.status.value >= 500 }
        retryOnExceptionIf { request, cause -> request.method == HttpMethod.Get && cause !is CancellationException }
        constantDelay(millis = 1_000)
    }
}
