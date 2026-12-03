package app.tsundoku.book.reader.data.models

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** How often one tag (a mood, a pace, a genre) appears across finished books. */
data class TagCount<T>(val tag: T, val count: Int)

/** Books finished in one calendar month, and their pages, for the activity chart. */
data class MonthlyCount(val year: Int, val month: Month, val count: Int, val pages: Int = 0)

/**
 * Figures derived from the local library only; nothing here comes from the
 * network. "Period" figures cover [selectedYear], or all time when it is null;
 * the rest describe the library as it is now.
 */
data class ReadingStats(
    /** Different books finished at least once, ever. */
    val booksRead: Int = 0,
    val currentlyReading: Int = 0,
    val wantToRead: Int = 0,
    /** Pages of every finished read plus pages reached in books not finished now, where length is known. */
    val pagesRead: Int = 0,
    val finishedThisMonth: Int = 0,
    val finishedThisYear: Int = 0,
    /** Pages of the reads finished this calendar year, for the pages goal. */
    val pagesThisYear: Int = 0,
    val currentYear: Int = 0,
    /** The year the period figures cover, or null for all time. */
    val selectedYear: Int? = null,
    /** Years with at least one finish, newest first, always including this one. */
    val availableYears: List<Int> = emptyList(),
    /** Finishes in the period; a re-read counts again. */
    val finishedInPeriod: Int = 0,
    val pagesInPeriod: Int = 0,
    /** Running time of audiobooks finished in the period, where the reader gave it. */
    val minutesInPeriod: Int = 0,
    /** Jan to Dec of the selected year, or the last twelve months for all time. */
    val monthlyFinished: List<MonthlyCount> = emptyList(),
    /** Average of the reader's ratings on books finished in the period, or null with none rated. */
    val averageRating: Double? = null,
    /** Books finished in the period by whole stars: index 0 is 1 star (and below), 4 is 5 stars. */
    val ratingDistribution: List<Int> = List(5) { 0 },
    /** How many books finished in the period the reader tagged with each mood, most common first. */
    /** Mood labels, listed and the reader's own, most used first. */
    val moods: List<TagCount<String>> = emptyList(),
    val paces: List<TagCount<Pace>> = emptyList(),
    /** Most common Open Library subjects among books finished in the period, at most five. */
    val genres: List<TagCount<String>> = emptyList(),
    /** Every distinct genre in the period, not only the top five. */
    val genreCount: Int = 0,
    /** Authors with more than one book finished in the period, most read first. */
    val topAuthors: List<TagCount<String>> = emptyList(),
    /** Books finished in the period by length, shortest bucket first. */
    val lengths: List<TagCount<String>> = emptyList()
) {
    val hasActivity: Boolean get() = monthlyFinished.any { it.count > 0 }
    val hasRatings: Boolean get() = ratingDistribution.any { it > 0 }

    companion object {
        const val ACTIVITY_MONTHS = 12
        private const val TOP_GENRES = 5
        private const val TOP_AUTHORS = 5

        /** Page-length buckets: short, standard and long reads. */
        private val LENGTH_BUCKETS = listOf(
            "Under 300 pages" to (0 until 300),
            "300 to 499 pages" to (300 until 500),
            "500 pages or more" to (500 until Int.MAX_VALUE)
        )

        private fun <T> countTags(tags: List<T>): List<TagCount<T>> =
            tags.groupingBy { it }.eachCount()
                .map { (tag, count) -> TagCount(tag, count) }
                .sortedByDescending { it.count }

        /**
         * [reads] are counted per finish, so a re-read book counts again in the
         * month it was finished, while [booksRead] counts each book once.
         * [year] picks the period; null covers all time.
         */
        fun from(
            entries: List<LibraryEntry>,
            reads: List<FinishedRead>,
            now: Instant,
            timeZone: TimeZone,
            year: Int? = now.toLocalDateTime(timeZone).year
        ): ReadingStats {
            val today = now.toLocalDateTime(timeZone).date
            val byKey = entries.associateBy { it.workKey }
            // A read whose book has since been removed no longer counts
            val keptReads = reads.filter { it.workKey in byKey }
                .map { it to it.dateFinished.toLocalDateTime(timeZone).date }
            val inPeriod = keptReads.filter { (_, date) -> year == null || date.year == year }

            // Audiobooks are timed in minutes, so they never add to page counts
            val pagesFromReads = keptReads.sumOf { (read, _) -> byKey[read.workKey]?.pagesForStats ?: 0 }
            val pagesInProgress = entries.sumOf { entry ->
                when (entry.status) {
                    ReadingStatus.FINISHED, ReadingStatus.WANT_TO_READ -> 0
                    else -> if (entry.format.isAudio) 0 else entry.currentPage
                }
            }
            fun pagesOf(read: FinishedRead) = byKey[read.workKey]?.pagesForStats ?: 0
            fun minutesOf(read: FinishedRead) = byKey[read.workKey]?.takeIf { it.format.isAudio }?.totalPages ?: 0

            // Tags, ratings and authors belong to the book, so a book read twice in the period counts once here
            val periodBooks = inPeriod.mapNotNull { (read, _) -> byKey[read.workKey] }.distinctBy { it.workKey }
            val ratings = periodBooks.mapNotNull { it.rating }

            return ReadingStats(
                booksRead = keptReads.distinctBy { (read, _) -> read.workKey }.size,
                currentlyReading = entries.count { it.status == ReadingStatus.READING },
                wantToRead = entries.count { it.status == ReadingStatus.WANT_TO_READ },
                pagesRead = pagesFromReads + pagesInProgress,
                finishedThisMonth = keptReads.count { (_, d) -> d.year == today.year && d.month == today.month },
                finishedThisYear = keptReads.count { (_, d) -> d.year == today.year },
                pagesThisYear = keptReads.filter { (_, d) -> d.year == today.year }.sumOf { (read, _) -> pagesOf(read) },
                currentYear = today.year,
                selectedYear = year,
                availableYears = (keptReads.map { (_, d) -> d.year } + today.year).distinct().sortedDescending(),
                finishedInPeriod = inPeriod.size,
                pagesInPeriod = inPeriod.sumOf { (read, _) -> pagesOf(read) },
                minutesInPeriod = inPeriod.sumOf { (read, _) -> minutesOf(read) },
                monthlyFinished = monthlyCounts(inPeriod.map { (read, d) -> d to pagesOf(read) }, today, year),
                averageRating = ratings.takeIf { it.isNotEmpty() }?.average(),
                ratingDistribution = (1..5).map { stars ->
                    ratings.count { rating -> rating.toInt().coerceIn(1, 5) == stars }
                },
                moods = countTags(periodBooks.flatMap { it.moodLabels }),
                paces = countTags(periodBooks.mapNotNull { it.pace }),
                genres = countTags(periodBooks.flatMap { Genres.of(it.book) }).take(TOP_GENRES),
                genreCount = periodBooks.flatMap { Genres.of(it.book) }.distinct().size,
                topAuthors = countTags(periodBooks.flatMap { it.book.authors.distinct() })
                    .filter { it.count > 1 }
                    .take(TOP_AUTHORS),
                lengths = LENGTH_BUCKETS.mapNotNull { (label, range) ->
                    periodBooks.count { it.pagesForStats in range }.takeIf { it > 0 }?.let { TagCount(label, it) }
                }
            )
        }

        /** Jan to Dec of [year]; for all time, the twelve months ending this one. */
        private fun monthlyCounts(finished: List<Pair<LocalDate, Int>>, today: LocalDate, year: Int?): List<MonthlyCount> {
            val byMonth = finished.groupBy { (date, _) -> date.year * 12 + (date.month.number - 1) }
            val lastIndex = if (year == null) today.year * 12 + (today.month.number - 1) else year * 12 + 11
            return (ACTIVITY_MONTHS - 1 downTo 0).map { offset ->
                val index = lastIndex - offset
                val month = byMonth[index].orEmpty()
                MonthlyCount(
                    year = index / 12,
                    month = Month.entries[index % 12],
                    count = month.size,
                    pages = month.sumOf { (_, pages) -> pages }
                )
            }
        }
    }
}
