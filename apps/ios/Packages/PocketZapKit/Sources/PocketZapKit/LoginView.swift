import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity
import CoreImage
import CoreImage.CIFilterBuiltins

#if os(iOS)
import UIKit
#elseif os(macOS)
import AppKit
#endif

public extension Notification.Name {
    static let pocketZapExternalCallback = Notification.Name("space.bitos.pocketzap.externalCallback")
}

public struct LoginView: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate
    private let onComplete: () -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

    @State private var secret = ""
    @State private var generatedNsec: String?
    @State private var isWorking = false
    @State private var showSecret = false
    @State private var confirmGenerate = false
    @State private var remoteInput = ""
    @State private var remoteError: String?
    @State private var qrStart: NostrConnectStartDTO?
    @State private var qrImage: Image?
    @State private var qrStatus: String?
    @State private var qrTask: Task<Void, Never>?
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
                VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                    PocketZapBrandMark(
                        accent: PocketZapColors.accent,
                        outlineColor: PocketZapColors.text,
                        wingColor: PocketZapColors.surface2
                    )
                    .frame(width: 62, height: 44)
                    Text(i18n.t("login.title"))
                        .font(.largeTitle.bold())
                        .foregroundStyle(PocketZapColors.text)
                    Text(i18n.t("common.tagline"))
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
                        Text("Paste an existing nsec (or hex) to import your identity. It is stored in the Keychain and never sent to a server.")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)

                        if vault.hasStoredNsec {
                            Text("Importing replaces the key already stored on this device. Back up the current key first.")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.zap)
                        }

                        HStack(spacing: PocketZapSpacing.sm) {
                            Group {
                                if showSecret {
                                    TextField("nsec1…", text: $secret)
                                } else {
                                    SecureField("nsec1…", text: $secret)
                                }
                            }
                            .textFieldStyle(.roundedBorder)
                            .font(.system(.body, design: .monospaced))
                            .autocorrectionDisabled()

                            Button {
                                showSecret.toggle()
                            } label: {
                                Image(systemName: showSecret ? "eye.slash" : "eye")
                                    .foregroundStyle(PocketZapColors.muted)
                            }
                            .buttonStyle(.borderless)
                            .accessibilityLabel(showSecret ? "Hide secret key" : "Show secret key")
                        }

                        HStack(spacing: PocketZapSpacing.sm) {
                            Button(i18n.t("login.login")) {
                                importSecret()
                            }
                            .buttonStyle(.borderedProminent)
                            .disabled(secret.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isWorking)

                            Button(i18n.t("login.generate")) {
                                if vault.hasStoredNsec {
                                    confirmGenerate = true
                                } else {
                                    generateAccount()
                                }
                            }
                            .buttonStyle(.bordered)
                            .disabled(isWorking)
                        }

                        if biometricGate.isAvailable && (vault.hasStoredNsec || vault.hasStoredRemoteSession) {
                            Button {
                                unlockWithBiometrics()
                            } label: {
                                Label(biometricGate.unlockLabel, systemImage: "faceid")
                            }
                            .buttonStyle(.bordered)
                            .disabled(isWorking)
                            Text("Authenticate to load the key already stored on this device.")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                        }

                        if isWorking {
                            ProgressView()
                                .controlSize(.small)
                        }
                    }
                }

                PocketZapCard {
                    VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                        HStack(spacing: 8) {
                            Image(systemName: "link")
                                .foregroundStyle(PocketZapColors.accent)
                            Text(i18n.t("login.remote"))
                                .font(.headline)
                                .foregroundStyle(PocketZapColors.text)
                        }
                        Text("NIP-46 keeps your key in Amber, nsec.app, or another signer app. PocketZap only receives signatures.")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                        if vault.hasStoredNsec || vault.hasStoredRemoteSession {
                            Text("Connecting a remote signer replaces the identity stored on this device. Back up the current key first.")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.zap)
                        }
                        TextField("bunker://… or name@domain", text: $remoteInput)
                            .textFieldStyle(.roundedBorder)
                            .autocorrectionDisabled()
                        if let remoteError {
                            Text(remoteError)
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.expense)
                        }
                        Button {
                            connectRemoteSigner()
                        } label: {
                            Label("Connect with bunker or NIP-05", systemImage: "link")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .disabled(remoteInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isWorking)

                        if let qrImage {
                            HStack {
                                Spacer()
                                qrImage
                                    .resizable()
                                    .interpolation(.none)
                                    .scaledToFit()
                                    .frame(width: 200, height: 200)
                                    .padding(8)
                                    .background(Color.white)
                                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                Spacer()
                            }
                            Text(qrStatus ?? "Scan with Amber, nsec.app or another NIP-46 signer.")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                                .frame(maxWidth: .infinity, alignment: .center)
                            if let uri = qrStart?.uri {
                                Button {
                                    openSignerApp(uri)
                                } label: {
                                    Label(i18n.t("login.openWithApp"), systemImage: "arrow.up.right.square")
                                        .frame(maxWidth: .infinity)
                                }
                                .buttonStyle(.borderedProminent)
                            }
                            HStack {
                                Button("Copy connection URI") {
                                    if let uri = qrStart?.uri { copyToClipboard(uri) }
                                }
                                .buttonStyle(.bordered)
                                Button("Cancel QR") {
                                    cancelQr()
                                }
                                .buttonStyle(.plain)
                                .foregroundStyle(PocketZapColors.expense)
                            }
                        } else {
                            Button {
                                startQr()
                            } label: {
                                Label("Show QR code", systemImage: "qrcode")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.bordered)
                            .disabled(isWorking)
                        }

                        if isWorking {
                            ProgressView()
                                .controlSize(.small)
                        }
                    }
                }
                .onDisappear {
                    cancelQr()
                }
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active, let id = qrStart?.id, qrTask == nil {
                        pollQr(id: id)
                    }
                }
                .onReceive(NotificationCenter.default.publisher(for: .pocketZapExternalCallback)) { _ in
                    if let id = qrStart?.id, qrTask == nil {
                        pollQr(id: id)
                    }
                }

                Button {
                    Task {
                        _ = await model.logout()
                        finish()
                    }
                } label: {
                    Text("Continue as guest")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)

                Text("PocketZap is non-custodial. Your keys and ledger stay on this device.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
                    .frame(maxWidth: .infinity, alignment: .center)
            }
            .padding(PocketZapSpacing.lg)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .confirmationDialog(
            "Replace stored key?",
            isPresented: $confirmGenerate,
            titleVisibility: .visible
        ) {
            Button("Generate new key", role: .destructive) { generateAccount() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("The new key overwrites the nsec stored on this device. Without a backup of the current key you will lose access to that identity.")
        }
        .sheet(isPresented: Binding(
            get: { generatedNsec != nil },
            set: { if !$0 { generatedNsec = nil } }
        )) {
            SecretRevealSheet(
                title: "Save your nsec",
                message: "This key is stored in the Keychain and shown only once. Anyone with it controls this identity. Reveal or copy it now and keep it offline.",
                secret: generatedNsec ?? "",
                primaryActionTitle: "I saved it — continue",
                secondaryActionTitle: "Back to sign in (nsec / other options)",
                onSecondaryAction: {
                    generatedNsec = nil
                    Task {
                        try? vault.wipeNsec()
                        _ = await model.logout()
                    }
                }
            ) {
                generatedNsec = nil
                finish()
            }
            .interactiveDismissDisabled()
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
                    try vault.wipeRemoteSession()
                    try vault.wipeAISession()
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
                    try vault.wipeRemoteSession()
                    try vault.wipeAISession()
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
                if let session = try vault.loadRemoteSession(), !session.isEmpty {
                    let restored = await model.restoreRemoteSigner(session: session)
                    isWorking = false
                    if restored {
                        finish()
                    } else {
                        localError = "The remote signer session could not be restored."
                    }
                    return
                }
            } catch {
                localError = error.localizedDescription
            }
            isWorking = false
        }
    }

    private func connectRemoteSigner() {
        let input = remoteInput.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !input.isEmpty else { return }
        isWorking = true
        remoteError = nil
        localError = nil
        Task {
            guard let result = await model.connectRemoteSigner(input: input),
                  let session = result.session,
                  !session.isEmpty
            else {
                remoteError = model.errorMessage ?? "Could not connect the remote signer."
                isWorking = false
                return
            }
            do {
                try vault.wipeAISession()
                try vault.saveRemoteSession(session)
                try? vault.wipeNsec()
                isWorking = false
                finish()
            } catch {
                remoteError = error.localizedDescription
                isWorking = false
            }
        }
    }

    private func startQr() {
        remoteError = nil
        isWorking = true
        Task { @MainActor in
            guard let start = await model.startNostrConnect(),
                  let id = start.id,
                  let uri = start.uri,
                  !id.isEmpty,
                  !uri.isEmpty
            else {
                remoteError = model.errorMessage ?? "Could not create a signer QR code."
                isWorking = false
                return
            }
            qrStart = start
            qrImage = makeQrImage(uri)
            qrStatus = "Waiting for your signer app to scan…"
            isWorking = false
            pollQr(id: id)
        }
    }

    private func pollQr(id: String) {
        qrTask?.cancel()
        qrTask = Task { @MainActor in
            while !Task.isCancelled {
                guard let result = await model.pollNostrConnect(id: id) else {
                    qrStatus = model.errorMessage ?? "QR login failed."
                    return
                }
                switch result.status {
                case "connected":
                    guard let session = result.session, !session.isEmpty else {
                        qrStatus = "The signer returned no session."
                        return
                    }
                    do {
                        try vault.wipeAISession()
                try vault.saveRemoteSession(session)
                        try? vault.wipeNsec()
                        qrTask?.cancel()
                        finish()
                    } catch {
                        qrStatus = error.localizedDescription
                    }
                    return
                case "expired", "missing":
                    qrStatus = "This QR code expired. Show a new one."
                    qrStart = nil
                    qrImage = nil
                    return
                default:
                    qrStatus = "Waiting for approval in your signer app…"
                    try? await Task.sleep(for: .milliseconds(250))
                }
            }
        }
    }

    private func cancelQr() {
        qrTask?.cancel()
        qrTask = nil
        if let id = qrStart?.id {
            Task { await model.cancelNostrConnect(id: id) }
        }
        qrStart = nil
        qrImage = nil
        qrStatus = nil
    }

    private func makeQrImage(_ value: String) -> Image? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(value.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 8, y: 8))
        let context = CIContext()
        guard let cgImage = context.createCGImage(scaled, from: scaled.extent) else {
            return nil
        }
        #if os(iOS)
        return Image(uiImage: UIImage(cgImage: cgImage))
        #elseif os(macOS)
        return Image(nsImage: NSImage(cgImage: cgImage, size: NSSize(width: cgImage.width, height: cgImage.height)))
        #endif
    }

    private func openSignerApp(_ uri: String) {
        remoteError = nil
        guard let url = URL(string: uri) else {
            remoteError = "Invalid signer connection URI."
            return
        }
        #if os(iOS)
        openURL(url) { accepted in
            if !accepted {
                remoteError = "No Nostr signer app found on this device. Scan the QR code or copy the URI instead."
            }
        }
        #elseif os(macOS)
        if !NSWorkspace.shared.open(url) {
            remoteError = "No Nostr signer app found on this Mac. Scan the QR code or copy the URI instead."
        }
        #endif
    }

    private func copyToClipboard(_ value: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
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
        ScrollView {
            VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
                HStack(spacing: 10) {
                    PocketZapBrandMark(
                        accent: PocketZapColors.accent,
                        outlineColor: PocketZapColors.text,
                        wingColor: PocketZapColors.surface2
                    )
                    .frame(width: 40, height: 30)
                    Text("PocketZap")
                        .font(.headline.bold())
                        .foregroundStyle(PocketZapColors.text)
                    Spacer()
                    Text("PRIVATE FINANCE")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)
                }

                VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle()
                                .fill(PocketZapColors.accent.opacity(0.12))
                                .frame(width: 46, height: 46)
                            Circle()
                                .strokeBorder(PocketZapColors.accent.opacity(0.28), lineWidth: 1)
                                .frame(width: 46, height: 46)
                            Image(systemName: "lock.fill")
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundStyle(PocketZapColors.accent)
                        }
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Welcome back")
                                .font(.title2.bold())
                                .foregroundStyle(PocketZapColors.text)
                            Text("Unlock to load your signing key and private ledger.")
                                .font(.subheadline)
                                .foregroundStyle(PocketZapColors.text2)
                        }
                    }

                    HStack(spacing: 6) {
                        Circle()
                            .fill(PocketZapColors.income)
                            .frame(width: 6, height: 6)
                        Text(vault.hasStoredRemoteSession ? "Remote signer session stored" : "Stored securely on this device")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(PocketZapColors.income)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(PocketZapColors.income.opacity(0.10))
                    .clipShape(Capsule())
                    .overlay(
                        Capsule().strokeBorder(PocketZapColors.income.opacity(0.24), lineWidth: 1)
                    )

                    if let message {
                        Text(message)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.expense)
                    }

                    if biometricGate.isAvailable && (vault.hasStoredNsec || vault.hasStoredRemoteSession) {
                        Button {
                            unlock()
                        } label: {
                            Label(biometricGate.unlockLabel, systemImage: "faceid")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(isWorking)
                        Text("Use your Face ID, Touch ID or device passcode.")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                    } else if vault.hasStoredNsec || vault.hasStoredRemoteSession {
                        Text("Device authentication is unavailable. Use your secret key backup to continue.")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.zap)
                        Button {
                            onUseSecret()
                        } label: {
                            Text("Use secret key")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                    }

                    if isWorking {
                        ProgressView()
                            .controlSize(.small)
                    }

                    Button {
                        onGuest()
                    } label: {
                        Text("Continue as guest")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)

                    if biometricGate.isAvailable && (vault.hasStoredNsec || vault.hasStoredRemoteSession) {
                        Button("Use a different secret key") { onUseSecret() }
                            .buttonStyle(.plain)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.text2)
                            .frame(maxWidth: .infinity)
                    }
                }
                .pocketZapCard(padding: PocketZapSpacing.lg)

                Text("PocketZap is non-custodial.\nYour keys and ledger stay on this device.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
            }
            .padding(PocketZapSpacing.lg)
            .frame(maxWidth: 520, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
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
                        try? vault.wipeRemoteSession()
                        onUnlock()
                    } else {
                        message = "Stored key could not be imported."
                    }
                    return
                }
                if let session = try vault.loadRemoteSession(), !session.isEmpty {
                    let ok = await model.restoreRemoteSigner(session: session)
                    isWorking = false
                    if ok {
                        onUnlock()
                    } else {
                        message = "The remote signer session could not be restored."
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
