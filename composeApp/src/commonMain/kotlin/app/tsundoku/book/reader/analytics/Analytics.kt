package app.tsundoku.book.reader.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.isGoogleBooksKey
import app.tsundoku.book.reader.data.models.isManualKey

/**
 * Where usage events and crash reports go: Firebase on both platforms. Android
 * implements this in Kotlin, iOS in Swift (FirebaseAnalyticsClient.swift), so
 * keep the signatures simple. Call [log], not [logEvent]: it makes values safe.
 */
interface Analytics {
    /** [params] values are only String, Long or Double, all that Firebase accepts. */
    fun logEvent(name: String, params: Map<String, Any>)

    /** A fact about the reader's set-up that every later event, and any crash report, can be grouped by. */
    fun setUserProperty(name: String, value: String?)

    /** A fact for crash reports alone, from [CrashKeys]. */
    fun setCrashKey(name: String, value: String)

    /**
     * A problem the app recovered from, listed in Crashlytics as a non-fatal.
     * [area] is from [Sources]. Only the error's type and stack are sent: a
     * message can quote a web address with the reader's search in it, or a
     * piece of their saved library.
     */
    fun recordError(area: String, error: Throwable)

    /**
     * Turns usage events and crash reports on or off; Firebase remembers it
     * across launches. Debug builds never send crash reports, whatever this says.
     */
    fun setCollectionEnabled(enabled: Boolean)
}

/** Tracks nothing: the default in tests and previews. */
object NoAnalytics : Analytics {
    override fun logEvent(name: String, params: Map<String, Any>) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun setCrashKey(name: String, value: String) = Unit
    override fun recordError(area: String, error: Throwable) = Unit
    override fun setCollectionEnabled(enabled: Boolean) = Unit
}

/** For events that belong to the screen alone, such as opening a sheet; ViewModels are given [Analytics]. */
val LocalAnalytics = staticCompositionLocalOf<Analytics> { NoAnalytics }

private const val MAX_VALUE_LENGTH = 100

/**
 * Logs [name] (from [Events]) with [params] (named in [Params]), leaving out nulls.
 *
 * Never pass anything the reader wrote: notes, tags, their own moods and
 * warnings, search text, or the title of a book they typed in. Log counts and
 * lengths instead; Firebase's terms forbid personal data, and free text can hold it.
 */
fun Analytics.log(name: String, vararg params: Pair<Param, Any?>) {
    val safe = buildMap<String, Any> {
        params.forEach { (param, value) ->
            when (value) {
                null -> Unit
                is Boolean -> put(param.key, if (value) "yes" else "no")
                is Int -> put(param.key, value.toLong())
                is Long, is Double -> put(param.key, value)
                is Enum<*> -> put(param.key, value.name.lowercase())
                else -> put(param.key, value.toString().take(MAX_VALUE_LENGTH))
            }
        }
    }
    logEvent(name, safe)
}

/** Something the app saved earlier, at [area], couldn't be read back. */
fun Analytics.unreadable(area: String, error: Throwable) {
    log(Events.SAVED_DATA_UNREADABLE, Params.SOURCE to area)
    recordError(area, error)
}

/** Which book an event is about. A book the reader typed in is only ever "manual". */
fun bookParams(workKey: String, title: String? = null): Array<Pair<Param, Any?>> =
    if (workKey.isManualKey) {
        arrayOf(Params.BOOK_SOURCE to Sources.MANUAL)
    } else {
        arrayOf(
            Params.BOOK_SOURCE to if (workKey.isGoogleBooksKey) Sources.GOOGLE_BOOKS else Sources.OPEN_LIBRARY,
            Params.BOOK_ID to workKey,
            Params.BOOK_TITLE to title
        )
    }

fun Book.eventParams(): Array<Pair<Param, Any?>> = bookParams(workKey, title)

/** [onBookClick], logging that a book was opened from the list called [source]. */
@Composable
fun trackedBookClick(source: String, onBookClick: (String) -> Unit): (String) -> Unit {
    val analytics = LocalAnalytics.current
    return remember(analytics, source, onBookClick) {
        { workKey ->
            analytics.log(Events.BOOK_OPENED, Params.SOURCE to source, *bookParams(workKey))
            onBookClick(workKey)
        }
    }
}
