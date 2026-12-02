package app.tsundoku.book.reader

import app.tsundoku.book.reader.utils.Isbn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IsbnTest {

    @Test
    fun book_barcodes_are_read_as_isbns() {
        assertEquals("9780441172719", Isbn.fromBarcode("9780441172719"))
        assertEquals("9791032305690", Isbn.fromBarcode("9791032305690"))
        assertEquals("0441172717", Isbn.fromBarcode("0-441-17271-7"))
        assertEquals("080442957X", Isbn.fromBarcode("0-8044-2957-x"))
    }

    @Test
    fun other_barcodes_and_typos_are_rejected() {
        // A grocery product, a wrong check digit, a price add-on, and nothing at all
        assertNull(Isbn.fromBarcode("5000159407236"))
        assertNull(Isbn.fromBarcode("9780441172710"))
        assertNull(Isbn.fromBarcode("51599"))
        assertNull(Isbn.fromBarcode(""))
    }
}
