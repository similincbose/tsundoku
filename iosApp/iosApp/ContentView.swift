import UIKit
import SwiftUI
import ComposeApp

/// Hosts the shared Compose UI. Compose draws its own insets, so the
/// controller is given the full screen.
struct ComposeView: UIViewControllerRepresentable {
    let analytics: FirebaseAnalyticsClient

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(analytics: analytics)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    let analytics: FirebaseAnalyticsClient

    var body: some View {
        ComposeView(analytics: analytics)
            .ignoresSafeArea(.all)
    }
}
