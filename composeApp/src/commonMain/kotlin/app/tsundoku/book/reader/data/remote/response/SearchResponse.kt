package app.tsundoku.book.reader.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GET /search.json. Only the fields we request with `fields=` are present. */
@Serializable
data class SearchResponse(
    @SerialName("numFound") val numFound: Int = 0,
    @SerialName("start") val start: Int = 0,
    @SerialName("docs") val docs: List<SearchDoc> = emptyList()
)

@Serializable
data class SearchDoc(
    @SerialName("key") val key: String,
    @SerialName("title") val title: String? = null,
    @SerialName("author_name") val authorName: List<String>? = null,
    @SerialName("first_publish_year") val firstPublishYear: Int? = null,
    @SerialName("cover_i") val coverId: Long? = null,
    @SerialName("isbn") val isbn: List<String>? = null,
    @SerialName("cover_edition_key") val coverEditionKey: String? = null,
    @SerialName("number_of_pages_median") val numberOfPagesMedian: Int? = null,
    @SerialName("edition_count") val editionCount: Int? = null
)
