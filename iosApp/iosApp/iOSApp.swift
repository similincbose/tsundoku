import UIKit
import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    /// Created with the app, so a crash while starting is still reported
    private let analytics = FirebaseAnalyticsClient()

    var body: some Scene {
        WindowGroup {
            ContentView(analytics: analytics)
                .ignoresSafeArea(.all)
        }
    }
}
