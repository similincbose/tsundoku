package app.tsundoku.book.reader.data.models

import io.ktor.http.encodeURLParameter

/** An ebook Google Play sells; [price] is null when it's free. */
data class EbookOffer(val volumeId: String, val price: Price?) {

    data class Price(val amount: Double, val currencyCode: String) {
        /** "₹353.56", "$14", or "CHF 12.50" for a currency with no symbol everyone knows. */
        val label: String
            get() {
                val cents = kotlin.math.round(amount * 100).toLong()
                val fraction = (cents % 100).toInt()
                val number = "${cents / 100}" + if (fraction == 0) "" else ".${fraction.toString().padStart(2, '0')}"
                return SYMBOLS[currencyCode]?.let { it + number } ?: "$currencyCode $number"
            }
    }

    private companion object {
        val SYMBOLS = mapOf("INR" to "₹", "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥")
    }
}

/** What Google Books knows about buying a book: where the reader is, and the ebook if it's sold there. */
data class StoreInfo(val country: String? = null, val ebook: EbookOffer? = null)

/** One shop on the book page. [detail] says what's behind the link: a known ebook price, or a search. */
data class StoreLink(val store: String, val url: String, val detail: String, val isEbook: Boolean = false)

/**
 * Where to buy a book. Only Google Play says whether it sells one, so its link
 * goes straight to the ebook when it does; the other shops have no open API
 * and get a search for the title and author instead. Searching by ISBN would
 * miss often, since Open Library's ISBN may be a long out-of-print printing.
 */
object StoreLinks {

    private const val SEARCH = "Search"

    private val AMAZON_DOMAINS = mapOf(
        "IN" to "in", "GB" to "co.uk", "IE" to "ie", "CA" to "ca", "AU" to "com.au", "NZ" to "com.au", "DE" to "de", "AT" to "de",
        "CH" to "de", "FR" to "fr", "IT" to "it", "ES" to "es", "NL" to "nl", "BE" to "com.be", "SE" to "se",
        "PL" to "pl", "TR" to "com.tr", "JP" to "co.jp", "SG" to "sg", "AE" to "ae", "SA" to "sa", "EG" to "eg",
        "ZA" to "co.za", "BR" to "com.br", "MX" to "com.mx"
    )

    /** [country] is a two-letter code; anywhere without its own Amazon gets amazon.com. */
    fun of(book: Book, country: String?, ebook: EbookOffer?): List<StoreLink> {
        val author = book.authors.firstOrNull()
        // A title alone is vague, so with no author an ISBN is the better search
        val terms = if (author == null && book.isbn != null) book.isbn else listOfNotNull(book.title, author).joinToString(" ")
        val query = terms.encodeURLParameter()
        val region = country?.uppercase()
        val amazon = "Amazon.${AMAZON_DOMAINS[region] ?: "com"}"

        return listOfNotNull(
            if (ebook != null) {
                StoreLink(
                    store = "Google Play",
                    url = "https://play.google.com/store/books/details?id=${ebook.volumeId.encodeURLParameter()}",
                    detail = "Ebook  ·  ${ebook.price?.label ?: "Free"}",
                    isEbook = true
                )
            } else {
                StoreLink("Google Play", "https://play.google.com/store/search?q=$query&c=books", SEARCH)
            },
            StoreLink(amazon, "https://www.${amazon.lowercase()}/s?k=$query&i=stripbooks", SEARCH),
            when (region) {
                "IN" -> StoreLink("Flipkart", "https://www.flipkart.com/search?q=$query", SEARCH)
                "US" -> StoreLink("Bookshop.org", "https://bookshop.org/search?keywords=$query", SEARCH)
                "GB" -> StoreLink("Bookshop.org", "https://uk.bookshop.org/search?keywords=$query", SEARCH)
                else -> null
            }
        )
    }
}
