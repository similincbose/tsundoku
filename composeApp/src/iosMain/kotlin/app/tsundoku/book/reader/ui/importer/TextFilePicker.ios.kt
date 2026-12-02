package app.tsundoku.book.reader.ui.importer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeCommaSeparatedText
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject

@Composable
actual fun rememberTextFilePicker(onResult: (TextFileResult) -> Unit): () -> Unit {
    val report by rememberUpdatedState(onResult)
    // UIKit holds its delegate weakly, so Compose keeps it alive
    val delegate = remember { PickerDelegate { report(it) } }
    return remember {
        {
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeCommaSeparatedText, UTTypePlainText),
                asCopy = true
            )
            picker.delegate = delegate
            picker.allowsMultipleSelection = false
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private fun topViewController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}

private class PickerDelegate(
    private val onResult: (TextFileResult) -> Unit
) : NSObject(), UIDocumentPickerDelegateProtocol {

    @OptIn(ExperimentalForeignApi::class)
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) {
            onResult(TextFileResult.Cancelled)
            return
        }
        // asCopy = true hands over a copy in the app's sandbox, so no security-scoped access is needed
        val text = NSString.stringWithContentsOfURL(url, encoding = NSUTF8StringEncoding, error = null)
        onResult(
            when {
                text == null -> TextFileResult.Failed("That file couldn't be read as text.")
                text.length > MAX_TEXT_FILE_BYTES -> TextFileResult.Failed("That file is too large to be an export.")
                else -> TextFileResult.Picked(text)
            }
        )
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onResult(TextFileResult.Cancelled)
    }
}
