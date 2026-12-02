package app.tsundoku.book.reader.ui.tracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.ReadingProgressBar
import app.tsundoku.book.reader.ui.components.progressCaption
import app.tsundoku.book.reader.utils.Durations
import app.tsundoku.book.reader.ui.theme.FigureStyle
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.DateLabels
import kotlin.time.Clock

private const val PAGE_STEP = 10
private const val MINUTE_STEP = 15

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingTrackerScreen(
    viewModel: ReadingTrackerViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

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
                title = { Text("Reading progress", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val entry = state.entry
        if (entry == null) {
            if (!state.isLoading) {
                EmptyState(
                    title = "Not in your library",
                    message = "Add this book to your library to track your reading.",
                    modifier = Modifier.padding(padding)
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(bottom = Spacing.xxl)
        ) {
            item { Summary(entry = entry) }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    val audio = entry.format.isAudio
                    val step = if (audio) MINUTE_STEP else PAGE_STEP
                    val unit = if (audio) "minutes" else "pages"
                    Eyebrow(text = if (audio) "Minutes listened" else "I'm on page")
                    // Top-aligned so the buttons centre on the field, not on field + helper text
                    Row(verticalAlignment = Alignment.Top) {
                        IconButton(onClick = { viewModel.adjustPage(-step) }, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Back $step $unit")
                        }
                        OutlinedTextField(
                            value = state.pageInput,
                            onValueChange = viewModel::onPageInputChanged,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            isError = state.pageError != null,
                            supportingText = {
                                val error = state.pageError
                                val preview = state.previewPercent
                                when {
                                    error != null -> Text(error)
                                    preview != null && audio -> Text(
                                        "${Durations.minutes(state.pageInput.toInt())} · $preview% of ${Durations.minutes(entry.totalPages ?: 0)}"
                                    )
                                    preview != null -> Text("$preview% of ${entry.totalPages} pages")
                                    audio -> Text("Length unknown - set it below to see a percentage")
                                    else -> Text("Page count unknown - set it below to see a percentage")
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                        )
                        IconButton(onClick = { viewModel.adjustPage(step) }, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(Icons.Outlined.Add, contentDescription = "Forward $step $unit")
                        }
                    }
                    if (state.showNoteField) {
                        OutlinedTextField(
                            value = state.noteInput,
                            onValueChange = viewModel::onNoteInputChanged,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Note for this session (optional)") },
                            maxLines = 3
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.saveProgress()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Save progress") }
                        if (entry.status != ReadingStatus.FINISHED) {
                            OutlinedButton(onClick = viewModel::markFinished, modifier = Modifier.weight(1f)) {
                                Text("Mark finished")
                            }
                        }
                    }
                }
            }

            item {
                TotalPagesEditor(
                    input = state.totalPagesInput,
                    error = state.totalPagesError,
                    openLibraryCount = entry.book.pageCount,
                    isAudio = entry.format.isAudio,
                    onInputChange = viewModel::onTotalPagesInputChanged,
                    onSave = {
                        focusManager.clearFocus()
                        viewModel.saveTotalPages()
                    }
                )
            }

            item {
                Eyebrow(
                    text = "History",
                    modifier = Modifier.padding(start = Spacing.screen, top = Spacing.lg, bottom = Spacing.xs)
                )
            }
            if (state.history.isEmpty()) {
                item {
                    Text(
                        text = "Each update you save is listed here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = Spacing.screen)
                    )
                }
            }
            items(state.history, key = { it.id }) { update ->
                HistoryRow(update = update, totalPages = entry.totalPages, format = entry.format)
            }
        }
    }
}

@Composable
private fun Summary(entry: LibraryEntry) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCover(
            title = entry.book.title,
            coverId = entry.book.coverId,
            isbn = entry.book.isbn,
            coverUrl = entry.book.coverUrl,
            modifier = Modifier.width(72.dp),
            elevation = 3.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = entry.book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2)
            val percent = entry.progressPercent
            Row(verticalAlignment = Alignment.Bottom) {
                val audio = entry.format.isAudio
                val current = if (audio) Durations.minutes(entry.currentPage) else entry.currentPage.toString()
                Text(text = percent?.let { "$it%" } ?: if (audio) current else "p. $current", style = FigureStyle)
                val total = entry.totalPages
                if (total != null) {
                    Text(
                        text = "  $current / ${if (audio) Durations.minutes(total) else total}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
            if (percent != null) ReadingProgressBar(fraction = percent / 100f, height = 4.dp)
            entry.dateStarted?.let {
                Text(
                    text = "Started ${DateLabels.date(it)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun TotalPagesEditor(
    input: String,
    error: String?,
    openLibraryCount: Int?,
    isAudio: Boolean,
    onInputChange: (String) -> Unit,
    onSave: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Eyebrow(text = if (isAudio) "Length in minutes" else "Pages in your copy", modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.xs))
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                isError = error != null,
                supportingText = {
                    Text(
                        error ?: if (isAudio) "The audiobook's running time, e.g. 570 for 9h 30m." else openLibraryCount?.let { "Open Library lists $it. Change it if your edition differs." }
                            ?: "Open Library doesn't list a page count for this book."
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() })
            )
            TextButton(onClick = onSave, modifier = Modifier.padding(top = 8.dp)) { Text("Set") }
        }
    }
}

@Composable
private fun HistoryRow(update: ProgressEntry, totalPages: Int?, format: BookFormat) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screen, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Text(
            text = DateLabels.relative(update.recordedAt, Clock.System.now()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = progressCaption(update.page, totalPages, format),
                style = MaterialTheme.typography.bodyMedium
            )
            update.note?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
