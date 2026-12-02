package app.tsundoku.book.reader.ui.components

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/** A grid item that spans the whole row - headers, chips and states inside a cover grid. */
fun LazyGridScope.fullWidthItem(key: Any? = null, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/**
 * Widens a horizontally scrolling row inside a padded grid out to the screen
 * edges, so it scrolls edge to edge instead of being cut off at the margin.
 * Pair it with `contentPadding = PaddingValues(horizontal = inset)` on the row
 * so its first item still lines up with the rest of the screen.
 */
fun Modifier.bleed(inset: Dp): Modifier = layout { measurable, constraints ->
    val extra = inset.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.maxWidth + extra * 2,
            maxWidth = constraints.maxWidth + extra * 2
        )
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
