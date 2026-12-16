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

    /** A fact about the reader's set-up that every later event can be grouped by. */
    fun setUserProperty(name: String, value: String?)

    /** A problem the app recovered from, listed in Crashlytics as a non-fatal. */
    fun recordError(error: Throwable)

    /** Turns usage events and crash reports on or off; Firebase remembers it across launches. */
    fun setCollectionEnabled(enabled: Boolean)
}

/** Tracks nothing: the default in tests and previews. */
object NoAnalytics : Analytics {
    override fun logEvent(name: String, params: Map<String, Any>) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun recordError(error: Throwable) = Unit
    override fun setCollectionEnabled(enabled: Boolean) = Unit
}

/** For events that belong to the screen alone, such as opening a sheet; ViewModels are given [Analytics]. */
val LocalAnalytics = staticCompositionLocalOf<Analytics> { NoAnalytics }

private const val MAX_VALUE_LENGTH = 100

/**
 * Logs [name] (from [Events]) with [params], leaving out nulls.
 *
 * Never pass anything the reader wrote: notes, tags, their own moods and
 * warnings, search text, or the title of a book they typed in. Log counts and
 * lengths instead; Firebase's terms forbid personal data, and free text can hold it.
 */
fun Analytics.log(name: String, vararg params: Pair<String, Any?>) {
    val safe = buildMap<String, Any> {
        params.forEach { (key, value) ->
            when (value) {
                null -> Unit
                is Boolean -> put(key, if (value) "yes" else "no")
                is Int -> put(key, value.toLong())
                is Long, is Double -> put(key, value)
                is Enum<*> -> put(key, value.name.lowercase())
                else -> put(key, value.toString().take(MAX_VALUE_LENGTH))
            }
        }
    }
    logEvent(name, safe)
}

/** Which book an event is about. A book the reader typed in is only ever "manual". */
fun bookParams(workKey: String, title: String? = null): Array<Pair<String, Any?>> =
    if (workKey.isManualKey) {
        arrayOf("book_source" to "manual")
    } else {
        arrayOf(
            "book_source" to if (workKey.isGoogleBooksKey) "google_books" else "open_library",
            "book_id" to workKey,
            "book_title" to title
        )
    }

fun Book.eventParams(): Array<Pair<String, Any?>> = bookParams(workKey, title)

/** [onBookClick], logging that a book was opened from the list called [source]. */
@Composable
fun trackedBookClick(source: String, onBookClick: (String) -> Unit): (String) -> Unit {
    val analytics = LocalAnalytics.current
    return remember(analytics, source, onBookClick) {
        { workKey ->
            analytics.log(Events.BOOK_OPENED, "source" to source, *bookParams(workKey))
            onBookClick(workKey)
        }
    }
}
