package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.SeriesLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeriesLabelTest {

    private fun editions(vararg series: String, language: String? = "eng") =
        series.mapIndexed { i, s -> Edition(key = "OL${i}M", languageCode = language, series = listOf(s)) }

    @Test
    fun the_shapes_open_library_uses_all_parse() {
        assertEquals("Dune" to 1, SeriesLabel.parse("Dune (1)"))
        assertEquals("Harry Potter" to 1, SeriesLabel.parse("Harry Potter, 1"))
        assertEquals("Harry Potter" to 1, SeriesLabel.parse("Harry Potter: Book One"))
        assertEquals("The Dune Chronicles" to 1, SeriesLabel.parse("The Dune Chronicles, Book 1;"))
        assertEquals("Mistborn" to 1, SeriesLabel.parse("Mistborn -- [bk. 1]"))
        assertEquals("Harry Potter" to 1, SeriesLabel.parse("Harry Potter, I"))
        assertEquals("The Stormlight Archive" to 1, SeriesLabel.parse("The Stormlight Archive #1"))
        assertEquals("Mistborn" to null, SeriesLabel.parse("Mistborn"))
        // Letters at the end of a name aren't a number
        assertEquals("Asterix" to null, SeriesLabel.parse("Asterix"))
        assertEquals("Phoenix" to null, SeriesLabel.parse("Phoenix"))
        assertEquals("Someone" to null, SeriesLabel.parse("Someone"))
        assertEquals("Asterix" to 12, SeriesLabel.parse("Asterix ; 12"))
    }

    @Test
    fun spellings_merge_and_the_most_common_wins() {
        // From Mistborn: The Final Empire's real editions
        val label = SeriesLabel.fromEditions(editions("Mistborn", "Mistborn", "Mistborn", "The Mistborn Saga", "The Mistborn Saga", "Mistborn -- [bk. 1]"))
        assertEquals("Mistborn #1", label?.text)
    }

    @Test
    fun nothing_is_shown_without_agreement_or_a_number() {
        // The Hobbit: boxed sets list The Lord of the Rings, with no number
        assertNull(SeriesLabel.fromEditions(editions("The Lord of the Rings", "The Lord of the Rings", "Cascades")))
        // One edition alone isn't enough
        assertNull(SeriesLabel.fromEditions(editions("Dune (1)")))
        // Translations don't count
        assertNull(SeriesLabel.fromEditions(editions("Duna #1", "Duna #1", language = "spa")))
    }
}
