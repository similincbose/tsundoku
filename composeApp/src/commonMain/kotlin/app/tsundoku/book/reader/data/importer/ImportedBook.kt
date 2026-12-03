package app.tsundoku.book.reader.data.importer

import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.ContentWarnings
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.utils.Isbn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Instant

/** Which app an export came from; decides how its columns are read. */
enum class ImportSource(val label: String) { GOODREADS("Goodreads"), STORYGRAPH("StoryGraph") }

/** One book from another app's export, in this app's terms. */
data class ImportedBook(
    val title: String,
    val authors: List<String>,
    val isbn: String?,
    val status: ReadingStatus,
    val rating: Double?,
    val dateAdded: Instant?,
    val dateFinished: Instant?,
    val notes: String?,
    val isOwned: Boolean,
    val pageCount: Int?,
    val moods: Set<Mood> = emptySet(),
    /** Moods outside the [Mood] list, as written (Tsundoku's own export carries the reader's). */
    val customMoods: List<String> = emptyList(),
    val pace: Pace? = null,
    val format: BookFormat = BookFormat.PRINT,
    val contentWarnings: List<String> = emptyList(),
    val tags: List<String> = emptyList()
)

/** What an export held: the books, and rows that couldn't be read at all. */
data class ImportFile(val source: ImportSource, val books: List<ImportedBook>, val unreadableRows: Int)

/**
 * Reads Goodreads' "Export Library" CSV and StoryGraph's export. Columns are
 * found by name, not position, since both apps add columns over time; the
 * format is recognised from columns only one of them has.
 */
object ExportReader {

    class UnknownFormatException : IllegalArgumentException("Not a Goodreads or StoryGraph export")

    fun read(text: String, timeZone: TimeZone = TimeZone.currentSystemDefault()): ImportFile {
        val rows = Csv.parse(text)
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: throw UnknownFormatException()
        val source = when {
            "exclusive shelf" in header -> ImportSource.GOODREADS
            "read status" in header -> ImportSource.STORYGRAPH
            else -> throw UnknownFormatException()
        }
        var unreadable = 0
        val books = rows.drop(1).mapNotNull { cells ->
            val row = Row(header, cells)
            val book = when (source) {
                ImportSource.GOODREADS -> goodreads(row, timeZone)
                ImportSource.STORYGRAPH -> storyGraph(row, timeZone)
            }
            if (book == null) unreadable++
            book
        }
        return ImportFile(source, books, unreadable)
    }

    private class Row(private val header: List<String>, private val cells: List<String>) {
        /** The first of [names] the export has, trimmed, or null when empty. */
        operator fun get(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
            header.indexOf(name).takeIf { it >= 0 }?.let { cells.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }
        }
    }

    private fun goodreads(row: Row, timeZone: TimeZone): ImportedBook? {
        val title = row["title"] ?: return null
        val authors = listOfNotNull(row["author"]) +
            row["additional authors"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val shelf = row["exclusive shelf"]?.lowercase()
        return ImportedBook(
            title = title,
            authors = authors.distinct(),
            // Goodreads wraps ISBNs as ="0441172717" so spreadsheets keep the leading zero
            // An empty ISBN-13 arrives as ="" and mustn't hide the ISBN-10
            isbn = row["isbn13"]?.let(::cleanIsbn) ?: row["isbn"]?.let(::cleanIsbn),
            // Custom exclusive shelves are free text; these are the usual names for the other states
            status = when (shelf) {
                "read" -> ReadingStatus.FINISHED
                "currently-reading" -> ReadingStatus.READING
                "did-not-finish", "dnf", "abandoned", "dropped", "gave-up" -> ReadingStatus.DROPPED
                "on-hold", "paused" -> ReadingStatus.ON_HOLD
                else -> ReadingStatus.WANT_TO_READ
            },
            // 0 means unrated
            rating = row["my rating"]?.toDoubleOrNull()?.takeIf { it > 0 },
            dateAdded = row["date added"]?.let { parseDate(it, timeZone) },
            dateFinished = row["date read"]?.let { parseDate(it, timeZone) },
            notes = listOfNotNull(row["my review"], row["private notes"]).joinToString("\n\n").ifEmpty { null }
                ?.replace(Regex("(?i)<br\\s*/?>"), "\n"),
            isOwned = (row["owned copies"]?.toIntOrNull() ?: 0) > 0,
            pageCount = row["number of pages"]?.toIntOrNull()?.takeIf { it > 0 }
        )
    }

    private fun storyGraph(row: Row, timeZone: TimeZone): ImportedBook? {
        val title = row["title"] ?: return null
        return ImportedBook(
            title = title,
            authors = row["authors", "author"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            isbn = row["isbn/uid", "isbn"]?.let(::cleanIsbn),
            status = when (row["read status"]?.lowercase()) {
                "read" -> ReadingStatus.FINISHED
                "currently-reading" -> ReadingStatus.READING
                "did-not-finish" -> ReadingStatus.DROPPED
                "paused" -> ReadingStatus.ON_HOLD
                else -> ReadingStatus.WANT_TO_READ
            },
            rating = row["star rating"]?.toDoubleOrNull()?.takeIf { it > 0 }
                ?.coerceIn(LibraryEntry.MIN_RATING, LibraryEntry.MAX_RATING),
            dateAdded = row["date added"]?.let { parseDate(it, timeZone) },
            // "Dates Read" holds ranges like 2024/05/03-2024/05/09; the last date is the finish
            dateFinished = (row["last date read"] ?: row["dates read"]?.let { lastDateIn(it) })?.let { parseDate(it, timeZone) },
            notes = row["review"],
            isOwned = row["owned?", "owned"]?.lowercase() in setOf("yes", "true", "owned"),
            pageCount = null,
            moods = row["moods"]?.split(",").orEmpty()
                .mapNotNull { mood -> Mood.entries.firstOrNull { it.name.equals(mood.trim(), ignoreCase = true) } }
                .toSet(),
            customMoods = row["moods"]?.split(",").orEmpty()
                .map { it.trim() }
                .filter { mood -> mood.isNotEmpty() && Mood.entries.none { it.name.equals(mood, ignoreCase = true) } },
            pace = Pace.entries.firstOrNull { it.name.equals(row["pace"], ignoreCase = true) },
            format = BookFormat.fromExport(row["format"]),
            contentWarnings = ContentWarnings.fromExport(row["content warnings"]),
            tags = row["tags"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        )
    }

    /** A real ISBN, or null; StoryGraph's UID column also holds its own non-ISBN ids. */
    private fun cleanIsbn(raw: String): String? = Isbn.fromBarcode(raw.removePrefix("=").trim('"'))

    private fun lastDateIn(text: String): String? =
        Regex("""\d{4}[/-]\d{1,2}[/-]\d{1,2}""").findAll(text).lastOrNull()?.value

    /** "2024/03/15", "2024-03-15" or "2024/3/5"; the time of day isn't recorded, so the start of that day. */
    internal fun parseDate(raw: String, timeZone: TimeZone): Instant? {
        val parts = raw.trim().split('/', '-').mapNotNull { it.trim().toIntOrNull() }
        if (parts.size != 3) return null
        val (year, month, day) = parts
        return runCatching { LocalDate(year, month, day).atStartOfDayIn(timeZone) }.getOrNull()
    }
}
