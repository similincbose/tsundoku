package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.importer.Csv
import app.tsundoku.book.reader.data.importer.ExportReader
import app.tsundoku.book.reader.data.importer.ImportSource
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportReaderTest {

    private val utc = TimeZone.UTC

    @Test
    fun csv_handles_quotes_commas_and_line_breaks_inside_fields() {
        val rows = Csv.parse("﻿a,b,c\r\n\"x, y\",\"He said \"\"hi\"\"\",\"line one\nline two\"\n\n1,2,3")
        assertEquals(listOf("a", "b", "c"), rows[0])
        assertEquals(listOf("x, y", "He said \"hi\"", "line one\nline two"), rows[1])
        assertEquals(listOf("1", "2", "3"), rows[2])
        assertEquals(3, rows.size)
    }

    /** Goodreads' real header; ISBNs come wrapped as ="..." */
    @Test
    fun goodreads_export_reads_shelf_dates_rating_and_owned() {
        val csv = """
            Book Id,Title,Author,Author l-f,Additional Authors,ISBN,ISBN13,My Rating,Average Rating,Publisher,Binding,Number of Pages,Year Published,Original Publication Year,Date Read,Date Added,Bookshelves,Bookshelves with positions,Exclusive Shelf,My Review,Spoiler,Private Notes,Read Count,Owned Copies
            68428,'The Final Empire (Mistborn, #1)',Brandon Sanderson,'Sanderson, Brandon',,'=''0765311780''','=''9780765311788''',5,4.47,Tor Fantasy,Hardcover,541,2006,2006,2024/03/15,2023/11/02,,,read,'Loved the <br/>heist.',,,1,1
            44767458,Dune,Frank Herbert,'Herbert, Frank',,'=''''','=''''',0,4.27,Ace,Paperback,604,1990,1965,,2024/01/05,to-read,to-read (#3),to-read,,,,0,0
        """.trimIndent().replace('\'', '"')

        // Written with ' for quotes so Goodreads' ="..." ISBNs fit in a raw string
        val file = ExportReader.read(csv, utc)
        assertEquals(ImportSource.GOODREADS, file.source)
        val (mistborn, dune) = file.books

        assertEquals("The Final Empire (Mistborn, #1)", mistborn.title)
        assertEquals(listOf("Brandon Sanderson"), mistborn.authors)
        assertEquals("9780765311788", mistborn.isbn)
        assertEquals(ReadingStatus.FINISHED, mistborn.status)
        assertEquals(5.0, mistborn.rating)
        assertEquals(LocalDate(2024, 3, 15).atStartOfDayIn(utc), mistborn.dateFinished)
        assertEquals(541, mistborn.pageCount)
        assertEquals("Loved the \nheist.", mistborn.notes)
        assertTrue(mistborn.isOwned)

        assertEquals(ReadingStatus.WANT_TO_READ, dune.status)
        assertNull(dune.isbn)
        assertNull(dune.rating)
        assertFalse(dune.isOwned)
    }

    /** StoryGraph's real header, with its quarter-star ratings, moods and pace. */
    @Test
    fun storygraph_export_reads_moods_pace_and_quarter_stars() {
        val csv = """
            Title,Authors,Contributors,ISBN/UID,Format,Read Status,Date Added,Last Date Read,Dates Read,Read Count,Moods,Pace,Character- or Plot-Driven?,Strong Character Development?,Loveable Characters?,Diverse Characters?,Flawed Characters?,Star Rating,Review,Content Warnings,Content Warning Description,Tags,Owned?
            Never Lie,Freida McFadden,,9781464216329,paperback,read,2024/05/01,2024/05/09,2024/05/03-2024/05/09,1,'tense, mysterious, dark',fast,Plot,No,No,No,No,4.25,Twisty.,,,,Yes
            Fourth Wing,Rebecca Yarros,,ab12-cd34,hardcover,did-not-finish,2024/02/01,,,0,,,,,,,,,,,,,No
        """.trimIndent().replace('\'', '"')

        val file = ExportReader.read(csv, utc)
        assertEquals(ImportSource.STORYGRAPH, file.source)
        val (neverLie, fourthWing) = file.books

        assertEquals(ReadingStatus.FINISHED, neverLie.status)
        assertEquals(4.25, neverLie.rating)
        assertEquals(setOf(Mood.TENSE, Mood.MYSTERIOUS, Mood.DARK), neverLie.moods)
        assertEquals(Pace.FAST, neverLie.pace)
        assertEquals(LocalDate(2024, 5, 9).atStartOfDayIn(utc), neverLie.dateFinished)
        assertTrue(neverLie.isOwned)

        assertEquals(ReadingStatus.DROPPED, fourthWing.status)
        // StoryGraph's own ids aren't ISBNs
        assertNull(fourthWing.isbn)
    }

    @Test
    fun goodreads_falls_back_to_isbn10_and_reads_dnf_shelves() {
        val csv = "Title,Author,ISBN,ISBN13,My Rating,Date Read,Date Added,Exclusive Shelf,Owned Copies\n" +
            "Dune,Frank Herbert,\"=\"\"0441172717\"\"\",\"=\"\"\"\"\",0,,2024/01/05,dnf,0"
        val dune = ExportReader.read(csv, utc).books.single()
        assertEquals("0441172717", dune.isbn)
        assertEquals(ReadingStatus.DROPPED, dune.status)
    }

    @Test
    fun storygraph_reads_the_finish_from_a_dates_read_range() {
        val csv = "Title,Authors,Read Status,Date Added,Last Date Read,Dates Read\n" +
            "Dune,Frank Herbert,read,2024/01/01,,\"2024/04/01-2024/04/20, 2024/05/03-2024/05/09\""
        assertEquals(LocalDate(2024, 5, 9).atStartOfDayIn(utc), ExportReader.read(csv, utc).books.single().dateFinished)
    }

    @Test
    fun other_files_are_refused() {
        assertFailsWith<ExportReader.UnknownFormatException> { ExportReader.read("name,amount\nrent,1200") }
    }
}
