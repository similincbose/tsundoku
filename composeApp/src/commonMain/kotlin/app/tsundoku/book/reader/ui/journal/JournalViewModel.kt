package app.tsundoku.book.reader.ui.journal

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Every progress update across the library, newest first: the reader's journal. */
class JournalViewModel(
    private val libraryRepository: LibraryRepository,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class JournalItem(val update: ProgressEntry, val entry: LibraryEntry)

    data class JournalUiState(
        val isLoading: Boolean = true,
        val items: List<JournalItem> = emptyList(),
        val notesOnly: Boolean = false
    ) {
        val visible: List<JournalItem> get() = if (notesOnly) items.filter { it.update.note != null } else items
    }

    var uiState = mutableStateOf(JournalUiState())
        private set

    init {
        viewModelScope.launch {
            combine(libraryRepository.observeAllProgress(), libraryRepository.observeLibrary()) { updates, entries ->
                val byKey = entries.associateBy { it.workKey }
                updates.mapNotNull { update -> byKey[update.workKey]?.let { JournalItem(update, it) } }
            }.collect { items -> uiState.value = uiState.value.copy(isLoading = false, items = items) }
        }
    }

    fun setNotesOnly(value: Boolean) {
        analytics.log(Events.JOURNAL_FILTER_CHANGED, Params.NOTES_ONLY to value)
        uiState.value = uiState.value.copy(notesOnly = value)
    }
}
