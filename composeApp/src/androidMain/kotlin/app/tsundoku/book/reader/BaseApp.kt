package app.tsundoku.book.reader

import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.Analytics
import android.app.Application
import android.os.Process
import android.os.Trace
import app.tsundoku.book.reader.data.backup.DriveBackup
import app.tsundoku.book.reader.data.local.cover.CoverFiles
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import app.tsundoku.book.reader.di.initKoin
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.Koin
import org.koin.core.logger.Level

class BaseApp : Application() {

    override fun onCreate() {
        super.onCreate()
        CoverFiles.init(this)
        val koin = initKoin {
            androidContext(this@BaseApp)
            androidLogger(if (BuildConfig.DEBUG) Level.ERROR else Level.NONE)
        }.koin
        warmUp(koin)
    }

    /**
     * Builds, off the main thread, what the first frame would otherwise build on
     * it: the repositories behind the Reading tab and Settings, and with them the
     * HTTP client, JSON setup and database. It overlaps the activity's own
     * start-up; on a low-end phone (realme RMX3430) this took the first frame's
     * composition from ~64 ms to ~33 ms. Koin creates each singleton once and
     * makes any other caller wait for it, so the main thread never builds a
     * second copy. (Warming up text the same way was tried and saved nothing.)
     */
    private fun warmUp(koin: Koin) {
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
            traced(koin, "Tsundoku:warmUp dependencies") {
                koin.get<Analytics>()
                koin.get<LibraryRepository>()
                koin.get<RecommendationRepository>()
                koin.get<DriveBackup>()
            }
        }, "tsundoku-warmup").start()
    }

    private inline fun traced(koin: Koin, name: String, block: () -> Unit) {
        Trace.beginSection(name)
        try {
            runCatching(block).onFailure { error ->
                // The first screen will ask for the same things and fail in plain sight; this says it began here
                runCatching { koin.get<Analytics>().recordError(Sources.START_UP, error) }
            }
        } finally {
            Trace.endSection()
        }
    }
}
