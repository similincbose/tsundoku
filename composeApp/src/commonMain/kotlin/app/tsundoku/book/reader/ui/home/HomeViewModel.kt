package app.tsundoku.book.reader.ui.home

import app.tsundoku.book.reader.analytics.Dialogs
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.FinishedRead
import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ProgressEntry
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.data.models.ReadingStreak
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.repo.Recommendation
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import kotlinx.coroutines.Job
import app.tsundoku.book.reader.utils.DateLabels
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

class HomeViewModel(
    private val libraryRepository: LibraryRepository,
    private val prefs: AppPreference,
    private val recommendationRepository: RecommendationRepository,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    companion object {
        private const val PREVIEW_COUNT = 8
    }

    data class HomeUiState(
        val isLoading: Boolean = true,
        val greeting: String = "",
        val todayLabel: String = "",
        val currentlyReading: List<LibraryEntry> = emptyList(),
        val wantToRead: List<LibraryEntry> = emptyList(),
        val wantToReadCount: Int = 0,
        val recentlyFinished: List<LibraryEntry> = emptyList(),
        val recentlyAdded: List<LibraryEntry> = emptyList(),
        /** In the order the books were queued. */
        val upNext: List<LibraryEntry> = emptyList(),
        val stats: ReadingStats = ReadingStats(),
        /** This year's goal, if the reader set one. */
        val readingGoal: Int? = null,
        val streak: ReadingStreak = ReadingStreak(),
        /** A random book from Want to Read, shown when the reader asks for one. */
        val pick: LibraryEntry? = null,
        val forYou: ForYou = ForYou.Hidden
    ) {
        val isLibraryEmpty: Boolean get() = !isLoading && recentlyAdded.isEmpty()
    }

    /** The "For you" row: AI suggestions from the reader's history. */
    sealed interface ForYou {
        data object Hidden : ForYou
        data object Loading : ForYou
        data class Ready(val items: List<Recommendation>) : ForYou
        data class Failed(val fallback: List<Recommendation>, val offline: Boolean = false) : ForYou
    }

    var uiState = mutableStateOf(HomeUiState())
        private set

    private var entries: List<LibraryEntry> = emptyList()
    private var reads: List<FinishedRead> = emptyList()
    private var goals: Map<Int, Int> = emptyMap()
    private var progress: List<ProgressEntry> = emptyList()

    init {
        viewModelScope.launch {
            combine(libraryRepository.observeLibrary(), libraryRepository.observeReads(), prefs.readingGoals, ::Triple)
                .collect { (entries, reads, goals) ->
                    this@HomeViewModel.entries = entries
                    this@HomeViewModel.reads = reads
                    this@HomeViewModel.goals = goals
                    rebuild()
                    loadForYou(refresh = false)
                }
        }
        viewModelScope.launch {
            libraryRepository.observeAllProgress().collect {
                progress = it
                if (!uiState.value.isLoading) rebuild()
            }
        }
    }

    /**
     * Chooses a book from Want to Read, never the one just shown when there is
     * another, so Pick again always changes the answer.
     */
    fun pickRandom() {
        val choices = entries.filter { it.status == ReadingStatus.WANT_TO_READ }
        val fresh = choices.filter { it.workKey != uiState.value.pick?.workKey }.ifEmpty { choices }
        analytics.log(Events.PICK_RANDOM_USED, Params.AGAIN to (uiState.value.pick != null), Params.CHOICES to choices.size)
        uiState.value = uiState.value.copy(pick = fresh.randomOrNull())
    }

    private var forYouJob: Job? = null

    /**
     * Runs on every library change, but the repository answers from its saved
     * list unless reading has changed or a week has passed, so this rarely
     * reaches the network. A load already running is left to finish.
     */
    fun loadForYou(refresh: Boolean) {
        if (!recommendationRepository.isEnabled) return
        if (refresh) analytics.log(Events.FOR_YOU_REFRESHED)
        if (forYouJob?.isActive == true && !refresh) return
        forYouJob?.cancel()
        forYouJob = viewModelScope.launch {
            if (uiState.value.forYou !is ForYou.Ready || refresh) {
                uiState.value = uiState.value.copy(forYou = ForYou.Loading)
            }
            val forYou = when (val result = recommendationRepository.recommendations(entries, refresh)) {
                is RecommendationRepository.Result.Ready -> ForYou.Ready(result.items)
                RecommendationRepository.Result.NeedsHistory -> ForYou.Hidden
                is RecommendationRepository.Result.Failed -> ForYou.Failed(result.fallback, result.offline)
            }
            // The library changes often; only a changed row is news
            if (forYou != uiState.value.forYou) when (forYou) {
                is ForYou.Ready -> analytics.log(Events.FOR_YOU_LOADED, Params.RESULT to Results.READY, Params.COUNT to forYou.items.size)
                is ForYou.Failed -> analytics.log(
                    Events.FOR_YOU_LOADED, Params.RESULT to if (forYou.offline) Results.OFFLINE else Results.FAILED, Params.COUNT to forYou.fallback.size
                )
                else -> Unit
            }
            uiState.value = uiState.value.copy(forYou = forYou)
        }
    }

    /** [opened]: the reader took the suggestion, rather than closing it. */
    fun dismissPick(opened: Boolean = false) {
        if (!opened) analytics.log(Events.DIALOG_DISMISSED, Params.DIALOG to Dialogs.PICK)
        uiState.value = uiState.value.copy(pick = null)
    }

    /**
     * The greeting, date and month figures depend on the clock, not only on the
     * library, so the screen calls this when it comes back into view.
     */
    fun refreshDate() {
        if (!uiState.value.isLoading) rebuild()
    }

    private fun rebuild() {
        val now = Clock.System.now()
        val timeZone = TimeZone.currentSystemDefault()
        val stats = ReadingStats.from(entries, reads, now, timeZone)
        val wantToRead = entries.filter { it.status == ReadingStatus.WANT_TO_READ }
        uiState.value = HomeUiState(
            isLoading = false,
            greeting = DateLabels.greeting(now),
            todayLabel = DateLabels.today(now),
            // Already ordered by last update, so the book touched most recently leads
            currentlyReading = entries.filter { it.status == ReadingStatus.READING },
            wantToRead = wantToRead.sortedByDescending { it.dateAdded }.take(PREVIEW_COUNT),
            wantToReadCount = wantToRead.size,
            recentlyFinished = entries
                .filter { it.status == ReadingStatus.FINISHED && it.dateFinished != null }
                .sortedByDescending { it.dateFinished }
                .take(PREVIEW_COUNT),
            recentlyAdded = entries.sortedByDescending { it.dateAdded }.take(PREVIEW_COUNT),
            upNext = entries.filter { it.isUpNext }.sortedBy { it.upNextSince },
            stats = stats,
            readingGoal = goals[stats.currentYear],
            streak = ReadingStreak.from(progress, reads, now, timeZone),
            pick = uiState.value.pick,
            forYou = uiState.value.forYou
        )
    }
}
