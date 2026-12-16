package app.tsundoku.book.reader.data.remote.apis

import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.ktor.getApiResponse
import app.tsundoku.book.reader.data.remote.response.GoogleVolume
import app.tsundoku.book.reader.data.remote.response.GoogleVolumesResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.url

/**
 * Google Books, the second source behind Open Library: it names ISBNs Open
 * Library doesn't list, fills missing page counts and descriptions, and finds
 * books Open Library lacks altogether (regional-language books especially).
 * Needs an API key; with none, [isEnabled] is false.
 */
class GoogleBooksApis(private val client: HttpClient, private val apiKey: String) {

    companion object {
        const val BASE_URL = "https://www.googleapis.com/books/v1"
    }

    val isEnabled: Boolean get() = apiKey.isNotBlank()

    /** The first volume matching [query] (e.g. "isbn:978..."), trimmed to [fields] (Google's partial-response syntax). */
    suspend fun search(query: String, fields: String): ApiResponse<GoogleVolumesResponse> = client.getApiResponse {
        url("$BASE_URL/volumes")
        parameter("q", query)
        parameter("maxResults", 1)
        parameter("fields", fields)
        parameter("key", apiKey)
    }

    /** Up to [maxResults] books matching [query], for listing alongside Open Library's results. */
    suspend fun searchBooks(query: String, maxResults: Int): ApiResponse<GoogleVolumesResponse> = client.getApiResponse {
        url("$BASE_URL/volumes")
        parameter("q", query)
        parameter("maxResults", maxResults)
        parameter("printType", "books")
        parameter("fields", "items(id,volumeInfo(title,authors,publishedDate,industryIdentifiers,imageLinks/thumbnail))")
        parameter("key", apiKey)
    }

    /**
     * Volumes matching [query] with their ebook price. No country is sent, so
     * Google prices them for wherever the request comes from. Not narrowed with
     * filter=paid-ebooks: that drops real matches and returns unrelated books.
     */
    suspend fun searchForSale(query: String): ApiResponse<GoogleVolumesResponse> = client.getApiResponse {
        url("$BASE_URL/volumes")
        parameter("q", query)
        parameter("maxResults", 20)
        parameter("printType", "books")
        parameter("fields", "items(id,volumeInfo(title,authors,language),saleInfo(country,saleability,retailPrice(amount,currencyCode)))")
        parameter("key", apiKey)
    }

    /** One volume in full: the only place Google reliably gives its page count. */
    suspend fun getVolume(
        id: String,
        fields: String = "id,volumeInfo(pageCount,printedPageCount,description)"
    ): ApiResponse<GoogleVolume> = client.getApiResponse {
        url("$BASE_URL/volumes/$id")
        parameter("fields", fields)
        parameter("key", apiKey)
    }
}
