package app.tsundoku.book.reader.data.remote.apis

import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.ktor.getApiResponse
import app.tsundoku.book.reader.data.remote.response.EditionResponse
import app.tsundoku.book.reader.data.remote.response.EditionsResponse
import app.tsundoku.book.reader.data.remote.response.SearchResponse
import app.tsundoku.book.reader.data.remote.response.SubjectResponse
import app.tsundoku.book.reader.data.remote.response.TrendingResponse
import app.tsundoku.book.reader.data.remote.response.WorkResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.url

/**
 * Open Library's public read API (https://openlibrary.org/developers/api).
 *
 * No key is needed. Open Library asks clients to identify themselves with a
 * User-Agent and to keep request volume modest, so callers cache and page
 * rather than re-fetch.
 */
class OpenLibraryApis(private val client: HttpClient) {

    companion object {
        const val BASE_URL = "https://openlibrary.org"
        const val COVERS_URL = "https://covers.openlibrary.org"
        const val USER_AGENT = "Tsundoku/1.0 (Kotlin Multiplatform)"

        /** Asking for only these keeps a search response small - full docs carry every ISBN ever printed. */
        private const val SEARCH_FIELDS =
            "key,title,author_name,first_publish_year,cover_i,isbn,cover_edition_key,number_of_pages_median,edition_count"
    }

    /** Which search.json parameter the query goes into. */
    enum class SearchField(val parameter: String) {
        ALL("q"),
        TITLE("title"),
        AUTHOR("author"),
        ISBN("isbn")
    }

    suspend fun search(
        query: String,
        field: SearchField,
        page: Int,
        limit: Int
    ): ApiResponse<SearchResponse> = client.getApiResponse {
        url("$BASE_URL/search.json")
        parameter(field.parameter, query)
        parameter("page", page)
        parameter("limit", limit)
        parameter("fields", SEARCH_FIELDS)
    }

    /** search.json filtered to one work: the cheapest way to get author names and a representative edition. */
    suspend fun searchByWorkKey(workKey: String): ApiResponse<SearchResponse> = client.getApiResponse {
        url("$BASE_URL/search.json")
        parameter("q", "key:/works/$workKey")
        parameter("limit", 1)
        parameter("fields", SEARCH_FIELDS)
    }

    suspend fun getWork(workKey: String): ApiResponse<WorkResponse> = client.getApiResponse {
        url("$BASE_URL/works/$workKey.json")
    }

    suspend fun getEdition(editionKey: String): ApiResponse<EditionResponse> = client.getApiResponse {
        url("$BASE_URL/books/$editionKey.json")
    }

    suspend fun getEditions(workKey: String, offset: Int, limit: Int): ApiResponse<EditionsResponse> =
        client.getApiResponse {
            url("$BASE_URL/works/$workKey/editions.json")
            parameter("offset", offset)
            parameter("limit", limit)
        }

    suspend fun getTrending(period: String, limit: Int): ApiResponse<TrendingResponse> =
        client.getApiResponse {
            url("$BASE_URL/trending/$period.json")
            parameter("limit", limit)
        }

    suspend fun getSubject(subject: String, offset: Int, limit: Int): ApiResponse<SubjectResponse> =
        client.getApiResponse {
            url("$BASE_URL/subjects/$subject.json")
            parameter("offset", offset)
            parameter("limit", limit)
        }
}
