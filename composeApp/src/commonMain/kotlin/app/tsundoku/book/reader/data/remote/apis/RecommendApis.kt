package app.tsundoku.book.reader.data.remote.apis

import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.ktor.postApiResponse
import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.api.MoodRequest
import app.tsundoku.book.reader.api.MoodResponse
import app.tsundoku.book.reader.api.RecommendRequest
import app.tsundoku.book.reader.api.RecommendResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * The Tsundoku server (the :server module), which holds the OpenRouter
 * key and asks the model. The app only knows the proxy's address and a shared
 * token, both from local.properties; without them [isEnabled] is false and the
 * AI features stay hidden.
 */
class RecommendApis(private val client: HttpClient, private val baseUrl: String, private val token: String) {

    companion object {
        /** A model can take a while to write ten recommendations. */
        private const val TIMEOUT_MILLIS = 90_000L
    }

    val isEnabled: Boolean get() = baseUrl.startsWith("https://") && token.isNotBlank()

    suspend fun recommend(request: RecommendRequest): ApiResponse<RecommendResponse> = client.postApiResponse {
        url(baseUrl + BookTrackerApi.RECOMMENDATIONS)
        send(request)
    }

    suspend fun moods(request: MoodRequest): ApiResponse<MoodResponse> = client.postApiResponse {
        url(baseUrl + BookTrackerApi.MOODS)
        send(request)
    }

    private inline fun <reified T> io.ktor.client.request.HttpRequestBuilder.send(body: T) {
        bearerAuth(token)
        contentType(ContentType.Application.Json)
        setBody(body)
        timeout {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }
}
