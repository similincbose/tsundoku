package app.tsundoku.book.reader.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import app.tsundoku.book.reader.analytics.Events
import app.tsundoku.book.reader.analytics.LocalAnalytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log

const val LINK_FAILED_MESSAGE = "No app on this phone could open that link."

/**
 * Opens a web address, calling [onFailed] when no app can: a phone with no
 * browser, or one managed by work or a parent, otherwise crashes on the tap.
 * The first argument names the link in reports.
 */
@Composable
fun rememberLinkOpener(onFailed: () -> Unit): (name: String, url: String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val analytics = LocalAnalytics.current
    return remember(uriHandler, analytics, onFailed) {
        { name, url ->
            try {
                uriHandler.openUri(url)
            } catch (error: Exception) {
                analytics.log(Events.LINK_FAILED, Params.LINK to name)
                analytics.recordError(Sources.LINK, error)
                onFailed()
            }
        }
    }
}
