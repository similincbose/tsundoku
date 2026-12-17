package app.tsundoku.book.reader.ui.library

import app.tsundoku.book.reader.ui.covers.PrefetchCovers
import app.tsundoku.book.reader.utils.CoverUrls
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.Dialogs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.components.BookRow
import app.tsundoku.book.reader.ui.components.BookTile
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.bleed
import app.tsundoku.book.reader.ui.components.fullWidthItem
import app.tsundoku.book.reader.ui.components.ReadingProgressBar
import app.tsundoku.book.reader.ui.components.ScreenHeader
import app.tsundoku.book.reader.ui.components.StatusSheet
import app.tsundoku.book.reader.ui.theme.Spacing

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onBookClick: (String) -> Unit,
    onHistoryClick: () -> Unit,
    onFindBooksClick: () -> Unit
) {
    val state by viewModel.uiState
    var sheetEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    val analytics = LocalAnalytics.current
    val openShelfSheet: (LibraryEntry) -> Unit = {
        analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.SHELF)
        sheetEntry = it
    }
    val entries = state.entries
    // The whole library, so it also has its covers offline
    PrefetchCovers(state.allEntries) { CoverUrls.prefetchable(it.book.coverId, it.book.coverUrl) }

    LazyVerticalGrid(
        columns = if (state.isGrid) GridCells.Adaptive(minSize = 104.dp) else GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (state.isGrid) Spacing.screen else 0.dp,
            end = if (state.isGrid) Spacing.screen else 0.dp,
            bottom = Spacing.bottomBarClearance
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(if (state.isGrid) Spacing.lg else 0.dp)
    ) {
        fullWidthItem {
            ScreenHeader(
                title = "Library",
                eyebrow = "${state.allEntries.size} ${if (state.allEntries.size == 1) "book" else "books"}",
                horizontalInset = if (state.isGrid) 0.dp else Spacing.screen
            ) {
                IconButton(onClick = onHistoryClick) {
                    Icon(Icons.Outlined.History, contentDescription = "Reading history")
                }
                Box {
                    IconButton(onClick = {
                        analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.SORT)
                        showSortMenu = true
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = {
                        analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.SORT)
                        showSortMenu = false
                    }) {
                        LibraryViewModel.SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        color = if (order == state.sortOrder) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    viewModel.onSortSelected(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = viewModel::toggleLayout) {
                    Icon(
                        imageVector = if (state.isGrid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                        contentDescription = if (state.isGrid) "Show as list" else "Show as grid"
                    )
                }
            }
        }

        fullWidthItem {
            FilterRow(
                options = state.filterOptions,
                selected = state.filter,
                countFor = state::countFor,
                onSelect = viewModel::onFilterSelected,
                isInPaddedGrid = state.isGrid
            )
        }

        when {
            state.isLoading -> Unit

            state.allEntries.isEmpty() -> fullWidthItem {
                EmptyState(
                    title = "No books yet",
                    message = "Books you save from Search or Discover appear here and stay available offline.",
                    primaryActionLabel = "Find a book",
                    onPrimaryAction = onFindBooksClick
                )
            }

            entries.isEmpty() -> fullWidthItem {
                EmptyState(
                    title = "Nothing here yet",
                    message = when (state.filter) {
                        LibraryFilter.UpNext -> "Line up to ${LibraryEntry.UP_NEXT_LIMIT} books to read next with Up next on a book's page."
                        LibraryFilter.Owned -> "Mark the books you own with Owned on a book's page."
                        LibraryFilter.Favorites -> "Tap Favourite on a book's page to keep it here."
                        LibraryFilter.FiveStars -> "Books you rate five stars collect here."
                        is LibraryFilter.Tag -> "No books are tagged ${state.filter.label} any more."
                        else -> "No books are on ${state.filter.label} right now."
                    }
                )
            }

            state.isGrid -> items(entries, key = { it.workKey }) { entry ->
                BookTile(
                    title = entry.book.title,
                    author = entry.book.authorLine,
                    coverId = entry.book.coverId,
                    isbn = entry.book.isbn,
                    coverUrl = entry.book.coverUrl,
                    onClick = { onBookClick(entry.workKey) },
                    footer = { GridFooter(entry = entry, onMore = { sheetEntry = entry }) }
                )
            }

            else -> items(entries, key = { it.workKey }) { entry ->
                BookRow(
                    title = entry.book.title,
                    author = entry.book.authorLine,
                    coverId = entry.book.coverId,
                    isbn = entry.book.isbn,
                    coverUrl = entry.book.coverUrl,
                    meta = listOfNotNull(
                        entry.status.label,
                        entry.progressPercent?.takeIf { entry.status == ReadingStatus.READING }?.let { "$it%" }
                    ).joinToString("  ·  "),
                    onClick = { onBookClick(entry.workKey) },
                    supporting = {
                        val fraction = entry.progressPercent
                        if (entry.status == ReadingStatus.READING && fraction != null) {
                            ReadingProgressBar(fraction = fraction / 100f, modifier = Modifier.padding(top = Spacing.xxs))
                        }
                    },
                    trailing = {
                        // Lifted so the icon sits on the title's first line; the 48dp target stays whole
                        IconButton(onClick = { openShelfSheet(entry) }, modifier = Modifier.offset(y = (-13).dp)) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Change shelf")
                        }
                    }
                )
            }
        }
    }

    sheetEntry?.let { entry ->
        StatusSheet(
            current = entry.status,
            onSelect = {
                viewModel.setStatus(entry.workKey, it)
                sheetEntry = null
            },
            onDismiss = {
                analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.SHELF)
                sheetEntry = null
            }
        )
    }
}

@Composable
private fun FilterRow(
    options: List<LibraryFilter>,
    selected: LibraryFilter,
    countFor: (LibraryFilter) -> Int,
    onSelect: (LibraryFilter) -> Unit,
    isInPaddedGrid: Boolean
) {
    val rowState = rememberLazyListState()
    // A filter opened from a link (Up next, Owned) can sit past the screen edge;
    // bring it into view so the reader sees why the list is narrowed
    LaunchedEffect(selected) {
        val index = options.indexOf(selected)
        val isVisible = rowState.layoutInfo.visibleItemsInfo.any {
            it.index == index && it.offset >= 0 && it.offset + it.size <= rowState.layoutInfo.viewportEndOffset
        }
        if (index > 0 && !isVisible) rowState.animateScrollToItem(index)
    }
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier
            .then(if (isInPaddedGrid) Modifier.bleed(Spacing.screen) else Modifier.fillMaxWidth())
            .padding(bottom = Spacing.xs)
    ) {
        items(options, key = { it.key }) { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text("${filter.label}  ${countFor(filter)}") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    }
}

@Composable
private fun GridFooter(entry: LibraryEntry, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val percent = entry.progressPercent
        if (entry.status == ReadingStatus.READING && percent != null) {
            ReadingProgressBar(fraction = percent / 100f, modifier = Modifier.weight(1f))
        } else {
            Text(
                text = entry.status.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.weight(1f)
            )
        }
        IconButton(onClick = onMore, modifier = Modifier.size(28.dp)) {
            Icon(
                Icons.Outlined.MoreVert,
                contentDescription = "Change shelf",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline
            )
        }
    }
}

