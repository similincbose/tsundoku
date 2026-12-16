package app.tsundoku.book.reader.ui.library

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.UserProperties
import app.tsundoku.book.reader.analytics.eventParams
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.launch

class LibraryViewModel(
    initialFilter: LibraryFilter,
    private val libraryRepository: LibraryRepository,
    private val prefs: AppPreference,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    enum class SortOrder(val label: String) {
        RECENTLY_UPDATED("Recently updated"),
        DATE_ADDED("Date added"),
        TITLE("Title"),
        AUTHOR("Author");

        companion object {
            fun fromName(name: String) = entries.firstOrNull { it.name == name } ?: RECENTLY_UPDATED
        }
    }

    data class LibraryUiState(
        val isLoading: Boolean = true,
        val allEntries: List<LibraryEntry> = emptyList(),
        val filter: LibraryFilter = LibraryFilter.All,
        val sortOrder: SortOrder = SortOrder.RECENTLY_UPDATED,
        val isGrid: Boolean = true
    ) {
        val entries: List<LibraryEntry> get() = when (filter) {
            // Up next is an ordered list; it reads in the order books were queued
            LibraryFilter.UpNext -> allEntries.filter { it.isUpNext }.sortedBy { it.upNextSince }
            else -> sort(allEntries.filter(filter::matches), sortOrder)
        }

        fun countFor(filter: LibraryFilter): Int = allEntries.count(filter::matches)

        val filterOptions: List<LibraryFilter> get() = LibraryFilter.optionsFor(allEntries)
    }

    var uiState = mutableStateOf(
        LibraryUiState(
            filter = initialFilter,
            sortOrder = SortOrder.fromName(prefs.librarySort),
            isGrid = prefs.libraryLayout == AppPreference.LAYOUT_GRID
        )
    )
        private set

    init {
        viewModelScope.launch {
            libraryRepository.observeLibrary().collect { entries ->
                uiState.value = uiState.value.copy(isLoading = false, allEntries = entries)
            }
        }
    }

    fun onFilterSelected(filter: LibraryFilter) {
        if (filter != uiState.value.filter) {
            analytics.log(Events.LIBRARY_FILTER_SELECTED, Params.FILTER to filter.eventName, Params.COUNT to uiState.value.countFor(filter))
        }
        uiState.value = uiState.value.copy(filter = filter)
    }

    fun onSortSelected(order: SortOrder) {
        analytics.log(Events.LIBRARY_SORT_SELECTED, Params.SORT to order)
        prefs.librarySort = order.name
        uiState.value = uiState.value.copy(sortOrder = order)
    }

    fun toggleLayout() {
        val isGrid = !uiState.value.isGrid
        prefs.libraryLayout = if (isGrid) AppPreference.LAYOUT_GRID else AppPreference.LAYOUT_LIST
        analytics.log(Events.LIBRARY_LAYOUT_CHANGED, Params.LAYOUT to prefs.libraryLayout.lowercase())
        analytics.setUserProperty(UserProperties.LIBRARY_LAYOUT, prefs.libraryLayout.lowercase())
        uiState.value = uiState.value.copy(isGrid = isGrid)
    }

    fun setStatus(workKey: String, status: ReadingStatus) {
        uiState.value.allEntries.firstOrNull { it.workKey == workKey }?.takeIf { it.status != status }?.let { entry ->
            analytics.log(Events.SHELF_CHANGED, Params.FROM to entry.status, Params.TO to status, Params.SOURCE to Sources.LIBRARY, *entry.book.eventParams())
        }
        viewModelScope.launch { libraryRepository.setStatus(workKey, status) }
    }
}

internal fun sort(entries: List<LibraryEntry>, order: LibraryViewModel.SortOrder): List<LibraryEntry> = when (order) {
    LibraryViewModel.SortOrder.RECENTLY_UPDATED -> entries.sortedByDescending { it.lastUpdated }
    LibraryViewModel.SortOrder.DATE_ADDED -> entries.sortedByDescending { it.dateAdded }
    LibraryViewModel.SortOrder.TITLE -> entries.sortedBy { it.book.title.lowercase().removePrefix("the ") }
    LibraryViewModel.SortOrder.AUTHOR -> entries.sortedWith(
        compareBy<LibraryEntry> { it.book.authors.firstOrNull()?.lowercase() ?: "￿" }
            .thenBy { it.book.title.lowercase() }
    )
}
