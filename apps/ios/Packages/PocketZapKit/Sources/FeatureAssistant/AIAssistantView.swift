import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity
import AICore

#if os(iOS)
import UIKit
#elseif os(macOS)
import AppKit
#endif

@MainActor
public struct AIAssistantView: View {
    private let appModel: AppModel
    private let vault: any SecretKeyVault
    @State private var assistant: AIAssistantModel
    @State private var draft = ""

    public init(model: AppModel, vault: any SecretKeyVault) {
        self.appModel = model
        self.vault = vault
        _assistant = State(initialValue: AIAssistantModel(model: model, vault: vault))
    }

    public var body: some View {
        @Bindable var assistant = assistant

        VStack(spacing: 0) {
            header
            Divider().overlay(PocketZapColors.borderSoft)

            if appModel.authenticated {
                conversation
                composer
            } else {
                connectState
            }
        }
        .background(PocketZapColors.bg)
        .navigationTitle("Assistant")
        .task { await assistant.load() }
        .sheet(isPresented: $assistant.showTopup) {
            topupSheet
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            ZStack {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(PocketZapColors.accent.opacity(0.14))
                    .frame(width: 38, height: 38)
                Image(systemName: "sparkles")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(PocketZapColors.accent)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text("PocketZap assistant")
                    .font(.headline)
                    .foregroundStyle(PocketZapColors.text)
                Text(
                    assistant.balanceUnits.map { "\($0) credits · private" }
                        ?? "Local data in, private answers out"
                )
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Button {
                assistant.newChat()
            } label: {
                Image(systemName: "square.and.pencil")
                    .foregroundStyle(PocketZapColors.text2)
            }
            .buttonStyle(.borderless)
            .help("New chat")
            .accessibilityLabel("New chat")
            Button {
                Task { await assistant.loadTopup() }
            } label: {
                Image(systemName: "bolt.badge.plus")
                    .foregroundStyle(PocketZapColors.accent)
            }
            .buttonStyle(.borderless)
            .help("Top up AI credits")
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
    }

    @ViewBuilder
    private var conversation: some View {
        if assistant.messages.isEmpty {
            emptyState
        } else {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 10) {
                        ForEach(assistant.messages) { item in
                            messageRow(item)
                                .id(item.id)
                        }
                    }
                    .padding(16)
                }
                .onChange(of: assistant.messages.count) { _, _ in scroll(proxy) }
                .onChange(of: assistant.messages.last?.text) { _, _ in scroll(proxy) }
            }
        }
    }

    private func scroll(_ proxy: ScrollViewProxy) {
        guard let last = assistant.messages.last else { return }
        withAnimation(.easeOut(duration: 0.15)) {
            proxy.scrollTo(last.id, anchor: .bottom)
        }
    }

    private var emptyState: some View {
        ScrollView {
            VStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(PocketZapColors.accent.opacity(0.14))
                        .frame(width: 54, height: 54)
                    Image(systemName: "sparkles")
                        .font(.system(size: 23, weight: .semibold))
                        .foregroundStyle(PocketZapColors.accent)
                }
                Text("Ask your money anything")
                    .font(.title3.bold())
                    .foregroundStyle(PocketZapColors.text)
                Text("The assistant reads local aggregates through tools and never saves a transaction without your confirmation.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: 380)

                VStack(spacing: 8) {
                    ForEach(suggestions, id: \.self) { prompt in
                        Button {
                            draft = prompt
                            send()
                        } label: {
                            Text(prompt)
                                .font(.caption.weight(.semibold))
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 9)
                                .background(PocketZapColors.surface)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .frame(maxWidth: 420)
                .padding(.top, 6)

                Text("Zero-retention by default · aggregates only · no private keys")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            .frame(maxWidth: .infinity)
            .padding(24)
        }
    }

    @ViewBuilder
    private func messageRow(_ item: AIAssistantModel.ChatItem) -> some View {
        switch item.role {
        case .user:
            HStack {
                Spacer(minLength: 40)
                Text(item.text)
                    .font(.callout)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 13)
                    .padding(.vertical, 10)
                    .background(PocketZapColors.accent)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
        case .assistant:
            HStack(alignment: .top) {
                bubble {
                    if item.text.isEmpty && item.isStreaming {
                        HStack(spacing: 6) {
                            ProgressView().controlSize(.small)
                            Text("Thinking…")
                                .font(.caption)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    } else {
                        Text(item.text)
                            .font(.callout)
                            .foregroundStyle(PocketZapColors.text)
                            .textSelection(.enabled)
                    }
                }
                Spacer(minLength: 40)
            }
        case .tool:
            HStack(spacing: 6) {
                Image(systemName: "sparkles")
                Text(toolLabel(item.toolName))
            }
            .font(.caption2.weight(.semibold))
            .foregroundStyle(PocketZapColors.muted)
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .overlay(
                Capsule().strokeBorder(PocketZapColors.borderSoft, style: StrokeStyle(lineWidth: 1, dash: [3]))
            )
        case .proposal:
            proposalCard(item)
        }
    }

    private func bubble<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        content()
            .padding(.horizontal, 13)
            .padding(.vertical, 10)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
    }

    private func proposalCard(_ item: AIAssistantModel.ChatItem) -> some View {
        let draft = item.draft
        return VStack(alignment: .leading, spacing: 8) {
            Label("Transaction draft", systemImage: "bolt.fill")
                .font(.caption.weight(.bold))
                .foregroundStyle(PocketZapColors.accent)
            Text("\(draft?.amount ?? "0") \(draft?.currency ?? "SAT")")
                .font(.title3.monospaced().weight(.bold))
                .foregroundStyle(PocketZapColors.text)
            if let category = draft?.category, !category.isEmpty {
                Text("Category: \(category)")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.text2)
            }
            if let note = draft?.note, !note.isEmpty {
                Text(note)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.text2)
            }
            if item.saved {
                Label("Saved", systemImage: "checkmark.circle.fill")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.income)
            } else {
                HStack(spacing: 8) {
                    Button("Save as expense") {
                        Task { await assistant.saveProposal(item) }
                    }
                    .buttonStyle(.borderedProminent)
                    Button("Discard") {
                        assistant.discardProposal(item)
                    }
                    .buttonStyle(.bordered)
                }
            }
        }
        .padding(12)
        .background(PocketZapColors.accent.opacity(0.08))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(PocketZapColors.accent.opacity(0.35), lineWidth: 1)
        )
    }

    private var composer: some View {
        VStack(spacing: 0) {
            Divider().overlay(PocketZapColors.borderSoft)
            HStack(alignment: .bottom, spacing: 8) {
                TextField("Ask about budgets, spending, zaps or journal notes…", text: $draft, axis: .vertical)
                    .lineLimit(1...5)
                    .textFieldStyle(.plain)
                    .font(.callout)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(PocketZapColors.surface2)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .onSubmit { send() }

                if assistant.isBusy {
                    Button("Stop") { assistant.stop() }
                        .buttonStyle(.bordered)
                } else {
                    Button {
                        send()
                    } label: {
                        Image(systemName: "arrow.up")
                            .font(.system(size: 15, weight: .bold))
                            .frame(width: 40, height: 40)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .padding(12)
        }
    }

    private var connectState: some View {
        VStack(spacing: 12) {
            Spacer()
            Image(systemName: "key.horizontal.fill")
                .font(.system(size: 30))
                .foregroundStyle(PocketZapColors.accent)
            Text("Connect to use the assistant")
                .font(.title3.bold())
                .foregroundStyle(PocketZapColors.text)
            Text("Sign in with Nostr first. The assistant authenticates with your key and only receives local aggregates.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 360)
            Spacer()
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var topupSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if let balance = assistant.balanceUnits {
                        Text("Balance: \(balance) credits")
                            .font(.headline)
                            .foregroundStyle(PocketZapColors.text)
                    }
                    Text("Choose a pack. Credits are added after the Lightning invoice is paid.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)

                    ForEach(assistant.packs) { pack in
                        Button {
                            Task { await assistant.createTopup(pack: pack) }
                        } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(pack.label)
                                        .font(.headline)
                                        .foregroundStyle(PocketZapColors.text)
                                    Text("\(pack.credits) credits")
                                        .font(.caption)
                                        .foregroundStyle(PocketZapColors.muted)
                                }
                                Spacer()
                                Text("\(pack.prices["SAT"] ?? "—") sats")
                                    .font(.caption.monospaced().weight(.bold))
                                    .foregroundStyle(PocketZapColors.zap)
                            }
                            .padding(12)
                            .background(PocketZapColors.surface)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }

                    if let invoice = assistant.topupInvoice {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(invoice)
                                .font(.caption2.monospaced())
                                .foregroundStyle(PocketZapColors.text2)
                                .textSelection(.enabled)
                            Button("Copy invoice") { copy(invoice) }
                                .buttonStyle(.bordered)
                        }
                        .padding(12)
                        .background(PocketZapColors.surface2)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    if let status = assistant.topupStatus {
                        Text(status)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text2)
                    }
                    if let error = assistant.errorMessage {
                        Text(error)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.expense)
                    }
                }
                .padding(16)
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Top up AI credits")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { assistant.showTopup = false }
                }
            }
        }
    }

    private func send() {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        draft = ""
        assistant.send(text)
    }

    private func copy(_ value: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
    }

    private func toolLabel(_ name: String?) -> String {
        switch name {
        case "get_monthly_budget_status": return "Checking budgets…"
        case "get_spending_by_category": return "Adding up spending…"
        case "get_zap_summary": return "Counting zaps…"
        case "search_journal_notes": return "Searching private notes…"
        case "propose_transaction": return "Preparing a transaction draft…"
        default: return "Reading local data…"
        }
    }

    private var suggestions: [String] {
        [
            "How are my budgets doing this month?",
            "Where did my money go this month?",
            "How many sats did I zap this month?",
            "What did I write about last week?",
        ]
    }
}
