package app.tsundoku.book.reader.ui.importer

import androidx.compose.runtime.Composable

sealed interface TextFileResult {
    data class Picked(val text: String) : TextFileResult
    data object Cancelled : TextFileResult
    data class Failed(val message: String, val cause: Throwable? = null) : TextFileResult
}

/** Exports are a few hundred KB; anything far larger isn't one. */
const val MAX_TEXT_FILE_BYTES = 5 * 1024 * 1024

/**
 * Returns a function that opens the platform's file chooser for a text file
 * (a CSV export) and reports its contents. Android uses the system document
 * picker, iOS the Files picker; neither needs storage permissions.
 */
@Composable
expect fun rememberTextFilePicker(onResult: (TextFileResult) -> Unit): () -> Unit
