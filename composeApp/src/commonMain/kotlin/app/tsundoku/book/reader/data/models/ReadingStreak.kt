package app.tsundoku.book.reader.data.models

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Days in a row with reading logged: a progress update or a finish. A streak
 * that ran until yesterday is still current, since today isn't over yet.
 */
data class ReadingStreak(val current: Int = 0, val longest: Int = 0, val readToday: Boolean = false) {

    companion object {
        fun from(progress: List<ProgressEntry>, reads: List<FinishedRead>, now: Instant, timeZone: TimeZone): ReadingStreak {
            val days = (progress.map { it.recordedAt } + reads.map { it.dateFinished })
                .mapTo(HashSet()) { it.toLocalDateTime(timeZone).date }
            return fromDays(days, now.toLocalDateTime(timeZone).date)
        }

        fun fromDays(days: Set<LocalDate>, today: LocalDate): ReadingStreak {
            if (days.isEmpty()) return ReadingStreak()
            val oneDay = DatePeriod(days = 1)
            val readToday = today in days
            var current = 0
            var day = if (readToday) today else today.minus(oneDay)
            while (day in days) {
                current++
                day = day.minus(oneDay)
            }
            var longest = 0
            var run = 0
            var previous: LocalDate? = null
            for (date in days.sorted()) {
                run = if (previous != null && previous.plus(oneDay) == date) run + 1 else 1
                longest = maxOf(longest, run)
                previous = date
            }
            return ReadingStreak(current = current, longest = longest, readToday = readToday)
        }
    }
}
