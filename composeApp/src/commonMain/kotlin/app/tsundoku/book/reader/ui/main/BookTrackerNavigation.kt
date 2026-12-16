package app.tsundoku.book.reader.ui.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector
import io.ktor.http.encodeURLParameter
import app.tsundoku.book.reader.ui.library.LibraryFilter

/** Every destination in the app. Mirrors the flat route list of our nav graphs. */
object BookTrackerRoutes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val SEARCH = "search"
    const val LIBRARY = "library?filter={filter}"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val HISTORY = "history"
    const val BOOK_DETAILS = "book/{workKey}"
    const val READING_TRACKER = "tracker/{workKey}"
    const val EDITIONS = "editions/{workKey}"
    const val IMPORT = "import"
    const val JOURNAL = "journal"
    const val ADD_BOOK = "addbook?title={title}&isbn={isbn}"
    const val EDIT_BOOK = "editbook/{workKey}"

    /** The name analytics knows a route by: "book/{workKey}" is "book", "library?filter=…" is "library". */
    fun screenName(route: String): String = route.substringBefore('?').substringBefore('/')

    fun library(filter: LibraryFilter = LibraryFilter.All) =
        if (filter == LibraryFilter.All) "library" else "library?filter=${filter.key}"
    fun bookDetails(workKey: String) = "book/$workKey"
    fun readingTracker(workKey: String) = "tracker/$workKey"
    fun editions(workKey: String) = "editions/$workKey"
    fun editBook(workKey: String) = "editbook/$workKey"
    fun addBook(title: String = "", isbn: String = "") =
        "addbook?title=${title.encodeURLParameter()}&isbn=${isbn.encodeURLParameter()}"
}

/** The five tabs in the bottom bar. */
enum class BookTrackerTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME(
        route = BookTrackerRoutes.HOME,
        label = "Reading",
        icon = Icons.Outlined.AutoStories,
        selectedIcon = Icons.Filled.AutoStories
    ),
    DISCOVER(
        route = BookTrackerRoutes.DISCOVER,
        label = "Discover",
        icon = Icons.Outlined.Explore,
        selectedIcon = Icons.Filled.Explore
    ),
    SEARCH(
        route = BookTrackerRoutes.SEARCH,
        label = "Search",
        icon = Icons.Outlined.Search,
        selectedIcon = Icons.Filled.Search
    ),
    LIBRARY(
        route = BookTrackerRoutes.LIBRARY,
        label = "Library",
        icon = Icons.AutoMirrored.Outlined.LibraryBooks,
        selectedIcon = Icons.AutoMirrored.Filled.LibraryBooks
    ),
    STATS(
        route = BookTrackerRoutes.STATS,
        label = "Stats",
        icon = Icons.Outlined.Insights,
        selectedIcon = Icons.Filled.Insights
    )
}
