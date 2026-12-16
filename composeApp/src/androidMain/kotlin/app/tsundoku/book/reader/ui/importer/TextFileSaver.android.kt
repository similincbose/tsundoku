package app.tsundoku.book.reader.ui.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberTextFileSaver(onResult: (SaveResult) -> Unit): (fileName: String, text: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val report by rememberUpdatedState(onResult)
    // The picker returns only a location, so the text waits here until it does
    val pending = remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val text = pending.value
        pending.value = null
        if (uri == null || text == null) {
            report(SaveResult.Cancelled)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
                }
            }
            report(if (written.getOrDefault(false)) SaveResult.Saved else SaveResult.Failed("The file couldn't be saved there.", written.exceptionOrNull()))
        }
    }
    return remember {
        { fileName, text ->
            pending.value = text
            launcher.launch(fileName)
        }
    }
}
