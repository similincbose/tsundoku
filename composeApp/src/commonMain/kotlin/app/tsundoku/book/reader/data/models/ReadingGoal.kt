package app.tsundoku.book.reader.data.models

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

/** Progress towards a yearly goal, and whether the reader is keeping pace with it. */
data class GoalProgress(
    val goal: Int,
    val finished: Int,
    /** Books a steady reader would have finished by today. */
    val expectedByNow: Int
) {
    val fraction: Float get() = (finished.toFloat() / goal).coerceIn(0f, 1f)
    val isReached: Boolean get() = finished >= goal
    /** Positive when ahead of a steady pace, negative when behind. */
    val aheadBy: Int get() = finished - expectedByNow

    companion object {
        /**
         * Progress for [year]'s goal. A past year is judged against its whole
         * goal and a future one against none, since a steady pace only makes
         * sense inside the year it applies to.
         */
        fun forYear(goal: Int, finished: Int, year: Int, today: LocalDate): GoalProgress = when {
            year < today.year -> GoalProgress(goal = goal, finished = finished, expectedByNow = goal)
            year > today.year -> GoalProgress(goal = goal, finished = finished, expectedByNow = 0)
            else -> of(goal, finished, today)
        }

        fun of(goal: Int, finished: Int, today: LocalDate): GoalProgress {
            val daysInYear = LocalDate(today.year, Month.DECEMBER, 31).dayOfYear
            val expected = (goal.toLong() * today.dayOfYear / daysInYear).toInt()
            return GoalProgress(goal = goal, finished = finished, expectedByNow = expected)
        }
    }
}
