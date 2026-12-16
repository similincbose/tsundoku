package app.tsundoku.book.reader.ui.addbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.tsundoku.book.reader.data.local.cover.isLocalCover
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.COVER_ASPECT_RATIO
import app.tsundoku.book.reader.ui.theme.CoverShape
import app.tsundoku.book.reader.utils.Isbn
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.ui.theme.Spacing

/** The shelves a new book can start on, with labels short enough to sit side by side; On hold and Dropped only make sense later. */
private val STARTING_SHELVES = listOf(
    ReadingStatus.WANT_TO_READ to "Want to read",
    ReadingStatus.READING to "Reading",
    ReadingStatus.FINISHED to "Finished"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBookScreen(
    viewModel: AddBookViewModel,
    onBackClick: () -> Unit,
    onSaved: (String) -> Unit
) {
    val state by viewModel.uiState
    LaunchedEffect(state.savedKey) {
        state.savedKey?.let {
            viewModel.consumeSaved()
            onSaved(it)
        }
    }
    val showErrors = state.triedToSave
    val pickPhoto = rememberCoverPhotoPicker(viewModel::onCoverPicked)
    var confirmDiscard by remember { mutableStateOf(false) }
    val askToDiscard = {
        viewModel.onDiscardAsked()
        confirmDiscard = true
    }
    val leave = { if (state.hasUnsavedChanges) askToDiscard() else onBackClick() }

    // One handler for both the system back gesture and the toolbar arrow; it only steps in when there's something to lose
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = state.hasUnsavedChanges,
        onBackCompleted = askToDiscard
    )
    if (confirmDiscard) {
        val keepEditing = {
            viewModel.onDiscardDismissed()
            confirmDiscard = false
        }
        AlertDialog(
            onDismissRequest = keepEditing,
            title = { Text(if (state.editKey != null) "Discard your changes?" else "Discard this book?") },
            text = { Text(if (state.editKey != null) "The book keeps its saved details." else "Nothing you've typed will be kept.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onDiscarded()
                    confirmDiscard = false
                    onBackClick()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = keepEditing) { Text("Keep editing", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (state.editKey != null) "Edit book" else "Add a book", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        // The save stays in reach of a thumb and above the keyboard, rather than past eight fields
        bottomBar = {
            if (!state.isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Button(
                        onClick = viewModel::save,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.sm)
                    ) { Text(if (state.editKey != null) "Save changes" else "Add to library") }
                }
            }
        }
    ) { padding ->
        // Editing: wait for the saved values, so the fields don't flash empty and then fill
        if (state.isLoading) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // padding already holds the bars and the save bar, which sits on the keyboard; nothing more to add
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (state.editKey == null) {
                Text(
                    text = "For a book no catalogue lists. Only the title is needed; the rest can stay blank.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CoverPicker(
                title = state.title,
                isbn = state.isbn,
                coverUrl = state.coverUrl,
                newCover = state.newCover,
                error = state.coverError,
                onPick = pickPhoto,
                onRemove = viewModel::removeCover
            )

            Field(
                label = "Title",
                value = state.title,
                onChange = { viewModel.update { copy(title = it) } },
                error = state.titleError.takeIf { showErrors }
            )
            Field(
                label = "Author",
                value = state.authors,
                onChange = { viewModel.update { copy(authors = it) } },
                helper = "Separate several with commas"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Field(
                    label = "Pages",
                    value = state.pageCount,
                    onChange = { viewModel.update { copy(pageCount = it) } },
                    error = state.pageError.takeIf { showErrors },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                Field(
                    label = "Year published",
                    value = state.year,
                    onChange = { viewModel.update { copy(year = it) } },
                    error = state.yearError.takeIf { showErrors },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
            Field(
                label = "ISBN",
                value = state.isbn,
                onChange = { viewModel.update { copy(isbn = it) } },
                error = state.isbnError.takeIf { showErrors },
                helper = "Finds a cover, if Open Library has one",
                // Not Number: an ISBN-10 can end in X
                keyboardType = KeyboardType.Ascii,
                capitalization = KeyboardCapitalization.Characters
            )
            Field(
                label = "Publisher",
                value = state.publisher,
                onChange = { viewModel.update { copy(publisher = it) } }
            )
            OutlinedTextField(
                value = state.description,
                onValueChange = { viewModel.update { copy(description = it) } },
                label = { Text("Description") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 8,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )

            // A saved book already has a shelf, changed from its page like any other
            if (state.editKey == null) {
                Text(
                    text = "Shelf",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    STARTING_SHELVES.forEachIndexed { index, (status, label) ->
                        SegmentedButton(
                            selected = state.status == status,
                            onClick = { viewModel.update { copy(status = status) } },
                            shape = SegmentedButtonDefaults.itemShape(index, STARTING_SHELVES.size)
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}

/**
 * The cover as it will be saved: a photo just picked, the saved one, or what
 * the ISBN finds on Open Library, else the cloth binding every coverless book gets.
 */
@Composable
private fun CoverPicker(
    title: String,
    isbn: String,
    coverUrl: String?,
    newCover: ByteArray?,
    error: String?,
    onPick: () -> Unit,
    onRemove: () -> Unit
) {
    val hasOwnPhoto = newCover != null || coverUrl?.isLocalCover() == true
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(96.dp)) {
            if (newCover != null) {
                AsyncImage(
                    model = newCover,
                    contentDescription = "Chosen cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(COVER_ASPECT_RATIO).clip(CoverShape)
                )
            } else {
                BookCover(
                    title = title.ifBlank { "?" },
                    coverId = null,
                    isbn = Isbn.fromBarcode(isbn),
                    coverUrl = coverUrl,
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 1.dp
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            OutlinedButton(onClick = onPick) { Text(if (hasOwnPhoto) "Change photo" else "Choose photo") }
            if (hasOwnPhoto) TextButton(onClick = onRemove) { Text("Remove photo") }
            if (error != null) {
                Text(text = error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    error: String? = null,
    helper: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization =
        if (keyboardType == KeyboardType.Text) KeyboardCapitalization.Words else KeyboardCapitalization.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: helper)?.let { text -> { Text(text) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            imeAction = ImeAction.Next
        )
    )
}
