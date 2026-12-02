package app.tsundoku.book.reader.ui.scanner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.compose.ui.window.Dialog
import app.tsundoku.book.reader.ui.components.fullScreenDialogProperties
import app.tsundoku.book.reader.ui.theme.Spacing
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeEAN13Code
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.UIKit.UIColor
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.DISPATCH_QUEUE_PRIORITY_HIGH
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun BarcodeScannerHost(active: Boolean, onResult: (ScanResult) -> Unit) {
    if (!active) return
    val reportResult by rememberUpdatedState(onResult)
    // null while the system permission prompt is up
    var hasPermission by remember { mutableStateOf<Boolean?>(null) }
    // The camera keeps reading frames; only the first barcode counts
    var hasReported by remember { mutableStateOf(false) }
    val report: (ScanResult) -> Unit = { result ->
        if (!hasReported) {
            hasReported = true
            reportResult(result)
        }
    }

    LaunchedEffect(Unit) {
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> hasPermission = true
            AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                dispatch_async(dispatch_get_main_queue()) { hasPermission = granted }
            }
            else -> hasPermission = false
        }
    }
    LaunchedEffect(hasPermission) {
        if (hasPermission == false) {
            report(ScanResult.Unavailable("Camera access is off. Turn it on in Settings, Tsundoku, to scan barcodes."))
        }
    }
    if (hasPermission == false) return

    Dialog(onDismissRequest = { report(ScanResult.Cancelled) }, properties = fullScreenDialogProperties()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            if (hasPermission == true) {
                UIKitViewController(
                    factory = { ScannerViewController { code -> report(ScanResult.Scanned(code)) } },
                    modifier = Modifier.fillMaxSize()
                )
            }
            Text(
                text = "Point the camera at the barcode on the back of the book",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(Spacing.xl)
            )
            IconButton(
                onClick = { report(ScanResult.Cancelled) },
                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(Spacing.xs)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close scanner")
            }
        }
    }
}

/** A full-screen camera preview that reports EAN-13 barcodes (UPC-A arrives as EAN-13 with a leading 0). */
@OptIn(ExperimentalForeignApi::class)
private class ScannerViewController(
    private val onCode: (String) -> Unit
) : UIViewController(nibName = null, bundle = null) {

    private val session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer? = null
    private val metadataDelegate = MetadataDelegate(onCode)

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.blackColor
        val camera = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return
        val input = AVCaptureDeviceInput.deviceInputWithDevice(camera, error = null) ?: return
        if (session.canAddInput(input)) session.addInput(input)

        val output = AVCaptureMetadataOutput()
        if (session.canAddOutput(output)) {
            session.addOutput(output)
            output.setMetadataObjectsDelegate(metadataDelegate, queue = dispatch_get_main_queue())
            output.metadataObjectTypes = listOf(AVMetadataObjectTypeEAN13Code)
        }

        val layer = AVCaptureVideoPreviewLayer(session = session)
        layer.videoGravity = AVLayerVideoGravityResizeAspectFill
        view.layer.addSublayer(layer)
        previewLayer = layer
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.setFrame(view.bounds)
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        // startRunning blocks while the camera spins up, so keep it off the main thread
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH.toLong(), 0u)) { session.startRunning() }
    }

    override fun viewWillDisappear(animated: Boolean) {
        super.viewWillDisappear(animated)
        session.stopRunning()
    }
}

private class MetadataDelegate(
    private val onCode: (String) -> Unit
) : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {

    override fun captureOutput(
        output: AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection: AVCaptureConnection
    ) {
        val code = didOutputMetadataObjects
            .firstNotNullOfOrNull { (it as? AVMetadataMachineReadableCodeObject)?.stringValue }
            ?: return
        onCode(code)
    }
}
