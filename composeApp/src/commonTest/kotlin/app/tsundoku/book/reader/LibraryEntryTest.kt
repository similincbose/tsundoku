package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class LibraryEntryTest {

    private val day1 = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val day2 = Instant.fromEpochMilliseconds(1_700_086_400_000)
    private val day3 = Instant.fromEpochMilliseconds(1_700_172_800_000)

    private fun entry(status: ReadingStatus = ReadingStatus.WANT_TO_READ, pages: Int? = 300) =
        LibraryEntry.create(Book(workKey = "OL1W", title = "Dune", pageCount = pages), status, day1)

    @Test
    fun starting_records_the_start_date_once() {
        val started = entry().movedTo(ReadingStatus.READING, day2)
        assertEquals(day2, started.dateStarted)

        val resumed = started.movedTo(ReadingStatus.ON_HOLD, day3).movedTo(ReadingStatus.READING, day3)
        assertEquals(day2, resumed.dateStarted)
    }

    @Test
    fun finishing_stamps_the_date_and_moves_to_the_last_page() {
        val finished = entry(ReadingStatus.READING).withProgress(120, day2).movedTo(ReadingStatus.FINISHED, day3)
        assertEquals(ReadingStatus.FINISHED, finished.status)
        assertEquals(day3, finished.dateFinished)
        assertEquals(300, finished.currentPage)
        assertEquals(100, finished.progressPercent)
    }

    @Test
    fun finishing_without_a_page_count_keeps_the_bookmark() {
        val finished = entry(ReadingStatus.READING, pages = null).withProgress(88, day2)
            .movedTo(ReadingStatus.FINISHED, day3)
        assertEquals(88, finished.currentPage)
        assertNull(finished.progressPercent)
    }

    @Test
    fun reading_a_finished_book_again_starts_a_new_read() {
        val reread = entry(ReadingStatus.FINISHED).movedTo(ReadingStatus.READING, day2)
        assertNull(reread.dateFinished)
        assertEquals(0, reread.currentPage)
        assertEquals(day2, reread.dateStarted)
    }

    @Test
    fun logging_progress_on_an_unstarted_book_starts_it() {
        val updated = entry().withProgress(25, day2)
        assertEquals(ReadingStatus.READING, updated.status)
        assertEquals(day2, updated.dateStarted)
        assertEquals(25, updated.currentPage)
    }

    @Test
    fun progress_is_bounded_by_the_page_count() {
        assertEquals(300, entry(ReadingStatus.READING).withProgress(999, day2).currentPage)
        assertEquals(0, entry(ReadingStatus.READING).withProgress(-4, day2).currentPage)
    }

    @Test
    fun reader_page_count_overrides_open_library_and_reclamps() {
        val reading = entry(ReadingStatus.READING).withProgress(280, day2)
        val shorter = reading.withTotalPages(250, day3)
        assertEquals(250, shorter.totalPages)
        assertEquals(250, shorter.currentPage)
        assertEquals(300, shorter.withTotalPages(null, day3).totalPages)
    }

    @Test
    fun ratings_are_kept_within_range_and_notes_trimmed() {
        assertEquals(5.0, entry().withRating(9.0, day2).rating)
        assertEquals(3.75, entry().withRating(3.8, day2).rating)
        assertEquals(0.25, entry().withRating(0.1, day2).rating)
        assertNull(entry().withRating(null, day2).rating)
        assertNull(entry().withNotes("   ", day2).notes)
        assertEquals("Loved it", entry().withNotes("  Loved it ", day2).notes)
    }

    @Test
    fun same_status_is_a_no_op() {
        val reading = entry(ReadingStatus.READING)
        assertEquals(reading, reading.movedTo(ReadingStatus.READING, day3))
    }
}
