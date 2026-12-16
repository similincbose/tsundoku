package app.tsundoku.book.reader.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GET googleapis.com/books/v1/volumes, trimmed by `fields` to what each call needs. */
@Serializable
data class GoogleVolumesResponse(
    @SerialName("items") val items: List<GoogleVolume>? = null
)

/** One volume, from a search listing or GET /volumes/{id}. Listings often report 0 pages; the single volume doesn't. */
@Serializable
data class GoogleVolume(
    @SerialName("id") val id: String? = null,
    @SerialName("volumeInfo") val volumeInfo: GoogleVolumeInfo? = null,
    @SerialName("saleInfo") val saleInfo: GoogleSaleInfo? = null
)

/** Whether Google Play sells the volume as an ebook in [country], which Google works out from the request. */
@Serializable
data class GoogleSaleInfo(
    @SerialName("country") val country: String? = null,
    /** "FOR_SALE", "FREE", "NOT_FOR_SALE" or "FOR_PREORDER". */
    @SerialName("saleability") val saleability: String? = null,
    @SerialName("retailPrice") val retailPrice: GooglePrice? = null
)

@Serializable
data class GooglePrice(
    @SerialName("amount") val amount: Double? = null,
    @SerialName("currencyCode") val currencyCode: String? = null
)

@Serializable
data class GoogleVolumeInfo(
    @SerialName("title") val title: String? = null,
    @SerialName("authors") val authors: List<String>? = null,
    @SerialName("pageCount") val pageCount: Int? = null,
    @SerialName("printedPageCount") val printedPageCount: Int? = null,
    /** May contain simple HTML (<p>, <b>, <br>). */
    @SerialName("description") val description: String? = null,
    @SerialName("publisher") val publisher: String? = null,
    /** Free text: "2009", "2009-05" or "2009-05-12". */
    @SerialName("publishedDate") val publishedDate: String? = null,
    /** Two letters, e.g. "en". */
    @SerialName("language") val language: String? = null,
    @SerialName("categories") val categories: List<String>? = null,
    @SerialName("industryIdentifiers") val industryIdentifiers: List<GoogleIdentifier>? = null,
    /** Present only when Google has a real cover; without it Google serves an "image not available" picture. */
    @SerialName("imageLinks") val imageLinks: GoogleImageLinks? = null
)

@Serializable
data class GoogleImageLinks(
    @SerialName("thumbnail") val thumbnail: String? = null
)

/** type is "ISBN_13", "ISBN_10" or "OTHER". */
@Serializable
data class GoogleIdentifier(
    @SerialName("type") val type: String? = null,
    @SerialName("identifier") val identifier: String? = null
)
