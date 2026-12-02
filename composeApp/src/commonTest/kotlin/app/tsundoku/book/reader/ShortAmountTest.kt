package app.tsundoku.book.reader

import app.tsundoku.book.reader.ui.stats.shortAmount
import kotlin.test.Test
import kotlin.test.assertEquals

class ShortAmountTest {
    @Test
    fun shortensPageCounts() {
        assertEquals("950", shortAmount(950))
        assertEquals("2.6k", shortAmount(2553))
        assertEquals("1k", shortAmount(1000))
        assertEquals("10k", shortAmount(9960))
        assertEquals("12k", shortAmount(12400))
    }
}
