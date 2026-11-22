import SwiftUI
import UIKit
import MworoziShared

struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let baseUrl = Bundle.main.object(forInfoDictionaryKey: "MworoziApiBaseURL") as? String ?? "https://mworozi.rw/api/v1/"
        return MainViewControllerKt.MainViewController(baseUrl: baseUrl)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main
struct MworoziIOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
        }
    }
}
