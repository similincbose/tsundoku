package app.tsundoku.book.reader.server

import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** At most [perHour] requests an hour from each caller address, kept in memory. */
class RateLimiter(private val perHour: Int, private val clock: Clock = Clock.System) {

    private val hits = ConcurrentHashMap<String, ArrayDeque<Instant>>()

    fun allow(caller: String): Boolean {
        val now = clock.now()
        if (hits.size > PRUNE_ABOVE) forgetIdleCallers(now)
        val recent = hits.getOrPut(caller) { ArrayDeque() }
        synchronized(recent) {
            while (recent.isNotEmpty() && now - recent.first() >= 1.hours) recent.removeFirst()
            if (recent.size >= perHour) return false
            recent.addLast(now)
            return true
        }
    }

    /** Drops callers whose last request is over an hour old, so the table can't grow without bound. */
    private fun forgetIdleCallers(now: Instant) {
        hits.entries.removeIf { (_, times) -> synchronized(times) { times.isEmpty() || now - times.last() >= 1.hours } }
    }

    private companion object {
        const val PRUNE_ABOVE = 1_000
    }
}
