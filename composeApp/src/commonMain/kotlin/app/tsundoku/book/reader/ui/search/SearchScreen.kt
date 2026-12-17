package app.tsundoku.book.reader.ui.search

import app.tsundoku.book.reader.ui.covers.PrefetchCovers
import app.tsundoku.book.reader.utils.CoverUrls
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.trackedBookClick
import app.tsundoku.book.reader.ui.scanner.BarcodeScannerHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.Subject
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.ui.components.BookRow
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.ErrorState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.ScreenHeader
import app.tsundoku.book.reader.ui.theme.Spacing

private const val LOAD_MORE_THRESHOLD = 5

private val SearchField.label: String
    get() = when (this) {
        SearchField.ALL -> "All"
        SearchField.TITLE -> "Title"
        SearchField.AUTHOR -> "Author"
        SearchField.ISBN -> "ISBN"
    }

private val SearchField.placeholder: String
    get() = when (this) {
        SearchField.ALL -> "Title, author or keyword"
        SearchField.TITLE -> "Book title"
        SearchField.AUTHOR -> "Author name"
        SearchField.ISBN -> "10 or 13 digit ISBN"
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBookClick: (String) -> Unit,
    onAddManually: (title: String, isbn: String) -> Unit
) {
    val state by viewModel.uiState
    val addFromQuery = {
        if (state.field == SearchField.ISBN) onAddManually("", state.query) else onAddManually(state.query, "")
    }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(shouldLoadMore, state.results.size) {
        if (shouldLoadMore && state.results.isNotEmpty()) viewModel.loadMore()
    }

    PrefetchCovers(state.results) { CoverUrls.prefetchable(it.coverId, it.coverUrl) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.scanMessage) {
        state.scanMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeScanMessage()
        }
    }
    val openScanned = trackedBookClick(Sources.SCAN, onBookClick)
    LaunchedEffect(state.openWorkKey) {
        state.openWorkKey?.let {
            viewModel.consumeOpenWorkKey()
            openScanned(it)
        }
    }
    BarcodeScannerHost(active = state.isScanning, onResult = viewModel::onScanResult)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = Spacing.bottomBarClearance)
        ) {
            item { ScreenHeader(title = "Search") }

            item {
                SearchField(
                    query = state.query,
                    field = state.field,
                    onQueryChange = viewModel::onQueryChanged,
                    onClear = viewModel::clearQuery,
                    onScan = {
                        focusManager.clearFocus()
                        viewModel.startScan()
                    },
                    focusRequest = state.focusRequest,
                    onSubmit = {
                        focusManager.clearFocus()
                        viewModel.onSubmit()
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SearchField.entries.forEach { field ->
                        FilterChip(
                            selected = state.field == field,
                            onClick = { viewModel.onFieldChanged(field) },
                            label = { Text(field.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            if (state.isLoading) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.xs),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent
                    )
                }
            }

            when {
                state.showSuggestions -> {
                    item {
                        Suggestions(
                            recentSearches = state.recentSearches,
                            onRecentClick = viewModel::onRecentSearchClick,
                            onClearRecent = viewModel::clearRecentSearches,
                            onSubjectClick = viewModel::onSubjectSuggestionClick
                        )
                    }
                }

                state.error != null -> {
                    item { ErrorState(error = state.error!!, onRetry = viewModel::retry) }
                }

                state.isEmptyResult -> {
                    item {
                        EmptyState(
                            title = if (state.field == SearchField.ISBN) "This edition isn't on Open Library" else "No books found",
                            message = if (state.field == SearchField.ISBN) {
                                "Open Library has no record of ISBN ${state.query}. Regional editions are often missing, " +
                                    "but the book itself is usually listed under another edition."
                            } else {
                                "Try fewer words, check the spelling, or search by author. If no catalogue has it, add it yourself."
                            },
                            icon = Icons.Outlined.SearchOff,
                            primaryActionLabel = if (state.field == SearchField.ISBN) "Search by title" else "Add it yourself",
                            onPrimaryAction = if (state.field == SearchField.ISBN) viewModel::searchByTitleInstead else addFromQuery,
                            secondaryActionLabel = if (state.field == SearchField.ISBN) "Add it yourself" else null,
                            onSecondaryAction = if (state.field == SearchField.ISBN) addFromQuery else null
                        )
                    }
                }

                else -> {
                    state.titleFallback?.let { fallback ->
                        item { TitleFallbackNote(fallback = fallback) }
                    }
                    if (state.hasSearched && state.results.isNotEmpty()) {
                        item {
                            Eyebrow(
                                text = "${state.totalCount} ${if (state.totalCount == 1) "result" else "results"}",
                                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs)
                            )
                        }
                    }
                    items(state.results, key = { it.workKey }, contentType = { "result" }) { book ->
                        val inLibrary = book.workKey in state.libraryKeys
                        BookRow(
                            title = book.title,
                            author = book.authorLine,
                            coverId = book.coverId,
                            isbn = book.isbn,
                            coverUrl = book.coverUrl,
                            meta = book.firstPublishYear?.let { "First published $it" },
                            onClick = {
                                viewModel.onResultOpened(book.workKey)
                                onBookClick(book.workKey)
                            },
                            trailing = {
                                if (inLibrary) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "In your library",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    }
                    if (state.isLoadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(Spacing.md), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                    if (state.loadMoreFailed) {
                        item {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = viewModel::retryLoadMore) { Text("Couldn't load more. Try again") }
                            }
                        }
                    }
                    if (state.hasSearched && state.results.isNotEmpty() && !state.isLoadingMore) {
                        item(key = "add-it-yourself", contentType = "add-it-yourself") {
                            Box(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), contentAlignment = Alignment.Center) {
                                TextButton(onClick = addFromQuery) { Text("Can't find it? Add it yourself") }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SearchField(
    query: String,
    field: SearchField,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onScan: () -> Unit,
    focusRequest: Int,
    onSubmit: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequest) {
        if (focusRequest > 0) focusRequester.requestFocus()
    }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .focusRequester(focusRequester)
            .fillMaxWidth()
            .padding(horizontal = Spacing.screen, vertical = Spacing.xs),
        placeholder = { Text(field.placeholder) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                }
            } else {
                IconButton(onClick = onScan) {
                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan a book's barcode")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Search,
            keyboardType = if (field == SearchField.ISBN) KeyboardType.Number else KeyboardType.Text
        ),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() })
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(
    recentSearches: List<String>,
    onRecentClick: (String) -> Unit,
    onClearRecent: () -> Unit,
    onSubjectClick: (String) -> Unit
) {
    if (recentSearches.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.xs, top = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow(text = "Recent", modifier = Modifier.weight(1f))
            TextButton(onClick = onClearRecent) { Text("Clear") }
        }
        recentSearches.forEach { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen)
            ) {
                TextButton(onClick = { onRecentClick(query) }, contentPadding = PaddingValues(0.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(end = Spacing.sm).size(18.dp)
                    )
                    Text(query, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }

    Eyebrow(
        text = "Browse a subject",
        modifier = Modifier.padding(start = Spacing.screen, top = Spacing.lg, bottom = Spacing.xs)
    )
    FlowRow(
        modifier = Modifier.padding(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Subject.featured.forEach { subject ->
            SuggestionChip(onClick = { onSubjectClick(subject.label) }, label = { Text(subject.label) })
        }
    }
}

/** Says why a scan shows a title search: Open Library lacked the edition, Google Books named the book. */
@Composable
private fun TitleFallbackNote(fallback: SearchViewModel.TitleFallback) {
    val byLine = fallback.hint.authors.firstOrNull()?.let { " by $it" }.orEmpty()
    Text(
        text = "Open Library doesn't list ISBN ${fallback.isbn}, so Google Books identified it as " +
            "${fallback.hint.title}$byLine. Showing Open Library's matches for that title.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screen, vertical = Spacing.xs)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp))
            .padding(Spacing.sm)
    )
}
