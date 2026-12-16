package app.tsundoku.book.reader.ui.stats

import app.tsundoku.book.reader.analytics.Dialogs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.GoalProgress
import app.tsundoku.book.reader.data.models.LibraryEntry.Companion.roundToQuarter
import app.tsundoku.book.reader.data.models.MonthlyCount
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.ui.components.EmptyState
import app.tsundoku.book.reader.ui.components.Eyebrow
import app.tsundoku.book.reader.ui.components.ReadingProgressBar
import app.tsundoku.book.reader.ui.components.ScreenHeader
import app.tsundoku.book.reader.ui.components.formatRating
import app.tsundoku.book.reader.ui.theme.FigureStyle
import app.tsundoku.book.reader.ui.theme.Spacing
import app.tsundoku.book.reader.utils.Durations
import app.tsundoku.book.reader.utils.DateLabels

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onHistoryClick: () -> Unit,
    onJournalClick: () -> Unit,
    onFindBooksClick: () -> Unit
) {
    val state by viewModel.uiState
    val stats = state.stats
    val analytics = LocalAnalytics.current
    var showGoalDialog by remember { mutableStateOf(false) }
    val period = stats.selectedYear?.let { "in $it" } ?: "all time"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.bottomBarClearance)
    ) {
        ScreenHeader(title = "Statistics", eyebrow = "From your library")

        if (!state.isLoading && state.libraryCount == 0) {
            EmptyState(
                title = "Nothing to count yet",
                message = "Statistics are worked out from the books you track. Add one to get started.",
                icon = Icons.Outlined.Insights,
                primaryActionLabel = "Find a book",
                onPrimaryAction = onFindBooksClick
            )
            return@Column
        }

        YearPicker(years = stats.availableYears, selected = stats.selectedYear, onSelect = viewModel::selectYear)

        GoalCard(
            year = state.goalYear,
            isCurrentYear = state.goalYear == stats.currentYear,
            goal = state.goal,
            pageGoal = state.pageGoal,
            onEdit = {
                analytics.log(Events.DIALOG_SHOWN, Params.DIALOG to Dialogs.GOALS)
                showGoalDialog = true
            },
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs)
        )

        Column(
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            FigureRow(
                first = stats.finishedInPeriod.toString() to "Finished $period",
                second = stats.pagesInPeriod.toString() to "Pages $period"
            )
            FigureRow(
                first = (stats.averageRating?.let { formatRating(roundToQuarter(it)) } ?: "–") to "Average rating",
                second = stats.genreCount.toString() to "Genres read"
            )
            FigureRow(
                first = stats.currentlyReading.toString() to "Currently reading",
                second = stats.wantToRead.toString() to "Want to read"
            )
            FigureRow(
                first = state.streak.current.toString() to "Day streak now",
                second = state.streak.longest.toString() to "Longest streak"
            )
            if (stats.minutesInPeriod > 0) {
                FigureRow(
                    first = Durations.minutes(stats.minutesInPeriod) to "Listened $period",
                    second = null
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        MonthlySection(
            months = stats.monthlyFinished,
            title = stats.selectedYear?.toString() ?: "Last ${ReadingStats.ACTIVITY_MONTHS} months",
            hasActivity = stats.hasActivity
        )

        Row(
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            OutlinedButton(onClick = onHistoryClick) { Text("History") }
            OutlinedButton(onClick = onJournalClick) { Text("Journal") }
        }

        TagSection(
            title = "Star ratings",
            caption = "Books finished $period, by how many stars you gave",
            emptyHint = "Rate the books you finish to see how your ratings spread.",
            rows = if (stats.hasRatings) {
                (5 downTo 1).map { stars -> (if (stars == 1) "1 star" else "$stars stars") to stats.ratingDistribution[stars - 1] }
            } else {
                emptyList()
            }
        )
        TagSection(
            title = "Moods",
            caption = "How your finished books felt, from the moods you tagged",
            emptyHint = "Tag moods on a book you've read, under How it felt on its page.",
            rows = stats.moods.map { it.tag to it.count }
        )
        TagSection(
            title = "Pace",
            caption = "Slow, medium or fast, as you felt it",
            emptyHint = "Choose a pace on a book you've read to see your mix.",
            rows = stats.paces.map { it.tag.label to it.count }
        )
        TagSection(
            title = "Book lengths",
            caption = "Books finished $period, by page count",
            emptyHint = "Finished books with a known page count will appear here.",
            rows = stats.lengths.map { it.tag to it.count }
        )
        TagSection(
            title = "Most read authors",
            caption = "Authors you finished more than one book by",
            emptyHint = "No author appears more than once $period yet.",
            rows = stats.topAuthors.map { it.tag to it.count }
        )
        TagSection(
            title = "Top genres",
            caption = "The subjects Open Library lists for your finished books",
            emptyHint = "Finish a book and its genres will appear here.",
            rows = stats.genres.map { it.tag to it.count }
        )
    }

    if (showGoalDialog) {
        GoalDialog(
            year = state.goalYear,
            currentBooks = state.goal?.goal,
            currentPages = state.pageGoal?.goal,
            onSave = { books, pages ->
                viewModel.setGoals(books, pages)
                showGoalDialog = false
            },
            onDismiss = {
                analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.GOALS)
                showGoalDialog = false
            }
        )
    }
}

/** Years with reading, newest first, then all time. */
@Composable
private fun YearPicker(years: List<Int>, selected: Int?, onSelect: (Int?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xs)
    ) {
        items(years, key = { it }) { year ->
            YearChip(label = year.toString(), selected = selected == year) { onSelect(year) }
        }
        item(key = "all") { YearChip(label = "All time", selected = selected == null) { onSelect(null) } }
    }
}

@Composable
private fun YearChip(label: String, selected: Boolean, onClick: () -> Unit) {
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

@Composable
private fun FigureRow(first: Pair<String, String>, second: Pair<String, String>?) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Figure(value = first.first, label = first.second, modifier = Modifier.weight(1f))
        if (second != null) Figure(value = second.first, label = second.second, modifier = Modifier.weight(1f))
        else Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = value, style = FigureStyle)
        Eyebrow(text = label)
    }
}

/**
 * The year's goals with a steady-pace check, or an invitation to set one.
 * "On track" compares progress with spreading the goal evenly over the year,
 * so 24 books expects 2 by the end of January; a past year is judged whole.
 */
@Composable
private fun GoalCard(
    year: Int,
    isCurrentYear: Boolean,
    goal: GoalProgress?,
    pageGoal: GoalProgress?,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        if (goal == null && pageGoal == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Set a $year reading goal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Choose how many books or pages to read and track your pace.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onEdit) { Text("Set goal") }
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(text = "$year goals", modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Edit") }
        }
        goal?.let { GoalRow(progress = it, unit = "books", isCurrentYear = isCurrentYear) }
        pageGoal?.let { GoalRow(progress = it, unit = "pages", isCurrentYear = isCurrentYear) }
    }
}

@Composable
private fun GoalRow(progress: GoalProgress, unit: String, isCurrentYear: Boolean) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(text = progress.finished.toString(), style = FigureStyle)
            Text(
                text = " of ${progress.goal} $unit",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        ReadingProgressBar(fraction = progress.fraction, height = 6.dp, modifier = Modifier.padding(top = Spacing.xs))
        val single = unit.removeSuffix("s")
        fun amount(count: Int) = "$count ${if (count == 1) single else unit}"
        Text(
            text = when {
                progress.isReached -> "Goal reached."
                !isCurrentYear -> "${amount(progress.goal - progress.finished)} short of the goal"
                progress.aheadBy > 0 -> "${amount(progress.aheadBy)} ahead of a steady pace"
                progress.aheadBy == 0 -> "On track"
                else -> "${amount(-progress.aheadBy)} behind a steady pace"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs)
        )
    }
}

@Composable
private fun GoalDialog(
    year: Int,
    currentBooks: Int?,
    currentPages: Int?,
    onSave: (Int?, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    // Cursor at the end so the keyboard's delete key edits the current goal
    fun fieldOf(value: Int?) = value?.toString().orEmpty().let { TextFieldValue(it, selection = TextRange(it.length)) }
    var books by remember { mutableStateOf(fieldOf(currentBooks)) }
    var pages by remember { mutableStateOf(fieldOf(currentPages)) }
    val focusRequester = remember { FocusRequester() }
    // The dialog exists to type numbers, so the keyboard opens with it
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val bookValue = books.text.toIntOrNull()
    val pageValue = pages.text.toIntOrNull()
    val booksValid = books.text.isBlank() || (bookValue != null && bookValue in 1..AppPreference.MAX_READING_GOAL)
    val pagesValid = pages.text.isBlank() || (pageValue != null && pageValue in 1..AppPreference.MAX_PAGES_GOAL)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$year reading goals") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = books,
                    onValueChange = { books = it.copy(text = it.text.filter(Char::isDigit).take(3)) },
                    modifier = Modifier.focusRequester(focusRequester),
                    label = { Text("Books to finish") },
                    singleLine = true,
                    isError = !booksValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                )
                OutlinedTextField(
                    value = pages,
                    onValueChange = { pages = it.copy(text = it.text.filter(Char::isDigit).take(6)) },
                    label = { Text("Pages to read") },
                    singleLine = true,
                    isError = !pagesValid,
                    supportingText = { Text("Leave either empty to have no goal for it") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (booksValid && pagesValid) onSave(bookValue, pageValue) })
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(bookValue, pageValue) }, enabled = booksValid && pagesValid) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Books or pages finished per month, switchable. */
@Composable
private fun MonthlySection(months: List<MonthlyCount>, title: String, hasActivity: Boolean) {
    var showPages by remember { mutableStateOf(false) }
    val analytics = LocalAnalytics.current
    Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(if (showPages) "Pages read" else "Books finished", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.width(168.dp)) {
                listOf(false, true).forEachIndexed { index, pages ->
                    SegmentedButton(
                        selected = showPages == pages,
                        onClick = {
                            if (showPages != pages) analytics.log(Events.STATS_CHART_CHANGED, Params.UNIT to if (pages) "pages" else "books")
                            showPages = pages
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        icon = {}
                    ) { Text(if (pages) "Pages" else "Books", style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        ActivityChart(
            months = months,
            value = { if (showPages) it.pages else it.count },
            unit = if (showPages) "pages" else "finished",
            modifier = Modifier.padding(top = Spacing.lg)
        )
        if (!hasActivity) {
            Text(
                text = "Finish a book and it will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = Spacing.sm)
            )
        }
    }
}

/** Twelve plain bars, one per month. Simple enough that no charting library is needed. */
@Composable
private fun ActivityChart(
    months: List<MonthlyCount>,
    value: (MonthlyCount) -> Int,
    unit: String,
    modifier: Modifier = Modifier
) {
    val max = (months.maxOfOrNull(value) ?: 0).coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth().height(160.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        months.forEach { month ->
            val amount = value(month)
            val fraction by animateFloatAsState(
                targetValue = amount / max.toFloat(),
                animationSpec = tween(600),
                label = "monthBar"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics { contentDescription = "${DateLabels.monthName(month.month)} ${month.year}: $amount $unit" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                if (amount > 0) {
                    Text(
                        // Pages can run to thousands; a short form keeps the label over its bar
                        text = shortAmount(amount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .fillMaxHeight(fraction.coerceAtLeast(0.02f))
                        .background(
                            color = if (amount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                        )
                )
                Text(
                    text = DateLabels.shortMonth(month.month).take(1),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = Spacing.xxs)
                )
            }
        }
    }
}

/** A titled list of tags, each with a bar scaled to the most common one. */
@Composable
private fun TagSection(title: String, caption: String, emptyHint: String, rows: List<Pair<String, Int>>) {
    Column(modifier = Modifier.padding(horizontal = Spacing.screen)) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = Spacing.lg),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            text = if (rows.isEmpty()) emptyHint else caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val max = (rows.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
        Column(
            modifier = Modifier.padding(top = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            rows.forEach { (label, count) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(156.dp)
                    )
                    ReadingProgressBar(
                        fraction = count / max.toFloat(),
                        height = 8.dp,
                        modifier = Modifier.weight(1f).padding(horizontal = Spacing.sm)
                    )
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(24.dp)
                    )
                }
            }
        }
    }
}

/** 2553 → "2.6k", 12400 → "12k", 950 → "950": short enough to sit over a chart bar. */
internal fun shortAmount(amount: Int): String = when {
    amount < 1000 -> amount.toString()
    amount < 10_000 -> {
        val tenths = (amount + 50) / 100
        if (tenths % 10 == 0) "${tenths / 10}k" else "${tenths / 10}.${tenths % 10}k"
    }
    else -> "${(amount + 500) / 1000}k"
}
