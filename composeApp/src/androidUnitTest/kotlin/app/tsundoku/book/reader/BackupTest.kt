package app.tsundoku.book.reader

import com.russhwolf.settings.MapSettings
import app.tsundoku.book.reader.data.backup.BackupRepository
import app.tsundoku.book.reader.data.backup.DriveBackup
import app.tsundoku.book.reader.data.backup.GoogleDriveApis
import app.tsundoku.book.reader.data.local.cover.CoverStorage
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.LibraryRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BackupTest {

    private val clock = TestClock()
    private val json = FakeOpenLibrary.testJson

    private class Phone(clock: TestClock, covers: CoverStorage = MemoryCovers()) {
        val database = testDatabase()
        val prefs = AppPreference(MapSettings())
        val library = LibraryRepository(database, clock, UnconfinedTestDispatcher())
        val backups = BackupRepository(database, prefs, FakeOpenLibrary.testJson, clock, UnconfinedTestDispatcher(), covers)
    }

    @Test
    fun a_backup_restores_everything_on_another_phone() = runTest {
        val old = Phone(clock)
        old.library.add(testBook(), ReadingStatus.READING)
        old.library.updateProgress("OL893414W", 120, "Spice!")
        old.library.setMoods("OL893414W", setOf(Mood.TENSE))
        old.library.setTags("OL893414W", listOf("classics"))
        old.library.setContentWarnings("OL893414W", listOf("Violence"))
        old.library.add(testBook("OL2W", "The Hobbit"), ReadingStatus.FINISHED)
        old.library.setFormat("OL2W", BookFormat.AUDIOBOOK)
        old.prefs.setReadingGoal(2026, 30)
        old.prefs.setPageGoal(2026, 9000)

        val file = old.backups.export()

        val new = Phone(clock)
        new.library.add(testBook("OL9W", "Something else"), ReadingStatus.WANT_TO_READ)
        new.prefs.setReadingGoal(2025, 5)
        assertEquals(2, new.backups.summary(file).books)
        new.backups.restore(file)

        assertEquals(old.library.observeLibrary().first(), new.library.observeLibrary().first())
        assertEquals(old.library.observeAllProgress().first(), new.library.observeAllProgress().first())
        assertEquals(old.library.observeReads().first(), new.library.observeReads().first())
        assertEquals(mapOf(2026 to 30), new.prefs.readingGoals.value)
        assertEquals(mapOf(2026 to 9000), new.prefs.pageGoals.value)
    }

    @Test
    fun a_backup_from_before_challenges_were_removed_still_restores() = runTest {
        val old = Phone(clock)
        old.library.add(testBook(), ReadingStatus.READING)
        // Backups made while the app had challenges carry two extra lists
        val withChallenges = old.backups.export().replaceFirst(
            "{",
            "{\"challenges\":[{\"id\":1,\"name\":\"2026\",\"createdAt\":0}]," +
                "\"prompts\":[{\"id\":1,\"challengeId\":1,\"position\":0,\"text\":\"A classic\",\"workKey\":null}],"
        )
        assertTrue("challenges" in withChallenges)

        val new = Phone(clock)
        new.backups.restore(withChallenges)
        assertEquals(old.library.observeLibrary().first(), new.library.observeLibrary().first())
    }

    @Test
    fun a_file_that_is_not_a_backup_changes_nothing() = runTest {
        val phone = Phone(clock)
        phone.library.add(testBook(), ReadingStatus.READING)
        assertFailsWith<BackupRepository.UnreadableBackupException> { phone.backups.restore("""{"hello":1}""") }
        assertFailsWith<BackupRepository.UnreadableBackupException> {
            phone.backups.restore(phone.backups.export().replace("\"formatVersion\":1", "\"formatVersion\":99"))
        }
        assertEquals(1, phone.library.observeLibrary().first().size)
    }

    @Test
    fun drive_creates_the_file_once_then_overwrites_it() = runTest {
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        val openings = mutableListOf<String>()
        var stored: String? = null
        val client = HttpClient(MockEngine { request ->
            requests += request.method to request.url.encodedPath
            val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            when {
                request.method == HttpMethod.Get && request.url.parameters["alt"] == "media" -> respond(stored!!, headers = json)
                request.method == HttpMethod.Get ->
                    respond(if (stored == null) """{"files":[]}""" else """{"files":[{"id":"f1"}]}""", headers = json)
                // Opening a resumable upload answers with where to send the file
                request.url.parameters["uploadType"] == "resumable" -> {
                    openings += request.body.toByteArray().decodeToString()
                    respond("", headers = headersOf(HttpHeaders.Location, "https://upload.example/session"))
                }
                else -> {
                    stored = request.body.toByteArray().decodeToString()
                    respond("""{"id":"f1"}""", headers = json)
                }
            }
        }) { install(ContentNegotiation) { json(json) } }

        val phone = Phone(clock)
        phone.library.add(testBook(), ReadingStatus.READING)
        val drive = DriveBackup(phone.backups, GoogleDriveApis(client, json), phone.prefs, clock)

        drive.backUp("token")
        assertTrue(openings.single().contains("appDataFolder"), "the first upload places the file in the app folder")
        assertEquals(HttpMethod.Put, requests.last().first)
        drive.backUp("token")
        // The second opens an upload over the existing file, then sends it
        assertEquals(HttpMethod.Patch, requests[requests.size - 2].first)
        assertEquals(clock.current, drive.lastBackupAt)

        // What was sent is the JSON alone, which reads back as a backup
        assertEquals(1, drive.find("token")!!.summary.books)
    }

    /** Photos kept in memory, standing in for each phone's app storage. */
    private class MemoryCovers : CoverStorage {
        val files = mutableMapOf<String, ByteArray>()
        override fun save(workKey: String, jpeg: ByteArray, nowMillis: Long) = "localcover:$workKey.jpg".also { files[it] = jpeg }
        override fun delete(coverUrl: String) { files.remove(coverUrl) }
        override fun read(coverUrl: String) = files[coverUrl]
        override fun restore(coverUrl: String, jpeg: ByteArray) { files[coverUrl] = jpeg }
    }

    @Test
    fun cover_photos_travel_with_the_backup() = runTest {
        val oldCovers = MemoryCovers()
        val old = Phone(clock, oldCovers)
        val photo = byteArrayOf(-1, -40, -1, 0, 1, 2, 3)
        val cover = oldCovers.save("MB_A", photo, 0)
        old.library.add(testBook("MB_A", "Ente Katha").copy(coverId = null, coverUrl = cover), ReadingStatus.READING)
        // A photo whose file is gone is left out rather than failing the backup
        old.library.add(testBook("MB_B", "Lost").copy(coverId = null, coverUrl = "localcover:MB_B.jpg"), ReadingStatus.READING)

        val file = old.backups.export()

        val newCovers = MemoryCovers()
        val new = Phone(clock, newCovers)
        val stale = newCovers.save("MB_OLD", byteArrayOf(9), 0)
        new.library.add(testBook("MB_OLD", "Old").copy(coverId = null, coverUrl = stale), ReadingStatus.READING)
        new.backups.restore(file)

        assertTrue(photo.contentEquals(newCovers.files[cover]))
        assertEquals(cover, new.library.getEntry("MB_A")!!.book.coverUrl)
        // The replaced library's own photo is cleared away
        assertEquals(setOf(cover), newCovers.files.keys)
    }
}
