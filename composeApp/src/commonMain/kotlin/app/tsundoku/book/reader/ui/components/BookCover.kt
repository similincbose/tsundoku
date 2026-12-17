package app.tsundoku.book.reader.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.snap
import coil3.compose.LocalPlatformContext
import coil3.decode.DataSource
import coil3.request.ImageRequest
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import app.tsundoku.book.reader.ui.theme.CoverShape
import app.tsundoku.book.reader.ui.theme.SpinePalette
import app.tsundoku.book.reader.utils.CoverUrls

const val COVER_ASPECT_RATIO = 2f / 3f

/**
 * A book cover at 2:3. While the image loads a band of light sweeps over a quiet
 * paper tone; when Open Library has no cover, a cloth-coloured binding with the title
 * set on it stands in, so a shelf of mixed results still looks like books.
 */
@Composable
fun BookCover(
    title: String,
    coverId: Long?,
    isbn: String?,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    size: CoverUrls.Size = CoverUrls.Size.MEDIUM,
    elevation: Dp = 2.dp
) {
    val url = remember(coverId, isbn, coverUrl, size) { CoverUrls.of(coverId, isbn, size, coverUrl) }
    // Only the outcome is kept (not every loader state), so a cover recomposes once when it arrives
    var loaded by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    // Already on the phone, or the list's smaller copy is standing in: show it at once
    var instant by remember(url) { mutableStateOf(false) }
    val context = LocalPlatformContext.current
    val request = remember(url, context) {
        ImageRequest.Builder(context)
            .data(url)
            // A book page opens with the cover from the list while its larger one loads
            .placeholderMemoryCacheKey(
                if (size == CoverUrls.Size.LARGE) CoverUrls.of(coverId, isbn, CoverUrls.Size.MEDIUM, coverUrl) else null
            )
            .build()
    }
    val imageAlpha by animateFloatAsState(
        targetValue = if (loaded) 1f else 0f,
        animationSpec = if (instant) snap() else tween(260),
        label = "coverFade"
    )
    val showFallback = url == null || failed

    Box(
        modifier = modifier
            .aspectRatio(COVER_ASPECT_RATIO)
            .coverShadow(elevation)
            .clip(CoverShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        if (showFallback) {
            FallbackBinding(title = title)
        } else if (!loaded) {
            CoverShimmer()
        }
        if (url != null) {
            AsyncImage(
                model = request,
                contentDescription = "Cover of $title",
                contentScale = ContentScale.Crop,
                onLoading = { state ->
                    if (state.painter != null) {
                        instant = true
                        loaded = true
                    }
                },
                onSuccess = { state ->
                    if (state.result.dataSource != DataSource.NETWORK) instant = true
                    loaded = true
                },
                onError = { failed = true },
                // Read in the draw phase: the fade runs without recomposing the cover every frame.
                // ModulateAlpha fades the image as it's drawn; the default would render each
                // fading cover through an offscreen buffer (and compile a GPU shader for it).
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = imageAlpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            )
        }
        // A faint spine line on the left edge, the way a cover meets its hinge
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(3.dp)
                .background(Color.Black.copy(alpha = 0.08f))
        )
    }
}

/**
 * The sweep of light over a cover that's still loading. It leaves the
 * composition when the image arrives, so finished covers animate nothing, and
 * each frame only redraws: the position is read in the draw phase. Every sweep
 * starts and ends out of sight, so a cover that loads at once shows no flash.
 */
@Composable
private fun CoverShimmer() {
    val sweep = rememberInfiniteTransition(label = "coverShimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MILLIS, easing = LinearEasing)),
        label = "sweep"
    )
    val light = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    Box(
        modifier = Modifier.fillMaxSize().drawWithCache {
            // Tilted, so the light crosses like a reflection rather than a bar
            val brush = Brush.linearGradient(
                colors = listOf(light.copy(alpha = 0f), light, light.copy(alpha = 0f)),
                start = Offset.Zero,
                end = Offset(size.width, size.width * SHIMMER_TILT)
            )
            // From wholly left of the top edge to wholly right of the bottom one
            val from = -size.width * (1 + SHIMMER_TILT * SHIMMER_TILT)
            val to = size.width + size.height * SHIMMER_TILT
            onDrawBehind {
                val x = from + (to - from) * sweep.value
                translate(left = x) {
                    drawRect(brush, topLeft = Offset(-x, 0f), size = size)
                }
            }
        }
    )
}

private const val SHIMMER_MILLIS = 1_300
private const val SHIMMER_TILT = 0.35f

/**
 * A soft drop shadow drawn as a few stacked translucent rounded rectangles,
 * each a little larger and lower. It stands in for Modifier.shadow, whose
 * elevation shadows made a low-end GPU (realme RMX3430) miss the frame on 64%
 * of frames scrolling the Library grid; these are plain fills any GPU draws
 * cheaply, and look the same at cover sizes.
 */
private fun Modifier.coverShadow(elevation: Dp): Modifier =
    if (elevation <= 0.dp) this else drawBehind {
        val lift = elevation.toPx()
        val radius = (CoverShape.topStart.toPx(size, this) + lift).coerceAtLeast(0f)
        for (step in 1..SHADOW_STEPS) {
            val spread = lift * step / SHADOW_STEPS
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.07f),
                topLeft = Offset(-spread / 2, lift * 0.6f - spread / 2 + spread * 0.3f),
                size = Size(size.width + spread, size.height + spread),
                cornerRadius = CornerRadius(radius)
            )
        }
    }

private const val SHADOW_STEPS = 3

/** Below this width a cover is too narrow to set a title without breaking words. */
private val SMALL_COVER_WIDTH = 90.dp

/**
 * Small covers (search rows, history) are too narrow to set a title without
 * breaking words, so they carry the title's initial like a monogrammed spine.
 * A plain [Layout] picks which to place from the width it's given, instead of
 * BoxWithConstraints, whose subcomposition costs every list item it sits in.
 */
@Composable
private fun FallbackBinding(title: String) {
    val cloth = SpinePalette[(title.hashCode() and Int.MAX_VALUE) % SpinePalette.size]
    val initial = remember(title) { title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "" }
    val ink = Color.White.copy(alpha = 0.92f)
    val rule = Color.White.copy(alpha = 0.35f)
    Layout(
        content = {
            Text(text = initial, style = MaterialTheme.typography.headlineMedium, color = ink)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .background(cloth)
            .drawBehind {
                // The inner frame, inset like a stamped binding
                val inset = (if (size.width < SMALL_COVER_WIDTH.toPx()) 4.dp else 6.dp).toPx()
                val frame = Size(size.width - inset * 2, size.height - inset * 2)
                translate(inset, inset) {
                    drawOutline(CoverShape.createOutline(frame, layoutDirection, this), rule, style = Stroke(0.75.dp.toPx()))
                }
            }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val small = width < SMALL_COVER_WIDTH.roundToPx()
        val sideInset = (if (small) 4.dp + 2.dp else 6.dp + 8.dp).roundToPx()
        val topInset = ((if (small) 4.dp else 6.dp) + 10.dp).roundToPx()
        val text = measurables[if (small) 0 else 1].measure(
            Constraints(
                maxWidth = (width - sideInset * 2).coerceAtLeast(0),
                maxHeight = (height - topInset * 2).coerceAtLeast(0)
            )
        )
        layout(width, height) { text.place((width - text.width) / 2, (height - text.height) / 2) }
    }
}
