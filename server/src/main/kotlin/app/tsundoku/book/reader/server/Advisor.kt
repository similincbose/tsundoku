package app.tsundoku.book.reader.server

import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.api.MoodRequest
import app.tsundoku.book.reader.api.MoodResponse
import app.tsundoku.book.reader.api.ReadBook
import app.tsundoku.book.reader.api.RecommendRequest
import app.tsundoku.book.reader.api.RecommendResponse
import app.tsundoku.book.reader.api.RecommendedBook
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The app's two questions, asked of the model with fixed prompts. Input is
 * trimmed to sensible sizes before it reaches the model, and answers are
 * checked before they reach the app: only real mood names, no recommended
 * books the reader already has, and no reasons citing books they never read.
 */
class Advisor(
    private val model: ModelClient,
    private val moodCache: MoodCache,
    private val modelName: String,
    private val json: Json = Json
) {

    companion object {
        /** Room for 8 suggestions (about 500 tokens) with margin; a runaway answer stops here. */
        const val RECOMMENDATION_TOKENS = 1000
        const val MOOD_TOKENS = 100
    }

    suspend fun recommend(request: RecommendRequest): RecommendResponse {
        val books = request.books.take(BookTrackerApi.MAX_HISTORY).map { book ->
            ReadBook(
                title = book.title.clip(200),
                authors = book.authors.clip(5, 100),
                status = book.status.clip(20),
                rating = book.rating,
                moods = book.moods.clip(14, 20),
                pace = book.pace?.clip(10)?.ifEmpty { null },
                tags = book.tags.clip(10, 30)
            )
        }.filter { it.title.isNotEmpty() }
        if (books.isEmpty()) return RecommendResponse()
        val exclude = request.exclude.clip(400, 200)
        val count = request.count.coerceIn(1, BookTrackerApi.MAX_RECOMMENDATIONS)

        val reply = model.ask(
            system = "You recommend books. Reply with JSON only: " +
                """{"recommendations":[{"title":"","author":"","reason":""}]}. """ +
                "The recommendations array must hold exactly $count different books. " +
                "Recommend real, published books that exist in library catalogues; never invent one. " +
                "Use the exact published title and the main author's full name. " +
                "Each reason is one sentence of at most 25 words, addressed to the reader as \"you\", " +
                "and names what in their reading it connects to. Besides the recommended book itself, a reason may only name " +
                "books that appear in readingHistory, using their exact titles; never mention any other book. " +
                "Never recommend a book from the exclude list.",
            user = json.encodeToString(RecommendPrompt(count, books, exclude)),
            maxTokens = RECOMMENDATION_TOKENS
        )

        val excluded = exclude.mapTo(HashSet()) { it.lowercase() }
        val read = books.map { it.title.lowercase() }
        val picks = (reply["recommendations"] as? JsonArray).orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            RecommendedBook(
                title = item.string("title").clip(200),
                author = item.string("author").clip(100),
                reason = item.string("reason").clip(240)
            )
        }
            .filter { it.title.isNotEmpty() && it.author.isNotEmpty() && it.title.lowercase() !in excluded }
            // A reason may name the book it recommends, and books the reader read; nothing else
            .filter { citesOnly(it.reason, read + it.title.lowercase()) }
            .distinctBy { it.title.lowercase() }
            .take(count)
        return RecommendResponse(recommendations = picks, model = modelName)
    }

    suspend fun moods(request: MoodRequest): MoodResponse {
        val title = request.title.clip(200)
        if (title.isEmpty()) return MoodResponse()
        val authors = request.authors.clip(5, 100)
        val key = moodCache.key(title, authors)
        moodCache.get(key)?.let { return it.copy(model = modelName) }

        val reply = model.ask(
            system = "You describe how books feel to read. Reply with JSON only: " +
                """{"moods":[],"pace":""}. moods: one to three of ${BookTrackerApi.MOOD_NAMES.joinToString(", ")}. """ +
                "pace: one of ${BookTrackerApi.PACE_NAMES.joinToString(", ")}. " +
                "If you don't know the book, reply with empty moods and an empty pace.",
            user = json.encodeToString(
                MoodRequest(
                    title = title,
                    authors = authors,
                    description = request.description?.clip(3000),
                    subjects = request.subjects.clip(15, 60)
                )
            ),
            maxTokens = MOOD_TOKENS
        )
        val moods = (reply["moods"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase() }
            .filter { it in BookTrackerApi.MOOD_NAMES }
            .distinct()
            .take(3)
        val pace = reply.string("pace").uppercase().takeIf { it in BookTrackerApi.PACE_NAMES }
        val answer = MoodResponse(moods = moods, pace = pace, model = modelName)
        // An empty answer means the model didn't know the book; asking again later may do better
        if (moods.isNotEmpty() || pace != null) moodCache.put(key, answer)
        return answer
    }

    @kotlinx.serialization.Serializable
    private data class RecommendPrompt(val count: Int, val readingHistory: List<ReadBook>, val exclude: List<String>)
}

/**
 * Whether every title quoted in [reason] ('Dune' or "Dune") is in [allowedTitles].
 * Models sometimes invent a link to a book the reader never touched; such a
 * suggestion is dropped rather than shown with a false reason. A quote must
 * open and close at a word boundary, so apostrophes ("you'll", "Dune's") aren't
 * taken for one.
 */
fun citesOnly(reason: String, allowedTitles: List<String>): Boolean {
    val quoted = QUOTED.findAll(reason).map { it.groupValues[1].trim().lowercase() }
    return quoted.all { cited -> allowedTitles.any { it == cited || it.startsWith(cited) || cited.startsWith(it) } }
}

private val QUOTED = Regex("""(?<![\p{L}\p{N}])['"‘“]([^"“”]{2,120}?)['"’”](?![\p{L}\p{N}])""")

private fun String.clip(max: Int): String = trim().take(max)

private fun List<String>.clip(maxItems: Int, maxLength: Int): List<String> =
    map { it.clip(maxLength) }.filter { it.isNotEmpty() }.take(maxItems)

private fun JsonObject.string(name: String): String =
    (this[name] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
