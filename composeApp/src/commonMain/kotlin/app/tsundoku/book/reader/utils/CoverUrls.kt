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

    /** Covers below this id are served by Open Library itself; later ones by a redirect to archive.org. */
    private const val FIRST_ARCHIVED_ID = 8_000_000L
    private val ID_COVER = Regex("${Regex.escape(OpenLibraryApis.COVERS_URL)}/b/id/(\\d{1,10})-([SML])\\.jpg")

    /**
     * Where Open Library would redirect [url] to, or null if it wouldn't. The
     * ten-digit id gives the place: 14656816 is 0014656816, in item 0014, zip 65.
     * The newest covers may not be there yet, so be ready to ask for [url] itself.
     */
    fun archiveUrl(url: String): String? {
        val (id, size) = ID_COVER.matchEntire(url)?.destructured ?: return null
        if (id.toLong() < FIRST_ARCHIVED_ID) return null
        val padded = id.padStart(10, '0')
        val item = "${size.lowercase()}_covers_${padded.take(4)}"
        return "https://archive.org/download/$item/${item}_${padded.substring(4, 6)}.zip/$padded-$size.jpg"
    }

    /**
     * The list-size cover to fetch ahead of time, or null. Covers known only by
     * ISBN are left out: they're guesses, and Open Library limits how many
     * of those it answers (100 in 5 minutes).
     */
    fun prefetchable(coverId: Long?, coverUrl: String?): String? =
        of(coverId, isbn = null, Size.MEDIUM, coverUrl)?.takeIf { it.startsWith("https://") }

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
