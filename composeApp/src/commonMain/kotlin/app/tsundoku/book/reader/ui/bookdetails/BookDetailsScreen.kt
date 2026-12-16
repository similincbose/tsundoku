package app.tsundoku.book.reader.ui.bookdetails

import app.tsundoku.book.reader.ui.components.rememberLinkOpener
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.analytics.Actions
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.eventParams
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.trackedBookClick
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.BookFormat
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.ContentWarnings
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.models.SeriesLabel
import app.tsundoku.book.reader.data.models.StoreInfo
import app.tsundoku.book.reader.data.models.StoreLink
import app.tsundoku.book.reader.data.models.StoreLinks
import app.tsundoku.book.reader.data.models.isGoogleBooksKey
import app.tsundoku.book.reader.data.models.isManualKey
import app.tsundoku.book.reader.data.models.isOpenLibraryKey
import app.tsundoku.book.reader.data.models.toGoogleVolumeId
import app.tsundoku.book.reader.data.models.withEdition
import app.tsundoku.book.reader.data.repo.MoodSuggestion
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.BookTile
import app.tsundoku.book.reader.ui.components.CoverViewer
import app.tsundoku.book.reader.ui.components.ErrorState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.NotesSheet
import app.tsundoku.book.reader.ui.components.RatingFineTune
import app.tsundoku.book.reader.ui.components.RatingPicker
import app.tsundoku.book.reader.ui.components.RatingStars
import app.tsundoku.book.reader.ui.components.formatRating
import app.tsundoku.book.reader.ui.components.ReadingProgressSummary
import app.tsundoku.book.reader.ui.components.StatusSheet
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.ui.theme.raisedSurface
import app.tsundoku.book.reader.utils.CoverUrls
import app.tsundoku.book.reader.utils.DateLabels

private const val COLLAPSED_DESCRIPTION_LINES = 6

/** The strip behind the floating back and menu buttons: their 48 dp, padding, and a fade. */
private val FLOATING_HEADER_HEIGHT = 80.dp

/** Room above the hero so the cover clears the floating buttons (48 dp plus their padding). */
private val HERO_TOP_CLEARANCE = 64.dp

private val HERO_COVER_WIDTH = 96.dp

/** The label column of the "your copy" rows: wide enough for "Warnings" at large font sizes. */
private val COPY_LABEL_WIDTH = 92.dp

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
    var showMenu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val openLink = rememberLinkOpener(viewModel::onLinkFailed)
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
                onChooseShelf = {
                    viewModel.onShelfSheetOpened()
                    showStatusSheet = true
                },
                onOpenTracker = { onOpenTracker(book.workKey) },
                copy = CopyActions(
                    onRatingChange = viewModel::setRating,
                    onSaveNotes = viewModel::saveNotes,
                    onToggleUpNext = viewModel::toggleUpNext,
                    onToggleOwned = viewModel::toggleOwned,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleMood = viewModel::toggleMood,
                    allCustomMoods = state.allCustomMoods,
                    onAddCustomMood = viewModel::addCustomMood,
                    onRemoveCustomMood = viewModel::removeCustomMood,
                    onSelectPace = viewModel::selectPace,
                    allTags = state.allTags,
                    onAddTag = viewModel::addTag,
                    onRemoveTag = viewModel::removeTag,
                    allWarnings = state.allWarnings,
                    onAddWarning = viewModel::addWarning,
                    onRemoveWarning = viewModel::removeWarning,
                    onSetFormat = viewModel::setFormat,
                    // Only Open Library has a list of editions to choose from
                    onChooseEdition = { onChooseEdition(book.workKey) }.takeIf { book.workKey.isOpenLibraryKey }
                ),
                moodHelp = MoodHelp(
                    isAvailable = state.canSuggestMoods,
                    isLoading = state.isSuggestingMoods,
                    suggestion = state.moodSuggestion,
                    onSuggest = viewModel::suggestMoods,
                    onAccept = viewModel::acceptMoodSuggestion,
                    onDismiss = viewModel::dismissMoodSuggestion
                ),
                similarGenre = state.similarGenre,
                similarBooks = state.similarBooks,
                series = state.series,
                storeInfo = state.storeInfo,
                onBuyLinkClick = { link ->
                    viewModel.onBuyLinkOpened(link)
                    openLink(link.store, link.url)
                },
                onBookClick = trackedBookClick(Sources.MORE_LIKE_THIS, onBookClick),
                onEditBook = { onEditBook(book.workKey) }
            )

            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            }

            state.error != null -> ErrorState(
                error = state.error!!,
                onRetry = viewModel::retry,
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
        // behind a menu, away from the everyday choices, and asks first
        if (state.isInLibrary) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(floatingButtonInsets)
                    .padding(Spacing.xs)
            ) {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.background(raisedSurface.copy(alpha = 0.9f), CircleShape)
                ) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, containerColor = raisedSurface) {
                    DropdownMenuItem(
                        text = { Text("Remove from library", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMenu = false
                            viewModel.onRemoveAsked()
                            confirmRemove = true
                        }
                    )
                }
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
            onDismiss = {
                viewModel.onShelfSheetDismissed()
                showStatusSheet = false
            }
        )
    }
    if (confirmRemove && book != null) {
        val keep = {
            viewModel.onRemoveDismissed()
            confirmRemove = false
        }
        val isManual = book.workKey.isManualKey
        AlertDialog(
            onDismissRequest = keep,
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
            dismissButton = { TextButton(onClick = keep) { Text("Keep", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        )
    }
}

/** Everything the reader can change about their copy, bundled so the content takes one argument. */
private class CopyActions(
    val onRatingChange: (Double?) -> Unit,
    val onSaveNotes: (String) -> Unit,
    val onToggleUpNext: () -> Unit,
    val onToggleOwned: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onToggleMood: (Mood) -> Unit,
    val allCustomMoods: List<String>,
    val onAddCustomMood: (String) -> Unit,
    val onRemoveCustomMood: (String) -> Unit,
    val onSelectPace: (Pace) -> Unit,
    val allTags: List<String>,
    val onAddTag: (String) -> Unit,
    val onRemoveTag: (String) -> Unit,
    val allWarnings: List<String>,
    val onAddWarning: (String) -> Unit,
    val onRemoveWarning: (String) -> Unit,
    val onSetFormat: (BookFormat) -> Unit,
    val onChooseEdition: (() -> Unit)?
)

/** Which "your copy" sheet is open. */
private enum class CopySheet { RATING, NOTES, TAGS, FEEL, WARNINGS, EDITION }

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
    copy: CopyActions,
    moodHelp: MoodHelp,
    similarGenre: String?,
    similarBooks: List<BookSummary>,
    series: SeriesLabel?,
    storeInfo: StoreInfo?,
    onBuyLinkClick: (StoreLink) -> Unit,
    onBookClick: (String) -> Unit,
    onEditBook: () -> Unit
) {
    var openSheet by remember { mutableStateOf<CopySheet?>(null) }
    val analytics = LocalAnalytics.current

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.xxl)
    ) {
        item(key = "hero", contentType = "hero") {
            Hero(book = book, series = series, entry = entry, onChooseShelf = onChooseShelf)
        }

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
                    onToggleUpNext = copy.onToggleUpNext,
                    onToggleOwned = copy.onToggleOwned,
                    onToggleFavorite = copy.onToggleFavorite
                )
            }
            item(key = "your-copy", contentType = "your-copy") {
                YourCopy(entry = entry, canChooseEdition = copy.onChooseEdition != null, onOpen = {
                    analytics.log(Events.COPY_SHEET_OPENED, Params.SHEET to it)
                    openSheet = it
                })
            }
        }

        book.description?.let { description ->
            item(key = "description", contentType = "description") { 
                Description(
                    text = description,
                    source = book.descriptionSource,
                    onExpand = { analytics.log(Events.DESCRIPTION_EXPANDED, *book.eventParams()) }
                )
            }
        }

        item(key = "buy", contentType = "buy") { BuyLinks(book = book, storeInfo = storeInfo, onLinkClick = onBuyLinkClick) }

        // Only a book the reader typed in is theirs to correct, and only once it's saved
        item(key = "metadata", contentType = "metadata") { Metadata(book = book, onEdit = onEditBook.takeIf { book.workKey.isManualKey && entry != null }) }

        if (book.subjects.isNotEmpty()) {
            item(key = "subjects", contentType = "subjects") { Subjects(subjects = book.subjects) }
        }

        if (similarGenre != null && similarBooks.isNotEmpty()) {
            item(key = "more-like-this", contentType = "more-like-this") { MoreLikeThis(genre = similarGenre, books = similarBooks, onBookClick = onBookClick) }
        }
    }

    // The entry can vanish while a sheet is open (removed from the library); the sheet goes with it
    val dismiss = { openSheet = null }
    if (entry != null) {
        when (openSheet) {
            CopySheet.RATING -> RatingSheet(rating = entry.rating, onRatingChange = copy.onRatingChange, onDismiss = dismiss)
            CopySheet.NOTES -> NotesSheet(
                bookTitle = book.title,
                initialNotes = entry.notes.orEmpty(),
                onSave = {
                    copy.onSaveNotes(it)
                    dismiss()
                },
                onDismiss = dismiss
            )
            CopySheet.TAGS -> LabelSheet(
                title = "Your tags",
                kind = "tag",
                emptyText = "Group books your own way, like \"book club\" or \"comfort reads\". Tags become Library filters.",
                labels = entry.tags,
                suggestions = copy.allTags,
                maxLength = LibraryEntry.MAX_TAG_LENGTH,
                showAllAsToggles = false,
                onAdd = copy.onAddTag,
                onRemove = copy.onRemoveTag,
                onDismiss = dismiss
            )
            CopySheet.WARNINGS -> LabelSheet(
                title = "Content warnings",
                kind = "warning",
                emptyText = "Note anything worth knowing before reading, for you or anyone you lend it to.",
                labels = entry.contentWarnings,
                suggestions = copy.allWarnings,
                maxLength = ContentWarnings.MAX_LENGTH,
                showAllAsToggles = true,
                onAdd = copy.onAddWarning,
                onRemove = copy.onRemoveWarning,
                onDismiss = dismiss
            )
            CopySheet.FEEL -> FeelSheet(
                entry = entry,
                allCustomMoods = copy.allCustomMoods,
                onToggleMood = copy.onToggleMood,
                onAddCustomMood = copy.onAddCustomMood,
                onRemoveCustomMood = copy.onRemoveCustomMood,
                onSelectPace = copy.onSelectPace,
                help = moodHelp,
                onDismiss = dismiss
            )
            CopySheet.EDITION -> EditionSheet(
                entry = entry,
                onChoose = copy.onChooseEdition?.let { choose ->
                    {
                        dismiss()
                        choose()
                    }
                },
                onSetFormat = copy.onSetFormat,
                onDismiss = dismiss
            )
            null -> Unit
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

/**
 * Cover beside the title rather than above it: the title, facts and shelf fit in
 * the cover's height, so the reader's own data starts on the first screen.
 */
@Composable
private fun Hero(book: Book, series: SeriesLabel?, entry: LibraryEntry?, onChooseShelf: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .statusBarsPadding()
            .padding(top = HERO_TOP_CLEARANCE, bottom = Spacing.lg, start = Spacing.screen, end = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        var showCover by remember { mutableStateOf(false) }
        val analytics = LocalAnalytics.current
        val hasCover = CoverUrls.of(book.coverId, book.isbn, CoverUrls.Size.LARGE, book.coverUrl) != null
        BookCover(
            title = book.title,
            coverId = book.coverId,
            isbn = book.isbn,
            coverUrl = book.coverUrl,
            size = CoverUrls.Size.LARGE,
            elevation = 6.dp,
            modifier = Modifier
                .width(HERO_COVER_WIDTH)
                .then(if (hasCover) Modifier.clickable(onClickLabel = "Enlarge cover") {
                    analytics.log(Events.COVER_ENLARGED, *book.eventParams())
                    showCover = true
                } else Modifier)
        )
        if (showCover) {
            CoverViewer(title = book.title, coverId = book.coverId, isbn = book.isbn, coverUrl = book.coverUrl, onDismiss = { showCover = false })
        }
        Column(modifier = Modifier.weight(1f)) {
            series?.let {
                Text(
                    text = it.text,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = Spacing.xxs)
                )
            }
            Text(text = book.title, style = MaterialTheme.typography.headlineSmall)
            if (book.authors.isNotEmpty()) {
                Text(
                    text = book.authorLine,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.xxs)
                )
            }
            val facts = listOfNotNull(
                book.publicationYear?.toString(),
                book.pageCount?.let { "$it pages" },
                entry?.format?.label
            )
            if (facts.isNotEmpty()) {
                Text(
                    text = facts.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = Spacing.xs)
                )
            }
            if (entry != null) {
                ShelfChip(status = entry.status, onClick = onChooseShelf, modifier = Modifier.padding(top = Spacing.sm))
            }
        }
    }
}

/** The book's shelf, worn as a label that opens the shelf sheet. */
@Composable
private fun ShelfChip(status: ReadingStatus, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = true,
        onClick = onClick,
        label = { Text(status.label) },
        trailingIcon = { Icon(Icons.Outlined.ExpandMore, contentDescription = "Change shelf", modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = modifier
    )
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
 * The back and menu buttons float over the page's top corners: clear of the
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

/**
 * Everything the reader has recorded, one line each. A line shows what's there
 * (or "Add" when nothing is) and opens a sheet to change it, so an empty part
 * costs one row instead of a paragraph of explanation.
 */
@Composable
private fun YourCopy(entry: LibraryEntry, canChooseEdition: Boolean, onOpen: (CopySheet) -> Unit) {
    Column(modifier = Modifier.padding(top = Spacing.xs)) {
        CopyRow(label = "Rating", onClick = { onOpen(CopySheet.RATING) }) {
            val rating = entry.rating
            if (rating == null) {
                AddText()
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    RatingStars(rating = rating, starSize = 18.dp)
                    Text(formatRating(rating), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        CopyRow(label = "Notes", onClick = { onOpen(CopySheet.NOTES) }) {
            SummaryText(entry.notes?.lineSequence()?.firstOrNull { it.isNotBlank() })
        }
        CopyRow(label = "Tags", onClick = { onOpen(CopySheet.TAGS) }) {
            SummaryText(entry.tags.joinToString(", ").ifEmpty { null })
        }
        // Mood and pace only mean something once the reader has opened the book
        if (entry.status != ReadingStatus.WANT_TO_READ) {
            CopyRow(label = "How it felt", onClick = { onOpen(CopySheet.FEEL) }) {
                val parts = listOfNotNull(
                    entry.moodLabels.joinToString(", ").ifEmpty { null },
                    entry.pace?.let { "${it.label} pace" }
                )
                SummaryText(parts.joinToString("  ·  ").ifEmpty { null })
            }
        }
        CopyRow(label = "Warnings", onClick = { onOpen(CopySheet.WARNINGS) }) {
            SummaryText(entry.contentWarnings.joinToString(", ").ifEmpty { null })
        }
        CopyRow(label = "Edition", onClick = { onOpen(CopySheet.EDITION) }) {
            val edition = entry.edition?.summary?.ifEmpty { "Chosen edition" }
                ?: if (canChooseEdition) "Usual edition" else null
            SummaryText(listOfNotNull(entry.format.label, edition).joinToString("  ·  "))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = Spacing.screen))

        val dates = listOfNotNull(
            "Added ${DateLabels.date(entry.dateAdded)}",
            entry.dateStarted?.let { "Started ${DateLabels.date(it)}" },
            entry.dateFinished?.let { "Finished ${DateLabels.date(it)}" }
        )
        Text(
            text = dates.joinToString("  ·  "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.sm)
        )
    }
}

@Composable
private fun CopyRow(label: String, onClick: () -> Unit, value: @Composable () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = Spacing.screen))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClickLabel = "Edit ${label.lowercase()}", onClick = onClick)
                .padding(horizontal = Spacing.screen, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(COPY_LABEL_WIDTH)
            )
            Box(modifier = Modifier.weight(1f)) { value() }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** One line of what the reader recorded, or "Add" when there's nothing yet. */
@Composable
private fun SummaryText(text: String?) {
    if (text == null) {
        AddText()
    } else {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddText() {
    Text(text = "Add", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** Shared frame for the "your copy" sheets: a serif title, the content, then Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CopySheetFrame(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = raisedSurface) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            content()
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

@Composable
private fun RatingSheet(rating: Double?, onRatingChange: (Double?) -> Unit, onDismiss: () -> Unit) {
    CopySheetFrame(title = "Your rating", onDismiss = onDismiss) {
        // Pulled left so the first star lines up with the title despite its touch target
        RatingPicker(rating = rating, onRatingChange = onRatingChange, modifier = Modifier.offset(x = (-12).dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Fine-tune by a quarter star",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            RatingFineTune(rating = rating, onRatingChange = onRatingChange, modifier = Modifier.offset(x = 12.dp))
        }
        if (rating != null) {
            TextButton(onClick = { onRatingChange(null) }, contentPadding = PaddingValues(0.dp)) { Text("Clear rating") }
        }
    }
}

/**
 * The reader's own labels for the book (tags or content warnings). With
 * [showAllAsToggles], every known label is a chip to switch on or off and the
 * field below adds one of the reader's own; otherwise the chosen labels show
 * with a remove icon and suggestions appear as the reader types.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelSheet(
    title: String,
    kind: String,
    emptyText: String,
    labels: List<String>,
    suggestions: List<String>,
    maxLength: Int,
    showAllAsToggles: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    CopySheetFrame(title = title, onDismiss = onDismiss) {
        if (labels.isEmpty()) {
            Text(text = emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showAllAsToggles) {
            // The book's own labels first, so a custom one never hides among the common list
            val options = (labels + suggestions).distinctBy { it.lowercase() }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                options.forEach { option ->
                    val chosen = labels.firstOrNull { it.equals(option, ignoreCase = true) }
                    ChoiceChip(
                        label = option,
                        selected = chosen != null,
                        onClick = { if (chosen != null) onRemove(chosen) else onAdd(option) }
                    )
                }
            }
            AddOwnField(kind = kind, maxLength = maxLength, autoFocus = false, onAdd = onAdd)
        } else {
            if (labels.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    labels.forEach { label ->
                        InputChip(
                            selected = false,
                            onClick = { onRemove(label) },
                            label = { Text(label) },
                            trailingIcon = {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove $kind $label", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }
            var typed by remember { mutableStateOf("") }
            // An empty list means the reader came to add one, so the keyboard is ready
            AddOwnField(kind = kind, maxLength = maxLength, autoFocus = labels.isEmpty(), onAdd = onAdd, onTextChange = { typed = it })
            val matching = suggestions
                .filterNot { suggestion -> labels.any { it.equals(suggestion, ignoreCase = true) } }
                .filter { it.contains(typed.trim(), ignoreCase = true) }
                .take(8)
            if (matching.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    matching.forEach { suggestion ->
                        SuggestionChip(onClick = { onAdd(suggestion) }, label = { Text(suggestion) })
                    }
                }
            }
        }
    }
}

/** A single-line field that adds the reader's own label, mood or warning, then clears. */
@Composable
private fun AddOwnField(
    kind: String,
    maxLength: Int,
    autoFocus: Boolean,
    onAdd: (String) -> Unit,
    onTextChange: (String) -> Unit = {}
) {
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) focusRequester.requestFocus() }
    val add = {
        if (text.isNotBlank()) {
            onAdd(text.trim())
            text = ""
            onTextChange("")
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it.take(maxLength)
            onTextChange(text)
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        label = { Text("Add your own $kind") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            TextButton(onClick = add, enabled = text.isNotBlank()) { Text("Add") }
        }
    )
}

/** An on/off chip in the app's selected colours. */
@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

/**
 * The reader's moods and pace, which feed the Stats screen. The listed moods
 * come first, then the reader's own: the ones on this book, and ones they've
 * used on other books, ready to switch on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeelSheet(
    entry: LibraryEntry,
    allCustomMoods: List<String>,
    onToggleMood: (Mood) -> Unit,
    onAddCustomMood: (String) -> Unit,
    onRemoveCustomMood: (String) -> Unit,
    onSelectPace: (Pace) -> Unit,
    help: MoodHelp,
    onDismiss: () -> Unit
) {
    CopySheetFrame(title = "How it felt", onDismiss = onDismiss) {
        help.suggestion?.let { suggestion ->
            MoodSuggestionCard(suggestion = suggestion, onAccept = help.onAccept, onDismiss = help.onDismiss)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = "Mood", modifier = Modifier.weight(1f))
            if (help.isAvailable) {
                TextButton(onClick = help.onSuggest, enabled = !help.isLoading) {
                    Text(if (help.isLoading) "Thinking..." else "Suggest")
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Mood.entries.forEach { mood ->
                ChoiceChip(label = mood.label, selected = mood in entry.moods, onClick = { onToggleMood(mood) })
            }
            val ownMoods = (entry.customMoods + allCustomMoods).distinctBy { it.lowercase() }
            ownMoods.forEach { mood ->
                val chosen = entry.customMoods.firstOrNull { it.equals(mood, ignoreCase = true) }
                ChoiceChip(
                    label = mood,
                    selected = chosen != null,
                    onClick = { if (chosen != null) onRemoveCustomMood(chosen) else onAddCustomMood(mood) }
                )
            }
        }
        AddOwnField(kind = "mood", maxLength = LibraryEntry.MAX_MOOD_LENGTH, autoFocus = false, onAdd = onAddCustomMood)
        Eyebrow(text = "Pace", modifier = Modifier.padding(top = Spacing.xs))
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

/**
 * Which printing the reader has. Until they choose, the details and page count
 * are Open Library's default edition, which may not match the copy in hand.
 */
@Composable
private fun EditionSheet(entry: LibraryEntry, onChoose: (() -> Unit)?, onSetFormat: (BookFormat) -> Unit, onDismiss: () -> Unit) {
    val edition = entry.edition
    CopySheetFrame(title = "Your edition", onDismiss = onDismiss) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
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
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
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
        if (onChoose != null) {
            OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth()) {
                Text(if (edition == null) "Choose edition" else "Change edition")
            }
        }
    }
}

@Composable
private fun Description(text: String, source: DataSource, onExpand: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var isOverflowing by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg).animateContentSize()) {
        SectionHeading("About this book")
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_DESCRIPTION_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) isOverflowing = it.hasVisualOverflow }
        )
        if (isOverflowing || expanded) {
            TextButton(
                onClick = {
                    if (!expanded) onExpand()
                    expanded = !expanded
                },
                contentPadding = PaddingValues(0.dp)
            ) {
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

/** Shops that may have the book. Google's answer adds an ebook price and corrects the country. */
@Composable
private fun BuyLinks(book: Book, storeInfo: StoreInfo?, onLinkClick: (StoreLink) -> Unit) {
    val country = storeInfo?.country ?: Locale.current.region
    val links = remember(book, storeInfo, country) { StoreLinks.of(book, country, storeInfo?.ebook) }
    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg)) {
        SectionHeading("Buy this book")
        links.forEach { link ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = "Open ${link.store}") {
                        onLinkClick(link)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = link.store,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = link.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = Spacing.xs).size(18.dp)
                )
            }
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
    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.lg)) {
        SectionHeading("Details", action = onEdit?.let { { TextButton(onClick = it) { Text("Edit") } } })
        rows.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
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
    Column(modifier = Modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.md)) {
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
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xs),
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

/** The AI mood helper's state and actions, bundled so the feel sheet takes one argument. */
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

/** A rule, then a serif heading: sections are told apart by their names, not by labels above them. */
@Composable
private fun SectionHeading(text: String, action: (@Composable () -> Unit)? = null) {
    SectionDivider()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
