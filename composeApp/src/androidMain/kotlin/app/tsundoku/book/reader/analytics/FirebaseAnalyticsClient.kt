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
        setUserProperty(UserProperties.BUILD, BuildConfig.BUILD_TYPE)
        crashlytics.setCustomKey(UserProperties.BUILD, BuildConfig.BUILD_TYPE)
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

    override fun setUserProperty(name: String, value: String?) = analytics.setUserProperty(name, value)

    override fun recordError(error: Throwable) = crashlytics.recordException(error)

    override fun setCollectionEnabled(enabled: Boolean) {
        analytics.setAnalyticsCollectionEnabled(enabled)
        crashlytics.setCrashlyticsCollectionEnabled(enabled)
    }
}
