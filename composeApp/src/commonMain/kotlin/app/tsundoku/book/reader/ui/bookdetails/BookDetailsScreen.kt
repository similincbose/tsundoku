package app.tsundoku.book.reader.ui.bookdetails

import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.graphics.vector.ImageVector
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.isGoogleBooksKey
import app.tsundoku.book.reader.data.models.isManualKey
import app.tsundoku.book.reader.data.models.isOpenLibraryKey
import app.tsundoku.book.reader.data.models.toGoogleVolumeId
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.SeriesLabel
import app.tsundoku.book.reader.data.models.withEdition
import app.tsundoku.book.reader.ui.components.RatingFineTune
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.InputChip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.repo.MoodSuggestion
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.ContentWarnings
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.BookTile
import app.tsundoku.book.reader.data.models.BookSummary
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import app.tsundoku.book.reader.ui.components.CoverViewer
import app.tsundoku.book.reader.ui.components.ErrorState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.NotesSheet
import app.tsundoku.book.reader.ui.components.RatingPicker
import app.tsundoku.book.reader.ui.components.ReadingProgressSummary
import app.tsundoku.book.reader.ui.components.StatusSheet
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.ui.theme.raisedSurface
import app.tsundoku.book.reader.utils.CoverUrls
import app.tsundoku.book.reader.utils.DateLabels

private const val COLLAPSED_DESCRIPTION_LINES = 6

/** The strip behind the floating back and remove buttons: their 48 dp, padding, and a fade. */
private val FLOATING_HEADER_HEIGHT = 80.dp

@Composable
fun BookDetailsScreen(
    viewModel: BookDetailsViewModel,
    onBackClick: () -> Unit,
    onOpenTracker: (String) -> Unit,
    onBookClick: (String) -> Unit,
    onChooseEdition: (String) -> Unit,
    onEditBook: (String) -> Unit
) {
    val state by viewModel.uiState
    val snackbarHostState = remember { SnackbarHostState() }
    var showStatusSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Once the page moves, a fade sits behind the floating buttons so text slides under it
    // rather than running into them. Read through derivedStateOf: it flips once, not per pixel.
    val isScrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }
    val headerAlpha by animateFloatAsState(if (isScrolled) 1f else 0f, tween(160), label = "headerFade")

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val book = state.book
        when {
            book != null -> BookDetailsContent(
                listState = listState,
                // A saved book shows the reader's own edition: its cover, ISBN and length
                book = state.entry?.edition?.let(book::withEdition) ?: book,
                entry = state.entry,
                isShowingSavedCopy = state.isShowingSavedCopy,
                onAdd = viewModel::addToLibrary,
                onSetStatus = viewModel::setStatus,
                onChooseShelf = { showStatusSheet = true },
                onOpenTracker = { onOpenTracker(book.workKey) },
                onRatingChange = viewModel::setRating,
                onEditNotes = { showNotesSheet = true },
                onToggleUpNext = viewModel::toggleUpNext,
                onToggleOwned = viewModel::toggleOwned,
                onToggleFavorite = viewModel::toggleFavorite,
                onToggleMood = viewModel::toggleMood,
                onSelectPace = viewModel::selectPace,
                moodHelp = MoodHelp(
                    isAvailable = state.canSuggestMoods,
                    isLoading = state.isSuggestingMoods,
                    suggestion = state.moodSuggestion,
                    onSuggest = viewModel::suggestMoods,
                    onAccept = viewModel::acceptMoodSuggestion,
                    onDismiss = viewModel::dismissMoodSuggestion
                ),
                allTags = state.allTags,
                onAddTag = viewModel::addTag,
                onRemoveTag = viewModel::removeTag,
                allWarnings = state.allWarnings,
                onAddWarning = viewModel::addWarning,
                onRemoveWarning = viewModel::removeWarning,
                onSetFormat = viewModel::setFormat,
                similarGenre = state.similarGenre,
                similarBooks = state.similarBooks,
                series = state.series,
                onBookClick = onBookClick,
                onChooseEdition = { onChooseEdition(book.workKey) },
                onEditBook = { onEditBook(book.workKey) }
            )

            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            }

            state.error != null -> ErrorState(
                error = state.error!!,
                onRetry = viewModel::load,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        val pageColor = MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(FLOATING_HEADER_HEIGHT)
                .graphicsLayer { alpha = headerAlpha }
                .background(Brush.verticalGradient(0f to pageColor, 0.7f to pageColor, 1f to pageColor.copy(alpha = 0f)))
        )
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .windowInsetsPadding(floatingButtonInsets)
                .padding(Spacing.xs)
                .background(raisedSurface.copy(alpha = 0.9f), CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
        }

        // Removing takes the book's progress, notes and history with it, so it sits
        // apart from the everyday shelf choices and asks first
        if (state.isInLibrary) {
            IconButton(
                onClick = { confirmRemove = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(floatingButtonInsets)
                    .padding(Spacing.xs)
                    .background(raisedSurface.copy(alpha = 0.9f), CircleShape)
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove from library")
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        )
    }

    val book = state.book
    if (showStatusSheet && book != null) {
        StatusSheet(
            current = state.entry?.status,
            onSelect = {
                viewModel.setStatus(it)
                showStatusSheet = false
            },
            onDismiss = { showStatusSheet = false }
        )
    }
    if (confirmRemove && book != null) {
        val isManual = book.workKey.isManualKey
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove from your library?") },
            text = {
                Text(
                    if (isManual) {
                        "${book.title} and everything you recorded for it - progress, notes, rating and reading history - will be deleted. You added this book yourself, so it can't be found again."
                    } else {
                        "Your progress, notes, rating and reading history for ${book.title} will be deleted. You can add the book again later."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    viewModel.remove()
                    // A hand-added book exists nowhere else, so its page has nothing left to show
                    if (isManual) onBackClick()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            // Only the destructive choice is red; the safe one stays neutral so two reds never meet
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Keep", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        )
    }
    if (showNotesSheet && book != null) {
        NotesSheet(
            bookTitle = book.title,
            initialNotes = state.entry?.notes.orEmpty(),
            onSave = {
                viewModel.saveNotes(it)
                showNotesSheet = false
            },
            onDismiss = { showNotesSheet = false }
        )
    }
}

@Composable
private fun BookDetailsContent(
    listState: LazyListState,
    book: Book,
    entry: LibraryEntry?,
    isShowingSavedCopy: Boolean,
    onAdd: (ReadingStatus) -> Unit,
    onSetStatus: (ReadingStatus) -> Unit,
    onChooseShelf: () -> Unit,
    onOpenTracker: () -> Unit,
    onRatingChange: (Double?) -> Unit,
    onEditNotes: () -> Unit,
    onToggleUpNext: () -> Unit,
    onToggleOwned: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleMood: (Mood) -> Unit,
    onSelectPace: (Pace) -> Unit,
    moodHelp: MoodHelp,
    allTags: List<String>,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    allWarnings: List<String>,
    onAddWarning: (String) -> Unit,
    onRemoveWarning: (String) -> Unit,
    onSetFormat: (BookFormat) -> Unit,
    similarGenre: String?,
    similarBooks: List<BookSummary>,
    series: SeriesLabel?,
    onBookClick: (String) -> Unit,
    onChooseEdition: () -> Unit,
    onEditBook: () -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.xxl)
    ) {
        item(key = "hero", contentType = "hero") { Hero(book = book, series = series) }

        if (isShowingSavedCopy) {
            item(key = "saved-copy", contentType = "saved-copy") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "  Showing your saved copy",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        item(key = "actions", contentType = "actions") {
            Actions(
                entry = entry,
                onAdd = onAdd,
                onSetStatus = onSetStatus,
                onChooseShelf = onChooseShelf,
                onOpenTracker = onOpenTracker
            )
        }

        if (entry != null) {
            item(key = "shelf-extras", contentType = "shelf-extras") {
                ShelfExtras(
                    entry = entry,
                    onToggleUpNext = onToggleUpNext,
                    onToggleOwned = onToggleOwned,
                    onToggleFavorite = onToggleFavorite
                )
            }
            item(key = "personal", contentType = "personal") { PersonalSection(entry = entry, onRatingChange = onRatingChange, onEditNotes = onEditNotes) }
            item(key = "tags", contentType = "labels") {
                LabelSection(
                    title = "Your tags",
                    kind = "tag",
                    emptyText = "Group books your own way, like \"book club\" or \"comfort reads\". Tags become Library filters.",
                    labels = entry.tags,
                    suggestions = allTags,
                    maxLength = LibraryEntry.MAX_TAG_LENGTH,
                    onAdd = onAddTag,
                    onRemove = onRemoveTag
                )
            }
            item(key = "warnings", contentType = "labels") {
                LabelSection(
                    title = "Content warnings",
                    kind = "warning",
                    emptyText = "Note anything worth knowing before reading, for you or anyone you lend it to.",
                    labels = entry.contentWarnings,
                    suggestions = allWarnings,
                    maxLength = ContentWarnings.MAX_LENGTH,
                    onAdd = onAddWarning,
                    onRemove = onRemoveWarning
                )
            }
            item(key = "edition", contentType = "edition") {
                YourEdition(
                    entry = entry,
                    // Only Open Library has a list of editions to choose from
                    onChoose = onChooseEdition.takeIf { book.workKey.isOpenLibraryKey },
                    onSetFormat = onSetFormat
                )
            }
            // Mood and pace only mean something once the reader has opened the book
            if (entry.status != ReadingStatus.WANT_TO_READ) {
                item(key = "feel", contentType = "feel") { FeelSection(entry = entry, onToggleMood = onToggleMood, onSelectPace = onSelectPace, help = moodHelp) }
            }
        }

        book.description?.let { description ->
            item(key = "description", contentType = "description") { Description(text = description, source = book.descriptionSource) }
        }

        // Only a book the reader typed in is theirs to correct, and only once it's saved
        item(key = "metadata", contentType = "metadata") { Metadata(book = book, onEdit = onEditBook.takeIf { book.workKey.isManualKey && entry != null }) }

        if (book.subjects.isNotEmpty()) {
            item(key = "subjects", contentType = "subjects") { Subjects(subjects = book.subjects) }
        }

        if (similarGenre != null && similarBooks.isNotEmpty()) {
            item(key = "more-like-this", contentType = "more-like-this") { MoreLikeThis(genre = similarGenre, books = similarBooks, onBookClick = onBookClick) }
        }
    }
}

/** Other books in this one's first genre, from Open Library's subject listing. */
@Composable
private fun MoreLikeThis(genre: String, books: List<BookSummary>, onBookClick: (String) -> Unit) {
    Column(modifier = Modifier.padding(top = Spacing.lg)) {
        Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
            SectionDivider()
            Text("More like this", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = Spacing.lg))
            Text(
                text = "Also in $genre on Open Library",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            items(books, key = { it.workKey }) { book ->
                BookTile(
                    title = book.title,
                    author = book.authorLine,
                    coverId = book.coverId,
                    isbn = book.isbn,
                    coverUrl = book.coverUrl,
                    onClick = { onBookClick(book.workKey) },
                    width = 108.dp
                )
            }
        }
    }
}

@Composable
private fun Hero(book: Book, series: SeriesLabel?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .statusBarsPadding()
            .padding(top = Spacing.xxl, bottom = Spacing.lg, start = Spacing.screen, end = Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        var showCover by remember { mutableStateOf(false) }
        val hasCover = CoverUrls.of(book.coverId, book.isbn, CoverUrls.Size.LARGE, book.coverUrl) != null
        BookCover(
            title = book.title,
            coverId = book.coverId,
            isbn = book.isbn,
            coverUrl = book.coverUrl,
            size = CoverUrls.Size.LARGE,
            elevation = 10.dp,
            modifier = Modifier
                .width(168.dp)
                .then(if (hasCover) Modifier.clickable(onClickLabel = "Enlarge cover") { showCover = true } else Modifier)
        )
        if (showCover) {
            CoverViewer(title = book.title, coverId = book.coverId, isbn = book.isbn, coverUrl = book.coverUrl, onDismiss = { showCover = false })
        }
        series?.let {
            Text(
                text = it.text,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.lg)
            )
        }
        Text(
            text = book.title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = if (series != null) Spacing.xxs else Spacing.lg)
        )
        if (book.authors.isNotEmpty()) {
            Text(
                text = book.authorLine,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.xxs)
            )
        }
        val facts = listOfNotNull(
            book.publicationYear?.toString(),
            book.pageCount?.let { "$it pages" }
        )
        if (facts.isNotEmpty()) {
            Text(
                text = facts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = Spacing.xs)
            )
        }
    }
}

@Composable
private fun Actions(
    entry: LibraryEntry?,
    onAdd: (ReadingStatus) -> Unit,
    onSetStatus: (ReadingStatus) -> Unit,
    onChooseShelf: () -> Unit,
    onOpenTracker: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        if (entry == null) {
            ActionPair(
                primary = "Want to read", onPrimary = { onAdd(ReadingStatus.WANT_TO_READ) },
                secondary = "Start reading", onSecondary = { onAdd(ReadingStatus.READING) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = { onAdd(ReadingStatus.FINISHED) }) { Text("Already read it") }
                TextButton(onClick = onChooseShelf) { Text("Add to library...") }
            }
            return@Column
        }

        ShelfButton(status = entry.status, onClick = onChooseShelf)

        when (entry.status) {
            ReadingStatus.READING -> {
                ReadingProgressSummary(
                    currentPage = entry.currentPage,
                    totalPages = entry.totalPages,
                    percent = entry.progressPercent,
                    format = entry.format
                )
                ActionPair(
                    primary = "Update progress", onPrimary = onOpenTracker,
                    secondary = "Mark finished", onSecondary = { onSetStatus(ReadingStatus.FINISHED) }
                )
            }

            ReadingStatus.FINISHED -> {
                OutlinedButton(onClick = { onSetStatus(ReadingStatus.READING) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Read again")
                }
            }

            ReadingStatus.WANT_TO_READ,
            ReadingStatus.ON_HOLD,
            ReadingStatus.DROPPED -> {
                ActionPair(
                    primary = if (entry.status == ReadingStatus.WANT_TO_READ) "Start reading" else "Resume",
                    onPrimary = { onSetStatus(ReadingStatus.READING) },
                    secondary = "Mark finished", onSecondary = { onSetStatus(ReadingStatus.FINISHED) }
                )
            }
        }
    }
}

/**
 * The back and remove buttons float over the page's top corners: clear of the
 * status bar, and in landscape of a side camera cutout or 3-button navigation bar.
 */
private val floatingButtonInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/**
 * Two side-by-side actions of equal width and height. The labels stay on one
 * line at phone widths (a 360 dp screen leaves each button ~154 dp); if a large
 * font size still wraps one, both buttons grow together rather than misalign.
 */
@Composable
private fun ActionPair(primary: String, onPrimary: () -> Unit, secondary: String, onSecondary: () -> Unit) {
    val padding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.sm)
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Button(onClick = onPrimary, modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = padding) {
            Text(primary, textAlign = TextAlign.Center)
        }
        OutlinedButton(onClick = onSecondary, modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = padding) {
            Text(secondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ShelfButton(status: ReadingStatus, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Eyebrow(text = "On your shelf")
            Text(text = status.label, style = MaterialTheme.typography.titleMedium)
        }
        Icon(Icons.Outlined.ExpandMore, contentDescription = "Change shelf")
    }
}

@Composable
private fun PersonalSection(
    entry: LibraryEntry,
    onRatingChange: (Double?) -> Unit,
    onEditNotes: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
        SectionDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow(text = "Your rating", modifier = Modifier.weight(1f))
            // Fine-tuning only means something once a star has set a rating; the
            // minimum height keeps the stars from jumping when it appears
            val rating = entry.rating
            Box(modifier = Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd) {
                if (rating != null) {
                    // Pulled right so the plus button's icon lines up with the screen edge
                    RatingFineTune(rating = rating, onRatingChange = onRatingChange, modifier = Modifier.offset(x = 12.dp))
                }
            }
        }
        // Pulled left so the first star lines up with the text despite its touch target
        RatingPicker(rating = entry.rating, onRatingChange = onRatingChange, modifier = Modifier.offset(x = (-12).dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow(text = "Your notes", modifier = Modifier.weight(1f))
            TextButton(onClick = onEditNotes) { Text(if (entry.notes == null) "Add" else "Edit") }
        }
        Text(
            text = entry.notes ?: "Nothing written yet.",
            style = MaterialTheme.typography.bodyLarge,
            color = if (entry.notes == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickable(onClick = onEditNotes)
        )

        val dates = listOfNotNull(
            "Added ${DateLabels.date(entry.dateAdded)}",
            entry.dateStarted?.let { "Started ${DateLabels.date(it)}" },
            entry.dateFinished?.let { "Finished ${DateLabels.date(it)}" }
        )
        Text(
            text = dates.joinToString("  ·  "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = Spacing.md)
        )
    }
}

@Composable
private fun Description(text: String, source: DataSource) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var isOverflowing by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(horizontal = Spacing.screen).animateContentSize()) {
        SectionDivider()
        Eyebrow(text = "About this book", modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.xs))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_DESCRIPTION_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) isOverflowing = it.hasVisualOverflow }
        )
        if (isOverflowing || expanded) {
            TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                Text(if (expanded) "Show less" else "Read more")
            }
        }
        // Open Library is the app's source throughout; anything else is credited where it appears
        if (source.isCredited) {
            Text(
                text = "Description from ${source.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = if (isOverflowing || expanded) 0.dp else Spacing.xs)
            )
        }
    }
}

@Composable
private fun Metadata(book: Book, onEdit: (() -> Unit)?) {
    val rows = listOfNotNull(
        book.publisher?.let { "Publisher" to it },
        book.publicationYear?.let { "First published" to it.toString() },
        book.pageCount?.let {
            "Pages" to if (!book.pageCountSource.isCredited) "$it" else "$it  ·  from ${book.pageCountSource.label}"
        },
        book.isbn?.let { "ISBN" to it },
        book.editionCount?.takeIf { it > 1 }?.let { "Editions" to "$it editions on Open Library" },
        when {
            book.workKey.isGoogleBooksKey -> "Google Books" to book.workKey.toGoogleVolumeId()
            book.workKey.isManualKey -> "Added by" to "You"
            else -> "Open Library" to book.workKey
        }
    )
    Column(modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md)) {
        SectionDivider()
        Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = "Details", modifier = Modifier.weight(1f))
            if (onEdit != null) TextButton(onClick = onEdit) { Text("Edit") }
        }
        rows.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(132.dp)
                )
                Text(text = value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Subjects(subjects: List<String>) {
    Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
        Eyebrow(text = "Subjects", modifier = Modifier.padding(bottom = Spacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            subjects.forEach { subject ->
                Text(
                    text = subject,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                        .padding(horizontal = Spacing.xs, vertical = Spacing.xxs)
                )
            }
        }
    }
}

/** The reader's own labels for the book (tags or content warnings), with suggestions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelSection(
    title: String,
    kind: String,
    emptyText: String,
    labels: List<String>,
    suggestions: List<String>,
    maxLength: Int,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val tags = labels
    var showDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg)) {
        SectionDivider()
        Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = title, modifier = Modifier.weight(1f))
            TextButton(onClick = { showDialog = true }) { Text("Add $kind") }
        }
        if (tags.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(tag) },
                        label = { Text(tag) },
                        trailingIcon = {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove $kind $tag", modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }
    }
    if (showDialog) {
        TagDialog(
            kind = kind,
            maxLength = maxLength,
            suggestions = suggestions.filterNot { suggestion -> tags.any { it.equals(suggestion, ignoreCase = true) } },
            onAdd = {
                onAdd(it)
                showDialog = false
            },
            onDismiss = { showDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagDialog(kind: String, maxLength: Int, suggestions: List<String>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val matching = suggestions.filter { it.contains(text.trim(), ignoreCase = true) }.take(8)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a $kind") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(maxLength) },
                    modifier = Modifier.focusRequester(focusRequester),
                    label = { Text(kind.replaceFirstChar { it.uppercase() }) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onAdd(text) })
                )
                if (matching.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        matching.forEach { suggestion ->
                            SuggestionChip(onClick = { onAdd(suggestion) }, label = { Text(suggestion) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(text) }, enabled = text.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Which printing the reader has. Until they choose, the details and page count
 * are Open Library's default edition, which may not match the copy in hand.
 */
@Composable
private fun YourEdition(entry: LibraryEntry, onChoose: (() -> Unit)?, onSetFormat: (BookFormat) -> Unit) {
    val edition = entry.edition
    Column(
        modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg, bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        SectionDivider()
        Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = "Your edition", modifier = Modifier.weight(1f))
            if (onChoose != null) {
                TextButton(onClick = onChoose) { Text(if (edition == null) "Choose" else "Change") }
            }
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm)) {
            BookFormat.entries.forEachIndexed { index, format ->
                SegmentedButton(
                    selected = entry.format == format,
                    onClick = { onSetFormat(format) },
                    shape = SegmentedButtonDefaults.itemShape(index, BookFormat.entries.size)
                ) { Text(format.label) }
            }
        }
        if (edition == null) {
            if (onChoose != null) {
                Text(
                    text = "Showing Open Library's usual edition. Choose yours so the cover and page count match your copy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(text = edition.summary.ifEmpty { "Chosen edition" }, style = MaterialTheme.typography.titleSmall)
            val facts = listOfNotNull(edition.pageCount?.let { "$it pages" }, edition.languageName, edition.isbn?.let { "ISBN $it" })
            if (facts.isNotEmpty()) {
                Text(
                    text = facts.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

/**
 * Up next, Owned and Favourite: facts about the reader's copy that sit beside
 * the shelf rather than replace it. Up next only applies before reading starts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfExtras(
    entry: LibraryEntry,
    onToggleUpNext: () -> Unit,
    onToggleOwned: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val canQueue = entry.status != ReadingStatus.READING && entry.status != ReadingStatus.FINISHED
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (canQueue) {
            ToggleChip(
                label = "Up next",
                selected = entry.isUpNext,
                icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                selectedIcon = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                onClick = onToggleUpNext
            )
        }
        ToggleChip(
            label = "Owned",
            selected = entry.isOwned,
            icon = Icons.Outlined.Inventory2,
            selectedIcon = Icons.Filled.Inventory2,
            onClick = onToggleOwned
        )
        ToggleChip(
            label = "Favourite",
            selected = entry.isFavorite,
            icon = Icons.Outlined.FavoriteBorder,
            selectedIcon = Icons.Filled.Favorite,
            onClick = onToggleFavorite
        )
    }
}

@Composable
private fun ToggleChip(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    selectedIcon: ImageVector,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = if (selected) selectedIcon else icon,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize)
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

/** The reader's own mood tags and pace, which feed the Stats screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeelSection(
    entry: LibraryEntry,
    onToggleMood: (Mood) -> Unit,
    onSelectPace: (Pace) -> Unit,
    help: MoodHelp
) {
    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg, bottom = Spacing.lg)) {
        SectionDivider()
        Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = "How it felt", modifier = Modifier.weight(1f))
            if (help.isAvailable) {
                TextButton(onClick = help.onSuggest, enabled = !help.isLoading) {
                    Text(if (help.isLoading) "Thinking..." else "Suggest")
                }
            }
        }
        help.suggestion?.let { suggestion ->
            MoodSuggestionCard(suggestion = suggestion, onAccept = help.onAccept, onDismiss = help.onDismiss)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Mood.entries.forEach { mood ->
                val selected = mood in entry.moods
                FilterChip(
                    selected = selected,
                    onClick = { onToggleMood(mood) },
                    label = { Text(mood.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
        Eyebrow(text = "Pace", modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.xs))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Pace.entries.forEachIndexed { index, pace ->
                SegmentedButton(
                    selected = entry.pace == pace,
                    onClick = { onSelectPace(pace) },
                    shape = SegmentedButtonDefaults.itemShape(index, Pace.entries.size)
                ) {
                    Text(pace.label)
                }
            }
        }
    }
}

/** The AI mood helper's state and actions, bundled so FeelSection takes one argument. */
private class MoodHelp(
    val isAvailable: Boolean,
    val isLoading: Boolean,
    val suggestion: MoodSuggestion?,
    val onSuggest: () -> Unit,
    val onAccept: () -> Unit,
    val onDismiss: () -> Unit
)

/** A guess, clearly labelled as one; nothing changes until the reader accepts it. */
@Composable
private fun MoodSuggestionCard(suggestion: MoodSuggestion, onAccept: () -> Unit, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.sm)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        Eyebrow(text = "AI suggestion")
        val parts = listOfNotNull(
            suggestion.moods.joinToString(", ") { it.label }.ifEmpty { null },
            suggestion.pace?.let { "${it.label} pace" }
        )
        Text(parts.joinToString("  ·  "), style = MaterialTheme.typography.bodyLarge)
        Text(
            "A guess from the book's description. Keep it only if it matches how it felt to you.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TextButton(onClick = onAccept) { Text("Use these") }
            TextButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
