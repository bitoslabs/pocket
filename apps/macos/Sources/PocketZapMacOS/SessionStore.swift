import Foundation
import Observation
import RustBridge
import AppSecurity

@Observable
@MainActor
final class SessionStore {
    enum UnlockOutcome: Sendable {
        case unlocked
        case needsLogin
        case locked
    }

    let model: AppModel
    let vault: any SecretKeyVault
    let biometricGate: BiometricGate

    init() {
        self.model = AppModel(client: RustCoreClient())
        self.vault = KeychainSecretVault()
        self.biometricGate = BiometricGate()
    }

    func bootstrapAndUnlock() async -> UnlockOutcome {
        await model.bootstrap()

        guard let nsec = try? vault.loadNsec(), !nsec.isEmpty else {
            return model.authenticated ? .unlocked : .needsLogin
        }

        if biometricGate.isAvailable {
            let allowed = await biometricGate.authenticate()
            guard allowed else { return .locked }
        }

        let signedIn = await model.signIn(secret: nsec)
        return signedIn ? .unlocked : .needsLogin
    }
}
