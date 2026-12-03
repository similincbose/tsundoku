package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.GoalProgress
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.ui.history.groupReadsByYear
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ReadingStatsTest {

    private val utc = TimeZone.UTC
    private val now = at(2026, Month.NOVEMBER, 28)

    private fun at(year: Int, month: Month, day: Int): Instant =
        LocalDateTime(year, month, day, 12, 0).toInstant(utc)

    private fun entry(
        key: String,
        status: ReadingStatus,
        pages: Int? = 200,
        currentPage: Int = 0,
        finished: Instant? = null
    ) = LibraryEntry(
        book = Book(workKey = key, title = key, pageCount = pages),
        status = status,
        dateAdded = at(2025, Month.JANUARY, 1),
        dateFinished = finished,
        currentPage = currentPage,
        lastUpdated = now
    )

    private val library = listOf(
        entry("a", ReadingStatus.FINISHED, pages = 300, finished = at(2026, Month.NOVEMBER, 3)),
        entry("b", ReadingStatus.FINISHED, pages = null, finished = at(2026, Month.NOVEMBER, 20)),
        entry("c", ReadingStatus.FINISHED, pages = 150, finished = at(2026, Month.MARCH, 9)),
        entry("d", ReadingStatus.FINISHED, pages = 100, finished = at(2025, Month.DECEMBER, 30)),
        entry("e", ReadingStatus.READING, currentPage = 40),
        entry("f", ReadingStatus.READING, currentPage = 10),
        entry("g", ReadingStatus.WANT_TO_READ),
        entry("h", ReadingStatus.DROPPED, currentPage = 25)
    )

    /** One read per finished book, as the migration backfills them. */
    private val reads = library.filter { it.status == ReadingStatus.FINISHED }
        .mapIndexed { i, e -> FinishedRead(i.toLong(), e.workKey, null, e.dateFinished!!) }

    @Test
    fun counts_come_from_the_library() {
        val stats = ReadingStats.from(library, reads, now, utc)
        assertEquals(4, stats.booksRead)
        assertEquals(2, stats.currentlyReading)
        assertEquals(1, stats.wantToRead)
        assertEquals(2, stats.finishedThisMonth)
        assertEquals(3, stats.finishedThisYear)
    }

    /** Finished books count in full where the length is known; others count pages reached. */
    @Test
    fun pages_read_skips_unknown_lengths() {
        val stats = ReadingStats.from(library, reads, now, utc)
        assertEquals(300 + 150 + 100 + 40 + 10 + 25, stats.pagesRead)
    }

    @Test
    fun activity_covers_the_chosen_year_or_the_last_twelve_months() {
        val year = ReadingStats.from(library, reads, now, utc).monthlyFinished
        assertEquals(12, year.size)
        assertEquals(Month.JANUARY to 2026, year.first().month to year.first().year)
        assertEquals(Month.DECEMBER to 2026, year.last().month to year.last().year)
        val november = year.single { it.month == Month.NOVEMBER }
        assertEquals(2, november.count)
        // "b" has no known length, so only "a" adds pages
        assertEquals(300, november.pages)
        assertEquals(150, year.single { it.month == Month.MARCH }.pages)

        val allTime = ReadingStats.from(library, reads, now, utc, year = null).monthlyFinished
        assertEquals(Month.DECEMBER to 2025, allTime.first().month to allTime.first().year)
        assertEquals(1, allTime.first().count)
        assertEquals(Month.NOVEMBER, allTime.last().month)
    }

    @Test
    fun a_past_year_has_its_own_figures() {
        val stats = ReadingStats.from(library, reads, now, utc, year = 2025)
        assertEquals(1, stats.finishedInPeriod)
        assertEquals(100, stats.pagesInPeriod)
        assertEquals(listOf(2026, 2025), stats.availableYears)
        // This year's figures, for Home and the goal, don't follow the chosen year
        assertEquals(3, stats.finishedThisYear)
        assertEquals(450, stats.pagesThisYear)
    }

    @Test
    fun ratings_authors_and_lengths_are_counted_per_book() {
        val withAuthors = library.map {
            when (it.workKey) {
                "a" -> it.copy(rating = 4.75, book = it.book.copy(authors = listOf("Jane Austen")))
                "b" -> it.copy(rating = 5.0, book = it.book.copy(authors = listOf("Jane Austen")))
                "c" -> it.copy(rating = 0.5, book = it.book.copy(authors = listOf("Frank Herbert")))
                else -> it
            }
        }
        val stats = ReadingStats.from(withAuthors, reads, now, utc)
        // 0.5 counts as one star, 4.75 as four
        assertEquals(listOf(1, 0, 0, 1, 1), stats.ratingDistribution)
        assertEquals(listOf("Jane Austen" to 2), stats.topAuthors.map { it.tag to it.count })
        assertEquals(
            listOf("Under 300 pages" to 1, "300 to 499 pages" to 1),
            stats.lengths.map { it.tag to it.count }
        )
    }

    @Test
    fun a_past_years_goal_is_judged_against_the_whole_year() {
        val today = LocalDate(2026, Month.NOVEMBER, 28)
        assertEquals(-4, GoalProgress.forYear(goal = 12, finished = 8, year = 2025, today = today).aheadBy)
        assertEquals(0, GoalProgress.forYear(goal = 12, finished = 0, year = 2027, today = today).expectedByNow)
    }

    @Test
    fun empty_library_has_no_activity() {
        val stats = ReadingStats.from(emptyList(), emptyList(), now, utc)
        assertEquals(0, stats.booksRead)
        assertFalse(stats.hasActivity)
    }

    @Test
    fun history_is_newest_first_grouped_by_year() {
        val years = groupReadsByYear(reads, library, utc)
        assertEquals(listOf(2026, 2025), years.map { it.year })
        assertEquals(listOf("b", "a", "c"), years.first().items.map { it.entry.workKey })
        assertEquals(listOf("d"), years.last().items.map { it.entry.workKey })
    }

    /** "a" finished in March, then re-read and finished again in November. */
    @Test
    fun a_reread_counts_as_another_finish_but_the_same_book() {
        val reread = reads + FinishedRead(99, "a", null, at(2026, Month.MARCH, 1))
        val stats = ReadingStats.from(library, reread, now, utc)

        assertEquals(4, stats.booksRead)
        assertEquals(4, stats.finishedThisYear)
        assertEquals(300 + 300 + 150 + 100 + 40 + 10 + 25, stats.pagesRead)
        assertEquals(2, groupReadsByYear(reread, library, utc).first().items.count { it.entry.workKey == "a" })
    }

    @Test
    fun reads_of_removed_books_are_ignored() {
        val stats = ReadingStats.from(library.filterNot { it.workKey == "a" }, reads, now, utc)
        assertEquals(3, stats.booksRead)
    }

    @Test
    fun moods_paces_genres_and_average_rating_come_from_finished_books() {
        val tagged = library.map {
            when (it.workKey) {
                "a" -> it.copy(rating = 4.5, moods = setOf(Mood.DARK, Mood.TENSE), pace = Pace.FAST,
                    book = it.book.copy(subjects = listOf("Fantasy", "Accessible book", "Fiction, fantasy, epic", "New York Times bestseller", "Dragons")))
                "b" -> it.copy(rating = 3.0, moods = setOf(Mood.DARK), customMoods = listOf("Cosy"), pace = Pace.FAST, book = it.book.copy(subjects = listOf("fantasy")))
                // Tags on a book still being read don't count yet
                "e" -> it.copy(rating = 1.0, moods = setOf(Mood.FUNNY))
                else -> it
            }
        }
        val stats = ReadingStats.from(tagged, reads, now, utc)

        assertEquals(3.75, stats.averageRating)
        // The reader's own moods count beside the listed ones
        assertEquals(listOf("Dark" to 2, "Tense" to 1, "Cosy" to 1), stats.moods.map { it.tag to it.count })
        assertEquals(listOf(Pace.FAST to 2), stats.paces.map { it.tag to it.count })
        assertEquals(listOf("Fantasy" to 2, "Dragons" to 1), stats.genres.map { it.tag to it.count })
        assertEquals(2, stats.genreCount)
    }

    @Test
    fun goal_pace_compares_with_an_even_spread_over_the_year() {
        // 28 November is day 332 of 365: a 24-book goal expects 21 by now
        val progress = GoalProgress.of(goal = 24, finished = 18, today = LocalDate(2026, Month.NOVEMBER, 28))
        assertEquals(21, progress.expectedByNow)
        assertEquals(-3, progress.aheadBy)
        assertEquals(0.75f, progress.fraction)
        assertTrue(GoalProgress.of(goal = 2, finished = 3, today = LocalDate(2026, Month.JANUARY, 1)).isReached)
    }
}
