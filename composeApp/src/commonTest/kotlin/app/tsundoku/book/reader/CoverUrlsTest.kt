package app.tsundoku.book.reader

import app.tsundoku.book.reader.utils.CoverUrls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoverUrlsTest {

    private fun cover(id: Long, size: CoverUrls.Size) = CoverUrls.of(id, isbn = null, size)!!

    @Test
    fun an_archived_cover_is_found_where_open_library_redirects_to() {
        assertEquals(
            "https://archive.org/download/m_covers_0014/m_covers_0014_65.zip/0014656816-M.jpg",
            CoverUrls.archiveUrl(cover(14656816, CoverUrls.Size.MEDIUM))
        )
        assertEquals(
            "https://archive.org/download/l_covers_0008/l_covers_0008_00.zip/0008000001-L.jpg",
            CoverUrls.archiveUrl(cover(8000001, CoverUrls.Size.LARGE))
        )
    }

    @Test
    fun other_covers_keep_their_own_address() {
        assertNull(CoverUrls.archiveUrl(cover(7999999, CoverUrls.Size.MEDIUM)))
        assertNull(CoverUrls.archiveUrl(CoverUrls.of(null, "9780140328721", CoverUrls.Size.MEDIUM)!!))
        assertNull(CoverUrls.archiveUrl(CoverUrls.google("abc")))
    }

    @Test
    fun covers_guessed_from_an_isbn_are_not_prefetched() {
        assertNull(CoverUrls.prefetchable(coverId = null, coverUrl = null))
        assertEquals(cover(42, CoverUrls.Size.MEDIUM), CoverUrls.prefetchable(42, null))
    }
}
