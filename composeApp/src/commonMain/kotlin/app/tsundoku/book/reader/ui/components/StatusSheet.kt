package app.tsundoku.book.reader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.ui.theme.raisedSurface

/**
 * Moves a book between shelves without leaving the current screen. A sheet
 * rather than a dropdown: it is the native pattern for a short choice on both
 * platforms and keeps every option within thumb reach.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusSheet(
    current: ReadingStatus?,
    onSelect: (ReadingStatus) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = raisedSurface) {
        Column(modifier = Modifier.navigationBarsPadding().padding(bottom = Spacing.md)) {
            ReadingStatus.entries.forEach { status ->
                SheetRow(
                    label = status.label,
                    selected = status == current,
                    onClick = { onSelect(status) }
                )
            }
        }
    }
}

@Composable
private fun SheetRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Current",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
