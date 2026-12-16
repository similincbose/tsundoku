package app.tsundoku.book.reader.ui.home

import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Events
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.trackedBookClick
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.data.models.ReadingStreak
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.library.LibraryFilter
import app.tsundoku.book.reader.ui.components.BookCover
import app.tsundoku.book.reader.ui.components.BookTile
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.RatingStars
import app.tsundoku.book.reader.ui.components.ReadingProgressSummary
import app.tsundoku.book.reader.ui.components.ScreenHeader
import app.tsundoku.book.reader.ui.components.SectionHeader
import app.tsundoku.book.reader.ui.theme.Spacing

/** How much of the next book shows at the pager's right edge, so it reads as swipeable. */
private val READING_PAGE_PEEK = 40.dp

/** Past this many books, dots stop fitting and a "2 / 9" count replaces them. */
private const val MAX_PAGE_DOTS = 8

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onBookClick: (String) -> Unit,
    onContinueReading: (String) -> Unit,
    onAddBookClick: () -> Unit,
    onDiscoverClick: () -> Unit,
    onSeeShelf: (LibraryFilter) -> Unit,
    onHistoryClick: () -> Unit,
    onStatsClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val state by viewModel.uiState
    // Coming back hours later should not still say "Good morning"
    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }
    val openReading = trackedBookClick(Sources.HOME_READING, onBookClick)
    val openUpNext = trackedBookClick(Sources.HOME_UP_NEXT, onBookClick)
    val openForYou = trackedBookClick(Sources.HOME_FOR_YOU, onBookClick)
    val openWantToRead = trackedBookClick(Sources.HOME_WANT_TO_READ, onBookClick)
    val openFinished = trackedBookClick(Sources.HOME_RECENTLY_FINISHED, onBookClick)
    val openAdded = trackedBookClick(Sources.HOME_RECENTLY_ADDED, onBookClick)
    val openPick = trackedBookClick(Sources.HOME_PICK, onBookClick)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.bottomBarClearance)
    ) {
        item(key = "header", contentType = "header") {
            ScreenHeader(title = state.greeting, eyebrow = state.todayLabel) {
                IconButton(onClick = onSettingsClick) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        }

        if (state.isLibraryEmpty) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    title = "Your shelf is waiting",
                    message = "Find a book you're reading or one you'd like to, and it will live here - even offline.",
                    primaryActionLabel = "Search",
                    onPrimaryAction = onAddBookClick,
                    secondaryActionLabel = "Discover",
                    onSecondaryAction = onDiscoverClick,
                    modifier = Modifier.padding(top = Spacing.xxl)
                )
            }
            return@LazyColumn
        }

        item(key = "reading-header", contentType = "section-header") {
            val count = state.currentlyReading.size
            SectionHeader(
                title = "Currently reading",
                modifier = Modifier.padding(top = Spacing.md),
                actionLabel = if (count > 1) "See all $count" else null,
                onActionClick = { onSeeShelf(LibraryFilter.Shelf(ReadingStatus.READING)) }.takeIf { count > 1 }
            )
        }
        if (state.currentlyReading.isEmpty() && !state.isLoading) {
            item(key = "reading-empty", contentType = "note") {
                Text(
                    text = if (state.wantToReadCount > 0) {
                        "Nothing open right now. Start something from your list below."
                    } else {
                        "Nothing open right now. Find your next book in Discover."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs)
                )
            }
        }
        if (state.currentlyReading.isNotEmpty()) {
            item(key = "reading-pager", contentType = "reading-pager") {
                CurrentlyReadingPager(
                    entries = state.currentlyReading,
                    onBookClick = openReading,
                    onContinue = onContinueReading
                )
            }
        }

        if (state.upNext.isNotEmpty()) {
            item(key = "up-next", contentType = "shelf") {
                ShelfSection(
                    title = "Up next",
                    actionLabel = "See all ${state.upNext.size}",
                    onActionClick = { onSeeShelf(LibraryFilter.UpNext) },
                    entries = state.upNext,
                    onBookClick = openUpNext
                )
            }
        }

        if (state.forYou != HomeViewModel.ForYou.Hidden) {
            item(key = "for-you", contentType = "for-you") {
                ForYouSection(
                    forYou = state.forYou,
                    onBookClick = openForYou,
                    onRefresh = { viewModel.loadForYou(refresh = true) }
                )
            }
        }

        item(key = "stats", contentType = "stats") {
            StatsStrip(
                stats = state.stats,
                readingGoal = state.readingGoal,
                streak = state.streak,
                onClick = onStatsClick,
                modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.md)
            )
        }

        if (state.wantToRead.isNotEmpty()) {
            item(key = "want-to-read", contentType = "shelf") {
                ShelfSection(
                    title = "Want to read",
                    actionLabel = "See all ${state.wantToReadCount}",
                    onActionClick = { onSeeShelf(LibraryFilter.Shelf(ReadingStatus.WANT_TO_READ)) },
                    entries = state.wantToRead,
                    onBookClick = openWantToRead
                )
            }
            if (state.wantToReadCount > 1) {
                item(key = "pick-one", contentType = "link") {
                    TextButton(
                        onClick = viewModel::pickRandom,
                        modifier = Modifier.padding(horizontal = Spacing.sm)
                    ) {
                        Icon(Icons.Outlined.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Can't decide? Pick one for me")
                    }
                }
            }
        }

        if (state.recentlyFinished.isNotEmpty()) {
            item(key = "recently-finished", contentType = "shelf") {
                ShelfSection(
                    title = "Recently finished",
                    actionLabel = "History",
                    onActionClick = onHistoryClick,
                    entries = state.recentlyFinished,
                    onBookClick = openFinished,
                    showRating = true
                )
            }
        }

        if (state.recentlyAdded.isNotEmpty()) {
            item(key = "recently-added", contentType = "shelf") {
                ShelfSection(
                    title = "Recently added",
                    actionLabel = "Library",
                    onActionClick = { onSeeShelf(LibraryFilter.All) },
                    entries = state.recentlyAdded,
                    onBookClick = openAdded
                )
            }
        }
    }

    state.pick?.let { pick ->
        PickDialog(
            entry = pick,
            onOpen = {
                viewModel.dismissPick(opened = true)
                openPick(pick.workKey)
            },
            onPickAgain = viewModel::pickRandom,
            onDismiss = { viewModel.dismissPick() }
        )
    }
}

/** AI suggestions from the reader's history, each with its reason. */
@Composable
private fun ForYouSection(forYou: HomeViewModel.ForYou, onBookClick: (String) -> Unit, onRefresh: () -> Unit) {
    val items = when (forYou) {
        is HomeViewModel.ForYou.Ready -> forYou.items
        is HomeViewModel.ForYou.Failed -> forYou.fallback
        else -> emptyList()
    }
    Column(modifier = Modifier.padding(top = Spacing.md)) {
        SectionHeader(
            title = "For you",
            actionLabel = if (forYou == HomeViewModel.ForYou.Loading) null else "Refresh",
            onActionClick = onRefresh
        )
        val note = when {
            forYou == HomeViewModel.ForYou.Loading -> "Finding books that fit what you've read..."
            // Say which it is: only a missing connection is the reader's to fix
            forYou is HomeViewModel.ForYou.Failed && forYou.offline && items.isEmpty() ->
                "Suggestions need a connection. Check it and refresh."
            forYou is HomeViewModel.ForYou.Failed && items.isEmpty() ->
                "Suggestions aren't available right now. Try again later."
            forYou is HomeViewModel.ForYou.Failed -> "Showing your last suggestions; new ones couldn't load."
            items.isEmpty() -> "No new suggestions found. Try Refresh."
            else -> "Suggested by AI from your ratings, moods and tags."
        }
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.screen)
        )
        if (items.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                items(items, key = { it.book.workKey }) { item ->
                    BookTile(
                        title = item.book.title,
                        author = item.book.authorLine,
                        coverId = item.book.coverId,
                        isbn = item.book.isbn,
                        coverUrl = item.book.coverUrl,
                        onClick = { onBookClick(item.book.workKey) },
                        width = 132.dp,
                        footer = {
                            Text(
                                text = item.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

/** The book chosen at random, with a way to open it or roll again. */
@Composable
private fun PickDialog(entry: LibraryEntry, onOpen: () -> Unit, onPickAgain: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Read this next?") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                BookCover(
                    title = entry.book.title,
                    coverId = entry.book.coverId,
                    isbn = entry.book.isbn,
                    coverUrl = entry.book.coverUrl,
                    modifier = Modifier.width(72.dp),
                    elevation = 2.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(entry.book.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        entry.book.authorLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onOpen) { Text("Open book") } },
        dismissButton = { TextButton(onClick = onPickAgain) { Text("Pick again") } }
    )
}

/**
 * Every book in progress, one page each, swiped sideways. The next book's edge
 * shows at the right so the row reads as swipeable; dots below say where you are.
 */
@Composable
private fun CurrentlyReadingPager(
    entries: List<LibraryEntry>,
    onBookClick: (String) -> Unit,
    onContinue: (String) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { entries.size })
    val hasMore = entries.size > 1
    val analytics = LocalAnalytics.current
    val count by rememberUpdatedState(entries.size)
    LaunchedEffect(pagerState) {
        // The page it opens on isn't a swipe
        snapshotFlow { pagerState.settledPage }.drop(1).collect { page ->
            analytics.log(Events.READING_SWIPED, Params.POSITION to page + 1, Params.COUNT to count)
        }
    }
    Column(modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = Spacing.screen, end = if (hasMore) READING_PAGE_PEEK + Spacing.screen else Spacing.screen),
            pageSpacing = Spacing.sm,
            verticalAlignment = Alignment.Top,
            key = { entries[it].workKey }
        ) { page ->
            val entry = entries[page]
            CurrentlyReadingCard(
                entry = entry,
                onClick = { onBookClick(entry.workKey) },
                onContinue = { onContinue(entry.workKey) }
            )
        }
        if (hasMore) {
            PageIndicator(
                count = entries.size,
                current = pagerState.currentPage,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.sm)
            )
        }
    }
}

@Composable
private fun PageIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    val description = "Book ${current + 1} of $count"
    if (count > MAX_PAGE_DOTS) {
        Text(
            text = "${current + 1} / $count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.semantics { contentDescription = description }
        )
        return
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val selected = index == current
            Box(
                modifier = Modifier
                    .size(if (selected) 8.dp else 6.dp)
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun CurrentlyReadingCard(
    entry: LibraryEntry,
    onClick: () -> Unit,
    onContinue: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        BookCover(
            title = entry.book.title,
            coverId = entry.book.coverId,
            isbn = entry.book.isbn,
            coverUrl = entry.book.coverUrl,
            modifier = Modifier.width(96.dp),
            elevation = 4.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            // Always two lines tall, so the pager keeps one height as books with short and long titles pass
            Text(
                text = entry.book.title,
                style = MaterialTheme.typography.titleLarge,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.book.authorLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(Spacing.sm))
            ReadingProgressSummary(
                currentPage = entry.currentPage,
                totalPages = entry.totalPages,
                percent = entry.progressPercent,
                format = entry.format
            )
            Spacer(Modifier.height(Spacing.sm))
            FilledTonalButton(onClick = onContinue, contentPadding = PaddingValues(horizontal = Spacing.md)) {
                Text("Continue reading", maxLines = 1)
            }
        }
    }
}

@Composable
private fun StatsStrip(stats: ReadingStats, readingGoal: Int?, streak: ReadingStreak, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Spacing.screen),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        ) {
            if (readingGoal != null) {
                StatFigure(value = "${stats.finishedThisYear}/$readingGoal", label = "${stats.currentYear} goal")
            } else {
                StatFigure(value = stats.finishedThisYear.toString(), label = "This year")
            }
            StatFigure(value = stats.finishedThisMonth.toString(), label = "This month")
            StatFigure(
                value = streak.current.toString(),
                label = if (streak.current == 1) "Day streak" else "Days streak"
            )
            StatFigure(value = stats.pagesRead.toString(), label = "Pages read")
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Spacing.screen),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

/** One of four equal columns, so a long label wraps within its own column instead of running into the next. */
@Composable
private fun RowScope.StatFigure(value: String, label: String) {
    Column(modifier = Modifier.weight(1f).padding(end = Spacing.xs)) {
        Text(text = value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Eyebrow(text = label)
    }
}

@Composable
private fun ShelfSection(
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    entries: List<LibraryEntry>,
    onBookClick: (String) -> Unit,
    showRating: Boolean = false
) {
    Column(modifier = Modifier.padding(top = Spacing.md)) {
        SectionHeader(title = title, actionLabel = actionLabel, onActionClick = onActionClick)
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            items(entries, key = { it.workKey }) { entry ->
                BookTile(
                    title = entry.book.title,
                    author = entry.book.authorLine,
                    coverId = entry.book.coverId,
                    isbn = entry.book.isbn,
                    coverUrl = entry.book.coverUrl,
                    onClick = { onBookClick(entry.workKey) },
                    width = 108.dp,
                    footer = {
                        val rating = entry.rating
                        if (showRating && rating != null) {
                            RatingStars(rating = rating, starSize = 12.dp)
                        }
                    }
                )
            }
        }
    }
}
