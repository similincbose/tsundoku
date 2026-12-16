package app.tsundoku.book.reader.ui.scanner

import androidx.compose.runtime.Composable

/** What came back from the camera. Whether the code is an ISBN is decided by the caller. */
sealed interface ScanResult {
    data class Scanned(val rawValue: String) : ScanResult
    data object Cancelled : ScanResult
    /** The camera or scanner couldn't run: no permission, no camera, or not ready yet. */
    data class Unavailable(val message: String, val cause: Throwable? = null) : ScanResult
}

/**
 * Shows the platform's barcode scanner while [active] is true and reports one
 * result. Android uses Google's code scanner, which brings its own camera
 * screen and needs no camera permission; iOS shows a camera view of our own.
 */
@Composable
expect fun BarcodeScannerHost(active: Boolean, onResult: (ScanResult) -> Unit)
