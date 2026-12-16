package app.tsundoku.book.reader.ui.history

import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.Dialogs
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
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.NotesSheet
import app.tsundoku.book.reader.ui.components.RatingPicker
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.DateLabels

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBookClick: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState
    val analytics = LocalAnalytics.current
    var notesEntry by remember { mutableStateOf<LibraryEntry?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Reading history", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        if (state.isEmpty) {
            EmptyState(
                title = "No finished books yet",
                message = "When you mark a book as finished it is recorded here, with your rating and notes.",
                icon = Icons.Outlined.EmojiEvents,
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = Spacing.xxl)
        ) {
            state.years.forEach { group ->
                item(key = "year-${group.year}") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(
                            start = Spacing.screen,
                            end = Spacing.screen,
                            top = Spacing.lg,
                            bottom = Spacing.xs
                        )
                    ) {
                        Text(text = group.year.toString(), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                        Text(
                            // Counts finishes: a book read twice in a year counts twice
                            text = "${group.items.size} finished",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Spacing.screen),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                items(group.items, key = { it.read.id }) { item ->
                    val entry = item.entry
                    FinishedBookRow(
                        entry = entry,
                        read = item.read,
                        onClick = { onBookClick(entry.workKey) },
                        onRatingChange = { viewModel.setRating(entry.workKey, it) },
                        onEditNotes = {
                            analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.NOTES)
                            notesEntry = entry
                        }
                    )
                }
            }
        }
    }

    notesEntry?.let { entry ->
        NotesSheet(
            bookTitle = entry.book.title,
            initialNotes = entry.notes.orEmpty(),
            onSave = {
                viewModel.saveNotes(entry.workKey, it)
                notesEntry = null
            },
            onDismiss = {
                analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.NOTES)
                notesEntry = null
            }
        )
    }
}

@Composable
private fun FinishedBookRow(
    entry: LibraryEntry,
    read: FinishedRead,
    onClick: () -> Unit,
    onRatingChange: (Double?) -> Unit,
    onEditNotes: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        BookCover(
            title = entry.book.title,
            coverId = entry.book.coverId,
            isbn = entry.book.isbn,
            coverUrl = entry.book.coverUrl,
            modifier = Modifier.width(64.dp),
            elevation = 2.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.book.authors.isNotEmpty()) {
                Text(
                    text = entry.book.authorLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = listOfNotNull(
                    read.dateStarted?.let { "Started ${DateLabels.date(it)}" },
                    "Finished ${DateLabels.date(read.dateFinished)}"
                ).joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Row(modifier = Modifier.padding(top = 2.dp)) {
                RatingPicker(rating = entry.rating, onRatingChange = onRatingChange, modifier = Modifier.weight(1f, fill = false))
                IconButton(onClick = onEditNotes) {
                    Icon(Icons.Outlined.EditNote, contentDescription = if (entry.notes == null) "Add notes" else "Edit notes")
                }
            }
            entry.notes?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onEditNotes)
                )
            }
        }
    }
}
