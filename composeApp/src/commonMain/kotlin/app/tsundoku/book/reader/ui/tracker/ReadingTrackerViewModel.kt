package app.tsundoku.book.reader.ui.tracker

import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.eventParams
import app.tsundoku.book.reader.analytics.log
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.utils.Durations
import app.tsundoku.book.reader.utils.ReadingProgress
import app.tsundoku.book.reader.utils.ReadingProgress.PageCheck
import kotlinx.coroutines.launch

class ReadingTrackerViewModel(
    private val workKey: String,
    private val libraryRepository: LibraryRepository,
    private val prefs: AppPreference,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class ReadingTrackerUiState(
        val isLoading: Boolean = true,
        val entry: LibraryEntry? = null,
        val history: List<ProgressEntry> = emptyList(),
        val pageInput: String = "",
        val noteInput: String = "",
        val pageError: String? = null,
        val totalPagesInput: String = "",
        val totalPagesError: String? = null,
        val showNoteField: Boolean = true,
        val message: String? = null
    ) {
        /** Live preview of the percentage the typed page would give, before saving. */
        val previewPercent: Int?
            get() {
                val total = entry?.totalPages ?: return null
                val page = pageInput.toIntOrNull() ?: return null
                return ReadingProgress.percent(page, total)
            }
    }

    var uiState = mutableStateOf(ReadingTrackerUiState(showNoteField = prefs.logNoteWithProgress))
        private set

    init {
        viewModelScope.launch {
            libraryRepository.observeEntry(workKey).collect { entry ->
                val state = uiState.value
                // Follow the saved values only when they actually change (first load,
                // a save, Mark as Finished), so typing in progress is never overwritten
                val pageChanged = state.entry?.currentPage != entry?.currentPage
                val totalChanged = state.entry?.totalPages != entry?.totalPages
                uiState.value = state.copy(
                    isLoading = false,
                    entry = entry,
                    pageInput = if (pageChanged) entry?.currentPage?.toString().orEmpty() else state.pageInput,
                    pageError = if (pageChanged) null else state.pageError,
                    totalPagesInput = if (totalChanged) entry?.totalPages?.toString().orEmpty() else state.totalPagesInput
                )
            }
        }
        viewModelScope.launch {
            libraryRepository.observeProgress(workKey).collect { history ->
                uiState.value = uiState.value.copy(history = history)
            }
        }
    }

    fun onPageInputChanged(value: String) {
        uiState.value = uiState.value.copy(pageInput = value.filter { it.isDigit() }.take(6), pageError = null)
    }

    fun onNoteInputChanged(value: String) {
        uiState.value = uiState.value.copy(noteInput = value)
    }

    fun onTotalPagesInputChanged(value: String) {
        uiState.value = uiState.value.copy(totalPagesInput = value.filter { it.isDigit() }.take(6), totalPagesError = null)
    }

    fun adjustPage(delta: Int) {
        val state = uiState.value
        val current = state.pageInput.toIntOrNull() ?: state.entry?.currentPage ?: 0
        val total = state.entry?.totalPages
        val next = (current + delta).coerceAtLeast(0).let { if (total != null) it.coerceAtMost(total) else it }
        uiState.value = state.copy(pageInput = next.toString(), pageError = null)
    }

    fun saveProgress() {
        val state = uiState.value
        val entry = state.entry ?: return
        val audio = entry.format.isAudio
        val check = ReadingProgress.checkPage(state.pageInput, entry.totalPages)
        if (check !is PageCheck.Valid) {
            val reason = when (check) {
                PageCheck.NotANumber -> "not_a_number"
                PageCheck.Negative -> "negative"
                else -> "beyond_end"
            }
            analytics.log(Events.PROGRESS_REJECTED, "reason" to reason, "format" to entry.format)
        }
        when (check) {
            PageCheck.NotANumber -> setPageError(if (audio) "Enter the minutes you've listened" else "Enter the page you're on")
            PageCheck.Negative -> setPageError(if (audio) "Minutes start at 0" else "Pages start at 0")
            is PageCheck.BeyondEnd -> setPageError(
                if (audio) "This audiobook runs ${Durations.minutes(check.totalPages)}" else "This edition has ${check.totalPages} pages"
            )
            is PageCheck.Valid -> {
                if (check.page == entry.currentPage && state.noteInput.isBlank() && entry.status == ReadingStatus.READING) {
                    setPageError(if (audio) "You're already at ${Durations.minutes(check.page)}" else "You're already on page ${check.page}")
                    return
                }
                analytics.log(
                    Events.PROGRESS_SAVED,
                    "format" to entry.format,
                    "amount" to check.page - entry.currentPage,
                    "percent" to ReadingProgress.percent(check.page, entry.totalPages),
                    "has_note" to state.noteInput.isNotBlank(),
                    "from" to entry.status,
                    *entry.book.eventParams()
                )
                viewModelScope.launch {
                    libraryRepository.updateProgress(workKey, check.page, state.noteInput)
                    uiState.value = uiState.value.copy(noteInput = "", message = progressMessage(check.page, entry))
                }
            }
        }
    }

    fun saveTotalPages() {
        val audio = uiState.value.entry?.format?.isAudio == true
        val input = uiState.value.totalPagesInput
        val pages = if (input.isBlank()) null else ReadingProgress.parseTotalPages(input)
        if (input.isNotBlank() && pages == null) {
            uiState.value = uiState.value.copy(totalPagesError = if (audio) "Enter a length above 0 minutes" else "Enter a page count above 0")
            return
        }
        analytics.log(Events.LENGTH_CHANGED, "format" to uiState.value.entry?.format, "length" to (pages ?: 0))
        viewModelScope.launch {
            libraryRepository.setTotalPages(workKey, pages)
            uiState.value = uiState.value.copy(message = if (audio) "Length updated" else "Page count updated")
        }
    }

    fun markFinished() {
        uiState.value.entry?.let { entry ->
            analytics.log(
                Events.SHELF_CHANGED,
                "from" to entry.status, "to" to ReadingStatus.FINISHED, "source" to "tracker", *entry.book.eventParams()
            )
        }
        viewModelScope.launch {
            libraryRepository.setStatus(workKey, ReadingStatus.FINISHED)
            uiState.value = uiState.value.copy(message = "Finished. Nicely done.")
        }
    }

    fun consumeMessage() {
        uiState.value = uiState.value.copy(message = null)
    }

    private fun setPageError(text: String) {
        uiState.value = uiState.value.copy(pageError = text)
    }

    private fun progressMessage(page: Int, entry: LibraryEntry): String {
        val total = entry.totalPages
        val end = if (entry.format.isAudio) "The end" else "Last page"
        return if (total != null && page >= total) "$end reached - mark it finished?" else "Progress saved"
    }
}
