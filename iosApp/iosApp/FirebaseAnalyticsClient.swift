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
        #else
        let build = "release"
        #endif
        setUserProperty(name: "build", value: build)
        Crashlytics.crashlytics().setCustomValue(build, forKey: "build")
    }

    func logEvent(name: String, params: [String: Any]) {
        FirebaseAnalytics.Analytics.logEvent(name, parameters: params)
    }

    func setUserProperty(name: String, value: String?) {
        FirebaseAnalytics.Analytics.setUserProperty(value, forName: name)
    }

    func recordError(error: KotlinThrowable) {
        let name = String(describing: type(of: error))
        let model = ExceptionModel(name: name, reason: error.message ?? "")
        let stack = error.getStackTrace()
        model.stackTrace = (0..<stack.size).compactMap { index in
            stack.get(index: index).map { StackFrame(symbol: $0 as String, file: "", line: 0) }
        }
        Crashlytics.crashlytics().record(exceptionModel: model)
    }

    func setCollectionEnabled(enabled: Bool) {
        FirebaseAnalytics.Analytics.setAnalyticsCollectionEnabled(enabled)
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(enabled)
    }
}
