package app.tsundoku.book.reader.di

import app.tsundoku.book.reader.data.backup.BackupRepository
import app.tsundoku.book.reader.data.backup.DriveBackup
import app.tsundoku.book.reader.data.backup.GoogleDriveApis
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import app.tsundoku.book.reader.database.BookTrackerDatabase
import org.koin.dsl.module

/** Provides preferences, the database and the repositories built on top of it **/
val dataModule = module {

    single { AppPreference(settings = get()) }

    single { BookTrackerDatabase(driver = get()) }

    single { LibraryRepository(database = get()) }


    single { PageCache(database = get(), json = get(), analytics = get()) }

    single { BookRepository(apis = get(), googleBooks = get(), pageCache = get()) }

    single { BackupRepository(database = get(), prefs = get(), json = get(), analytics = get()) }

    single { GoogleDriveApis(client = get(), json = get()) }

    single { DriveBackup(backups = get(), drive = get(), prefs = get()) }

    single { RecommendationRepository(apis = get(), bookRepository = get(), pageCache = get(), json = get(), analytics = get()) }
}
