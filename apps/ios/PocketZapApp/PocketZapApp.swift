import SwiftUI
import PocketZapKit
import RustBridge
import AppSecurity

@main
struct PocketZapApp: App {
    @State private var session = SessionStore()

    var body: some Scene {
        WindowGroup {
            PocketZapRootView(
                model: session.model,
                vault: session.vault,
                biometricGate: session.biometricGate
            )
            .onOpenURL { url in
                NotificationCenter.default.post(
                    name: .pocketZapExternalCallback,
                    object: url
                )
            }
        }
    }
}
