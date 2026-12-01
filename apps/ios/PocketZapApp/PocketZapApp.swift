import SwiftUI
import PocketZapKit

@main
struct PocketZapApp: App {
    @State private var session = SessionStore()

    var body: some Scene {
        WindowGroup {
            PocketZapRootView(ownerLabel: session.activeOwner)
        }
    }
}
