package app.tsundoku.book.reader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.Durations

/** A hairline progress track. Animates when the bookmark moves. */
@Composable
fun ReadingProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(500),
        label = "readingProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height))
            .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .clip(RoundedCornerShape(height))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

/**
 * Progress with its caption: "42% · page 120 of 288", or just the page when
 * the length is unknown - no bar is drawn for a percentage we can't compute.
 */
@Composable
fun ReadingProgressSummary(
    currentPage: Int,
    totalPages: Int?,
    percent: Int?,
    modifier: Modifier = Modifier,
    format: BookFormat = BookFormat.PRINT
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (percent != null) {
            ReadingProgressBar(fraction = percent / 100f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (percent != null) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = progressCaption(currentPage, totalPages, format),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** "Page 120 of 288", or for an audiobook "2h 10m of 9h 30m". */
fun progressCaption(currentPage: Int, totalPages: Int?, format: BookFormat = BookFormat.PRINT): String = when {
    totalPages != null && format.isAudio -> "${Durations.minutes(currentPage)} of ${Durations.minutes(totalPages)}"
    totalPages != null -> "Page $currentPage of $totalPages"
    currentPage > 0 -> position(currentPage, format)
    else -> "Not started"
}

/** Where the reader is: "Page 120", or "2h 10m" listened. */
fun position(value: Int, format: BookFormat): String =
    if (format.isAudio) Durations.minutes(value) else "Page $value"
