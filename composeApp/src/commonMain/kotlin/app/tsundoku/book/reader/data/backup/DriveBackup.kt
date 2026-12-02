package app.tsundoku.book.reader.data.backup

import app.tsundoku.book.reader.data.local.preference.AppPreference
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Backs the library up to, and restores it from, the app's folder in Google Drive. */
class DriveBackup(
    private val backups: BackupRepository,
    private val drive: GoogleDriveApis,
    private val prefs: AppPreference,
    private val clock: Clock = Clock.System
) {

    companion object {
        private val AUTO_EVERY = 24.hours
    }

    /** A backup found in Drive, read and checked, waiting for the reader to confirm the restore. */
    data class Found(val text: String, val summary: BackupSummary)

    val lastBackupAt: Instant?
        get() = prefs.lastDriveBackupMillis.takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds)

    /** Whether the daily backup should run now. */
    val isAutoBackupDue: Boolean
        get() = prefs.driveAutoBackup && (lastBackupAt?.let { clock.now() - it >= AUTO_EVERY } ?: true)

    suspend fun backUp(token: String): Instant {
        val content = backups.export()
        val existing = drive.findBackup(token)
        drive.upload(token, existing?.id, content)
        val now = clock.now()
        prefs.lastDriveBackupMillis = now.toEpochMilliseconds()
        return now
    }

    /** The backup in Drive, or null when there isn't one yet. Throws when it can't be read. */
    suspend fun find(token: String): Found? {
        val file = drive.findBackup(token) ?: return null
        val text = drive.download(token, file.id)
        return Found(text, backups.summary(text))
    }

    suspend fun restore(found: Found) = backups.restore(found.text)
}
