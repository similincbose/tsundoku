package app.tsundoku.book.reader.utils

import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.ktor.statusCode
import com.skydoves.sandwich.message
import app.tsundoku.book.reader.data.models.BookError

/** Translates a Sandwich failure into one of our own errors. */
object ApiErrorMapper {

    fun map(failure: ApiResponse.Failure<*>): BookError = when (failure) {
        is ApiResponse.Failure.Error -> mapError(failure)
        is ApiResponse.Failure.Exception -> mapException(failure)
    }

    private fun mapError(failure: ApiResponse.Failure.Error): BookError {
        val code = runCatching { failure.statusCode.code }.getOrNull()
        return when {
            code == 404 -> BookError.NOT_FOUND
            code == 429 -> BookError.RATE_LIMITED
            code != null && code >= 500 -> BookError.SERVER
            else -> BookError.UNKNOWN
        }
    }

    /**
     * Sorts a failed request by what actually went wrong. Only a phone that
     * can't reach the internet is "offline"; Open Library answering slowly
     * is not, and saying so sent readers checking a connection that was fine.
     * Exception class names and messages differ between OkHttp (Android) and
     * NSURLSession (iOS), so the whole cause chain is checked for both.
     */
    private fun mapException(failure: ApiResponse.Failure.Exception): BookError {
        // Raised by the repository for a work whose merge redirects never resolve
        if (failure.throwable is NoSuchElementException) return BookError.NOT_FOUND
        val chain = generateSequence(failure.throwable) { it.cause }.take(MAX_CAUSES).toList()
        val description = (chain.joinToString(" ") { "${it::class.simpleName} ${it.message}" } + " " + failure.message())
            .lowercase()
        return when {
            OFFLINE.any { it in description } -> BookError.NETWORK
            TIMEOUT.any { it in description } -> BookError.SLOW
            DROPPED.any { it in description } -> BookError.SERVER
            else -> BookError.UNKNOWN
        }
    }

    private const val MAX_CAUSES = 5

    /** No internet: the host can't be looked up or there's no route to it. */
    private val OFFLINE = listOf(
        "unknownhost", "unable to resolve host", "unresolvedaddress", "unresolved address",
        "no address associated", "network is unreachable", "no route to host",
        "appears to be offline", "not connected to the internet"
    )

    /** Reachable but too slow: Ktor's, OkHttp's and NSURLSession's wordings. */
    private val TIMEOUT = listOf("timeout", "timed out")

    /** The connection opened but broke before an answer. */
    private val DROPPED = listOf(
        "connection reset", "unexpected end of stream", "connection refused", "broken pipe",
        "failed to connect", "connectexception", "sslhandshake", "connection abort", "network connection was lost"
    )
}
