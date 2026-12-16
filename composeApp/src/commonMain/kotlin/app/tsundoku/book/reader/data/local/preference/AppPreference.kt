package app.tsundoku.book.reader.data.local.preference

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Wraps multiplatform settings so the rest of the app reads preferences as plain properties **/
class AppPreference(private val settings: Settings) {

    companion object {
        const val THEME_MODE = "THEME_MODE"
        const val LIBRARY_LAYOUT = "LIBRARY_LAYOUT"
        const val LIBRARY_SORT = "LIBRARY_SORT"
        const val LOG_NOTE_WITH_PROGRESS = "LOG_NOTE_WITH_PROGRESS"
        const val RECENT_SEARCHES = "RECENT_SEARCHES"
        const val SHARE_USAGE_DATA = "SHARE_USAGE_DATA"
        const val DRIVE_AUTO_BACKUP = "DRIVE_AUTO_BACKUP"
        const val DRIVE_LAST_BACKUP = "DRIVE_LAST_BACKUP"

        const val THEME_SYSTEM = "SYSTEM"
        const val THEME_LIGHT = "LIGHT"
        const val THEME_DARK = "DARK"

        const val LAYOUT_GRID = "GRID"
        const val LAYOUT_LIST = "LIST"

        private const val READING_GOAL_PREFIX = "READING_GOAL_"
        private const val PAGES_GOAL_PREFIX = "PAGES_GOAL_"
        const val MAX_PAGES_GOAL = 999_999
        const val MAX_READING_GOAL = 999
        private const val MAX_RECENT_SEARCHES = 6
        private const val RECENT_SEPARATOR = "\n"
    }

    fun clearPreferences() {
        settings.clear()
        recentSearchesState.value = emptyList()
        readingGoalsState.value = emptyMap()
        pageGoalsState.value = emptyMap()
    }

    private fun storedReadingGoals(): Map<Int, Int> = storedGoals(READING_GOAL_PREFIX)

    private fun storedGoals(prefix: String): Map<Int, Int> = settings.keys
        .filter { it.startsWith(prefix) }
        .mapNotNull { key -> key.removePrefix(prefix).toIntOrNull()?.let { it to settings.getInt(key, 0) } }
        .filter { it.second > 0 }
        .toMap()

    private val pageGoalsState = MutableStateFlow(storedGoals(PAGES_GOAL_PREFIX))

    /** Pages the reader aims to read, by year. */
    val pageGoals: StateFlow<Map<Int, Int>> = pageGoalsState.asStateFlow()

    fun setPageGoal(year: Int, pages: Int?) {
        val key = PAGES_GOAL_PREFIX + year
        val goal = pages?.takeIf { it > 0 }?.coerceAtMost(MAX_PAGES_GOAL)
        if (goal == null) settings.remove(key) else settings.putInt(key, goal)
        pageGoalsState.value = storedGoals(PAGES_GOAL_PREFIX)
    }

    private val readingGoalsState = MutableStateFlow(storedReadingGoals())

    /** Books the reader aims to finish, by year. A year with no goal is absent. */
    val readingGoals: StateFlow<Map<Int, Int>> = readingGoalsState.asStateFlow()

    /** Sets or, with null, removes the goal for [year]. */
    fun setReadingGoal(year: Int, books: Int?) {
        val key = READING_GOAL_PREFIX + year
        val goal = books?.takeIf { it > 0 }?.coerceAtMost(MAX_READING_GOAL)
        if (goal == null) settings.remove(key) else settings.putInt(key, goal)
        readingGoalsState.value = storedReadingGoals()
    }

    /** Back up to Google Drive once a day when the app opens, if access was granted before. */
    var driveAutoBackup: Boolean
        get() = settings.getBoolean(DRIVE_AUTO_BACKUP, false)
        set(value) = settings.putBoolean(DRIVE_AUTO_BACKUP, value)

    /** When the last Drive backup finished, epoch millis; 0 when never. */
    var lastDriveBackupMillis: Long
        get() = settings.getLong(DRIVE_LAST_BACKUP, 0L)
        set(value) = settings.putLong(DRIVE_LAST_BACKUP, value)

    var themeMode: String
        get() = settings.getString(THEME_MODE, THEME_SYSTEM)
        set(value) = settings.putString(THEME_MODE, value)

    var libraryLayout: String
        get() = settings.getString(LIBRARY_LAYOUT, LAYOUT_GRID)
        set(value) = settings.putString(LIBRARY_LAYOUT, value)

    var librarySort: String
        get() = settings.getString(LIBRARY_SORT, "")
        set(value) = settings.putString(LIBRARY_SORT, value)

    /** Whether the progress sheet offers a note field alongside the page number. */
    var logNoteWithProgress: Boolean
        get() = settings.getBoolean(LOG_NOTE_WITH_PROGRESS, true)
        set(value) = settings.putBoolean(LOG_NOTE_WITH_PROGRESS, value)

    /** Whether usage events and crash reports go to Firebase. */
    var shareUsageData: Boolean
        get() = settings.getBoolean(SHARE_USAGE_DATA, true)
        set(value) = settings.putBoolean(SHARE_USAGE_DATA, value)

    val recentSearches: List<String>
        get() = settings.getString(RECENT_SEARCHES, "")
            .split(RECENT_SEPARATOR)
            .filter { it.isNotBlank() }

    private val recentSearchesState = MutableStateFlow(recentSearches)

    /** Recent searches as they change, so every screen showing them stays in step. */
    val recentSearchesFlow: StateFlow<List<String>> = recentSearchesState.asStateFlow()

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val updated = (listOf(trimmed) + recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        settings.putString(RECENT_SEARCHES, updated.joinToString(RECENT_SEPARATOR))
        recentSearchesState.value = updated
    }

    fun clearRecentSearches() {
        settings.remove(RECENT_SEARCHES)
        recentSearchesState.value = emptyList()
    }
}
