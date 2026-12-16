package app.tsundoku.book.reader.di

import androidx.compose.ui.text.intl.Locale
import app.tsundoku.book.reader.ui.addbook.AddBookViewModel
import app.tsundoku.book.reader.ui.bookdetails.BookDetailsViewModel
import app.tsundoku.book.reader.ui.discover.DiscoverViewModel
import app.tsundoku.book.reader.ui.editions.EditionsViewModel
import app.tsundoku.book.reader.ui.history.HistoryViewModel
import app.tsundoku.book.reader.ui.home.HomeViewModel
import app.tsundoku.book.reader.ui.journal.JournalViewModel
import app.tsundoku.book.reader.ui.importer.ImportViewModel
import app.tsundoku.book.reader.ui.library.LibraryViewModel
import app.tsundoku.book.reader.ui.search.SearchViewModel
import app.tsundoku.book.reader.ui.settings.SettingsViewModel
import app.tsundoku.book.reader.ui.stats.StatsViewModel
import app.tsundoku.book.reader.ui.tracker.ReadingTrackerViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModelOf(::HomeViewModel)
    viewModelOf(::DiscoverViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::HistoryViewModel)
    viewModelOf(::StatsViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::ImportViewModel)
    viewModelOf(::JournalViewModel)

    // Take a runtime argument (the work key, or the shelf to open on), so
    // viewModelOf's constructor-reflection can't wire them automatically.
    viewModel { params -> LibraryViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> BookDetailsViewModel(params.get(), get(), get(), get(), preferredLanguage = Locale.current.language, analytics = get()) }
    viewModel { params -> ReadingTrackerViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> EditionsViewModel(params.get(), get(), get(), analytics = get()) }
    viewModel { params -> AddBookViewModel(params.get(), get(), analytics = get()) }
}
