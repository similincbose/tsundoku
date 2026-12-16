package app.tsundoku.book.reader.ui.settings

import app.tsundoku.book.reader.ui.components.rememberLinkOpener
import app.tsundoku.book.reader.analytics.Dialogs
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.backup.rememberDriveAuthorizer
import app.tsundoku.book.reader.ui.importer.rememberTextFileSaver
import app.tsundoku.book.reader.utils.DateLabels
import kotlin.time.Clock
import kotlin.time.Instant
import app.tsundoku.book.reader.ui.theme.Spacing

private const val APP_VERSION = "1.0.0"
private const val OPEN_LIBRARY_URL = "https://openlibrary.org"
private const val OPEN_LIBRARY_API_URL = "https://openlibrary.org/developers/api"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onImportClick: () -> Unit
) {
    val state by viewModel.uiState
    val openLink = rememberLinkOpener(viewModel::onLinkFailed)
    val analytics = LocalAnalytics.current
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmClear by remember { mutableStateOf(false) }
    val saveFile = rememberTextFileSaver(viewModel::onExportResult)
    val drive = rememberDriveAuthorizer()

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
                title = { Text("Settings", style = MaterialTheme.typography.titleMedium) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xxl)
        ) {
            Section(title = "Appearance") {
                val options = listOf(
                    AppPreference.THEME_SYSTEM to "System",
                    AppPreference.THEME_LIGHT to "Light",
                    AppPreference.THEME_DARK to "Dark"
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = state.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size)
                        ) { Text(label) }
                    }
                }
            }

            Section(title = "Reading") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notes with progress updates", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Show a note field when you log the page you're on",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.logNoteWithProgress, onCheckedChange = viewModel::setLogNoteWithProgress)
                }
            }

            Section(title = "Your data") {
                Text(
                    text = "${state.libraryCount} ${if (state.libraryCount == 1) "book" else "books"} stored on this device",
                    style = MaterialTheme.typography.bodyLarge
                )
                ActionRow(label = "Import from Goodreads or StoryGraph", onClick = onImportClick)
                ActionRow(
                    label = "Export library as CSV",
                    onClick = { viewModel.exportCsv(saveFile) },
                    enabled = state.libraryCount > 0
                )
                ActionRow(label = "Clear search history", onClick = viewModel::clearSearchHistory)
                ActionRow(
                    label = "Clear library",
                    onClick = {
                        analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.CLEAR_LIBRARY)
                        confirmClear = true
                    },
                    isDestructive = true,
                    enabled = state.libraryCount > 0
                )
            }

            if (drive.isSupported) {
                Section(title = "Google Drive backup") {
                    Text(
                        text = state.lastDriveBackup?.let { "Last backed up ${DateLabels.ago(it, Clock.System.now())}" }
                            ?: "Not backed up yet",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Saved in a private app folder in your Google Drive, which only Tsundoku can open. " +
                            "Restoring on a new phone brings back your library, progress, history and goals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ActionRow(
                        label = if (state.isDriveWorking) "Working..." else "Back up now",
                        onClick = { viewModel.backUpToDrive { drive.authorize(interactive = true) } },
                        enabled = !state.isDriveWorking && state.libraryCount > 0
                    )
                    ActionRow(
                        label = "Restore from Google Drive",
                        onClick = { viewModel.findDriveBackup { drive.authorize(interactive = true) } },
                        enabled = !state.isDriveWorking
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Back up daily", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Once a day when you open the app, after your first backup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = state.driveAutoBackup, onCheckedChange = viewModel::setDriveAutoBackup)
                    }
                }
            }

            Section(title = "Privacy") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Share usage data", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Helps improve Tsundoku with how you use it, and reports when it crashes or something goes wrong",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.shareUsageData, onCheckedChange = viewModel::setShareUsageData)
                }
                Body(
                    "Your library, progress, ratings and notes are stored on this device. There is no account. " +
                        "If you back up to Google Drive, the backup goes to your own Drive. " +
                        "AI suggestions, when on, send the titles, authors, shelves, ratings, moods, pace and tags of your " +
                        "books (never notes or dates) to the Tsundoku server, which asks an AI model through OpenRouter. " +
                        "Usage data, when on, goes to Google Firebase with an ID for this installation, not your name: " +
                        "the screens you open, the books you view, and what you do with them, such as shelves, ratings, moods, " +
                        "pace and progress. It never includes your notes, tags, your own moods and warnings, what you search for, " +
                        "or the titles of books you typed in. Reports of crashes, errors and slow connections go there too. " +
                        "Searches and book lookups are sent to Open Library to fetch results. " +
                        "Google Books is sent some searches, ISBNs, and the titles and authors of books you open, to fill in " +
                        "missing details and find ebook prices. On Android, barcodes are read by Google's scanner in Google Play services."
                )
            }

            Section(title = "About") {
                Body("Tsundoku $APP_VERSION")
                Body(
                    "Book data and covers come from Open Library, an open, editable catalogue run by the Internet " +
                        "Archive. Information can be incomplete or vary between editions."
                )
                LinkRow(label = "Open Library", onClick = {
                    analytics.log(Events.LINK_OPENED, Params.LINK to "open_library")
                    openLink("open_library", OPEN_LIBRARY_URL)
                })
                LinkRow(label = "Open Library API", onClick = {
                    analytics.log(Events.LINK_OPENED, Params.LINK to "open_library_api")
                    openLink("open_library_api", OPEN_LIBRARY_API_URL)
                })
            }
        }
    }

    state.pendingRestore?.let { found ->
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            title = { Text("Restore from Google Drive?") },
            text = {
                Text(
                    "The backup from ${DateLabels.date(Instant.fromEpochMilliseconds(found.summary.createdAtMillis))} has " +
                        "${found.summary.books} ${if (found.summary.books == 1) "book" else "books"}. It replaces the " +
                        "${state.libraryCount} on this phone, with their progress and history."
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRestore) { Text("Replace and restore", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelRestore) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        )
    }

    if (confirmClear) {
        val keepLibrary = {
            analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.CLEAR_LIBRARY)
            confirmClear = false
        }
        AlertDialog(
            onDismissRequest = keepLibrary,
            title = { Text("Clear your library?") },
            text = {
                Text(
                    "This permanently deletes all ${state.libraryCount} books, with their reading progress, ratings " +
                        "and notes, from this device. It can't be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearLibrary()
                    confirmClear = false
                }) { Text("Clear library", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = keepLibrary) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Eyebrow(text = title, modifier = Modifier.padding(top = Spacing.sm))
        content()
    }
}

@Composable
private fun Body(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit, isDestructive: Boolean = false, enabled: Boolean = true) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.outline
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // In dark mode the error red sits close to the salmon accent, so a
        // destructive action also carries an icon rather than relying on colour
        if (isDestructive) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(end = Spacing.xs).size(20.dp)
            )
        }
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Spacing.xs).padding(top = 2.dp)
        )
    }
}
