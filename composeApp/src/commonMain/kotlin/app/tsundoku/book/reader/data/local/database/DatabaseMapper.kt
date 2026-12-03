package app.tsundoku.book.reader.data.local.database

import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.withEdition
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.database.Finished_read
import app.tsundoku.book.reader.database.Library_entry
import app.tsundoku.book.reader.database.Reading_progress
import kotlin.time.Instant
import app.tsundoku.book.reader.database.Book as BookRow

private const val LIST_SEPARATOR = "\n"

fun List<String>.joinForStorage(): String = joinToString(LIST_SEPARATOR)

/** Listed moods by name, then the reader's own, in the one `moods` column. */
fun LibraryEntry.moodsForStorage(): String = (moods.map { it.name } + customMoods).joinForStorage()

fun String.splitFromStorage(): List<String> =
    split(LIST_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }

fun BookRow.toDomain() = Book(
    workKey = work_key,
    title = title,
    authors = authors.splitFromStorage(),
    coverId = cover_id,
    coverUrl = cover_url,
    description = description,
    isbn = isbn,
    publisher = publisher,
    publicationYear = publication_year?.toInt(),
    pageCount = page_count?.toInt(),
    subjects = subjects.splitFromStorage(),
    editionKey = edition_key,
    descriptionSource = DataSource.fromStored(description_source),
    pageCountSource = DataSource.fromStored(page_count_source)
)

fun Library_entry.toDomain(): LibraryEntry {
    val edition = ed_key?.let { key ->
        Edition(
            key = key,
            title = ed_title,
            publisher = ed_publisher,
            publicationYear = ed_year?.toInt(),
            pageCount = ed_pages?.toInt(),
            isbn = ed_isbn,
            coverId = ed_cover_id,
            languageCode = ed_language,
            format = ed_format
        )
    }
    val work = Book(
        workKey = work_key,
        title = title,
        authors = authors.splitFromStorage(),
        coverId = cover_id,
        coverUrl = cover_url,
        description = description,
        isbn = isbn,
        publisher = publisher,
        publicationYear = publication_year?.toInt(),
        pageCount = page_count?.toInt(),
        subjects = subjects.splitFromStorage(),
        editionKey = edition_key,
        descriptionSource = DataSource.fromStored(description_source),
        pageCountSource = DataSource.fromStored(page_count_source)
    )
    return LibraryEntry(
    book = edition?.let(work::withEdition) ?: work,
    edition = edition,
    status = ReadingStatus.fromName(status),
    dateAdded = Instant.fromEpochMilliseconds(date_added),
    dateStarted = date_started?.let(Instant::fromEpochMilliseconds),
    dateFinished = date_finished?.let(Instant::fromEpochMilliseconds),
    currentPage = current_page.toInt(),
    totalPagesOverride = total_pages?.toInt(),
    rating = rating_quarters?.let { it / 4.0 },
    notes = notes,
    lastUpdated = Instant.fromEpochMilliseconds(last_updated),
    isOwned = is_owned != 0L,
    isFavorite = is_favorite != 0L,
    upNextSince = up_next_since?.let(Instant::fromEpochMilliseconds),
    moods = moods.splitFromStorage().mapNotNullTo(LinkedHashSet()) { Mood.fromName(it) },
    // Anything that isn't a listed mood's name is one the reader typed
    customMoods = moods.splitFromStorage().filter { Mood.fromName(it) == null },
    pace = Pace.fromName(pace),
    tags = tags.splitFromStorage(),
    format = BookFormat.fromName(format),
    contentWarnings = content_warnings.splitFromStorage()
)
}

fun Reading_progress.toDomain() = ProgressEntry(
    id = id,
    workKey = work_key,
    page = page.toInt(),
    recordedAt = Instant.fromEpochMilliseconds(recorded_at),
    note = note
)

fun Finished_read.toDomain() = FinishedRead(
    id = id,
    workKey = work_key,
    dateStarted = date_started?.let(Instant::fromEpochMilliseconds),
    dateFinished = Instant.fromEpochMilliseconds(date_finished)
)
