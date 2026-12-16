package app.tsundoku.book.reader.ui.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberTextFilePicker(onResult: (TextFileResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val report by rememberUpdatedState(onResult)

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            report(TextFileResult.Cancelled)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
            }
            val bytes = read.getOrNull()
            report(
                when {
                    bytes == null -> TextFileResult.Failed("That file couldn't be opened.", read.exceptionOrNull())
                    bytes.size > MAX_TEXT_FILE_BYTES -> TextFileResult.Failed("That file is too large to be an export.")
                    else -> TextFileResult.Picked(bytes.decodeToString())
                }
            )
        }
    }
    // File apps label CSVs inconsistently, so accept the usual names for it
    return {
        launcher.launch(
            arrayOf(
                "text/csv", "text/comma-separated-values", "text/plain", "application/csv",
                "application/vnd.ms-excel", "application/octet-stream"
            )
        )
    }
}
