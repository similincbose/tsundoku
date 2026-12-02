package app.tsundoku.book.reader.server

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Asks a language model and returns its reply as JSON. A seam for tests. */
fun interface ModelClient {
    suspend fun ask(system: String, user: String, maxTokens: Int): JsonObject
}

class ModelException(message: String) : Exception(message)

/** OpenRouter's chat completions endpoint, asking for a JSON object reply. */
class OpenRouterClient(
    private val client: HttpClient,
    private val apiKey: String,
    private val model: String,
    private val json: Json
) : ModelClient {

    override suspend fun ask(system: String, user: String, maxTokens: Int): JsonObject {
        val response = client.post("https://openrouter.ai/api/v1/chat/completions") {
            bearerAuth(apiKey)
            header("X-Title", "Tsundoku")
            contentType(ContentType.Application.Json)
            timeout { requestTimeoutMillis = 60_000 }
            setBody(
                buildJsonObject {
                    put("model", model)
                    put("temperature", 0.7)
                    put("max_tokens", maxTokens)
                    put("response_format", buildJsonObject { put("type", "json_object") })
                    put("messages", buildJsonArray {
                        add(buildJsonObject { put("role", "system"); put("content", system) })
                        add(buildJsonObject { put("role", "user"); put("content", user) })
                    })
                }.toString()
            )
        }
        if (!response.status.isSuccess()) {
            throw ModelException("OpenRouter ${response.status.value}: ${response.bodyAsText().take(200)}")
        }
        val content = response.body<JsonObject>()["choices"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            ?: throw ModelException("OpenRouter sent no message")
        return parseObject(content, json)
    }
}

/** Some models wrap JSON in a code fence despite being asked not to; take what's between the outer braces. */
fun parseObject(content: String, json: Json): JsonObject {
    val start = content.indexOf('{')
    val end = content.lastIndexOf('}')
    if (start < 0 || end <= start) throw ModelException("The model's reply wasn't JSON")
    return runCatching { json.parseToJsonElement(content.substring(start, end + 1)).jsonObject }
        .getOrElse { throw ModelException("The model's reply wasn't JSON") }
}
