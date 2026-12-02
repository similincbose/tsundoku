package app.tsundoku.book.reader

import com.russhwolf.settings.MapSettings
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.library.LibraryFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class LibraryFilterTest {

    private val now = Instant.fromEpochMilliseconds(0)
    private fun entry(key: String, rating: Double? = null, tags: List<String> = emptyList()) = LibraryEntry(
        book = Book(workKey = key, title = key), status = ReadingStatus.FINISHED,
        dateAdded = now, lastUpdated = now, rating = rating, tags = tags
    )

    @Test
    fun five_star_reads_and_tags_filter_the_library() {
        val entries = listOf(entry("a", rating = 5.0, tags = listOf("Book club")), entry("b", rating = 4.75, tags = listOf("reread")))
        assertTrue(LibraryFilter.FiveStars.matches(entries[0]))
        assertFalse(LibraryFilter.FiveStars.matches(entries[1]))
        assertTrue(LibraryFilter.Tag("book club").matches(entries[0]))

        val tagChips = LibraryFilter.optionsFor(entries).filterIsInstance<LibraryFilter.Tag>().map { it.name }
        assertEquals(listOf("Book club", "reread"), tagChips)
        // A tag filter survives the trip through a navigation argument
        assertEquals(LibraryFilter.Tag("Book club"), LibraryFilter.fromKey(LibraryFilter.Tag("Book club").key))
    }

    @Test
    fun page_goals_are_kept_per_year() {
        val prefs = AppPreference(MapSettings())
        prefs.setPageGoal(2026, 8000)
        prefs.setPageGoal(2025, 0)
        assertEquals(mapOf(2026 to 8000), prefs.pageGoals.value)
        prefs.setPageGoal(2026, null)
        assertTrue(prefs.pageGoals.value.isEmpty())
    }
}
