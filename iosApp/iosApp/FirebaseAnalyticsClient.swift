import ComposeApp
import FirebaseAnalytics
import FirebaseCore
import FirebaseCrashlytics

/// The iOS half of the shared Kotlin `Analytics` interface.
final class FirebaseAnalyticsClient: ComposeApp.Analytics {

    init() {
        FirebaseApp.configure()
        #if DEBUG
        let build = "debug"
        // Off before anything can crash: debug crashes would count against real readers' numbers
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(false)
        // A release build installed over this one would otherwise send them
        Crashlytics.crashlytics().deleteUnsentReports()
        #else
        let build = "release"
        #endif
        setUserProperty(name: "build", value: build)
    }

    func logEvent(name: String, params: [String: Any]) {
        FirebaseAnalytics.Analytics.logEvent(name, parameters: params)
    }

    func setUserProperty(name: String, value: String?) {
        FirebaseAnalytics.Analytics.setUserProperty(value, forName: name)
        Crashlytics.crashlytics().setCustomValue(value ?? "", forKey: name)
    }

    func setCrashKey(name: String, value: String) {
        Crashlytics.crashlytics().setCustomValue(value, forKey: name)
    }

    /// The error's message stays on the phone: it can quote the reader's own words.
    func recordError(area: String, error: KotlinThrowable) {
        let name = String(describing: type(of: error))
        let model = ExceptionModel(name: name, reason: area)
        let stack = error.getStackTrace()
        model.stackTrace = (0..<stack.size).compactMap { index in
            stack.get(index: index).map { StackFrame(symbol: $0 as String, file: "", line: 0) }
        }
        Crashlytics.crashlytics().record(exceptionModel: model)
    }

    func setCollectionEnabled(enabled: Bool) {
        FirebaseAnalytics.Analytics.setAnalyticsCollectionEnabled(enabled)
        #if !DEBUG
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(enabled)
        #endif
    }
}
