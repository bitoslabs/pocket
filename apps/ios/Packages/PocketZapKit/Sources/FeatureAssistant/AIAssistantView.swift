import SwiftUI
import PhotosUI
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
    @State private var photoItem: PhotosPickerItem?
    @State private var attachment: ComposerImage?
    @StateObject private var dictation = SpeechDictation()
    @State private var dictationBase = ""
    @FocusState private var isInputFocused: Bool

    public init(model: AppModel, vault: any SecretKeyVault) {
        self.appModel = model
        self.vault = vault
        _assistant = State(initialValue: AIAssistantModel(model: model, vault: vault))
    }

    public var body: some View {
        @Bindable var assistant = assistant

        VStack(spacing: 0) {
            header

            if appModel.authenticated {
                conversation
                    .safeAreaInset(edge: .bottom, spacing: 0) {
                        composer
                    }
            } else {
                connectState
            }
        }
        .background(PocketZapColors.bg)
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(isInputFocused ? .hidden : .visible, for: .tabBar)
        #endif
        .task { await assistant.load() }
        .onChange(of: photoItem) { _, item in
            Task { await loadPhoto(item) }
        }
        .sheet(isPresented: $assistant.showTopup) {
            topupSheet
        }
    }

    private var header: some View {
        PocketZapPageHeader(
            systemImage: "sparkles",
            title: "PocketZap AI",
            subtitle: assistant.balanceUnits.map { "\($0) credits · private" }
                ?? "Local data in, private answers out"
        ) {
            PocketZapHeaderIconButton(
                systemImage: "square.and.pencil",
                label: "New chat"
            ) {
                dictation.stop()
                draft = ""
                attachment = nil
                photoItem = nil
                assistant.newChat()
            }
            PocketZapHeaderIconButton(
                systemImage: "bolt.badge.plus",
                label: "Top up AI credits",
                accentStyle: true
            ) {
                Task { await assistant.loadTopup() }
            }
        }
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.top, PocketZapSpacing.sm)
        .padding(.bottom, PocketZapSpacing.sm)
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
                    .padding(PocketZapSpacing.lg)
                }
                .scrollDismissesKeyboard(.interactively)
                .onChange(of: assistant.messages.count) { _, _ in scroll(proxy) }
                .onChange(of: assistant.messages.last?.text) { _, _ in scroll(proxy) }
                .onChange(of: isInputFocused) { _, focused in
                    if focused { scroll(proxy) }
                }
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

                let columns = [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
                let promptIcons = ["target", "chart.pie.fill", "bolt.fill", "book.closed.fill"]
                LazyVGrid(columns: columns, spacing: 10) {
                    ForEach(Array(suggestions.enumerated()), id: \.offset) { idx, prompt in
                        Button {
                            draft = prompt
                            send()
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                Image(systemName: promptIcons[idx % promptIcons.count])
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(PocketZapColors.accent)
                                    .frame(width: 28, height: 28)
                                    .background(
                                        PocketZapColors.accent.opacity(0.12),
                                        in: RoundedRectangle(cornerRadius: 8, style: .continuous)
                                    )
                                Text(prompt)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.text)
                                    .multilineTextAlignment(.leading)
                                    .lineLimit(3)
                            }
                            .frame(maxWidth: .infinity, minHeight: 88, alignment: .topLeading)
                            .padding(12)
                            .background(PocketZapColors.surface)
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .frame(maxWidth: 440)
                .padding(.top, 6)

                Text("Zero-retention by default · aggregates only · no private keys")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            .frame(maxWidth: .infinity)
            .padding(24)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    @ViewBuilder
    private func messageRow(_ item: AIAssistantModel.ChatItem) -> some View {
        switch item.role {
        case .user:
            HStack {
                Spacer(minLength: 40)
                VStack(alignment: .leading, spacing: 6) {
                    if let dataURL = item.imageDataURL, let image = image(from: dataURL) {
                        image
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: 240, maxHeight: 220)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                    Text(item.text)
                        .font(.callout)
                        .foregroundStyle(.white)
                }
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
            VStack(alignment: .leading, spacing: 8) {
                if let attachment {
                    HStack(spacing: 8) {
                        attachment.preview
                            .resizable()
                            .scaledToFill()
                            .frame(width: 46, height: 46)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        Text(attachment.name)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.text2)
                            .lineLimit(1)
                        Spacer()
                        Button {
                            self.attachment = nil
                            photoItem = nil
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 12, weight: .bold))
                                .frame(width: 28, height: 28)
                                .background(PocketZapColors.surface2, in: Circle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("Remove image")
                    }
                }

                TextField("Ask about budgets, spending, zaps or journal notes…", text: $draft, axis: .vertical)
                    .lineLimit(1...5)
                    .textFieldStyle(.plain)
                    .font(.callout)
                    .focused($isInputFocused)
                    .padding(.horizontal, 2)
                    .onSubmit { send() }

                HStack(spacing: 4) {
                    PhotosPicker(selection: $photoItem, matching: .images) {
                        Image(systemName: "photo.on.rectangle.angled")
                            .font(.system(size: 17, weight: .medium))
                            .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)
                    .foregroundStyle(PocketZapColors.text2)
                    .accessibilityLabel("Attach image")

                    Button {
                        toggleDictation()
                    } label: {
                        Image(systemName: dictation.isListening ? "mic.fill" : "mic")
                            .font(.system(size: 17, weight: .medium))
                            .frame(width: 36, height: 36)
                            .background(
                                dictation.isListening ? PocketZapColors.expense.opacity(0.14) : .clear,
                                in: Circle()
                            )
                            .foregroundStyle(
                                dictation.isListening ? PocketZapColors.expense : PocketZapColors.text2
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(dictation.isListening ? "Stop listening" : "Voice input")

                    Spacer()

                    if assistant.isBusy {
                        Button {
                            assistant.stop()
                        } label: {
                            Image(systemName: "stop.fill")
                                .font(.system(size: 13, weight: .bold))
                                .frame(width: 36, height: 36)
                                .background(PocketZapColors.surface2, in: Circle())
                                .foregroundStyle(PocketZapColors.text)
                        }
                        .buttonStyle(.plain)
                    } else {
                        Button {
                            send()
                        } label: {
                            Image(systemName: "arrow.up")
                                .font(.system(size: 15, weight: .bold))
                                .frame(width: 36, height: 36)
                                .background(
                                    canSend ? PocketZapColors.accent : PocketZapColors.surface2,
                                    in: Circle()
                                )
                                .foregroundStyle(canSend ? .white : PocketZapColors.muted)
                        }
                        .buttonStyle(.plain)
                        .disabled(!canSend)
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(
                        isInputFocused ? PocketZapColors.accent : PocketZapColors.border,
                        lineWidth: isInputFocused ? 1.5 : 1
                    )
            )
            .animation(.easeOut(duration: 0.15), value: isInputFocused)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            if let error = dictation.errorMessage {
                Text(error)
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.expense)
                    .padding(.horizontal, PocketZapSpacing.lg)
                    .padding(.bottom, 8)
            }
        }
        .background(PocketZapColors.bg)
    }

    private var canSend: Bool {
        !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || attachment != nil
    }

    private func send() {
        guard canSend else { return }
        dictation.stop()
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        let image = attachment?.dataURL
        draft = ""
        attachment = nil
        photoItem = nil
        assistant.send(text, imageDataURL: image)
    }

    private func toggleDictation() {
        if dictation.isListening {
            dictation.stop()
            return
        }
        dictationBase = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        dictation.start { transcript in
            let value = dictationBase + (dictationBase.isEmpty || transcript.isEmpty ? "" : " ") + transcript
            draft = value
        }
    }

    private func loadPhoto(_ item: PhotosPickerItem?) async {
        guard let item else { return }
        defer { photoItem = nil }
        guard let raw = try? await item.loadTransferable(type: Data.self),
              let prepared = ComposerImage.prepare(raw)
        else { return }
        attachment = prepared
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
                .padding(PocketZapSpacing.lg)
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


private struct ComposerImage {
    let dataURL: String
    let name: String
    let preview: Image

    static func prepare(_ data: Data) -> ComposerImage? {
        #if os(iOS)
        guard let source = UIImage(data: data) else { return nil }
        let maxSide: CGFloat = 1536
        let scale = min(1, maxSide / max(source.size.width, source.size.height))
        let image: UIImage
        if scale < 1 {
            let size = CGSize(width: source.size.width * scale, height: source.size.height * scale)
            let renderer = UIGraphicsImageRenderer(size: size)
            image = renderer.image { _ in
                source.draw(in: CGRect(origin: .zero, size: size))
            }
        } else {
            image = source
        }
        guard let jpeg = image.jpegData(compressionQuality: 0.84) else { return nil }
        return ComposerImage(
            dataURL: "data:image/jpeg;base64,\(jpeg.base64EncodedString())",
            name: "Photo",
            preview: Image(uiImage: image)
        )
        #elseif os(macOS)
        guard let image = NSImage(data: data), data.count <= 8 * 1024 * 1024 else { return nil }
        let mime: String
        if data.starts(with: [0xFF, 0xD8]) {
            mime = "image/jpeg"
        } else if data.starts(with: [0x89, 0x50, 0x4E, 0x47]) {
            mime = "image/png"
        } else {
            mime = "image/jpeg"
        }
        return ComposerImage(
            dataURL: "data:\(mime);base64,\(data.base64EncodedString())",
            name: "Photo",
            preview: Image(nsImage: image)
        )
        #else
        return nil
        #endif
    }
}

private func image(from dataURL: String) -> Image? {
    guard let marker = dataURL.range(of: "base64,"),
          let data = Data(base64Encoded: String(dataURL[marker.upperBound...]))
    else { return nil }
    #if os(iOS)
    guard let image = UIImage(data: data) else { return nil }
    return Image(uiImage: image)
    #elseif os(macOS)
    guard let image = NSImage(data: data) else { return nil }
    return Image(nsImage: image)
    #else
    return nil
    #endif
}
