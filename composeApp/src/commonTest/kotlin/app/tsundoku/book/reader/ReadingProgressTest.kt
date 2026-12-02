package app.tsundoku.book.reader

import app.tsundoku.book.reader.utils.ReadingProgress
import app.tsundoku.book.reader.utils.ReadingProgress.PageCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingProgressTest {

    @Test
    fun percent_is_current_over_total_times_hundred() {
        assertEquals(50, ReadingProgress.percent(150, 300))
        assertEquals(0, ReadingProgress.percent(0, 300))
        assertEquals(100, ReadingProgress.percent(300, 300))
    }

    /** 299 of 300 is 99.67%; it must not read as finished. */
    @Test
    fun percent_rounds_down() {
        assertEquals(99, ReadingProgress.percent(299, 300))
        assertEquals(33, ReadingProgress.percent(1, 3))
    }

    @Test
    fun percent_is_null_without_a_usable_page_count() {
        assertNull(ReadingProgress.percent(40, null))
        assertNull(ReadingProgress.percent(40, 0))
        assertNull(ReadingProgress.percent(40, -5))
    }

    @Test
    fun percent_clamps_out_of_range_pages() {
        assertEquals(100, ReadingProgress.percent(500, 300))
        assertEquals(0, ReadingProgress.percent(-10, 300))
    }

    @Test
    fun check_page_rejects_invalid_input() {
        assertEquals(PageCheck.NotANumber, ReadingProgress.checkPage("", 300))
        assertEquals(PageCheck.NotANumber, ReadingProgress.checkPage("twelve", 300))
        assertEquals(PageCheck.Negative, ReadingProgress.checkPage("-3", 300))
        assertEquals(PageCheck.BeyondEnd(300), ReadingProgress.checkPage("301", 300))
    }

    @Test
    fun check_page_accepts_any_non_negative_page_when_length_unknown() {
        assertEquals(PageCheck.Valid(0), ReadingProgress.checkPage("0", 300))
        assertEquals(PageCheck.Valid(300), ReadingProgress.checkPage(" 300 ", 300))
        assertEquals(PageCheck.Valid(9000), ReadingProgress.checkPage("9000", null))
    }

    @Test
    fun total_pages_must_be_positive() {
        assertEquals(320, ReadingProgress.parseTotalPages("320"))
        assertNull(ReadingProgress.parseTotalPages("0"))
        assertNull(ReadingProgress.parseTotalPages("abc"))
    }

    @Test
    fun pages_left_never_negative() {
        assertEquals(100, ReadingProgress.pagesLeft(200, 300))
        assertEquals(0, ReadingProgress.pagesLeft(400, 300))
        assertNull(ReadingProgress.pagesLeft(10, null))
    }
}
