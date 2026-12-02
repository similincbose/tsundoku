package app.tsundoku.book.reader.server

import app.tsundoku.book.reader.api.MoodResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Mood and pace answers per book. How a book feels doesn't depend on who
 * asks, so after the first request for Dune every later one is free and
 * instant. Saved to [file] after each new answer, when there is one, so a
 * restart keeps what was learned.
 */
class MoodCache(
    private val file: File?,
    private val json: Json,
    private val clock: Clock = Clock.System,
    private val keepFor: Duration = 30.days,
    private val maxEntries: Int = 5_000
) {

    @Serializable
    private data class Entry(val moods: List<String>, val pace: String?, val storedAtMillis: Long)

    private val log = LoggerFactory.getLogger(MoodCache::class.java)
    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()

    init {
        file?.takeIf { it.exists() }?.let { saved ->
            runCatching { json.decodeFromString<Map<String, Entry>>(saved.readText()) }
                .onSuccess { entries.putAll(it) }
                .onFailure { log.warn("Mood cache at {} couldn't be read; starting empty", saved) }
        }
    }

    val size: Int get() = synchronized(lock) { entries.size }

    /** The same book however it is typed: case, spacing and a trailing subtitle don't matter. */
    fun key(title: String, authors: List<String>): String {
        fun norm(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        return norm(title.substringBefore(':')) + "|" + norm(authors.firstOrNull().orEmpty())
    }

    fun get(key: String): MoodResponse? = synchronized(lock) {
        val entry = entries[key] ?: return null
        if (clock.now() - Instant.fromEpochMilliseconds(entry.storedAtMillis) > keepFor) {
            entries.remove(key)
            return null
        }
        MoodResponse(moods = entry.moods, pace = entry.pace, cached = true)
    }

    fun put(key: String, answer: MoodResponse) {
        val snapshot = synchronized(lock) {
            entries.remove(key)
            entries[key] = Entry(answer.moods, answer.pace, clock.now().toEpochMilliseconds())
            // Oldest first, so the least recently learned book goes when full
            while (entries.size > maxEntries) entries.remove(entries.keys.first())
            LinkedHashMap(entries)
        }
        save(snapshot)
    }

    /** Writes a temporary file and moves it into place, so a crash never leaves half a file. */
    private fun save(snapshot: Map<String, Entry>) {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val temporary = File(target.parentFile, target.name + ".tmp")
            temporary.writeText(json.encodeToString(snapshot))
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.onFailure { log.warn("Mood cache couldn't be saved: {}", it.message) }
    }
}
