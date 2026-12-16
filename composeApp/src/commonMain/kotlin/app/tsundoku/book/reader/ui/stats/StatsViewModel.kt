package app.tsundoku.book.reader.ui.stats

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.NoAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.GoalProgress
import app.tsundoku.book.reader.data.models.ReadingStats
import app.tsundoku.book.reader.data.models.ReadingStreak
import app.tsundoku.book.reader.data.repo.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

class StatsViewModel(
    private val libraryRepository: LibraryRepository,
    private val prefs: AppPreference,
    private val analytics: Analytics = NoAnalytics
) : ViewModel() {

    data class StatsUiState(
        val isLoading: Boolean = true,
        val stats: ReadingStats = ReadingStats(),
        val libraryCount: Int = 0,
        /** The year the goals belong to: the selected one, or this year for all time. */
        val goalYear: Int = 0,
        /** Null when no goal is set for [goalYear]. */
        val goal: GoalProgress? = null,
        val pageGoal: GoalProgress? = null,
        val streak: ReadingStreak = ReadingStreak()
    )

    var uiState = mutableStateOf(StatsUiState())
        private set

    /** Null shows all time. Starts on this year. */
    private val selectedYear = MutableStateFlow<Int?>(currentYear())

    init {
        viewModelScope.launch {
            combine(
                libraryRepository.observeLibrary(),
                libraryRepository.observeReads(),
                prefs.readingGoals,
                prefs.pageGoals,
                selectedYear
            ) { entries, reads, goals, pageGoals, year ->
                val now = Clock.System.now()
                val timeZone = TimeZone.currentSystemDefault()
                val stats = ReadingStats.from(entries, reads, now, timeZone, year)
                val goalYear = year ?: stats.currentYear
                val today = now.toLocalDateTime(timeZone).date
                // Goals are per calendar year, so all time shows this year's
                val (books, pages) = if (year == null) {
                    stats.finishedThisYear to stats.pagesThisYear
                } else {
                    stats.finishedInPeriod to stats.pagesInPeriod
                }
                StatsUiState(
                    isLoading = false,
                    stats = stats,
                    libraryCount = entries.size,
                    goalYear = goalYear,
                    goal = goals[goalYear]?.let { GoalProgress.forYear(it, books, goalYear, today) },
                    pageGoal = pageGoals[goalYear]?.let { GoalProgress.forYear(it, pages, goalYear, today) }
                )
            }.collect { uiState.value = it.copy(streak = uiState.value.streak) }
        }
        viewModelScope.launch {
            combine(libraryRepository.observeAllProgress(), libraryRepository.observeReads()) { progress, reads ->
                ReadingStreak.from(progress, reads, Clock.System.now(), TimeZone.currentSystemDefault())
            }.collect { uiState.value = uiState.value.copy(streak = it) }
        }
    }

    fun selectYear(year: Int?) {
        analytics.log(Events.STATS_YEAR_SELECTED, Params.YEAR to (year?.toString() ?: "all_time"))
        selectedYear.value = year
    }

    /** Sets the goals for the year on screen; null or 0 removes a goal. */
    fun setGoals(books: Int?, pages: Int?) {
        val year = uiState.value.goalYear
        analytics.log(Events.GOALS_SAVED, Params.YEAR to year.toString(), Params.BOOKS_GOAL to (books ?: 0), Params.PAGES_GOAL to (pages ?: 0))
        prefs.setReadingGoal(year, books)
        prefs.setPageGoal(year, pages)
    }

    private fun currentYear(): Int = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
}
