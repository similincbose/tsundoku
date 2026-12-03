package app.tsundoku.book.reader.data.importer

import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Writes the library as a CSV in StoryGraph's column layout, so the file opens
 * in any spreadsheet, StoryGraph can import it, and so can this app's own
 * importer. Each finish becomes a range in Dates Read.
 */
object ExportWriter {

    private val HEADER = listOf(
        "Title", "Authors", "ISBN/UID", "Format", "Read Status", "Date Added", "Last Date Read",
        "Dates Read", "Read Count", "Moods", "Pace", "Star Rating", "Review", "Content Warnings", "Tags", "Owned?"
    )

    fun write(
        entries: List<LibraryEntry>,
        reads: List<FinishedRead>,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): String {
        val readsByKey = reads.groupBy { it.workKey }
        fun date(instant: Instant?) = instant?.let { formatDate(it, timeZone) }.orEmpty()
        val rows = entries.sortedBy { it.dateAdded }.map { entry ->
            val finishes = readsByKey[entry.workKey].orEmpty().sortedBy { it.dateFinished }
            listOf(
                entry.book.title,
                entry.book.authors.joinToString(", "),
                entry.book.isbn.orEmpty(),
                when (entry.format) {
                    BookFormat.AUDIOBOOK -> "audio"
                    BookFormat.EBOOK -> "digital"
                    BookFormat.PRINT -> "print"
                },
                when (entry.status) {
                    ReadingStatus.FINISHED -> "read"
                    ReadingStatus.READING -> "currently-reading"
                    ReadingStatus.DROPPED -> "did-not-finish"
                    ReadingStatus.ON_HOLD -> "paused"
                    ReadingStatus.WANT_TO_READ -> "to-read"
                },
                date(entry.dateAdded),
                date(finishes.lastOrNull()?.dateFinished),
                finishes.joinToString(", ") { read ->
                    listOfNotNull(read.dateStarted?.let(::date), date(read.dateFinished)).joinToString("-")
                },
                finishes.size.toString(),
                (entry.moods.map { it.name.lowercase() } + entry.customMoods).joinToString(", "),
                entry.pace?.name?.lowercase().orEmpty(),
                entry.rating?.toString().orEmpty(),
                entry.notes.orEmpty(),
                entry.contentWarnings.joinToString(", "),
                entry.tags.joinToString(", "),
                if (entry.isOwned) "Yes" else "No"
            )
        }
        return (listOf(HEADER) + rows).joinToString("\r\n") { row -> row.joinToString(",", transform = ::escape) } + "\r\n"
    }

    fun fileName(now: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): String =
        "tsundoku-${formatDate(now, timeZone).replace('/', '-')}.csv"

    private fun formatDate(instant: Instant, timeZone: TimeZone): String {
        val date = instant.toLocalDateTime(timeZone).date
        return "${date.year}/${date.month.number.toString().padStart(2, '0')}/${date.day.toString().padStart(2, '0')}"
    }

    /** Quotes a field when it holds a comma, quote or line break, doubling inner quotes. */
    private fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${field.replace("\"", "\"\"")}\"" else field
}
