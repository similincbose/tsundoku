package app.tsundoku.book.reader.ui.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.progressCaption
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.DateLabels
import app.tsundoku.book.reader.utils.ReadingProgress
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(
    viewModel: JournalViewModel,
    onBookClick: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Reading journal", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (!state.isLoading && state.items.isEmpty()) {
            EmptyState(
                title = "Nothing logged yet",
                message = "Each time you save your page, with or without a note, it's written here.",
                icon = Icons.Outlined.EditNote,
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        val timeZone = TimeZone.currentSystemDefault()
        // Grouped by day, so a reading session's updates sit together
        val days = state.visible.groupBy { it.update.recordedAt.toLocalDateTime(timeZone).date }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xxl)) {
            item {
                FilterChip(
                    selected = state.notesOnly,
                    onClick = { viewModel.setNotesOnly(!state.notesOnly) },
                    label = { Text("Only updates with notes") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.padding(horizontal = Spacing.screen)
                )
            }
            days.forEach { (day, items) ->
                item(key = "day-$day") {
                    Eyebrow(text = DateLabels.date(day), modifier = Modifier.padding(start = Spacing.screen, top = Spacing.lg, bottom = Spacing.xs))
                }
                items(items, key = { it.update.id }) { item ->
                    JournalRow(item = item, onClick = { onBookClick(item.entry.workKey) })
                }
            }
        }
    }
}

@Composable
private fun JournalRow(item: JournalViewModel.JournalItem, onClick: () -> Unit) {
    val book = item.entry.book
    val total = item.entry.totalPages
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        BookCover(title = book.title, coverId = book.coverId, isbn = book.isbn, coverUrl = book.coverUrl, modifier = Modifier.width(40.dp), elevation = 1.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOfNotNull(
                    progressCaption(item.update.page, total, item.entry.format),
                    ReadingProgress.percent(item.update.page, total)?.let { "$it%" }
                ).joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
            item.update.note?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Spacing.xxs))
            }
        }
    }
}
