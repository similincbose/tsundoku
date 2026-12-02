package app.tsundoku.book.reader.server

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.File
import kotlin.system.exitProcess
import io.ktor.client.engine.cio.CIO as ClientCIO

fun main() {
    val log = LoggerFactory.getLogger("BookTracker")
    val config = runCatching { Config.fromEnvironment() }.getOrElse {
        log.error(it.message)
        exitProcess(1)
    }
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    val http = HttpClient(ClientCIO) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout)
    }
    val moodCache = MoodCache(config.cacheDir?.let { File(it, "moods.json") }, json)
    val advisor = Advisor(OpenRouterClient(http, config.openRouterKey, config.model, json), moodCache, config.model, json)

    log.info("Tsundoku server on :{} using {}, {} moods cached", config.port, config.model, moodCache.size)
    embeddedServer(CIO, port = config.port) {
        bookTracker(
            advisor, config.appToken, RateLimiter(config.requestsPerHour), json,
            globalLimiter = RateLimiter(config.globalRequestsPerHour)
        )
    }.start(wait = true)
}
