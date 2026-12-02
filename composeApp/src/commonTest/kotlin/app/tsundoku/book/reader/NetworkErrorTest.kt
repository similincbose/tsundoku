package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.di.retryingReads
import app.tsundoku.book.reader.utils.ApiErrorMapper
import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.ktor.getApiResponse
import com.skydoves.sandwich.ktor.postApiResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

// Stand-ins named like the platform exceptions, so the mapping is tested by name as on a phone
private class UnknownHostException(message: String) : Exception(message)
private class SocketTimeoutException(message: String) : Exception(message)
private class ConnectException(message: String) : Exception(message)

class NetworkErrorTest {

    private fun failure(error: Throwable) = ApiResponse.Failure.Exception(error)

    @Test
    fun only_a_phone_without_internet_is_offline() {
        assertEquals(BookError.NETWORK, ApiErrorMapper.map(failure(UnknownHostException("Unable to resolve host \"openlibrary.org\""))))
        // iOS: NSURLErrorNotConnectedToInternet
        assertEquals(BookError.NETWORK, ApiErrorMapper.map(failure(Exception("The Internet connection appears to be offline."))))
    }

    @Test
    fun a_slow_answer_is_not_offline() {
        assertEquals(BookError.SLOW, ApiErrorMapper.map(failure(SocketTimeoutException("timeout"))))
        assertEquals(BookError.SLOW, ApiErrorMapper.map(failure(Exception("Request timeout has expired [url=https://openlibrary.org/works/OL1W.json, request_timeout=15000 ms]"))))
        // OkHttp's connect timeout mentions "failed to connect" too; the timeout wins
        assertEquals(BookError.SLOW, ApiErrorMapper.map(failure(SocketTimeoutException("failed to connect to openlibrary.org after 10000ms"))))
        // iOS: NSURLErrorTimedOut
        assertEquals(BookError.SLOW, ApiErrorMapper.map(failure(Exception("The request timed out."))))
        // Wrapped one level down, as Ktor does
        assertEquals(BookError.SLOW, ApiErrorMapper.map(failure(IllegalStateException("call failed", SocketTimeoutException("Read timed out")))))
    }

    @Test
    fun a_dropped_connection_is_the_catalogue_not_the_phone() {
        assertEquals(BookError.SERVER, ApiErrorMapper.map(failure(Exception("Connection reset"))))
        assertEquals(BookError.SERVER, ApiErrorMapper.map(failure(ConnectException("Connection refused"))))
        assertEquals(BookError.SERVER, ApiErrorMapper.map(failure(Exception("unexpected end of stream on https://openlibrary.org/..."))))
    }

    @Test
    fun a_stalled_read_is_tried_once_more() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine {
            calls++
            if (calls == 1) throw SocketTimeoutException("Read timed out") else respond("ok")
        }) { retryingReads() }

        val response = client.getApiResponse<String> { url("https://openlibrary.org/search.json") }
        assertIs<ApiResponse.Success<String>>(response)
        assertEquals(2, calls)
    }

    @Test
    fun a_server_error_on_a_read_is_retried_once_then_reported() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { calls++; respondError(HttpStatusCode.ServiceUnavailable) }) { retryingReads() }

        val response = client.getApiResponse<String> { url("https://openlibrary.org/search.json") }
        assertEquals(BookError.SERVER, ApiErrorMapper.map(assertIs<ApiResponse.Failure<String>>(response)))
        assertEquals(2, calls)
    }

    @Test
    fun posts_are_never_repeated() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { calls++; respondError(HttpStatusCode.BadGateway) }) { retryingReads() }

        client.postApiResponse<String> { url("https://books.example.com/v1/recommendations") }
        assertEquals(1, calls)
    }
}
