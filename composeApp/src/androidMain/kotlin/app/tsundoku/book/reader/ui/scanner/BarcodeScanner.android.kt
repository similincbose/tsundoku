package app.tsundoku.book.reader.ui.scanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@Composable
actual fun BarcodeScannerHost(active: Boolean, onResult: (ScanResult) -> Unit) {
    val context = LocalContext.current
    val reportResult by rememberUpdatedState(onResult)

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        // Book barcodes are EAN-13; UPC-A covers some US mass-market paperbacks
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_UPC_A)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options)
            .startScan()
            .addOnSuccessListener { barcode -> reportResult(ScanResult.Scanned(barcode.rawValue.orEmpty())) }
            .addOnCanceledListener { reportResult(ScanResult.Cancelled) }
            .addOnFailureListener { error ->
                // Most often the scanner module is still downloading through Play services
                reportResult(ScanResult.Unavailable("The scanner isn't ready yet. Try again in a moment.", error))
            }
    }
}
