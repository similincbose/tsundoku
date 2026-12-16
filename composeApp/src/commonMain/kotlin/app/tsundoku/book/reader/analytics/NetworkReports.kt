package app.tsundoku.book.reader.analytics

import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.utils.ApiErrorMapper
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/** Slower than this and a reader is likely to think the app is stuck. */
private const val SLOW_MILLIS = 5_000L

/**
 * Logs every request that fails (after its retry) or is slow, in one place, so
 * lookups whose failure the screens hide still leave a trace. Only the service
 * and kind of request are named: the rest of an address can hold a search.
 */
fun HttpClientConfig<*>.networkReports(analytics: Analytics) {
    HttpResponseValidator {
        validateResponse { response ->
            val url = response.call.request.url
            val took = response.responseTime.timestamp - response.requestTime.timestamp
            if (!response.status.isSuccess()) {
                analytics.log(
                    Events.REQUEST_FAILED,
                    Params.SERVICE to url.service, Params.ENDPOINT to url.endpoint,
                    Params.STATUS to response.status.value.toString(), Params.DURATION_MS to took
                )
            } else if (took >= SLOW_MILLIS) {
                analytics.log(Events.REQUEST_SLOW, Params.SERVICE to url.service, Params.ENDPOINT to url.endpoint, Params.DURATION_MS to took)
            }
        }
        handleResponseExceptionWithRequest { error, request ->
            // The reader typed on or left the screen: nothing went wrong
            if (error is CancellationException) return@handleResponseExceptionWithRequest
            val kind = ApiErrorMapper.map(error)
            analytics.log(
                Events.REQUEST_FAILED,
                Params.SERVICE to request.url.service, Params.ENDPOINT to request.url.endpoint, Params.ERROR to kind
            )
            // Not the connection, so most likely an answer the app can't read: that's a bug to fix
            if (kind == BookError.UNKNOWN) analytics.recordError(Sources.NETWORK, error)
        }
    }
}

private val Url.service: String
    get() = when {
        host.endsWith("openlibrary.org") -> "open_library"
        "/drive/" in encodedPath -> "google_drive"
        host.endsWith("googleapis.com") -> "google_books"
        else -> "tsundoku_server"
    }

/** "works" or "search" for Open Library, "books/v1/volumes" for the rest: never the ids after them. */
private val Url.endpoint: String
    get() = encodedPath.split('/').filter { it.isNotEmpty() }
        .take(if (host.endsWith("openlibrary.org")) 1 else 3)
        .joinToString("/").removeSuffix(".json")
