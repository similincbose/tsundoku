package app.tsundoku.book.reader.utils

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Human date labels. Hand-rolled because kotlinx-datetime has no localized formatter. */
object DateLabels {

    private val timeZone: TimeZone get() = TimeZone.currentSystemDefault()

    fun monthName(month: Month): String =
        month.name.lowercase().replaceFirstChar { it.uppercase() }

    fun shortMonth(month: Month): String = monthName(month).take(3)

    /** "28 Nov 2026" */
    fun date(instant: Instant): String = date(instant.toLocalDateTime(timeZone).date)

    fun date(date: LocalDate): String = "${date.day} ${shortMonth(date.month)} ${date.year}"

    /** "Saturday, 28 November" */
    fun today(now: Instant): String {
        val date = now.toLocalDateTime(timeZone).date
        val weekday = date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        return "$weekday, ${date.day} ${monthName(date.month)}"
    }

    fun greeting(now: Instant): String = when (now.toLocalDateTime(timeZone).hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    /** "a few minutes ago", "3 hours ago", else as [relative]. */
    fun ago(instant: Instant, now: Instant): String {
        val minutes = (now - instant).inWholeMinutes
        return when {
            minutes < 5 -> "a few minutes ago"
            minutes < 60 -> "$minutes minutes ago"
            minutes < 24 * 60 -> (minutes / 60).let { if (it == 1L) "an hour ago" else "$it hours ago" }
            else -> relative(instant, now).lowercase()
        }
    }

    /** "Today", "Yesterday", "3 days ago", else the date. */
    fun relative(instant: Instant, now: Instant): String {
        val day = instant.toLocalDateTime(timeZone).date
        val today = now.toLocalDateTime(timeZone).date
        val days = (today.toEpochDays() - day.toEpochDays()).toInt()
        return when {
            days <= 0 -> "Today"
            days == 1 -> "Yesterday"
            days < 7 -> "$days days ago"
            else -> date(day)
        }
    }
}
