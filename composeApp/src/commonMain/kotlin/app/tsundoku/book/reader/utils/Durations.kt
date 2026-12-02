package app.tsundoku.book.reader.utils

/** Listening time for audiobooks: 45 → "45m", 130 → "2h 10m", 120 → "2h". */
object Durations {
    fun minutes(total: Int): String {
        val hours = total / 60
        val minutes = total % 60
        return when {
            hours == 0 -> "${minutes}m"
            minutes == 0 -> "${hours}h"
            else -> "${hours}h ${minutes}m"
        }
    }
}
