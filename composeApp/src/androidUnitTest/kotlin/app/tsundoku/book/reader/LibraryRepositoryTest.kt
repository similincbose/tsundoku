package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.local.cover.CoverStorage

import app.tsundoku.book.reader.data.importer.ImportedBook
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.database.BookTrackerDatabase
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepositoryTest {

    private val database = testDatabase()
    private val clock = TestClock()
    private val repository = LibraryRepository(database, clock, UnconfinedTestDispatcher())

    @Test
    fun adding_a_book_stores_metadata_and_personal_data_separately() = runTest {
        assertTrue(repository.add(testBook(), ReadingStatus.WANT_TO_READ))

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals("Dune", entry.book.title)
        assertEquals(listOf("Frank Herbert"), entry.book.authors)
        assertEquals(ReadingStatus.WANT_TO_READ, entry.status)
        assertEquals(clock.current, entry.dateAdded)
        assertNotNull(repository.getCachedBook("OL893414W"))
    }

    @Test
    fun the_same_work_cannot_be_added_twice() = runTest {
        assertTrue(repository.add(testBook(), ReadingStatus.READING))
        assertFalse(repository.add(testBook(title = "Dune (Deluxe)"), ReadingStatus.WANT_TO_READ))

        val library = repository.observeLibrary().first()
        assertEquals(1, library.size)
        assertEquals(ReadingStatus.READING, library.single().status)
        assertEquals("Dune", library.single().book.title)
    }

    @Test
    fun status_changes_persist_with_their_dates() = runTest {
        repository.add(testBook(), ReadingStatus.WANT_TO_READ)
        clock.advanceDays(1)
        repository.setStatus("OL893414W", ReadingStatus.READING)
        val started = clock.current
        clock.advanceDays(10)
        repository.setStatus("OL893414W", ReadingStatus.FINISHED)

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(ReadingStatus.FINISHED, entry.status)
        assertEquals(started, entry.dateStarted)
        assertEquals(clock.current, entry.dateFinished)
        assertEquals(412, entry.currentPage)
    }

    @Test
    fun progress_updates_are_recorded_as_history() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.updateProgress("OL893414W", 50)
        clock.advanceDays(1)
        repository.updateProgress("OL893414W", 120, note = "  Fremen chapter ")
        clock.advanceDays(1)
        repository.updateProgress("OL893414W", 9999)

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(412, entry.currentPage)
        assertEquals(100, entry.progressPercent)

        val history = repository.observeProgress("OL893414W").first()
        assertEquals(listOf(412, 120, 50), history.map { it.page })
        assertEquals("Fremen chapter", history[1].note)
    }

    @Test
    fun rating_notes_and_page_count_are_saved() = runTest {
        repository.add(testBook(pages = null), ReadingStatus.READING)
        repository.setRating("OL893414W", 4.25)
        repository.setNotes("OL893414W", "Spice must flow")
        repository.setTotalPages("OL893414W", 500)
        repository.updateProgress("OL893414W", 250)

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(4.25, entry.rating)
        assertEquals("Spice must flow", entry.notes)
        assertEquals(500, entry.totalPages)
        assertEquals(50, entry.progressPercent)
    }

    @Test
    fun refreshing_metadata_never_erases_known_values() = runTest {
        repository.add(testBook().copy(publisher = "Ace"), ReadingStatus.READING)
        repository.refreshMetadata(testBook(pages = null).copy(description = "Arrakis.", publisher = null))

        val book = assertNotNull(repository.getCachedBook("OL893414W"))
        assertEquals("Arrakis.", book.description)
        assertEquals("Ace", book.publisher)
        assertEquals(412, book.pageCount)
    }

    @Test
    fun refreshing_metadata_does_not_add_unsaved_books() = runTest {
        repository.refreshMetadata(testBook())
        assertNull(repository.getCachedBook("OL893414W"))
    }

    @Test
    fun removing_a_book_deletes_its_progress_and_metadata() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.updateProgress("OL893414W", 10)
        repository.remove("OL893414W")

        assertNull(repository.getEntry("OL893414W"))
        assertNull(repository.getCachedBook("OL893414W"))
        assertTrue(repository.observeProgress("OL893414W").first().isEmpty())
        assertTrue(repository.add(testBook(), ReadingStatus.WANT_TO_READ))
    }

    @Test
    fun every_finish_is_kept_when_a_book_is_read_again() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.setStatus("OL893414W", ReadingStatus.FINISHED)
        clock.advanceDays(30)
        repository.setStatus("OL893414W", ReadingStatus.READING)
        val restarted = clock.current
        clock.advanceDays(5)
        repository.setStatus("OL893414W", ReadingStatus.FINISHED)

        val reads = repository.observeReads().first()
        assertEquals(2, reads.size)
        assertEquals(restarted, reads.first().dateStarted)
        assertEquals(clock.current, reads.first().dateFinished)
    }

    @Test
    fun moving_off_finished_by_mistake_takes_the_finish_back() = runTest {
        repository.add(testBook(), ReadingStatus.FINISHED)
        assertEquals(1, repository.observeReads().first().size)

        repository.setStatus("OL893414W", ReadingStatus.WANT_TO_READ)
        assertTrue(repository.observeReads().first().isEmpty())
    }

    @Test
    fun removing_a_book_removes_its_reads() = runTest {
        repository.add(testBook(), ReadingStatus.FINISHED)
        repository.remove("OL893414W")
        assertTrue(repository.observeReads().first().isEmpty())
    }

    /**
     * Upgrading from version 1: each finished book becomes its first recorded
     * read, and whole-star ratings become quarter stars without changing value.
     */
    @Test
    fun migration_from_version_1_keeps_every_book_and_rating() {
        val driver = version1Driver()
        driver.execute(null, "INSERT INTO book (work_key, title, authors, subjects, cached_at) VALUES ('OL1W', 'Emma', '', '', 0)", 0)
        driver.execute(null, "INSERT INTO book (work_key, title, authors, subjects, cached_at) VALUES ('OL2W', 'Dune', '', '', 0)", 0)
        driver.execute(
            null,
            "INSERT INTO user_book (work_key, status, date_added, date_started, date_finished, current_page, rating, notes, last_updated) " +
                "VALUES ('OL1W', 'FINISHED', 0, 100, 200, 0, 4, 'Loved it', 0), ('OL2W', 'READING', 0, 100, NULL, 5, NULL, NULL, 0)",
            0
        )

        BookTrackerDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = BookTrackerDatabase.Schema.version)

        val database = BookTrackerDatabase(driver)
        val reads = database.finishedReadQueries.selectAll().executeAsList()
        assertEquals(listOf("OL1W"), reads.map { it.work_key })
        assertEquals(200L, reads.single().date_finished)

        assertNull(database.bookQueries.selectByKey("OL1W").executeAsOne().description_source)
        assertNull(database.bookQueries.selectByKey("OL1W").executeAsOne().cover_url)
        val emma = database.userBookQueries.selectEntryByKey("OL1W").executeAsOne()
        assertEquals(16L, emma.rating_quarters)
        assertEquals("Loved it", emma.notes)
        assertEquals(0L, emma.is_owned)
        val dune = database.userBookQueries.selectEntryByKey("OL2W").executeAsOne()
        assertEquals(5L, dune.current_page)
        assertNull(dune.rating_quarters)

        // Challenges came in version 7 and were removed in 9; their tables are gone again
        val tables = driver.executeQuery(
            null, "SELECT name FROM sqlite_master WHERE type = 'table' AND name LIKE 'challenge%'",
            { cursor -> app.cash.sqldelight.db.QueryResult.Value(buildList { while (cursor.next().value) add(cursor.getString(0)) }) },
            0
        ).value
        assertTrue(tables.isEmpty(), "challenge tables left behind: $tables")
    }

    @Test
    fun a_google_books_cover_is_saved_and_kept_on_refresh() = runTest {
        val cover = "https://books.google.com/books/content?id=AfgCMwEACAAJ&printsec=frontcover&img=1&zoom=1"
        repository.add(testBook().copy(workKey = "GB_AfgCMwEACAAJ", coverId = null, coverUrl = cover), ReadingStatus.WANT_TO_READ)
        // A later refresh without a cover doesn't erase the saved one
        repository.refreshMetadata(testBook().copy(workKey = "GB_AfgCMwEACAAJ", coverId = null, coverUrl = null))

        assertEquals(cover, assertNotNull(repository.getEntry("GB_AfgCMwEACAAJ")).book.coverUrl)
    }

    @Test
    fun removing_a_book_deletes_its_own_cover_photo() = runTest {
        val deleted = mutableListOf<String>()
        val covers = object : CoverStorage {
            override fun save(workKey: String, jpeg: ByteArray, nowMillis: Long) = error("not used")
            override fun delete(coverUrl: String) { deleted += coverUrl }
            override fun read(coverUrl: String): ByteArray? = null
            override fun restore(coverUrl: String, jpeg: ByteArray) = Unit
        }
        val repository = LibraryRepository(database, clock, UnconfinedTestDispatcher(), covers)
        repository.add(testBook("MB_A").copy(coverId = null, coverUrl = "localcover:MB_A-1.jpg"), ReadingStatus.READING)
        repository.add(testBook("GB_B").copy(coverId = null, coverUrl = "https://books.google.com/books/content?id=B"), ReadingStatus.READING)

        repository.remove("MB_A")
        repository.remove("GB_B")

        // Only the picked photo is a file of the app's; Google's cover is just an address
        assertEquals(listOf("localcover:MB_A-1.jpg"), deleted)
    }

    @Test
    fun owned_favourite_moods_and_pace_are_saved() = runTest {
        repository.add(testBook(), ReadingStatus.FINISHED)
        repository.setOwned("OL893414W", true)
        repository.setFavorite("OL893414W", true)
        repository.setMoods("OL893414W", setOf(Mood.DARK, Mood.TENSE))
        repository.setPace("OL893414W", Pace.SLOW)

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertTrue(entry.isOwned)
        assertTrue(entry.isFavorite)
        assertEquals(setOf(Mood.DARK, Mood.TENSE), entry.moods)
        assertEquals(Pace.SLOW, entry.pace)
    }

    @Test
    fun custom_moods_are_saved_beside_listed_ones_and_cleaned() = runTest {
        repository.add(testBook(), ReadingStatus.FINISHED)
        repository.setMoods("OL893414W", setOf(Mood.DARK))
        // A repeat in other case, a blank, and a listed mood's label are dropped
        repository.setCustomMoods("OL893414W", listOf(" Cosy ", "cosy", "", "tense", "Whimsical"))

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(setOf(Mood.DARK), entry.moods)
        assertEquals(listOf("Cosy", "Whimsical"), entry.customMoods)
        assertEquals(listOf("Dark", "Cosy", "Whimsical"), entry.moodLabels)

        // Changing the listed moods keeps the reader's own
        repository.setMoods("OL893414W", setOf(Mood.SAD))
        assertEquals(listOf("Cosy", "Whimsical"), assertNotNull(repository.getEntry("OL893414W")).customMoods)
    }

    @Test
    fun up_next_holds_five_and_starting_a_book_takes_it_off() = runTest {
        (1..6).forEach { repository.add(testBook(key = "OL${it}W"), ReadingStatus.WANT_TO_READ) }
        (1..5).forEach { assertTrue(repository.setUpNext("OL${it}W", true)) }

        assertFalse(repository.setUpNext("OL6W", true))
        assertFalse(assertNotNull(repository.getEntry("OL6W")).isUpNext)

        repository.setStatus("OL1W", ReadingStatus.READING)
        assertFalse(assertNotNull(repository.getEntry("OL1W")).isUpNext)
        assertTrue(repository.setUpNext("OL6W", true))
    }

    @Test
    fun choosing_an_edition_sets_the_cover_and_length_of_the_readers_copy() = runTest {
        repository.add(testBook(pages = 412), ReadingStatus.READING)
        repository.setTotalPages("OL893414W", 500)
        repository.updateProgress("OL893414W", 450)

        repository.chooseEdition("OL893414W", Edition(key = "OL1M", pageCount = 300, coverId = 99, isbn = "9781444738209"))

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals("OL1M", entry.edition?.key)
        assertEquals(300, entry.totalPages)
        assertNull(entry.totalPagesOverride)
        assertEquals(300, entry.currentPage)
        assertEquals(99L, entry.book.coverId)
        // The work's own record is untouched, so a refresh can't undo the choice
        assertEquals(412, repository.getCachedBook("OL893414W")?.pageCount)

        repository.remove("OL893414W")
        repository.add(testBook(), ReadingStatus.READING)
        assertNull(repository.getEntry("OL893414W")?.edition)
    }

    @Test
    fun google_sourced_values_keep_their_credit_after_saving() = runTest {
        repository.add(
            testBook(pages = 302).copy(description = "From Google", descriptionSource = DataSource.GOOGLE_BOOKS, pageCountSource = DataSource.GOOGLE_BOOKS),
            ReadingStatus.WANT_TO_READ
        )
        // A later refresh from Open Library still lacks both, so the saved values and their credit stay
        repository.refreshMetadata(testBook(pages = null))

        val book = assertNotNull(repository.getEntry("OL893414W")).book
        assertEquals("From Google", book.description)
        assertEquals(DataSource.GOOGLE_BOOKS, book.descriptionSource)
        assertEquals(302, book.pageCount)
        assertEquals(DataSource.GOOGLE_BOOKS, book.pageCountSource)
    }

    @Test
    fun an_imported_book_keeps_its_history() = runTest {
        val finished = Instant.fromEpochMilliseconds(1_700_000_000_000)
        val imported = ImportedBook(
            title = "Dune", authors = listOf("Frank Herbert"), isbn = null, status = ReadingStatus.FINISHED,
            rating = 4.25, dateAdded = Instant.fromEpochMilliseconds(1_690_000_000_000), dateFinished = finished,
            notes = "  Spice  ", isOwned = true, pageCount = 604, moods = setOf(Mood.DARK), pace = Pace.SLOW
        )
        assertTrue(repository.importBook(testBook(pages = 412), imported))
        assertFalse(repository.importBook(testBook(pages = 412), imported))

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(ReadingStatus.FINISHED, entry.status)
        assertEquals(finished, entry.dateFinished)
        assertEquals(604, entry.totalPages)
        assertEquals(604, entry.currentPage)
        assertEquals(4.25, entry.rating)
        assertEquals("Spice", entry.notes)
        assertTrue(entry.isOwned)
        assertEquals(setOf(Mood.DARK), entry.moods)
        assertEquals(finished, repository.observeReads().first().single().dateFinished)
    }

    @Test
    fun an_edition_without_a_page_count_keeps_the_readers_own() = runTest {
        repository.add(testBook(pages = 412), ReadingStatus.READING)
        repository.setTotalPages("OL893414W", 500)
        repository.updateProgress("OL893414W", 450)

        repository.chooseEdition("OL893414W", Edition(key = "OL2M", pageCount = null))

        val entry = assertNotNull(repository.getEntry("OL893414W"))
        assertEquals(500, entry.totalPages)
        assertEquals(450, entry.currentPage)
    }

    @Test
    fun tags_are_cleaned_and_saved() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.setTags("OL893414W", listOf(" Book club ", "book CLUB", "", "Reread"))
        assertEquals(listOf("Book club", "Reread"), assertNotNull(repository.getEntry("OL893414W")).tags)
    }

    @Test
    fun the_journal_lists_every_update_newest_first() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.add(testBook(key = "OL1W", title = "Emma"), ReadingStatus.READING)
        repository.updateProgress("OL893414W", 10)
        clock.advanceDays(1)
        repository.updateProgress("OL1W", 20, note = "Box Hill")
        val journal = repository.observeAllProgress().first()
        assertEquals(listOf("OL1W" to 20, "OL893414W" to 10), journal.map { it.workKey to it.page })
        assertEquals("Box Hill", journal.first().note)
    }

    @Test
    fun clearing_the_library_empties_every_table() = runTest {
        repository.add(testBook(), ReadingStatus.READING)
        repository.add(testBook(key = "OL1W", title = "Emma"), ReadingStatus.FINISHED)
        repository.clearAll()

        assertTrue(repository.observeLibrary().first().isEmpty())
        assertTrue(repository.observeReads().first().isEmpty())
    }
}
