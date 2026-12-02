package app.tsundoku.book.reader.server

import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.api.ErrorResponse
import app.tsundoku.book.reader.api.MoodRequest
import app.tsundoku.book.reader.api.RecommendRequest
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.security.MessageDigest

private const val MAX_BODY_BYTES = 64 * 1024

/**
 * The HTTP surface: a health check and the two questions. Both questions need
 * the app token and count against the caller's hourly limit; a leaked token
 * can only ask these fixed questions, never use the model freely.
 */
fun Application.bookTracker(
    advisor: Advisor,
    appToken: String,
    limiter: RateLimiter,
    json: Json,
    globalLimiter: RateLimiter = RateLimiter(perHour = Int.MAX_VALUE)
) {
    val log = LoggerFactory.getLogger("BookTracker")
    install(ContentNegotiation) { json(json) }

    routing {
        get(BookTrackerApi.HEALTH) { call.respond(mapOf("ok" to true)) }

        post(BookTrackerApi.RECOMMENDATIONS) {
            call.answer(appToken, limiter, globalLimiter, json, log) { body -> advisor.recommend(json.decodeFromString<RecommendRequest>(body)) }
        }

        post(BookTrackerApi.MOODS) {
            call.answer(appToken, limiter, globalLimiter, json, log) { body -> advisor.moods(json.decodeFromString<MoodRequest>(body)) }
        }
    }
}

private suspend inline fun <reified T : Any> ApplicationCall.answer(
    appToken: String,
    limiter: RateLimiter,
    globalLimiter: RateLimiter,
    json: Json,
    log: org.slf4j.Logger,
    crossinline handle: suspend (String) -> T
) {
    if (!tokenMatches(request.header("Authorization"), appToken)) {
        return respond(HttpStatusCode.Unauthorized, ErrorResponse("unauthorised"))
    }
    val caller = callerAddress(
        realIp = request.header("X-Real-IP"),
        forwardedFor = request.header("X-Forwarded-For"),
        peer = request.origin.remoteAddress
    )
    if (!limiter.allow(caller) || !globalLimiter.allow("everyone")) {
        return respond(HttpStatusCode.TooManyRequests, ErrorResponse("too many requests"))
    }
    if ((request.header("Content-Length")?.toLongOrNull() ?: 0) > MAX_BODY_BYTES) {
        return respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("too large"))
    }
    // Read at most one byte past the limit: a streamed body has no Content-Length to check up front
    val bytes = receiveChannel().readRemaining(MAX_BODY_BYTES + 1L).readByteArray()
    if (bytes.size > MAX_BODY_BYTES) return respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("too large"))
    val body = bytes.decodeToString()
    try {
        respond(handle(body))
    } catch (_: SerializationException) {
        respond(HttpStatusCode.BadRequest, ErrorResponse("invalid body"))
    } catch (_: IllegalArgumentException) {
        respond(HttpStatusCode.BadRequest, ErrorResponse("invalid body"))
    } catch (error: ModelException) {
        log.warn("{} {}", request.local.uri, error.message)
        respond(HttpStatusCode.BadGateway, ErrorResponse("the model didn't answer"))
    } catch (error: java.io.IOException) {
        log.warn("{} {}", request.local.uri, error.message)
        respond(HttpStatusCode.BadGateway, ErrorResponse("the model didn't answer"))
    }
}

/**
 * The caller's real address. Nginx Proxy Manager sets X-Real-IP to the address
 * it saw, which the client can't forge. X-Forwarded-For can: Nginx keeps what
 * the client sent and appends the real address at the END, so only the last
 * entry is trustworthy; the first would let a caller pick a fresh identity on
 * every request and escape the per-address limit.
 */
internal fun callerAddress(realIp: String?, forwardedFor: String?, peer: String): String =
    realIp?.trim()?.takeIf { it.isNotEmpty() }
        ?: forwardedFor?.substringAfterLast(',')?.trim()?.takeIf { it.isNotEmpty() }
        ?: peer

/** Compares in constant time, so response timing can't reveal how much of a guess was right. */
private fun tokenMatches(header: String?, appToken: String): Boolean {
    val given = header?.removePrefix("Bearer ")?.toByteArray() ?: return false
    return MessageDigest.isEqual(given, appToken.toByteArray())
}
