import SwiftUI
import AppSecurity
import CoreUI
import DesignSystem
import RustBridge

/// Lightning Wallet (NIP-47 NWC) connection card stored in Keychain.
struct SettingsNwcCard: View {
    let model: AppModel
    let vault: any SecretKeyVault

    @State private var uriInput = ""
    @State private var info: NwcInfoDTO?
    @State private var balanceSats: Int64?
    @State private var statusMessage: String?
    @State private var isWorking = false

    var body: some View {
        SettingsCard(title: "Lightning Wallet (NWC)") {
            if let info {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(info.lud16 ?? String(info.walletPubkey.prefix(16)) + "…")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                        if let balanceSats {
                            Text("\(balanceSats) sats")
                                .font(.caption)
                                .foregroundStyle(PocketZapColors.income)
                        } else {
                            Text("\(info.relays.count) relay(s) connected")
                                .font(.caption)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                    Spacer()
                    PocketZapBadge("Connected", tint: PocketZapColors.income)
                }

                HStack(spacing: PocketZapSpacing.sm) {
                    Button("Sync wallet") { syncWallet() }
                        .buttonStyle(.borderedProminent)
                        .tint(PocketZapColors.accent)
                    Button("Balance") { checkBalance() }
                        .buttonStyle(.bordered)
                    Button("Disconnect", role: .destructive) { disconnect() }
                        .buttonStyle(.bordered)
                }
                .disabled(isWorking)
            } else {
                Text("Paste a nostr+walletconnect:// URI from Alby, Mutiny, Primal, or Zeus to auto-log Lightning payments.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                SecureField("nostr+walletconnect://...", text: $uriInput)
                    .textFieldStyle(.roundedBorder)
                Button("Connect wallet") { connect() }
                    .buttonStyle(.borderedProminent)
                    .tint(PocketZapColors.accent)
                    .disabled(uriInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isWorking)
            }

            if let statusMessage {
                Text(statusMessage)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
        .task { await loadStored() }
    }

    private func loadStored() async {
        guard let stored = try? vault.loadNwcUri(), !stored.isEmpty else {
            info = nil
            return
        }
        info = await model.nwcInfo(uri: stored)
    }

    private func connect() {
        let trimmed = uriInput.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        isWorking = true
        statusMessage = nil
        Task {
            defer { isWorking = false }
            guard let parsed = await model.nwcInfo(uri: trimmed) else {
                statusMessage = model.errorMessage ?? "Invalid NWC URI."
                return
            }
            do {
                try vault.saveNwcUri(trimmed)
                info = parsed
                uriInput = ""
                statusMessage = "Wallet connected."
            } catch {
                statusMessage = error.localizedDescription
            }
        }
    }

    private func checkBalance() {
        guard let stored = try? vault.loadNwcUri(), !stored.isEmpty else { return }
        isWorking = true
        Task {
            defer { isWorking = false }
            if let sats = await model.nwcBalanceSats(uri: stored) {
                balanceSats = sats
                statusMessage = "Wallet balance: \(sats) sats"
            } else {
                statusMessage = model.errorMessage ?? "Could not fetch balance."
            }
        }
    }

    private func syncWallet() {
        guard let stored = try? vault.loadNwcUri(), !stored.isEmpty else { return }
        isWorking = true
        Task {
            defer { isWorking = false }
            if let report = await model.nwcSyncTransactions(uri: stored) {
                statusMessage = "Synced \(report.merged ?? 0) new payment(s) (\(report.fetched ?? 0) fetched)."
            } else {
                statusMessage = model.errorMessage ?? "Wallet sync failed."
            }
        }
    }

    private func disconnect() {
        try? vault.wipeNwcUri()
        info = nil
        balanceSats = nil
        statusMessage = "Wallet disconnected."
    }
}
