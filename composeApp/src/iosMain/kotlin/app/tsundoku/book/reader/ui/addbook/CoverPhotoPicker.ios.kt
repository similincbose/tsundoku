package app.tsundoku.book.reader.ui.addbook

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

@Composable
actual fun rememberCoverPhotoPicker(onResult: (CoverPhotoResult) -> Unit): () -> Unit {
    val report by rememberUpdatedState(onResult)
    // UIKit holds its delegate weakly, so Compose keeps it alive
    val delegate = remember { PhotoPickerDelegate { report(it) } }
    return remember {
        {
            val configuration = PHPickerConfiguration().apply {
                filter = PHPickerFilter.imagesFilter
                selectionLimit = 1
            }
            val picker = PHPickerViewController(configuration = configuration)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private fun topViewController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) controller = controller.presentedViewController
    return controller
}

private class PhotoPickerDelegate(
    private val onResult: (CoverPhotoResult) -> Unit
) : NSObject(), PHPickerViewControllerDelegateProtocol {

    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val result = didFinishPicking.firstOrNull() as? PHPickerResult
        if (result == null) {
            onResult(CoverPhotoResult.Cancelled)
            return
        }
        result.itemProvider.loadDataRepresentationForTypeIdentifier(UTTypeImage.identifier) { data, _ ->
            val jpeg = data?.let(::coverJpeg)
            dispatch_async(dispatch_get_main_queue()) {
                onResult(if (jpeg == null) CoverPhotoResult.Failed("That photo couldn't be opened.") else CoverPhotoResult.Picked(jpeg))
            }
        }
    }
}

/** Redraws at cover size, which also turns the photo upright, and re-encodes as JPEG. */
@OptIn(ExperimentalForeignApi::class)
private fun coverJpeg(data: NSData): ByteArray? {
    val image = UIImage(data = data)
    val (width, height) = image.size.useContents { width to height }
    if (width <= 0.0 || height <= 0.0) return null
    val scale = minOf(1.0, COVER_MAX_SIDE_PX / maxOf(width, height))
    val target = CGSizeMake(width * scale, height * scale)
    val format = UIGraphicsImageRendererFormat.defaultFormat().apply { this.scale = 1.0 }
    val scaled = UIGraphicsImageRenderer(size = target, format = format).imageWithActions { _ ->
        image.drawInRect(CGRectMake(0.0, 0.0, width * scale, height * scale))
    }
    val jpeg = UIImageJPEGRepresentation(scaled, COVER_JPEG_QUALITY / 100.0) ?: return null
    val size = jpeg.length.toInt()
    if (size == 0) return null
    return ByteArray(size).apply { usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) } }
}
