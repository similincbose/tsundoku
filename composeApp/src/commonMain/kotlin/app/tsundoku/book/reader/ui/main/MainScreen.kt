package app.tsundoku.book.reader.ui.main

import app.tsundoku.book.reader.analytics.bookParams
import app.tsundoku.book.reader.analytics.CrashKeys
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.analytics.trackedBookClick
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.ui.addbook.AddBookScreen
import app.tsundoku.book.reader.ui.addbook.AddBookViewModel
import app.tsundoku.book.reader.ui.bookdetails.BookDetailsScreen
import app.tsundoku.book.reader.ui.bookdetails.BookDetailsViewModel
import app.tsundoku.book.reader.ui.discover.DiscoverScreen
import app.tsundoku.book.reader.ui.discover.DiscoverViewModel
import app.tsundoku.book.reader.ui.editions.EditionsScreen
import app.tsundoku.book.reader.ui.editions.EditionsViewModel
import app.tsundoku.book.reader.ui.history.HistoryScreen
import app.tsundoku.book.reader.ui.history.HistoryViewModel
import app.tsundoku.book.reader.ui.home.HomeScreen
import app.tsundoku.book.reader.ui.journal.JournalScreen
import app.tsundoku.book.reader.ui.journal.JournalViewModel
import app.tsundoku.book.reader.ui.importer.ImportScreen
import app.tsundoku.book.reader.ui.importer.ImportViewModel
import app.tsundoku.book.reader.ui.home.HomeViewModel
import app.tsundoku.book.reader.ui.library.LibraryScreen
import app.tsundoku.book.reader.ui.library.LibraryFilter
import app.tsundoku.book.reader.ui.library.LibraryViewModel
import app.tsundoku.book.reader.ui.search.SearchScreen
import app.tsundoku.book.reader.ui.search.SearchViewModel
import app.tsundoku.book.reader.ui.settings.SettingsScreen
import app.tsundoku.book.reader.ui.settings.SettingsViewModel
import app.tsundoku.book.reader.ui.stats.StatsScreen
import app.tsundoku.book.reader.ui.stats.StatsViewModel
import app.tsundoku.book.reader.ui.theme.raisedSurface
import app.tsundoku.book.reader.ui.tracker.ReadingTrackerScreen
import app.tsundoku.book.reader.ui.tracker.ReadingTrackerViewModel
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import app.tsundoku.book.reader.ui.backup.DriveAutoBackup
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun MainScreen(
    settingsViewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BookTrackerRoutes.HOME
    val currentTab = BookTrackerTab.entries.firstOrNull { it.route == currentRoute }

    DriveAutoBackup()

    val analytics = LocalAnalytics.current
    // Keyed by the entry, so one book page opened from another still counts
    // and read here, not in the effect: at start-up the effect would see Home early and log it twice
    val shownEntry = backStackEntry
    LaunchedEffect(shownEntry?.id) {
        val screen = BookTrackerRoutes.screenName(shownEntry?.destination?.route ?: return@LaunchedEffect)
        analytics.setCrashKey(CrashKeys.SCREEN, screen)
        analytics.log(Events.SCREEN_VIEW, Params.SCREEN_NAME to screen, Params.SCREEN_CLASS to screen)
    }

    val openBook: (String) -> Unit = { navController.navigate(BookTrackerRoutes.bookDetails(it)) }
    val openTracker: (String, String) -> Unit = { workKey, source ->
        analytics.log(Events.TRACKER_OPENED, Params.SOURCE to source, *bookParams(workKey))
        navController.navigate(BookTrackerRoutes.readingTracker(workKey))
    }
    val openTab: (String) -> Unit = { route -> navController.switchTab(route) }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(modifier = Modifier.weight(1f)) {
            NavHost(
                navController = navController,
                startDestination = BookTrackerRoutes.HOME,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(180)) }
            ) {
                composable(BookTrackerRoutes.HOME) {
                    HomeScreen(
                        viewModel = koinViewModel<HomeViewModel>(),
                        onBookClick = openBook,
                        onContinueReading = { openTracker(it, Sources.HOME) },
                        onAddBookClick = { openTab(BookTrackerRoutes.SEARCH) },
                        onDiscoverClick = { openTab(BookTrackerRoutes.DISCOVER) },
                        onSeeShelf = { filter ->
                            analytics.log(Events.SHELF_LINK_OPENED, Params.FILTER to filter.eventName)
                            navController.switchTab(BookTrackerRoutes.library(filter), restore = false)
                        },
                        onHistoryClick = { navController.navigate(BookTrackerRoutes.HISTORY) },
                        onStatsClick = { openTab(BookTrackerRoutes.STATS) },
                        onSettingsClick = { navController.navigate(BookTrackerRoutes.SETTINGS) }
                    )
                }

                composable(BookTrackerRoutes.DISCOVER) {
                    DiscoverScreen(viewModel = koinViewModel<DiscoverViewModel>(), onBookClick = openBook)
                }

                composable(BookTrackerRoutes.SEARCH) {
                    SearchScreen(
                        viewModel = koinViewModel<SearchViewModel>(),
                        onBookClick = openBook,
                        onAddManually = { title, isbn ->
                            analytics.log(Events.MANUAL_BOOK_STARTED, Params.HAS_TITLE to title.isNotBlank(), Params.HAS_ISBN to isbn.isNotBlank())
                            navController.navigate(BookTrackerRoutes.addBook(title, isbn))
                        }
                    )
                }

                composable(
                    route = BookTrackerRoutes.LIBRARY,
                    arguments = listOf(navArgument("filter") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    })
                ) { entry ->
                    val filter = LibraryFilter.fromKey(entry.arguments?.read { getStringOrNull("filter") })
                    val viewModel = koinViewModel<LibraryViewModel> { parametersOf(filter) }
                    // Arriving from a "See all" link re-targets the filter on an existing instance
                    LaunchedEffect(filter) { if (filter != LibraryFilter.All) viewModel.onFilterSelected(filter) }
                    LibraryScreen(
                        viewModel = viewModel,
                        onBookClick = trackedBookClick(Sources.LIBRARY, openBook),
                        onHistoryClick = { navController.navigate(BookTrackerRoutes.HISTORY) },
                        onFindBooksClick = { openTab(BookTrackerRoutes.SEARCH) }
                    )
                }

                composable(BookTrackerRoutes.STATS) {
                    StatsScreen(
                        viewModel = koinViewModel<StatsViewModel>(),
                        onHistoryClick = { navController.navigate(BookTrackerRoutes.HISTORY) },
                        onJournalClick = { navController.navigate(BookTrackerRoutes.JOURNAL) },
                        onFindBooksClick = { openTab(BookTrackerRoutes.SEARCH) }
                    )
                }

                composable(
                    route = BookTrackerRoutes.BOOK_DETAILS,
                    arguments = listOf(navArgument("workKey") { type = NavType.StringType })
                ) { entry ->
                    val workKey = entry.arguments?.read { getString("workKey") } ?: return@composable
                    BookDetailsScreen(
                        viewModel = koinViewModel<BookDetailsViewModel>(key = "details-$workKey") { parametersOf(workKey) },
                        onBackClick = { navController.popBackStack() },
                        onOpenTracker = { openTracker(it, Sources.BOOK_PAGE) },
                        onBookClick = openBook,
                        onChooseEdition = { navController.navigate(BookTrackerRoutes.editions(it)) },
                        onEditBook = { navController.navigate(BookTrackerRoutes.editBook(it)) }
                    )
                }

                composable(
                    route = BookTrackerRoutes.READING_TRACKER,
                    arguments = listOf(navArgument("workKey") { type = NavType.StringType })
                ) { entry ->
                    val workKey = entry.arguments?.read { getString("workKey") } ?: return@composable
                    ReadingTrackerScreen(
                        viewModel = koinViewModel<ReadingTrackerViewModel>(key = "tracker-$workKey") { parametersOf(workKey) },
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable(
                    route = BookTrackerRoutes.EDITIONS,
                    arguments = listOf(navArgument("workKey") { type = NavType.StringType })
                ) { entry ->
                    val workKey = entry.arguments?.read { getString("workKey") } ?: return@composable
                    EditionsScreen(
                        viewModel = koinViewModel<EditionsViewModel>(key = "editions-$workKey") { parametersOf(workKey) },
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable(BookTrackerRoutes.HISTORY) {
                    HistoryScreen(
                        viewModel = koinViewModel<HistoryViewModel>(),
                        onBookClick = trackedBookClick(Sources.HISTORY, openBook),
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable(BookTrackerRoutes.SETTINGS) {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        onBackClick = { navController.popBackStack() },
                        onImportClick = { navController.navigate(BookTrackerRoutes.IMPORT) }
                    )
                }

                composable(BookTrackerRoutes.JOURNAL) {
                    JournalScreen(
                        viewModel = koinViewModel<JournalViewModel>(),
                        onBookClick = trackedBookClick(Sources.JOURNAL, openBook),
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable(
                    route = BookTrackerRoutes.ADD_BOOK,
                    arguments = listOf(
                        navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        navArgument("isbn") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val prefill = AddBookViewModel.Prefill(
                        title = entry.arguments?.read { getStringOrNull("title") }.orEmpty(),
                        isbn = entry.arguments?.read { getStringOrNull("isbn") }.orEmpty()
                    )
                    AddBookScreen(
                        viewModel = koinViewModel<AddBookViewModel> { parametersOf(prefill) },
                        onBackClick = { navController.popBackStack() },
                        // The form is done with: back from the new book goes to search, not to a blank form
                        onSaved = { key ->
                            navController.navigate(BookTrackerRoutes.bookDetails(key)) {
                                popUpTo(BookTrackerRoutes.ADD_BOOK) { inclusive = true }
                            }
                        }
                    )
                }

                composable(
                    route = BookTrackerRoutes.EDIT_BOOK,
                    arguments = listOf(navArgument("workKey") { type = NavType.StringType })
                ) { entry ->
                    val workKey = entry.arguments?.read { getString("workKey") } ?: return@composable
                    AddBookScreen(
                        viewModel = koinViewModel<AddBookViewModel>(key = "edit-$workKey") {
                            parametersOf(AddBookViewModel.Prefill(editKey = workKey))
                        },
                        onBackClick = { navController.popBackStack() },
                        // The book's page is underneath and already shows the change
                        onSaved = { navController.popBackStack() }
                    )
                }

                composable(BookTrackerRoutes.IMPORT) {
                    ImportScreen(
                        viewModel = koinViewModel<ImportViewModel>(),
                        onBackClick = { navController.popBackStack() },
                        onOpenLibrary = { navController.switchTab(BookTrackerRoutes.library(), restore = false) }
                    )
                }
            }
            // Content scrolls edge to edge; this keeps it from running under the clock and icons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background)
            )
        }

        if (currentTab != null) {
            BottomBar(currentTab = currentTab, onTabSelected = {
                analytics.log(Events.TAB_SELECTED, Params.TAB to it)
                openTab(it.route.substringBefore('?'))
            })
        }
    }
}

/**
 * Tab switches keep one copy of each tab and restore its scroll and state.
 * A link that opens a tab with arguments (a shelf filter) passes [restore] =
 * false: restoring would bring back the saved entry with its old arguments.
 */
private fun NavHostController.switchTab(route: String, restore: Boolean = true) {
    navigate(route) {
        popUpTo(BookTrackerRoutes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = restore
    }
}

/**
 * A quiet full-width bar: icon over a small label for every tab, the layout
 * both Material's navigation bar and iOS's tab bar use, so it feels native on
 * each without two implementations.
 */
@Composable
private fun BottomBar(currentTab: BookTrackerTab, onTabSelected: (BookTrackerTab) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().background(raisedSurface)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            BookTrackerTab.entries.forEach { tab ->
                TabItem(
                    tab = tab,
                    isSelected = tab == currentTab,
                    onClick = { if (tab != currentTab) onTabSelected(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: BookTrackerTab,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        animationSpec = tween(200),
        label = "tabTint"
    )
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(text = tab.label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
