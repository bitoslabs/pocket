import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity

public struct LoginView: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate
    private let onComplete: () -> Void

    @Environment(\.dismiss) private var dismiss

    @State private var secret = ""
    @State private var generatedNsec: String?
    @State private var isWorking = false
    @State private var localError: String?

    public init(
        model: AppModel,
        vault: any SecretKeyVault,
        biometricGate: BiometricGate = BiometricGate(),
        onComplete: @escaping () -> Void = {}
    ) {
        self.model = model
        self.vault = vault
        self.biometricGate = biometricGate
        self.onComplete = onComplete
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
                VStack(alignment: .leading, spacing: PocketZapSpacing.xs) {
                    Image(systemName: "bolt.circle.fill")
                        .font(.system(size: 44))
                        .foregroundStyle(PocketZapColors.zap)
                    Text("Welcome to PocketZap")
                        .font(.largeTitle.bold())
                        .foregroundStyle(PocketZapColors.text)
                    Text("Sign in with a Nostr secret key, create a new account, or keep using the local guest ledger.")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                }

                if let localError {
                    PocketZapErrorBanner(message: localError) { self.localError = nil }
                }
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }

                PocketZapCard {
                    VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                        Text("Secret key")
                            .font(.headline)
                            .foregroundStyle(PocketZapColors.text)
                        Text("Paste an existing `nsec` (or hex) to import your identity.")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                        SecureField("nsec1…", text: $secret)
                            .textFieldStyle(.roundedBorder)
                            .font(.system(.body, design: .monospaced))

                        HStack(spacing: PocketZapSpacing.sm) {
                            Button("Import") {
                                importSecret()
                            }
                            .buttonStyle(.borderedProminent)
                            .disabled(secret.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isWorking)

                            Button("Generate new account") {
                                generateAccount()
                            }
                            .buttonStyle(.bordered)
                            .disabled(isWorking)
                        }

                        if biometricGate.isAvailable {
                            Button {
                                unlockWithBiometrics()
                            } label: {
                                Label("Unlock with \(biometricGate.biometryLabel)", systemImage: "faceid")
                            }
                            .buttonStyle(.bordered)
                            .disabled(!vault.hasStoredNsec || isWorking)
                        }
                    }
                }

                Button {
                    finish()
                } label: {
                    Text("Continue as guest")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }
            .padding(PocketZapSpacing.base)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .alert("Save your nsec", isPresented: Binding(
            get: { generatedNsec != nil },
            set: { if !$0 { generatedNsec = nil } }
        )) {
            Button("I saved it") {
                generatedNsec = nil
                finish()
            }
        } message: {
            Text("This key is shown only once and has been stored in the Keychain:\n\(generatedNsec ?? "")")
        }
    }

    private func importSecret() {
        let value = secret.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !value.isEmpty else { return }
        isWorking = true
        localError = nil
        Task {
            let signedIn = await model.signIn(secret: value)
            if signedIn {
                do {
                    try vault.saveNsec(value)
                } catch {
                    localError = error.localizedDescription
                }
                finish()
            } else {
                localError = "The secret key could not be imported."
            }
            isWorking = false
        }
    }

    private func generateAccount() {
        isWorking = true
        localError = nil
        Task {
            if let info = await model.createAccount(), let nsec = info.nsec {
                do {
                    try vault.saveNsec(nsec)
                    generatedNsec = nsec
                } catch {
                    localError = error.localizedDescription
                }
            } else {
                localError = "Could not generate an account."
            }
            isWorking = false
        }
    }

    private func unlockWithBiometrics() {
        isWorking = true
        localError = nil
        Task {
            let allowed = await biometricGate.authenticate()
            guard allowed else {
                localError = "\(biometricGate.biometryLabel) authentication failed."
                isWorking = false
                return
            }
            do {
                if let stored = try vault.loadNsec(), !stored.isEmpty {
                    _ = await model.signIn(secret: stored)
                    isWorking = false
                    finish()
                    return
                }
            } catch {
                localError = error.localizedDescription
            }
            isWorking = false
        }
    }

    private func finish() {
        onComplete()
        dismiss()
    }
}

public struct LockScreen: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate
    private let onUnlock: () -> Void
    private let onUseSecret: () -> Void
    private let onGuest: () -> Void

    @State private var isWorking = false
    @State private var message: String?

    public init(
        model: AppModel,
        vault: any SecretKeyVault,
        biometricGate: BiometricGate = BiometricGate(),
        onUnlock: @escaping () -> Void,
        onUseSecret: @escaping () -> Void,
        onGuest: @escaping () -> Void
    ) {
        self.model = model
        self.vault = vault
        self.biometricGate = biometricGate
        self.onUnlock = onUnlock
        self.onUseSecret = onUseSecret
        self.onGuest = onGuest
    }

    public var body: some View {
        VStack(spacing: PocketZapSpacing.base) {
            Image(systemName: "lock.shield.fill")
                .font(.system(size: 56))
                .foregroundStyle(PocketZapColors.accent)
            Text("PocketZap is locked")
                .font(.title2.bold())
                .foregroundStyle(PocketZapColors.text)
            Text("Unlock to load your signing key from the Keychain.")
                .font(.subheadline)
                .foregroundStyle(PocketZapColors.text2)

            if let message {
                Text(message)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.expense)
            }

            if biometricGate.isAvailable && vault.hasStoredNsec {
                Button {
                    unlock()
                } label: {
                    Label("Unlock with \(biometricGate.biometryLabel)", systemImage: "faceid")
                }
                .buttonStyle(.borderedProminent)
                .disabled(isWorking)
            }

            Button("Use secret key") { onUseSecret() }
                .buttonStyle(.bordered)
            Button("Continue as guest") { onGuest() }
                .buttonStyle(.plain)
                .foregroundStyle(PocketZapColors.muted)
        }
        .padding(PocketZapSpacing.xl)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(PocketZapColors.bg)
    }

    private func unlock() {
        isWorking = true
        message = nil
        Task {
            let allowed = await biometricGate.authenticate()
            guard allowed else {
                message = "Authentication failed."
                isWorking = false
                return
            }
            do {
                if let stored = try vault.loadNsec(), !stored.isEmpty {
                    let ok = await model.signIn(secret: stored)
                    isWorking = false
                    if ok {
                        onUnlock()
                    } else {
                        message = "Stored key could not be imported."
                    }
                    return
                }
            } catch {
                message = error.localizedDescription
            }
            isWorking = false
        }
    }
}
