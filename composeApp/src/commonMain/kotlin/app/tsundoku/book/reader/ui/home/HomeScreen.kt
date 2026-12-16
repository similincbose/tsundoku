package app.tsundoku.book.reader.ui.home

import app.tsundoku.book.reader.analytics.trackedBookClick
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

private const val FEATURED_READING_COUNT = 3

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
    val openReading = trackedBookClick("home_reading", onBookClick)
    val openUpNext = trackedBookClick("home_up_next", onBookClick)
    val openForYou = trackedBookClick("home_for_you", onBookClick)
    val openWantToRead = trackedBookClick("home_want_to_read", onBookClick)
    val openFinished = trackedBookClick("home_recently_finished", onBookClick)
    val openAdded = trackedBookClick("home_recently_added", onBookClick)
    val openPick = trackedBookClick("home_pick", onBookClick)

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

        item(key = "reading-header", contentType = "section-header") { SectionHeader(title = "Currently reading", modifier = Modifier.padding(top = Spacing.md)) }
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
        items(state.currentlyReading.take(FEATURED_READING_COUNT), key = { "reading-${it.workKey}" }, contentType = { "reading-card" }) { entry ->
            CurrentlyReadingCard(
                entry = entry,
                onClick = { openReading(entry.workKey) },
                onContinue = { onContinueReading(entry.workKey) }
            )
        }
        if (state.currentlyReading.size > FEATURED_READING_COUNT) {
            item(key = "reading-see-all", contentType = "link") {
                Text(
                    text = "See all ${state.currentlyReading.size} in progress",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onSeeShelf(LibraryFilter.Shelf(ReadingStatus.READING)) }
                        .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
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
                viewModel.dismissPick()
                openPick(pick.workKey)
            },
            onPickAgain = viewModel::pickRandom,
            onDismiss = viewModel::dismissPick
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

@Composable
private fun CurrentlyReadingCard(
    entry: LibraryEntry,
    onClick: () -> Unit,
    onContinue: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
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
            Text(
                text = entry.book.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.book.authors.isNotEmpty()) {
                Text(
                    text = entry.book.authorLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            ReadingProgressSummary(
                currentPage = entry.currentPage,
                totalPages = entry.totalPages,
                percent = entry.progressPercent,
                format = entry.format
            )
            Spacer(Modifier.height(Spacing.sm))
            FilledTonalButton(onClick = onContinue, contentPadding = PaddingValues(horizontal = Spacing.md)) {
                Text("Continue reading")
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
