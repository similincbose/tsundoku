package app.tsundoku.book.reader.di

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.Settings
import app.tsundoku.book.reader.database.BookTrackerDatabase
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSUserDefaults

actual val platformModule: Module = module {

    single<Settings> { NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults) }

    single<SqlDriver> { NativeSqliteDriver(BookTrackerDatabase.Schema, "booktracker.db") }
}
