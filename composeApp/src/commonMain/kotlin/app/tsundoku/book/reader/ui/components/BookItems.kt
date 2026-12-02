package app.tsundoku.book.reader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.ui.theme.Spacing

/**
 * A cover with its title and author underneath - the shelf presentation used by
 * carousels and the library grid.
 */
@Composable
fun BookTile(
    title: String,
    author: String,
    coverId: Long?,
    isbn: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    width: Dp? = null,
    footer: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        BookCover(
            title = title,
            coverId = coverId,
            isbn = isbn,
            coverUrl = coverUrl,
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xxs)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (author.isNotBlank()) {
            Text(
                text = author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        footer()
    }
}

/** A list row: small cover on the left, text and an optional trailing slot. */
@Composable
fun BookRow(
    title: String,
    author: String,
    coverId: Long?,
    isbn: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    meta: String? = null,
    coverWidth: Dp = 56.dp,
    supporting: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        // Text hangs from the top of the cover, the way a catalogue entry reads,
        // so a short title doesn't float in the middle of the thumbnail
        verticalAlignment = Alignment.Top
    ) {
        BookCover(
            title = title,
            coverId = coverId,
            isbn = isbn,
            coverUrl = coverUrl,
            modifier = Modifier.width(coverWidth),
            elevation = 1.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (author.isNotBlank()) {
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (meta != null) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            supporting()
        }
        trailing()
    }
}
