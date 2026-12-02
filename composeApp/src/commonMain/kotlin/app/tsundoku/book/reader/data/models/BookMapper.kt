package app.tsundoku.book.reader.data.models

import app.tsundoku.book.reader.data.remote.response.EditionResponse
import app.tsundoku.book.reader.data.remote.response.GoogleVolume
import app.tsundoku.book.reader.utils.CoverUrls
import app.tsundoku.book.reader.utils.htmlToPlainText
import app.tsundoku.book.reader.data.remote.response.SearchDoc
import app.tsundoku.book.reader.data.remote.response.SubjectWork
import app.tsundoku.book.reader.data.remote.response.WorkResponse
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_SUBJECTS = 12

/**
 * Books Open Library doesn't have are keyed by their Google Books volume id
 * behind this prefix, so they share every screen and the library with Open
 * Library works. Volume ids are letters, digits, '-' and '_', safe in a route.
 */
const val GOOGLE_KEY_PREFIX = "GB_"

val String.isGoogleBooksKey: Boolean get() = startsWith(GOOGLE_KEY_PREFIX)

/** Books the reader typed in themselves, which exist only in their library. */
const val MANUAL_KEY_PREFIX = "MB_"

val String.isManualKey: Boolean get() = startsWith(MANUAL_KEY_PREFIX)

/** Only Open Library works have editions, series and a page to fetch them from. */
val String.isOpenLibraryKey: Boolean get() = !isGoogleBooksKey && !isManualKey

/** A fresh key for a book typed in by hand. Unambiguous letters, so it reads fine if it ever shows. */
fun newManualKey(): String =
    MANUAL_KEY_PREFIX + (1..12).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")

/** "GB_AfgCMwEACAAJ" -> "AfgCMwEACAAJ". */
fun String.toGoogleVolumeId(): String = removePrefix(GOOGLE_KEY_PREFIX)

/** "/works/OL893414W" -> "OL893414W". Already-bare keys pass through. */
fun String.toBareKey(): String = substringAfterLast('/')

fun SearchDoc.toSummary(): BookSummary? {
    val title = title?.takeIf { it.isNotBlank() } ?: return null
    return BookSummary(
        workKey = key.toBareKey(),
        title = title,
        authors = authorName.orEmpty().distinct(),
        coverId = coverId?.takeIf { it > 0 },
        firstPublishYear = firstPublishYear,
        isbn = isbn?.firstOrNull()
    )
}

fun SubjectWork.toSummary(): BookSummary? {
    val title = title?.takeIf { it.isNotBlank() } ?: return null
    return BookSummary(
        workKey = key.toBareKey(),
        title = title,
        authors = authors.orEmpty().mapNotNull { it.name }.distinct(),
        coverId = coverId?.takeIf { it > 0 },
        firstPublishYear = firstPublishYear
    )
}

/**
 * Builds the details view from the three sources Open Library splits it across:
 * the work (description, subjects, covers), the search index entry (author
 * names, first year, typical length) and the edition shown on the cover
 * (publisher, ISBN, exact page count). Any of the last two may be missing.
 */
fun WorkResponse.toBook(doc: SearchDoc?, edition: EditionResponse?): Book = Book(
    workKey = key.toBareKey(),
    title = title?.takeIf { it.isNotBlank() } ?: doc?.title.orEmpty(),
    authors = doc?.authorName.orEmpty().distinct(),
    coverId = covers?.firstOrNull { it > 0 } ?: doc?.coverId?.takeIf { it > 0 },
    description = descriptionText(),
    isbn = edition?.isbn13?.firstOrNull() ?: edition?.isbn10?.firstOrNull() ?: doc?.isbn?.firstOrNull(),
    publisher = edition?.publishers?.firstOrNull(),
    publicationYear = doc?.firstPublishYear ?: edition?.publishDate?.let(::yearFrom),
    pageCount = edition?.numberOfPages?.takeIf { it > 0 } ?: doc?.numberOfPagesMedian?.takeIf { it > 0 },
    subjects = subjects.orEmpty().distinct().take(MAX_SUBJECTS),
    editionKey = edition?.key?.toBareKey() ?: doc?.coverEditionKey,
    editionCount = doc?.editionCount
)

private fun WorkResponse.descriptionText(): String? {
    val text = when (val element = description) {
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> element["value"]?.jsonPrimitive?.contentOrNull
        else -> null
    }
    return text?.cleanDescription()?.takeIf { it.isNotBlank() }
}

/**
 * Descriptions are often pasted with a "----------" footer of source links and
 * markdown link syntax. Keep the prose, drop the rest.
 */
internal fun String.cleanDescription(): String = this
    .substringBefore("\n----------")
    .substringBefore("\r\n----------")
    .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
    .replace("\r\n", "\n")
    .trim()

/** Publish dates are free text ("Jul 22, 2006", "1987", "c1965"); the year is the only reliable part. */
internal fun yearFrom(text: String): Int? =
    Regex("""(?<!\d)(1\d{3}|20\d{2})(?!\d)""").find(text)?.value?.toIntOrNull()

fun EditionResponse.toEdition(): Edition = Edition(
    key = key.toBareKey(),
    title = title?.takeIf { it.isNotBlank() },
    publisher = publishers?.firstOrNull()?.takeIf { it.isNotBlank() },
    publicationYear = publishDate?.let(::yearFrom),
    pageCount = numberOfPages?.takeIf { it > 0 },
    isbn = isbn13?.firstOrNull() ?: isbn10?.firstOrNull(),
    coverId = covers?.firstOrNull { it > 0 },
    languageCode = languages?.firstOrNull()?.key?.substringAfterLast('/'),
    format = physicalFormat?.trim()?.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() },
    series = series.orEmpty().filter { it.isNotBlank() }
)

private fun GoogleVolume.isbn(): String? {
    val ids = volumeInfo?.industryIdentifiers.orEmpty()
    return (ids.firstOrNull { it.type == "ISBN_13" } ?: ids.firstOrNull { it.type == "ISBN_10" })
        ?.identifier?.trim()?.takeIf { it.isNotEmpty() }
}

fun GoogleVolume.toSummary(): BookSummary? {
    val volumeId = id?.takeIf { it.isNotBlank() } ?: return null
    val info = volumeInfo ?: return null
    val title = info.title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return BookSummary(
        workKey = GOOGLE_KEY_PREFIX + volumeId,
        title = title,
        authors = info.authors.orEmpty().filter { it.isNotBlank() }.distinct(),
        coverId = null,
        firstPublishYear = info.publishedDate?.let(::yearFrom),
        isbn = isbn(),
        coverUrl = info.imageLinks?.thumbnail?.let { CoverUrls.google(volumeId) }
    )
}

/** A Google Books volume as a book; everything on it came from Google, so it's credited that way. */
fun GoogleVolume.toBook(): Book? {
    val summary = toSummary() ?: return null
    val info = volumeInfo ?: return null
    return summary.toBook().copy(
        description = info.description?.htmlToPlainText()?.takeIf { it.isNotBlank() },
        publisher = info.publisher?.trim()?.takeIf { it.isNotEmpty() },
        pageCount = (info.printedPageCount ?: info.pageCount)?.takeIf { it > 0 },
        subjects = info.categories.orEmpty().filter { it.isNotBlank() }.distinct().take(MAX_SUBJECTS),
        descriptionSource = DataSource.GOOGLE_BOOKS,
        pageCountSource = DataSource.GOOGLE_BOOKS
    )
}
