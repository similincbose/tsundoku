package app.tsundoku.book.reader.ui.backup

import androidx.compose.runtime.Composable

/** What asking for Google Drive access gave. */
sealed interface DriveAccess {
    data class Granted(val token: String) : DriveAccess
    /** Access needs the reader to agree, which a background backup can't ask for. */
    data object NeedsConsent : DriveAccess
    data object Cancelled : DriveAccess
    data class Unavailable(val message: String, val code: Int? = null, val cause: Throwable? = null) : DriveAccess
}

interface DriveAuthorizer {
    val isSupported: Boolean

    /**
     * A short-lived access token for the app's Drive folder. With [interactive]
     * the account picker and consent screen show when needed; without, only
     * access granted earlier is used.
     */
    suspend fun authorize(interactive: Boolean): DriveAccess
}

/** Google sign-in for Drive: Google Play services on Android; not built for iOS yet. */
@Composable
expect fun rememberDriveAuthorizer(): DriveAuthorizer
