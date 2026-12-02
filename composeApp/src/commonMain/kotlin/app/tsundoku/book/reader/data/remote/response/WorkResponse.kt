package app.tsundoku.book.reader.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * GET /works/{id}.json.
 *
 * Merged works answer with type "/type/redirect" and the surviving work in
 * [location]. [description] is either a plain string or {"type", "value"}
 * depending on how it was entered, so it stays a raw element until mapping.
 */
@Serializable
data class WorkResponse(
    @SerialName("key") val key: String,
    @SerialName("title") val title: String? = null,
    @SerialName("type") val type: KeyRef? = null,
    @SerialName("location") val location: String? = null,
    @SerialName("description") val description: JsonElement? = null,
    @SerialName("covers") val covers: List<Long>? = null,
    @SerialName("subjects") val subjects: List<String>? = null
) {
    val isRedirect: Boolean get() = type?.key == "/type/redirect"
}

/** GET /books/{id}.json - one physical edition of a work. Also each entry of /works/{id}/editions.json. */
@Serializable
data class EditionResponse(
    @SerialName("key") val key: String,
    @SerialName("title") val title: String? = null,
    @SerialName("publishers") val publishers: List<String>? = null,
    @SerialName("publish_date") val publishDate: String? = null,
    @SerialName("number_of_pages") val numberOfPages: Int? = null,
    @SerialName("isbn_13") val isbn13: List<String>? = null,
    @SerialName("isbn_10") val isbn10: List<String>? = null,
    @SerialName("covers") val covers: List<Long>? = null,
    @SerialName("languages") val languages: List<KeyRef>? = null,
    @SerialName("physical_format") val physicalFormat: String? = null,
    /** Free text, e.g. "Dune (1)" or "Harry Potter, 1"; see SeriesLabel. */
    @SerialName("series") val series: List<String>? = null
)

/** GET /works/{id}/editions.json - one page of a work's editions, in no particular order. */
@Serializable
data class EditionsResponse(
    @SerialName("size") val size: Int = 0,
    @SerialName("entries") val entries: List<EditionResponse> = emptyList()
)

@Serializable
data class KeyRef(@SerialName("key") val key: String)
