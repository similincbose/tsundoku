package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.importer.ExportReader
import app.tsundoku.book.reader.data.importer.ExportWriter
import app.tsundoku.book.reader.data.importer.ImportSource
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.ContentWarnings
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.ReadingStreak
import app.tsundoku.book.reader.ui.components.progressCaption
import app.tsundoku.book.reader.utils.Durations
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class FormatsAndExportTest {

    private val day1 = Instant.parse("2026-03-01T10:00:00Z")
    private val utc = TimeZone.UTC

    private fun entry(status: ReadingStatus = ReadingStatus.READING, pages: Int? = 300) =
        LibraryEntry.create(Book(workKey = "OL1W", title = "Dune", authors = listOf("Frank Herbert"), pageCount = pages), status, day1)

    @Test
    fun an_audiobook_ignores_the_page_count_and_starts_over() {
        val reading = entry().withProgress(120, day1)
        val audio = reading.withFormat(BookFormat.AUDIOBOOK, day1)
        assertEquals(0, audio.currentPage)
        assertNull(audio.totalPages)
        assertNull(audio.pagesForStats)
        // Print and ebook share pages, so the bookmark stays
        assertEquals(120, reading.withFormat(BookFormat.EBOOK, day1).currentPage)
    }

    @Test
    fun audiobook_minutes_stay_out_of_page_stats() {
        val audio = entry(ReadingStatus.WANT_TO_READ).withFormat(BookFormat.AUDIOBOOK, day1)
            .withTotalPages(570, day1).movedTo(ReadingStatus.FINISHED, day1)
        val read = FinishedRead(1, audio.workKey, null, day1)
        val stats = ReadingStats.from(listOf(audio), listOf(read), day1, utc)
        assertEquals(0, stats.pagesInPeriod)
        assertEquals(570, stats.minutesInPeriod)
        assertEquals(1, stats.finishedInPeriod)
    }

    @Test
    fun captions_show_minutes_for_audiobooks() {
        assertEquals("2h 10m of 9h 30m", progressCaption(130, 570, BookFormat.AUDIOBOOK))
        assertEquals("Page 120 of 300", progressCaption(120, 300, BookFormat.PRINT))
        assertEquals("45m", Durations.minutes(45))
        assertEquals("2h", Durations.minutes(120))
    }

    @Test
    fun storygraph_warnings_lose_their_severity_labels() {
        assertEquals(
            listOf("Violence", "Death", "Grief"),
            ContentWarnings.fromExport("Graphic: Violence, Death; Moderate: Grief, violence")
        )
        assertEquals(BookFormat.AUDIOBOOK, BookFormat.fromExport("audio"))
        assertEquals(BookFormat.EBOOK, BookFormat.fromExport("digital"))
        assertEquals(BookFormat.PRINT, BookFormat.fromExport("paperback"))
    }

    @Test
    fun streak_counts_back_from_today_or_yesterday() {
        val today = LocalDate(2026, 3, 10)
        val days = setOf(LocalDate(2026, 3, 9), LocalDate(2026, 3, 8), LocalDate(2026, 3, 7), LocalDate(2026, 3, 1), LocalDate(2026, 3, 2))
        assertEquals(ReadingStreak(current = 3, longest = 3, readToday = false), ReadingStreak.fromDays(days, today))
        assertEquals(0, ReadingStreak.fromDays(setOf(LocalDate(2026, 3, 7)), today).current)
        assertEquals(1, ReadingStreak.fromDays(setOf(today), today).current)
    }

    @Test
    fun an_export_reads_back_in() {
        val finished = entry(ReadingStatus.FINISHED)
            .withRating(4.5, day1)
            .withMoods(setOf(Mood.DARK, Mood.TENSE), day1)
            .withPace(Pace.FAST, day1)
            .withTags(listOf("book club"), day1)
            .withContentWarnings(listOf("Violence"), day1)
            .withNotes("Spice, \"must\" flow,\nsays Paul", day1)
            .withOwned(true, day1)
            .withFormat(BookFormat.EBOOK, day1)
        val read = FinishedRead(1, finished.workKey, day1, day1)
        val csv = ExportWriter.write(listOf(finished), listOf(read), utc)

        val file = ExportReader.read(csv, utc)
        assertEquals(ImportSource.STORYGRAPH, file.source)
        val book = file.books.single()
        assertEquals("Dune", book.title)
        assertEquals(listOf("Frank Herbert"), book.authors)
        assertEquals(ReadingStatus.FINISHED, book.status)
        assertEquals(4.5, book.rating)
        assertEquals(setOf(Mood.DARK, Mood.TENSE), book.moods)
        assertEquals(Pace.FAST, book.pace)
        assertEquals(listOf("book club"), book.tags)
        assertEquals(listOf("Violence"), book.contentWarnings)
        assertEquals("Spice, \"must\" flow,\nsays Paul", book.notes)
        assertEquals(true, book.isOwned)
        assertEquals(BookFormat.EBOOK, book.format)
        assertEquals(Instant.parse("2026-03-01T00:00:00Z"), book.dateFinished)
    }
}
