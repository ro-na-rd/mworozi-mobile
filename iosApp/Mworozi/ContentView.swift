import SwiftUI
import UIKit
import MworoziShared

/** The shared Kotlin Multiplatform app (registration, farms and the offline queues). */
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let baseUrl = Bundle.main.object(forInfoDictionaryKey: "MworoziApiBaseURL") as? String ?? "https://mworozi.rw/api/v1/"
        return MainViewControllerKt.MainViewController(baseUrl: baseUrl)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/** Dark green of the association name, as on Android (MworoziDarkGreen, #1B5E20). */
private let mworoziDarkGreen = Color(red: 0x1B / 255.0, green: 0x5E / 255.0, blue: 0x20 / 255.0)

/** The splash page, as on Android: white, the coat of arms and the association name, for 4.5 seconds. */
struct SplashView: View {
    var body: some View {
        ZStack {
            Color.white.ignoresSafeArea()
            VStack(spacing: 16) {
                Image("SplashEmblem")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 120, height: 120)
                    .accessibilityLabel("Coat of arms of the Republic of Rwanda")
                Text("MWOROZI ASSOCIATION")
                    .font(.system(size: 16, weight: .bold))
                    .tracking(1)
                    .foregroundColor(mworoziDarkGreen)
                    .multilineTextAlignment(.center)
            }
        }
    }
}

struct RootView: View {
    @State private var showSplash = true

    var body: some View {
        ZStack {
            ContentView().ignoresSafeArea()
            if showSplash {
                SplashView().transition(.opacity)
            }
        }
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 4.5) {
                withAnimation(.easeOut(duration: 0.3)) { showSplash = false }
            }
        }
    }
}

@main
struct MworoziIOSApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}
