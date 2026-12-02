package app.tsundoku.book.reader.ui.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberDriveAuthorizer(): DriveAuthorizer = remember {
    object : DriveAuthorizer {
        override val isSupported = false
        override suspend fun authorize(interactive: Boolean): DriveAccess =
            DriveAccess.Unavailable("Google Drive backup is on Android for now.")
    }
}
