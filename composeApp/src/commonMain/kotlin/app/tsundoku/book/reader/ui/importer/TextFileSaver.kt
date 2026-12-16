package app.tsundoku.book.reader.ui.importer

import androidx.compose.runtime.Composable

sealed interface SaveResult {
    data object Saved : SaveResult
    data object Cancelled : SaveResult
    data class Failed(val message: String, val cause: Throwable? = null) : SaveResult
}

/**
 * Returns a function that asks where to save a text file and writes it there:
 * the system "Save to" picker on Android, the Files export sheet on iOS. The
 * reader can pick Google Drive, Downloads or any other place their phone offers.
 */
@Composable
expect fun rememberTextFileSaver(onResult: (SaveResult) -> Unit): (fileName: String, text: String) -> Unit
