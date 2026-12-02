package app.tsundoku.book.reader.utils

import app.tsundoku.book.reader.data.local.cover.isLocalCover
import app.tsundoku.book.reader.data.local.cover.localCoverFileUrl
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis

/**
 * Open Library cover URLs (https://openlibrary.org/dev/docs/api/covers), and
 * Google Books ones for books Open Library doesn't have.
 *
 * Lists ask for M (~180px wide), which is already sharper than a list
 * thumbnail needs; only the details hero asks for L.
 */
object CoverUrls {

    /** [googleWidth]: the width in pixels asked of Google, which scales its covers to order. */
    enum class Size(val suffix: String, val googleWidth: Int) { SMALL("S", 200), MEDIUM("M", 400), LARGE("L", 800) }

    private const val GOOGLE_COVER_PREFIX = "https://books.google.com/books/content?id="

    /**
     * The stored form of a Google Books cover. Only made for volumes Google
     * says have a cover: for the rest it serves an "image not available"
     * picture rather than an error, which would hide the app's own fallback.
     */
    fun google(volumeId: String): String = "$GOOGLE_COVER_PREFIX$volumeId&printsec=frontcover&img=1&zoom=1"

    /**
     * Prefers the cover id. Falls back to the ISBN with `default=false`, which
     * makes the covers service answer 404 instead of a blank placeholder image,
     * so the app's own fallback shows rather than an empty rectangle.
     */
    fun of(coverId: Long?, isbn: String?, size: Size, coverUrl: String? = null): String? = when {
        // A photo the reader chose beats any catalogue's
        coverUrl != null && coverUrl.isLocalCover() -> coverUrl.localCoverFileUrl()
        coverId != null && coverId > 0 -> "${OpenLibraryApis.COVERS_URL}/b/id/$coverId-${size.suffix}.jpg"
        // Google's is a real cover; an ISBN cover is only a guess, so Google's wins
        coverUrl != null && coverUrl.startsWith(GOOGLE_COVER_PREFIX) -> "$coverUrl&fife=w${size.googleWidth}"
        coverUrl != null -> coverUrl
        !isbn.isNullOrBlank() -> "${OpenLibraryApis.COVERS_URL}/b/isbn/$isbn-${size.suffix}.jpg?default=false"
        else -> null
    }
}
