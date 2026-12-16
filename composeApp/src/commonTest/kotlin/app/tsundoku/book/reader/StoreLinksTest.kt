package app.tsundoku.book.reader

import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.EbookOffer
import app.tsundoku.book.reader.data.models.StoreLinks
import app.tsundoku.book.reader.data.repo.BookRepository
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreLinksTest {

    private val volumes = "/books/v1/volumes"
    private val server = FakeOpenLibrary()
    private val repository = BookRepository(server.apis, googleBooks = server.googleBooks)
    private val dune = Book(workKey = "OL893414W", title = "Dune", authors = listOf("Frank Herbert"), isbn = "9780441172719")

    private fun volume(id: String, title: String, author: String, sale: String, language: String = "en") =
        """{"id":"$id","volumeInfo":{"title":"$title","authors":["$author"],"language":"$language"},"saleInfo":{"country":"IN",$sale}}"""

    private val forSale = """"saleability":"FOR_SALE","retailPrice":{"amount":384.26,"currencyCode":"INR"}"""

    @Test
    fun shops_follow_the_country() {
        fun stores(country: String?) = StoreLinks.of(dune, country, ebook = null).map { it.store }
        assertEquals(listOf("Google Play", "Amazon.in", "Flipkart"), stores("IN"))
        assertEquals(listOf("Google Play", "Amazon.co.uk", "Bookshop.org"), stores("gb"))
        assertEquals(listOf("Google Play", "Amazon.com"), stores("LK"))
        assertEquals(listOf("Google Play", "Amazon.com"), stores(null))
    }

    @Test
    fun searches_are_url_safe_and_use_the_isbn_only_without_an_author() {
        val book = dune.copy(title = "Q&A #1", authors = listOf("Vikas Swarup"))
        val amazon = StoreLinks.of(book, "IN", null)[1].url
        assertEquals("https://www.amazon.in/s?k=Q%26A%20%231%20Vikas%20Swarup&i=stripbooks", amazon)
        assertTrue("k=9780441172719&" in StoreLinks.of(dune.copy(authors = emptyList()), "IN", null)[1].url)
    }

    @Test
    fun prices_read_naturally() {
        assertEquals("₹353.56", EbookOffer.Price(353.56, "INR").label)
        assertEquals("$14", EbookOffer.Price(14.0, "USD").label)
        assertEquals("€9.05", EbookOffer.Price(9.05, "EUR").label)
        assertEquals("CHF 12.50", EbookOffer.Price(12.5, "CHF").label)
    }

    @Test
    fun only_the_same_title_by_the_same_author_is_offered() = runTest {
        server.on(volumes, """{"items":[
            ${volume("a", "Children of Dune", "Frank Herbert", forSale)},
            ${volume("b", "Dune", "Someone Else", forSale)},
            ${volume("c", "Dune", "Frank Herbert", """"saleability":"NOT_FOR_SALE"""")},
            ${volume("d", "Dune", "Frank Herbert", forSale, language = "fr")},
            ${volume("e", "DUNE", "F. Herbert", forSale)}]}""")

        val info = assertNotNull(repository.getStoreInfo(dune, preferredLanguage = "en"))
        assertEquals("IN", info.country)
        val play = StoreLinks.of(dune, info.country, info.ebook).first()
        assertEquals("https://play.google.com/store/books/details?id=e", play.url)
        assertEquals("Ebook  ·  ₹384.26", play.detail)
    }

    @Test
    fun malayalam_titles_differing_in_a_vowel_sign_are_different_books() = runTest {
        server.on(volumes, """{"items":[${volume("a", "ആട", "Benyamin", forSale)}]}""")
        assertNull(assertNotNull(repository.getStoreInfo(dune.copy(title = "ആടു", authors = listOf("Benyamin")))).ebook)
    }

    @Test
    fun a_failed_lookup_is_not_remembered() = runTest {
        server.on(volumes, "{}", HttpStatusCode.InternalServerError)
        assertNull(repository.getStoreInfo(dune))
        server.on(volumes, """{"items":[${volume("a", "Dune", "Frank Herbert", """"saleability":"FREE"""")}]}""")
        assertEquals(EbookOffer("a", price = null), repository.getStoreInfo(dune)?.ebook)
    }
}
