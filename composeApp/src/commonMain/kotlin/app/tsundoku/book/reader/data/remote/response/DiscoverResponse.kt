package app.tsundoku.book.reader.data.remote.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GET /trending/{daily|weekly|monthly|yearly}.json - works by recent reader activity. */
@Serializable
data class TrendingResponse(
    @SerialName("works") val works: List<SearchDoc> = emptyList()
)

/** GET /subjects/{subject}.json */
@Serializable
data class SubjectResponse(
    @SerialName("name") val name: String? = null,
    @SerialName("work_count") val workCount: Int = 0,
    @SerialName("works") val works: List<SubjectWork> = emptyList()
)

@Serializable
data class SubjectWork(
    @SerialName("key") val key: String,
    @SerialName("title") val title: String? = null,
    @SerialName("cover_id") val coverId: Long? = null,
    @SerialName("first_publish_year") val firstPublishYear: Int? = null,
    @SerialName("authors") val authors: List<SubjectAuthor>? = null
)

@Serializable
data class SubjectAuthor(
    @SerialName("name") val name: String? = null
)
