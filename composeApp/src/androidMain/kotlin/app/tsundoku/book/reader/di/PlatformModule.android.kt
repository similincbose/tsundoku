package app.tsundoku.book.reader.di

import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.FirebaseAnalyticsClient
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import app.tsundoku.book.reader.database.BookTrackerDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {

    single<Settings> {
        SharedPreferencesSettings(
            androidContext().getSharedPreferences("booktracker_prefs", android.content.Context.MODE_PRIVATE)
        )
    }

    single<Analytics> { FirebaseAnalyticsClient(androidContext()) }

    single<SqlDriver> {
        AndroidSqliteDriver(BookTrackerDatabase.Schema, androidContext(), "booktracker.db")
    }
}
