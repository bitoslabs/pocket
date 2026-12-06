import Foundation
import Observation
import RustBridge
import AppSecurity

@Observable
@MainActor
final class SessionStore {
    let model: AppModel
    let vault: any SecretKeyVault
    let biometricGate: BiometricGate

    init() {
        self.model = AppModel(client: RustCoreClient())
        self.vault = KeychainSecretVault()
        self.biometricGate = BiometricGate()
    }
}
