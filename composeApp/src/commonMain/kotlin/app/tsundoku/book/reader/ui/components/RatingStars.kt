package app.tsundoku.book.reader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.LibraryEntry

private const val STAR_COUNT = 5

/** "4", "4.25", "4.5": quarter-star ratings without trailing zeros. */
fun formatRating(rating: Double): String {
    val quarters = kotlin.math.round(rating * 4).toInt()
    val whole = quarters / 4
    return whole.toString() + when (quarters % 4) {
        1 -> ".25"
        2 -> ".5"
        3 -> ".75"
        else -> ""
    }
}

/** One star filled to [fill] (0..1) from the left, so 4.25 shows a quarter of the fifth star. */
@Composable
private fun PartialStar(fill: Float, size: Dp, filledColor: Color, emptyColor: Color) {
    Box(modifier = Modifier.size(size)) {
        Icon(Icons.Outlined.StarOutline, contentDescription = null, tint = emptyColor, modifier = Modifier.size(size))
        if (fill > 0f) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = filledColor,
                modifier = Modifier
                    .size(size)
                    .drawWithContent { clipRect(right = this.size.width * fill) { this@drawWithContent.drawContent() } }
            )
        }
    }
}

/**
 * How far across the icon box to fill one star for a rating. A plain fraction
 * looks wrong: the glyph only spans about 8-92% of its box, and a star's ink is
 * mostly in the middle, so a straight 25% clip shows nothing. Quarters are
 * pulled towards the centre so 4.25, 4.5 and 4.75 each read differently.
 */
private fun fillFor(starIndex: Int, rating: Double?): Float {
    val fraction = ((rating ?: 0.0) - starIndex).coerceIn(0.0, 1.0)
    if (fraction <= 0.0 || fraction >= 1.0) return fraction.toFloat()
    val perceived = 0.5 + (fraction - 0.5) * 0.48
    return (GLYPH_START + perceived * GLYPH_SPAN).toFloat()
}

private const val GLYPH_START = 0.08
private const val GLYPH_SPAN = 0.84

/** Read-only stars for rows and history. */
@Composable
fun RatingStars(
    rating: Double,
    modifier: Modifier = Modifier,
    starSize: Dp = 14.dp
) {
    Row(
        modifier = modifier.semantics { contentDescription = "Rated ${formatRating(rating)} of $STAR_COUNT" },
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        repeat(STAR_COUNT) { index ->
            PartialStar(
                fill = fillFor(index, rating),
                size = starSize,
                filledColor = MaterialTheme.colorScheme.tertiary,
                emptyColor = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

/** Tappable stars. A tap sets whole stars; tapping the current rating again clears it. */
@Composable
fun RatingPicker(
    rating: Double?,
    onRatingChange: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier) {
        repeat(STAR_COUNT) { index ->
            val value = (index + 1).toDouble()
            IconButton(
                onClick = { onRatingChange(if (rating == value) null else value) },
                modifier = Modifier.semantics { contentDescription = "Rate ${index + 1} of $STAR_COUNT" }
            ) {
                PartialStar(
                    fill = fillFor(index, rating),
                    size = 28.dp,
                    filledColor = MaterialTheme.colorScheme.tertiary,
                    emptyColor = if (rating != null && rating > index) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

/**
 * Minus, the rating, plus: steps a quarter star, for the reader who means
 * 3.75 rather than 4. Sits beside the rating's label, above the stars.
 */
@Composable
fun RatingFineTune(
    rating: Double?,
    onRatingChange: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {
                val lowered = (rating ?: return@IconButton) - LibraryEntry.RATING_STEP
                onRatingChange(lowered.takeIf { it >= LibraryEntry.MIN_RATING })
            },
            enabled = rating != null
        ) {
            Icon(Icons.Outlined.Remove, contentDescription = "Lower by a quarter star")
        }
        Text(
            text = rating?.let(::formatRating) ?: "–",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = if (rating == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(min = 40.dp)
        )
        IconButton(
            onClick = { onRatingChange(((rating ?: 0.0) + LibraryEntry.RATING_STEP).coerceAtMost(LibraryEntry.MAX_RATING)) },
            enabled = rating == null || rating < LibraryEntry.MAX_RATING
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Raise by a quarter star")
        }
    }
}
