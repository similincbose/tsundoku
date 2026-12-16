package app.tsundoku.book.reader.ui.settings

import app.tsundoku.book.reader.ui.components.LINK_FAILED_MESSAGE
import app.tsundoku.book.reader.ui.backup.logDriveError
import app.tsundoku.book.reader.ui.backup.logDriveAccess
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.UserProperties
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.backup.BackupRepository
import app.tsundoku.book.reader.data.backup.DriveBackup
import app.tsundoku.book.reader.data.backup.GoogleDriveApis
import app.tsundoku.book.reader.data.importer.ExportWriter
import app.tsundoku.book.reader.ui.backup.DriveAccess
import kotlinx.coroutines.CancellationException
import kotlin.time.Instant
import app.tsundoku.book.reader.ui.importer.SaveResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

class SettingsViewModel(
    val prefs: AppPreference,
    private val libraryRepository: LibraryRepository,
    private val driveBackup: DriveBackup,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class SettingsUiState(
        val themeMode: String,
        val logNoteWithProgress: Boolean,
        val libraryCount: Int = 0,
        val message: String? = null,
        val isDriveWorking: Boolean = false,
        val lastDriveBackup: Instant? = null,
        val driveAutoBackup: Boolean = false,
        val shareUsageData: Boolean = true,
        /** A backup read from Drive, waiting for the reader to confirm replacing this phone's library. */
        val pendingRestore: DriveBackup.Found? = null
    )

    var uiState = mutableStateOf(
        SettingsUiState(
            themeMode = prefs.themeMode,
            logNoteWithProgress = prefs.logNoteWithProgress,
            lastDriveBackup = driveBackup.lastBackupAt,
            driveAutoBackup = prefs.driveAutoBackup,
            shareUsageData = prefs.shareUsageData
        )
    )
        private set

    init {
        // Firebase remembers the last build's choice, and a debug build leaves crash reports off
        analytics.setCollectionEnabled(prefs.shareUsageData)
        // This ViewModel lives as long as the app, so the reader's set-up is reported from here
        analytics.setUserProperty(UserProperties.THEME, prefs.themeMode.lowercase())
        analytics.setUserProperty(UserProperties.LIBRARY_LAYOUT, prefs.libraryLayout.lowercase())
        analytics.setUserProperty(UserProperties.DRIVE_AUTO_BACKUP, onOff(prefs.driveAutoBackup))
        analytics.setUserProperty(UserProperties.PROGRESS_NOTES, onOff(prefs.logNoteWithProgress))
        viewModelScope.launch {
            libraryRepository.observeLibrary().collect { entries ->
                analytics.setUserProperty(UserProperties.LIBRARY_SIZE, UserProperties.librarySize(entries.size))
                uiState.value = uiState.value.copy(libraryCount = entries.size)
            }
        }
    }

    private fun onOff(value: Boolean) = if (value) "on" else "off"

    private fun trackSetting(setting: String, value: String) =
        analytics.log(Events.SETTING_CHANGED, Params.SETTING to setting, Params.VALUE to value)

    /** Turning it off is the last thing logged; turning it on is the first. */
    fun setShareUsageData(enabled: Boolean) {
        if (enabled) analytics.setCollectionEnabled(true)
        trackSetting("share_usage_data", onOff(enabled))
        if (!enabled) analytics.setCollectionEnabled(false)
        prefs.shareUsageData = enabled
        uiState.value = uiState.value.copy(shareUsageData = enabled)
    }

    fun setThemeMode(mode: String) {
        trackSetting(UserProperties.THEME, mode.lowercase())
        analytics.setUserProperty(UserProperties.THEME, mode.lowercase())
        prefs.themeMode = mode
        uiState.value = uiState.value.copy(themeMode = mode)
    }

    fun setLogNoteWithProgress(enabled: Boolean) {
        trackSetting(UserProperties.PROGRESS_NOTES, onOff(enabled))
        analytics.setUserProperty(UserProperties.PROGRESS_NOTES, onOff(enabled))
        prefs.logNoteWithProgress = enabled
        uiState.value = uiState.value.copy(logNoteWithProgress = enabled)
    }

    /** Builds the CSV of the whole library, then hands it to [save] with a dated file name. */
    fun exportCsv(save: (fileName: String, text: String) -> Unit) {
        viewModelScope.launch {
            val entries = libraryRepository.observeLibrary().first()
            val reads = libraryRepository.observeReads().first()
            save(ExportWriter.fileName(Clock.System.now()), ExportWriter.write(entries, reads))
        }
    }

    fun onExportResult(result: SaveResult) {
        val outcome = when (result) {
            SaveResult.Saved -> Results.SAVED
            SaveResult.Cancelled -> Results.CANCELLED
            is SaveResult.Failed -> Results.FAILED
        }
        analytics.log(Events.LIBRARY_EXPORTED, Params.RESULT to outcome, Params.COUNT to uiState.value.libraryCount)
        (result as? SaveResult.Failed)?.cause?.let { analytics.recordError(Sources.EXPORT, it) }
        val message = when (result) {
            SaveResult.Saved -> "Library exported"
            SaveResult.Cancelled -> null
            is SaveResult.Failed -> result.message
        }
        uiState.value = uiState.value.copy(message = message)
    }

    fun setDriveAutoBackup(enabled: Boolean) {
        trackSetting(UserProperties.DRIVE_AUTO_BACKUP, onOff(enabled))
        analytics.setUserProperty(UserProperties.DRIVE_AUTO_BACKUP, onOff(enabled))
        prefs.driveAutoBackup = enabled
        uiState.value = uiState.value.copy(driveAutoBackup = enabled)
    }

    /** Runs a Drive action once access is in hand; [access] comes from the screen's Google sign-in. */
    fun backUpToDrive(access: suspend () -> DriveAccess) = withDrive(Events.DRIVE_BACKUP, access) { token ->
        val at = driveBackup.backUp(token)
        analytics.log(Events.DRIVE_BACKUP, Params.RESULT to Results.DONE, Params.SOURCE to Sources.MANUAL, Params.COUNT to uiState.value.libraryCount)
        uiState.value = uiState.value.copy(lastDriveBackup = at, message = "Backed up to Google Drive")
    }

    fun findDriveBackup(access: suspend () -> DriveAccess) = withDrive(Events.DRIVE_RESTORE, access) { token ->
        val found = driveBackup.find(token)
        analytics.log(Events.DRIVE_RESTORE, Params.RESULT to if (found == null) Results.NO_BACKUP else Results.FOUND, Params.COUNT to found?.summary?.books)
        uiState.value = if (found == null) {
            uiState.value.copy(message = "There's no backup in Google Drive yet")
        } else {
            uiState.value.copy(pendingRestore = found)
        }
    }

    fun confirmRestore() {
        val found = uiState.value.pendingRestore ?: return
        uiState.value = uiState.value.copy(pendingRestore = null, isDriveWorking = true)
        viewModelScope.launch {
            val message = try {
                driveBackup.restore(found)
                analytics.log(Events.DRIVE_RESTORE, Params.RESULT to Results.DONE, Params.COUNT to found.summary.books)
                "Library restored from Google Drive"
            } catch (error: BackupRepository.UnreadableBackupException) {
                analytics.logDriveError(Events.DRIVE_RESTORE, error, Sources.MANUAL)
                error.message
            }
            uiState.value = uiState.value.copy(isDriveWorking = false, message = message)
        }
    }

    fun cancelRestore() {
        analytics.log(Events.DRIVE_RESTORE, Params.RESULT to Results.CANCELLED)
        uiState.value = uiState.value.copy(pendingRestore = null)
    }

    /** [event] is logged for anything that stops [action] before it finishes. */
    private fun withDrive(event: String, access: suspend () -> DriveAccess, action: suspend (token: String) -> Unit) {
        if (uiState.value.isDriveWorking) return
        uiState.value = uiState.value.copy(isDriveWorking = true)
        viewModelScope.launch {
            val granted = access()
            analytics.logDriveAccess(event, granted, Sources.MANUAL)
            val message = when (granted) {
                is DriveAccess.Granted -> try {
                    action(granted.token)
                    null
                } catch (error: GoogleDriveApis.DriveException) {
                    analytics.logDriveError(event, error, Sources.MANUAL)
                    if (error.status == 401 || error.status == 403) "Google Drive refused access. Try again." else "Google Drive couldn't be reached (${error.status})."
                } catch (error: BackupRepository.UnreadableBackupException) {
                    analytics.logDriveError(event, error, Sources.MANUAL)
                    error.message
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    analytics.logDriveError(event, error, Sources.MANUAL)
                    "Google Drive couldn't be reached. Check your connection."
                }
                DriveAccess.Cancelled -> null
                DriveAccess.NeedsConsent -> "Allow access to Google Drive to continue."
                is DriveAccess.Unavailable -> granted.message
            }
            uiState.value = uiState.value.copy(isDriveWorking = false, message = message ?: uiState.value.message)
        }
    }

    fun clearSearchHistory() {
        analytics.log(Events.SEARCH_HISTORY_CLEARED, Params.SOURCE to Sources.SETTINGS)
        prefs.clearRecentSearches()
        uiState.value = uiState.value.copy(message = "Search history cleared")
    }

    fun clearLibrary() {
        viewModelScope.launch {
            analytics.log(Events.LIBRARY_CLEARED, Params.COUNT to uiState.value.libraryCount)
            libraryRepository.clearAll()
            uiState.value = uiState.value.copy(message = "Library cleared")
        }
    }

    fun onLinkFailed() {
        uiState.value = uiState.value.copy(message = LINK_FAILED_MESSAGE)
    }

    fun consumeMessage() {
        uiState.value = uiState.value.copy(message = null)
    }
}
