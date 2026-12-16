package app.tsundoku.book.reader.ui.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.backup.DriveBackup
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

/**
 * The daily Drive backup, run once when the app opens. It only uses access
 * granted earlier, never shows a sign-in, and fails quietly: the next launch
 * tries again, and Settings shows when the last backup was.
 */
@Composable
fun DriveAutoBackup() {
    val authorizer = rememberDriveAuthorizer()
    val driveBackup = koinInject<DriveBackup>()
    val analytics = LocalAnalytics.current
    LaunchedEffect(Unit) {
        if (!authorizer.isSupported || !driveBackup.isAutoBackupDue) return@LaunchedEffect
        val access = authorizer.authorize(interactive = false)
        if (access !is DriveAccess.Granted) {
            analytics.logDriveAccess(Events.DRIVE_BACKUP, access, Sources.DAILY)
            return@LaunchedEffect
        }
        try {
            driveBackup.backUp(access.token)
            analytics.log(Events.DRIVE_BACKUP, Params.RESULT to Results.DONE, Params.SOURCE to Sources.DAILY)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            analytics.logDriveError(Events.DRIVE_BACKUP, error, Sources.DAILY)
            // Offline or Drive unavailable: tomorrow's launch, or Back up now, will cover it
        }
    }
}
