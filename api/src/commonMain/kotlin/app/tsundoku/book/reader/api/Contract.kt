package app.tsundoku.book.reader.api

import kotlinx.serialization.Serializable

/** Paths and limits the app and the server share. */
object BookTrackerApi {
    const val HEALTH = "/health"
    const val RECOMMENDATIONS = "/v1/recommendations"
    const val MOODS = "/v1/moods"

    /** Each suggestion costs about 60 output tokens and half a second; 8 keeps an answer near 3 seconds. */
    const val MAX_RECOMMENDATIONS = 8
    const val MAX_HISTORY = 60

    /** Mood and pace names as the app stores them; the server only returns these. */
    val MOOD_NAMES = listOf(
        "ADVENTUROUS", "CHALLENGING", "DARK", "EMOTIONAL", "FUNNY", "HOPEFUL", "INFORMATIVE",
        "INSPIRING", "LIGHTHEARTED", "MYSTERIOUS", "REFLECTIVE", "RELAXING", "SAD", "TENSE"
    )
    val PACE_NAMES = listOf("SLOW", "MEDIUM", "FAST")
}

/** One book from the reader's history, as the server sees it: no ids, no dates, no notes. */
@Serializable
data class ReadBook(
    val title: String,
    val authors: List<String>,
    val status: String,
    val rating: Double? = null,
    val moods: List<String> = emptyList(),
    val pace: String? = null,
    val tags: List<String> = emptyList()
)

@Serializable
data class RecommendRequest(val books: List<ReadBook>, val exclude: List<String>, val count: Int)

@Serializable
data class RecommendedBook(val title: String, val author: String, val reason: String)

@Serializable
data class RecommendResponse(val recommendations: List<RecommendedBook> = emptyList(), val model: String? = null)

@Serializable
data class MoodRequest(
    val title: String,
    val authors: List<String>,
    val description: String? = null,
    val subjects: List<String> = emptyList()
)

/** [cached] is true when the answer came from the server's cache rather than the model. */
@Serializable
data class MoodResponse(
    val moods: List<String> = emptyList(),
    val pace: String? = null,
    val model: String? = null,
    val cached: Boolean = false
)

@Serializable
data class ErrorResponse(val error: String)
