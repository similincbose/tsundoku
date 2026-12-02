package app.tsundoku.book.reader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.CoverUrls

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2f

/**
 * A cover on its own, as large as the screen allows. Pinch to zoom, double-tap
 * to toggle 2x. A single tap leaves, as in a photo viewer, unless zoomed in,
 * where it would be too easy to hit while panning; close and Back always work.
 */
@Composable
fun CoverViewer(
    title: String,
    coverId: Long?,
    isbn: String?,
    coverUrl: String? = null,
    onDismiss: () -> Unit
) {
    val url = remember(coverId, isbn, coverUrl) { CoverUrls.of(coverId, isbn, CoverUrls.Size.LARGE, coverUrl) } ?: return
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
        // Panning only means something once the image is larger than the screen
        offset = if (scale > 1f) offset + panChange else Offset.Zero
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = fullScreenDialogProperties()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = url,
                contentDescription = "Cover of $title",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(Spacing.lg)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                scale = if (scale > 1f) 1f else DOUBLE_TAP_ZOOM
                                offset = Offset.Zero
                            },
                            onTap = { if (scale == 1f) onDismiss() }
                        )
                    }
                    .transformable(transformState)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
            IconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(Spacing.xs)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close")
            }
        }
    }
}
