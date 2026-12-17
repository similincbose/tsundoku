package app.tsundoku.book.reader.ui.discover

import app.tsundoku.book.reader.ui.covers.PrefetchCovers
import app.tsundoku.book.reader.utils.CoverUrls
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.trackedBookClick
import kotlin.time.Instant
import kotlin.time.Clock
import app.tsundoku.book.reader.utils.DateLabels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.data.repo.BookRepository.TrendingPeriod
import app.tsundoku.book.reader.ui.components.BookTile
import app.tsundoku.book.reader.ui.components.ErrorState
import app.tsundoku.book.reader.ui.components.bleed
import app.tsundoku.book.reader.ui.components.fullWidthItem
import app.tsundoku.book.reader.ui.components.ScreenHeader
import app.tsundoku.book.reader.ui.theme.Spacing

private const val LOAD_MORE_THRESHOLD = 6

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onBookClick: (String) -> Unit
) {
    val state by viewModel.uiState
    val gridState = rememberLazyGridState()
    val openTrending = trackedBookClick(Sources.DISCOVER_TRENDING, onBookClick)
    val openSubject = trackedBookClick(Sources.DISCOVER_SUBJECT, onBookClick)

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= gridState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(shouldLoadMore, state.subjectBooks.books.size) {
        if (shouldLoadMore && state.subjectBooks.books.isNotEmpty()) viewModel.loadMoreSubject()
    }

    PrefetchCovers(state.trending.books) { CoverUrls.prefetchable(it.coverId, it.coverUrl) }
    PrefetchCovers(state.subjectBooks.books) { CoverUrls.prefetchable(it.coverId, it.coverUrl) }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.bottomBarClearance),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        fullWidthItem {
            // The grid already insets its content, so the header adds none of its own
            ScreenHeader(title = "Discover", eyebrow = "From Open Library", horizontalInset = 0.dp)
        }

        fullWidthItem {
            TrendingSection(
                period = state.trendingPeriod,
                section = state.trending,
                onPeriodSelected = viewModel::onTrendingPeriodSelected,
                onRetry = viewModel::retryTrending,
                onBookClick = openTrending
            )
        }

        fullWidthItem {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Browse by subject", style = MaterialTheme.typography.titleLarge)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    contentPadding = PaddingValues(horizontal = Spacing.screen),
                    modifier = Modifier.bleed(Spacing.screen)
                ) {
                    items(state.subjects, key = { it.slug }) { subject ->
                        FilterChip(
                            selected = subject == state.selectedSubject,
                            onClick = { viewModel.onSubjectSelected(subject) },
                            label = { Text(subject.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        val subject = state.subjectBooks
        when {
            subject.isLoading -> fullWidthItem { LoadingBlock() }
            subject.error != null -> fullWidthItem { ErrorState(error = subject.error, onRetry = viewModel::retrySubject) }
            else -> {
                subject.savedAtMillis?.let { fullWidthItem { SavedListNote(it) } }
                items(subject.books, key = { "subject-${it.workKey}" }) { book ->
                    BookTile(
                        title = book.title,
                        author = book.authorLine,
                        coverId = book.coverId,
                        isbn = book.isbn,
                        coverUrl = book.coverUrl,
                        onClick = { openSubject(book.workKey) }
                    )
                }
                if (state.isLoadingMoreSubject) {
                    fullWidthItem { LoadingBlock(height = 64) }
                }
            }
        }
    }
}

@Composable
private fun TrendingSection(
    period: TrendingPeriod,
    section: DiscoverViewModel.SectionState,
    onPeriodSelected: (TrendingPeriod) -> Unit,
    onRetry: () -> Unit,
    onBookClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text("Trending", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "What Open Library readers are opening",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            TrendingPeriod.entries.forEach { option ->
                TextButton(onClick = { onPeriodSelected(option) }, contentPadding = PaddingValues(horizontal = Spacing.xs)) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (option == period) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
        section.savedAtMillis?.let { SavedListNote(it) }
        when {
            section.isLoading -> LoadingBlock(height = 220)
            section.error != null -> ErrorState(error = section.error, onRetry = onRetry)
            else -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                contentPadding = PaddingValues(horizontal = Spacing.screen),
                modifier = Modifier.bleed(Spacing.screen)
            ) {
                items(section.books, key = { "trending-${it.workKey}" }) { book ->
                    BookTile(
                        title = book.title,
                        author = book.authorLine,
                        coverId = book.coverId,
                        isbn = book.isbn,
                        coverUrl = book.coverUrl,
                        onClick = { onBookClick(book.workKey) },
                        width = 120.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingBlock(height: Int = 160) {
    Box(Modifier.fillMaxWidth().height(height.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}


/** Says the list on screen is a saved copy, because Open Library couldn't be reached. */
@Composable
private fun SavedListNote(savedAtMillis: Long) {
    val savedAt = Instant.fromEpochMilliseconds(savedAtMillis)
    Text(
        text = "Offline. Showing the list saved ${DateLabels.ago(savedAt, Clock.System.now())}.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.outline
    )
}
