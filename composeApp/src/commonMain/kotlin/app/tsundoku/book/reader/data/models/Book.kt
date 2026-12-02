package app.tsundoku.book.reader.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * A work as Open Library describes it. Every field past the title is optional
 * because the catalogue is crowd-sourced and coverage varies book to book; the
 * UI shows only what is present.
 */
data class Book(
    /** Work id without the "/works/" prefix, e.g. "OL893414W". */
    val workKey: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val coverId: Long? = null,
    /** A Google Books cover, for books with no Open Library [coverId]. */
    val coverUrl: String? = null,
    val description: String? = null,
    val isbn: String? = null,
    val publisher: String? = null,
    val publicationYear: Int? = null,
    val pageCount: Int? = null,
    val subjects: List<String> = emptyList(),
    /** The edition the publisher, ISBN and page count were read from. */
    val editionKey: String? = null,
    val editionCount: Int? = null,
    /** Who supplied [description] and [pageCount]; Google Books only fills what Open Library lacks. */
    val descriptionSource: DataSource = DataSource.OPEN_LIBRARY,
    val pageCountSource: DataSource = DataSource.OPEN_LIBRARY
) {
    val authorLine: String get() = authors.joinToString(", ")
}

/** Where a piece of book data came from, so the page can credit it. */
enum class DataSource(val label: String) {
    OPEN_LIBRARY("Open Library"),
    GOOGLE_BOOKS("Google Books"),
    /** Typed in by the reader for a book no catalogue has. */
    MANUAL("You");

    /** Open Library is the app's usual source and the reader knows what they typed; only others are named. */
    val isCredited: Boolean get() = this == GOOGLE_BOOKS

    companion object {
        /** Stored as a name, with null meaning Open Library, the usual source. */
        fun fromStored(name: String?): DataSource = entries.firstOrNull { it.name == name } ?: OPEN_LIBRARY
    }
}

/** A row in search, trending and subject results: only what a list needs. */
@Serializable
data class BookSummary(
    val workKey: String,
    val title: String,
    val authors: List<String>,
    val coverId: Long?,
    val firstPublishYear: Int?,
    val isbn: String? = null,
    val coverUrl: String? = null
) {
    val authorLine: String get() = authors.joinToString(", ")

    fun toBook() = Book(
        workKey = workKey,
        title = title,
        authors = authors,
        coverId = coverId,
        coverUrl = coverUrl,
        isbn = isbn,
        publicationYear = firstPublishYear
    )
}

/** One page of a paged Open Library listing. */
@Serializable
data class BookPage(
    val books: List<BookSummary>,
    val totalCount: Int,
    val hasMore: Boolean,
    /**
     * Set only when Open Library couldn't be reached and this is a copy saved
     * earlier (epoch millis), so the screen can say how old it is.
     */
    @Transient val savedAtMillis: Long? = null
)
