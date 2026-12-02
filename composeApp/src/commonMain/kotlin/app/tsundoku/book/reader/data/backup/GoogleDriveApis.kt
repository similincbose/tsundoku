package app.tsundoku.book.reader.data.backup

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Google Drive's REST API, limited to the app's own hidden folder
 * (appDataFolder): the drive.appdata scope can't see or touch anything else in
 * the reader's Drive, and the file doesn't clutter their Drive's file list.
 */
class GoogleDriveApis(private val client: HttpClient, private val json: Json) {

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val FILE_NAME = "tsundoku-backup.json"
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    }

    class DriveException(val status: Int, message: String) : Exception(message)

    @Serializable
    data class DriveFile(val id: String, val name: String? = null, val modifiedTime: String? = null, val size: String? = null)

    @Serializable
    private data class FileList(val files: List<DriveFile> = emptyList())

    /** The backup in the app folder, newest first if there were ever two. */
    suspend fun findBackup(token: String): DriveFile? {
        val response = client.get(FILES_URL) {
            bearerAuth(token)
            parameter("spaces", "appDataFolder")
            parameter("q", "name = '$FILE_NAME' and trashed = false")
            parameter("orderBy", "modifiedTime desc")
            parameter("fields", "files(id,name,modifiedTime,size)")
            parameter("pageSize", 5)
        }
        return response.checked().body<FileList>().files.firstOrNull()
    }

    /**
     * Writes [content] over the existing backup, or creates the first one.
     * Resumable upload, because simple and multipart uploads stop at 5 MB and
     * cover photos can take a backup past that. One request opens the upload
     * (with the metadata that places a new file in the app folder), a second
     * sends the file.
     */
    suspend fun upload(token: String, existingId: String?, content: String): DriveFile {
        val start = if (existingId != null) {
            client.patch("$UPLOAD_URL/$existingId") {
                bearerAuth(token)
                parameter("uploadType", "resumable")
                parameter("fields", "id,name,modifiedTime,size")
                header("X-Upload-Content-Type", "application/json")
                setBody(TextContent("{}", ContentType.Application.Json))
            }
        } else {
            client.post(UPLOAD_URL) {
                bearerAuth(token)
                parameter("uploadType", "resumable")
                parameter("fields", "id,name,modifiedTime,size")
                header("X-Upload-Content-Type", "application/json")
                setBody(
                    TextContent(
                        """{"name":"$FILE_NAME","parents":["appDataFolder"],"mimeType":"application/json"}""",
                        ContentType.Application.Json
                    )
                )
            }
        }
        val session = start.checked().headers[HttpHeaders.Location]
            ?: throw DriveException(start.status.value, "Drive didn't open an upload")
        return client.put(session) {
            setBody(TextContent(content, ContentType.Application.Json))
        }.checked().body()
    }

    suspend fun download(token: String, id: String): String =
        client.get("$FILES_URL/$id") {
            bearerAuth(token)
            parameter("alt", "media")
        }.checked().bodyAsText()

    private suspend fun HttpResponse.checked(): HttpResponse {
        if (!status.isSuccess()) throw DriveException(status.value, bodyAsText().take(300))
        return this
    }
}
