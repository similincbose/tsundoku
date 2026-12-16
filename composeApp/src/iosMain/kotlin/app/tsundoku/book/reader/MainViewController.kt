package app.tsundoku.book.reader

import app.tsundoku.book.reader.analytics.Sources
import kotlin.experimental.ExperimentalNativeApi
import org.koin.dsl.module
import platform.UIKit.UIViewController
import app.tsundoku.book.reader.analytics.Analytics
import androidx.compose.ui.window.ComposeUIViewController
import app.tsundoku.book.reader.di.initKoin

/** [analytics] is Firebase, which on iOS is only reachable from Swift. */
fun MainViewController(analytics: Analytics): UIViewController {
    reportKotlinCrashes(analytics)
    return ComposeUIViewController(
        configure = { initKoin { modules(module { single<Analytics> { analytics } }) } }
    ) {
        App()
    }
}

/**
 * An uncaught Kotlin exception reaches Crashlytics as a bare abort with no
 * Kotlin stack. Recording it first keeps the real cause, beside the crash.
 */
@OptIn(ExperimentalNativeApi::class)
private fun reportKotlinCrashes(analytics: Analytics) {
    setUnhandledExceptionHook { error ->
        analytics.recordError(Sources.CRASH, error)
        terminateWithUnhandledException(error)
    }
}
