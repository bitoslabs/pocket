import Foundation
import Observation

@Observable
@MainActor
final class SessionStore {
    var activeOwner: String = "guest"
    var isUnlocked: Bool = true
}
