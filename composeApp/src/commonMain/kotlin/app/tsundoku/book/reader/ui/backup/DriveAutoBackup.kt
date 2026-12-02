package app.tsundoku.book.reader.ui.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    LaunchedEffect(Unit) {
        if (!authorizer.isSupported || !driveBackup.isAutoBackupDue) return@LaunchedEffect
        val access = authorizer.authorize(interactive = false) as? DriveAccess.Granted ?: return@LaunchedEffect
        try {
            driveBackup.backUp(access.token)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Offline or Drive unavailable: tomorrow's launch, or Back up now, will cover it
        }
    }
}
