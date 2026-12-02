package app.tsundoku.book.reader.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    private val driveBackup: DriveBackup
) : ViewModel() {

    data class SettingsUiState(
        val themeMode: String,
        val logNoteWithProgress: Boolean,
        val libraryCount: Int = 0,
        val message: String? = null,
        val isDriveWorking: Boolean = false,
        val lastDriveBackup: Instant? = null,
        val driveAutoBackup: Boolean = false,
        /** A backup read from Drive, waiting for the reader to confirm replacing this phone's library. */
        val pendingRestore: DriveBackup.Found? = null
    )

    var uiState = mutableStateOf(
        SettingsUiState(
            themeMode = prefs.themeMode,
            logNoteWithProgress = prefs.logNoteWithProgress,
            lastDriveBackup = driveBackup.lastBackupAt,
            driveAutoBackup = prefs.driveAutoBackup
        )
    )
        private set

    init {
        viewModelScope.launch {
            libraryRepository.observeLibrary().collect { entries ->
                uiState.value = uiState.value.copy(libraryCount = entries.size)
            }
        }
    }

    fun setThemeMode(mode: String) {
        prefs.themeMode = mode
        uiState.value = uiState.value.copy(themeMode = mode)
    }

    fun setLogNoteWithProgress(enabled: Boolean) {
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
        val message = when (result) {
            SaveResult.Saved -> "Library exported"
            SaveResult.Cancelled -> null
            is SaveResult.Failed -> result.message
        }
        uiState.value = uiState.value.copy(message = message)
    }

    fun setDriveAutoBackup(enabled: Boolean) {
        prefs.driveAutoBackup = enabled
        uiState.value = uiState.value.copy(driveAutoBackup = enabled)
    }

    /** Runs a Drive action once access is in hand; [access] comes from the screen's Google sign-in. */
    fun backUpToDrive(access: suspend () -> DriveAccess) = withDrive(access) { token ->
        val at = driveBackup.backUp(token)
        uiState.value = uiState.value.copy(lastDriveBackup = at, message = "Backed up to Google Drive")
    }

    fun findDriveBackup(access: suspend () -> DriveAccess) = withDrive(access) { token ->
        val found = driveBackup.find(token)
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
                "Library restored from Google Drive"
            } catch (error: BackupRepository.UnreadableBackupException) {
                error.message
            }
            uiState.value = uiState.value.copy(isDriveWorking = false, message = message)
        }
    }

    fun cancelRestore() {
        uiState.value = uiState.value.copy(pendingRestore = null)
    }

    private fun withDrive(access: suspend () -> DriveAccess, action: suspend (token: String) -> Unit) {
        if (uiState.value.isDriveWorking) return
        uiState.value = uiState.value.copy(isDriveWorking = true)
        viewModelScope.launch {
            val message = when (val granted = access()) {
                is DriveAccess.Granted -> try {
                    action(granted.token)
                    null
                } catch (error: GoogleDriveApis.DriveException) {
                    if (error.status == 401 || error.status == 403) "Google Drive refused access. Try again." else "Google Drive couldn't be reached (${error.status})."
                } catch (error: BackupRepository.UnreadableBackupException) {
                    error.message
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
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
        prefs.clearRecentSearches()
        uiState.value = uiState.value.copy(message = "Search history cleared")
    }

    fun clearLibrary() {
        viewModelScope.launch {
            libraryRepository.clearAll()
            uiState.value = uiState.value.copy(message = "Library cleared")
        }
    }

    fun consumeMessage() {
        uiState.value = uiState.value.copy(message = null)
    }
}
