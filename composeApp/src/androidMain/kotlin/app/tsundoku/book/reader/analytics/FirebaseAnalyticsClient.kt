package app.tsundoku.book.reader.analytics

import android.content.Context
import android.os.Bundle
import app.tsundoku.book.reader.BuildConfig
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Crashlytics also keeps the last events before a crash, so crash reports show what led to it. */
class FirebaseAnalyticsClient(context: Context) : Analytics {

    private val analytics = FirebaseAnalytics.getInstance(context)
    private val crashlytics = FirebaseCrashlytics.getInstance()

    init {
        // Off before anything can crash: debug crashes would count against real readers' numbers
        if (BuildConfig.DEBUG) {
            crashlytics.setCrashlyticsCollectionEnabled(false)
            // A release build installed over this one would otherwise send them
            crashlytics.deleteUnsentReports()
        }
        setUserProperty(UserProperties.BUILD, BuildConfig.BUILD_TYPE)
    }

    override fun logEvent(name: String, params: Map<String, Any>) {
        val bundle = Bundle(params.size)
        params.forEach { (key, value) ->
            when (value) {
                is Long -> bundle.putLong(key, value)
                is Double -> bundle.putDouble(key, value)
                else -> bundle.putString(key, value.toString())
            }
        }
        analytics.logEvent(name, bundle)
    }

    override fun setUserProperty(name: String, value: String?) {
        analytics.setUserProperty(name, value)
        crashlytics.setCustomKey(name, value.orEmpty())
    }

    override fun setCrashKey(name: String, value: String) = crashlytics.setCustomKey(name, value)

    override fun recordError(area: String, error: Throwable) = crashlytics.recordException(HandledError(area, error))

    override fun setCollectionEnabled(enabled: Boolean) {
        analytics.setAnalyticsCollectionEnabled(enabled)
        crashlytics.setCrashlyticsCollectionEnabled(enabled && !BuildConfig.DEBUG)
    }
}

/** [error] with its type, stack and causes but not its message, which can quote the reader's own words. */
private class HandledError(area: String, error: Throwable, depth: Int = 0) : Exception(
    "$area: ${error.javaClass.name}",
    error.cause?.takeIf { depth < MAX_CAUSES }?.let { HandledError(area, it, depth + 1) }
) {
    init {
        stackTrace = error.stackTrace
    }

    private companion object {
        const val MAX_CAUSES = 4
    }
}
