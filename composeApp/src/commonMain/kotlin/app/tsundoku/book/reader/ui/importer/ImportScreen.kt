package app.tsundoku.book.reader.ui.importer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.formatRating
import app.tsundoku.book.reader.ui.importer.ImportViewModel.MatchState
import app.tsundoku.book.reader.ui.importer.ImportViewModel.Phase
import app.tsundoku.book.reader.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    viewModel: ImportViewModel,
    onBackClick: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val state by viewModel.uiState
    val snackbarHostState = remember { SnackbarHostState() }
    val pickFile = rememberTextFilePicker(onResult = viewModel::onFilePicked)

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import books", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.phase == Phase.REVIEW) {
                ImportBar(count = state.selectedCount, onImport = viewModel::importSelected)
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (state.phase) {
                Phase.CHOOSE_FILE -> Instructions(onChooseFile = pickFile)
                Phase.MATCHING -> Matching(done = state.matchedCount, total = state.rows.size, source = state.source?.label)
                Phase.REVIEW -> Review(
                    state = state,
                    onToggle = viewModel::toggle,
                    onSelectAll = viewModel::setAllSelected,
                    onRetryFailed = viewModel::retryFailed
                )
                Phase.IMPORTING -> Centered { CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp) }
                Phase.DONE -> Done(count = state.importedCount, onOpenLibrary = onOpenLibrary, onClose = onBackClick)
            }
        }
    }
}

@Composable
private fun Instructions(onChooseFile: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Text(
            text = "Bring your shelves, ratings and reading dates over from Goodreads or StoryGraph. " +
                "Each book is matched on Open Library, and you choose what to import before anything is saved.",
            style = MaterialTheme.typography.bodyLarge
        )
        Step(app = "Goodreads", steps = "My Books, then Import and export, then Export Library. Download the CSV file it makes.")
        Step(app = "StoryGraph", steps = "Your profile, Manage account, then Export StoryGraph Library. Download the CSV file it emails or offers.")
        Button(onClick = onChooseFile, modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.xs))
            Text("Choose export file")
        }
        Text(
            text = "Only searches go to Open Library; your ratings, notes and dates stay on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Step(app: String, steps: String) {
    Column {
        Eyebrow(text = "From $app")
        Text(text = steps, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Matching(done: Int, total: Int, source: String?) {
    Centered {
        Text("Finding your books on Open Library", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done / total.toFloat() },
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md)
        )
        Text(
            text = "$done of $total${source?.let { " from $it" }.orEmpty()}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Review(
    state: ImportViewModel.ImportUiState,
    onToggle: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onRetryFailed: () -> Unit
) {
    val found = state.count(MatchState.FOUND)
    val failed = state.count(MatchState.FAILED)
    // Found books first, then ones to try again, then saved ones, then ones Open Library doesn't have
    val order = listOf(MatchState.FOUND, MatchState.FAILED, MatchState.IN_LIBRARY, MatchState.DUPLICATE, MatchState.NOT_FOUND)
    val rows = state.rows.sortedBy { order.indexOf(it.state) }
    LazyColumn(contentPadding = PaddingValues(bottom = Spacing.lg)) {
        item {
            Column(modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs)) {
                Text(
                    text = listOfNotNull(
                        "$found to import",
                        failed.takeIf { it > 0 }?.let { "$it couldn't be checked" },
                        state.count(MatchState.IN_LIBRARY).takeIf { it > 0 }?.let { "$it already in your library" },
                        state.count(MatchState.NOT_FOUND).takeIf { it > 0 }?.let { "$it not found" }
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    if (found > 0) {
                        val allSelected = state.selectedCount == found
                        TextButton(onClick = { onSelectAll(!allSelected) }, contentPadding = PaddingValues(0.dp)) {
                            Text(if (allSelected) "Select none" else "Select all")
                        }
                    }
                    if (failed > 0) {
                        TextButton(onClick = onRetryFailed, contentPadding = PaddingValues(0.dp)) {
                            Text(if (failed == 1) "Try the failed one again" else "Try the $failed failed again")
                        }
                    }
                }
            }
        }
        items(rows, key = { it.id }) { row ->
            ImportRowItem(row = row, onToggle = { onToggle(row.id) })
        }
    }
}

@Composable
private fun ImportRowItem(row: ImportViewModel.ImportRow, onToggle: () -> Unit) {
    val match = row.match
    val canImport = row.state == MatchState.FOUND
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canImport, onClick = onToggle)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        BookCover(
            title = match?.title ?: row.book.title,
            coverId = match?.coverId,
            isbn = match?.isbn ?: row.book.isbn,
            coverUrl = match?.coverUrl,
            modifier = Modifier.width(44.dp),
            elevation = 1.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = match?.title ?: row.book.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val author = match?.authorLine?.takeIf { it.isNotEmpty() } ?: row.book.authors.joinToString(", ")
            if (author.isNotEmpty()) {
                Text(author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(
                text = when (row.state) {
                    MatchState.FOUND -> listOfNotNull(
                        row.book.status.label,
                        row.book.rating?.let { "rated ${formatRating(it)}" }
                    ).joinToString("  ·  ")
                    MatchState.IN_LIBRARY -> "Already in your library"
                    MatchState.NOT_FOUND -> "Not found on Open Library. Search for it after importing."
                    MatchState.FAILED -> "Couldn't reach Open Library for this one"
                    MatchState.DUPLICATE -> "Same book as another row in this export"
                    MatchState.PENDING -> ""
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (canImport) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (canImport) {
            Checkbox(checked = row.isSelected, onCheckedChange = { onToggle() })
        }
    }
}

@Composable
private fun ImportBar(count: Int, onImport: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Button(
                onClick = onImport,
                enabled = count > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
            ) {
                Text(if (count == 1) "Import 1 book" else "Import $count books")
            }
        }
    }
}

@Composable
private fun Done(count: Int, onOpenLibrary: () -> Unit, onClose: () -> Unit) {
    Centered {
        Text(
            text = if (count == 1) "1 book imported" else "$count books imported",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Shelves, ratings, notes and reading dates came across with them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.lg)
        )
        Button(onClick = onOpenLibrary) { Text("Go to Library") }
        OutlinedButton(onClick = onClose, modifier = Modifier.padding(top = Spacing.xs)) { Text("Done") }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}
