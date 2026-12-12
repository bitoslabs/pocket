import SwiftUI
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

import AICore
import AppSecurity
import CoreUI
import DesignSystem
import RustBridge

/// Personal API keys for ZCode, Pi and other OpenAI-compatible CLI tools.
struct ApiKeysCard: View {
    let model: AppModel
    let vault: any SecretKeyVault

    @State private var keys: [AIApiKey] = []
    @State private var apps: [AIApiKeyApp] = []
    @State private var loading = false
    @State private var error: String?
    @State private var showCreate = false
    @State private var revealed: RevealedApiKey?
    @State private var pendingRevoke: AIApiKey?
    @State private var copied = false

    private var client: AIClient { AIClient(model: model, vault: vault) }
    private var baseURL: String { client.apiKeyBaseURL }

    var body: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
            baseURLBlock

            if !model.authenticated {
                Text("Sign in with Nostr to create API keys.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            } else if loading {
                ProgressView()
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, PocketZapSpacing.md)
            } else if let error {
                VStack(alignment: .leading, spacing: 8) {
                    Text(error)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.expense)
                    Button("Retry") { Task { await load() } }
                        .buttonStyle(.bordered)
                }
            } else if keys.isEmpty {
                PocketZapEmptyState(
                    title: "No API keys yet",
                    message: "Create one, then paste it into your CLI's OpenAI-compatible provider settings.",
                    systemImage: "key.horizontal"
                )
            } else {
                VStack(spacing: 0) {
                    ForEach(keys) { key in
                        keyRow(key)
                        if key.id != keys.last?.id {
                            Divider().overlay(PocketZapColors.borderSoft)
                        }
                    }
                }
            }

            if model.authenticated {
                Button {
                    showCreate = true
                } label: {
                    Label("Create key", systemImage: "plus.circle")
                }
                .buttonStyle(.borderedProminent)
                .tint(PocketZapColors.accent)
            }

            Text("Keys only work with AI endpoints and cannot manage apps, keys, or billing.")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
        }
        .padding(PocketZapSpacing.lg)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .task { await load() }
        .sheet(isPresented: $showCreate) {
            CreateApiKeySheet(apps: apps) { name, appId, expiresInDays in
                Task { await create(name: name, appId: appId, expiresInDays: expiresInDays) }
            }
        }
        .sheet(item: $revealed) { item in
            SecretRevealSheet(
                title: "Copy your API key",
                message: "This is the only time the full key is shown. Copy it now; if you lose it, revoke the key and create a new one.\n\nBase URL: \(baseURL)\n\nIn ZCode, Pi or any OpenAI-compatible tool, use this key as the API key.",
                secret: item.value,
                primaryActionTitle: "Done",
                onDone: { revealed = nil }
            )
        }
        .confirmationDialog(
            "Revoke API key?",
            isPresented: Binding(
                get: { pendingRevoke != nil },
                set: { if !$0 { pendingRevoke = nil } }
            ),
            presenting: pendingRevoke
        ) { key in
            Button("Revoke", role: .destructive) {
                Task { await revoke(key) }
            }
        } message: { key in
            Text("“\(key.name)” will stop working immediately. Any CLI using it must be given a new key.")
        }
    }

    private var baseURLBlock: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("OpenAI-compatible base URL")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            HStack(spacing: 8) {
                Text(baseURL)
                    .font(.system(.caption, design: .monospaced))
                    .foregroundStyle(PocketZapColors.text)
                    .textSelection(.enabled)
                Spacer()
                Button {
                    copyToClipboard(baseURL)
                    copied = true
                    Task {
                        try? await Task.sleep(nanoseconds: 1_400_000_000)
                        copied = false
                    }
                } label: {
                    Image(systemName: copied ? "checkmark" : "doc.on.doc")
                }
                .buttonStyle(.bordered)
                .accessibilityLabel("Copy base URL")
            }
        }
        .padding(12)
        .background(PocketZapColors.surface2)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }

    private func keyRow(_ key: AIApiKey) -> some View {
        HStack(alignment: .top, spacing: 10) {
            PocketZapIconChip(systemImage: "key.horizontal", tint: PocketZapColors.accent, size: 36)
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(key.name)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(key.appName)
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(PocketZapColors.surface2)
                        .clipShape(Capsule())
                }
                Text("\(key.prefix)…")
                    .font(.system(.caption2, design: .monospaced))
                    .foregroundStyle(PocketZapColors.text2)
                Text(
                    "Created \(displayDate(key.createdAt)) · "
                        + (key.lastUsedAt.map { "Last used \(displayDate($0))" } ?? "Never used")
                        + " · "
                        + (key.expiresAt.map { "Expires \(displayDate($0))" } ?? "No expiry")
                )
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            }
            Spacer(minLength: 6)
            Button("Revoke", role: .destructive) {
                pendingRevoke = key
            }
            .font(.caption.weight(.semibold))
            .buttonStyle(.bordered)
        }
        .padding(.vertical, 8)
    }

    @MainActor
    private func load() async {
        guard model.authenticated else { return }
        loading = true
        error = nil
        do {
            let result = try await client.listApiKeys()
            keys = result.keys
            apps = result.availableApps
        } catch {
            self.error = error.localizedDescription
        }
        loading = false
    }

    @MainActor
    private func create(name: String, appId: String, expiresInDays: Int?) async {
        do {
            let result = try await client.createApiKey(
                name: name,
                appId: appId,
                expiresInDays: expiresInDays
            )
            revealed = RevealedApiKey(value: result.apiKey)
            await load()
        } catch {
            self.error = error.localizedDescription
        }
    }

    @MainActor
    private func revoke(_ key: AIApiKey) async {
        pendingRevoke = nil
        do {
            try await client.revokeApiKey(id: key.id)
            await load()
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func displayDate(_ iso: String?) -> String {
        guard let iso else { return "—" }
        let formatter = ISO8601DateFormatter()
        guard let date = formatter.date(from: iso) else { return String(iso.prefix(10)) }
        return PocketZapFormat.dateOnly(ms: Int64(date.timeIntervalSince1970 * 1000))
    }

    private func copyToClipboard(_ value: String) {
        #if canImport(UIKit)
        UIPasteboard.general.string = value
        #elseif canImport(AppKit)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
    }
}

private struct RevealedApiKey: Identifiable {
    let id = UUID()
    let value: String
}

private struct CreateApiKeySheet: View {
    let apps: [AIApiKeyApp]
    let onCreate: (String, String, Int?) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var appId = "cli"
    @State private var expiryDays = 90

    private var choices: [AIApiKeyApp] {
        apps.isEmpty ? [AIApiKeyApp(id: "cli", name: "Bitdigo CLI")] : apps
    }

    private var trimmedName: String {
        name.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Name", text: $name)
                        .autocorrectionDisabled()
                } footer: {
                    Text("A label to recognise this key, e.g. zcode-laptop.")
                }

                Section {
                    Picker("App", selection: $appId) {
                        ForEach(choices) { app in
                            Text("\(app.name) (\(app.id))").tag(app.id)
                        }
                    }
                } footer: {
                    Text("The app controls the system prompt, rate limits, and allowed models.")
                }

                Section {
                    Picker("Expires", selection: $expiryDays) {
                        Text("30 days").tag(30)
                        Text("90 days").tag(90)
                        Text("1 year").tag(365)
                        Text("Never").tag(0)
                    }
                }
            }
            .navigationTitle("Create API key")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(trimmedName, appId, expiryDays == 0 ? nil : expiryDays)
                        dismiss()
                    }
                    .disabled(trimmedName.isEmpty)
                }
            }
        }
        .onAppear {
            if !choices.contains(where: { $0.id == appId }) {
                appId = choices.first?.id ?? "cli"
            }
        }
    }
}
