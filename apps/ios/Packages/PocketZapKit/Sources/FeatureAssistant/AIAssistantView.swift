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
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    private let appModel: AppModel
    private let vault: any SecretKeyVault
    @State private var assistant: AIAssistantModel
    @State private var draft = ""
    @State private var photoItem: PhotosPickerItem?
    @State private var attachment: ComposerImage?
    #if os(iOS)
    @State private var showCamera = false
    #endif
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
            AITopupSheet(assistant: assistant)
        }
    }

    private var header: some View {
        PocketZapPageHeader(
            systemImage: "sparkles",
            title: i18n.t("ai.chatTitle"),
            subtitle: assistant.balanceUnits.map { "\(AIAssistantModel.formatCredits($0)) credits · \(i18n.t("ai.private"))" }
                ?? i18n.t("ai.chatSub")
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
            if !AIConfig.isStoreBuild {
                PocketZapHeaderIconButton(
                    systemImage: "bolt.badge.plus",
                    label: "Top up AI credits",
                    accentStyle: true
                ) {
                    Task { await assistant.loadTopup() }
                }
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
                .onChange(of: assistant.messages.count) { _, _ in scroll(proxy, animated: true) }
                .onChange(of: assistant.messages.last?.text) { _, _ in scroll(proxy, animated: false) }
                .onChange(of: isInputFocused) { _, focused in
                    if focused { scroll(proxy, animated: true) }
                }
            }
        }
    }

    private func scroll(_ proxy: ScrollViewProxy, animated: Bool) {
        guard let last = assistant.messages.last else { return }
        if animated {
            withAnimation(.easeOut(duration: 0.15)) {
                proxy.scrollTo(last.id, anchor: .bottom)
            }
        } else {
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
                Text(i18n.t("ai.emptyTitle"))
                    .font(.title3.bold())
                    .foregroundStyle(PocketZapColors.text)
                Text(i18n.t("ai.emptyBody"))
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
                            Text(i18n.t("ai.thinking"))
                                .font(.caption)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    } else {
                        VStack(alignment: .leading, spacing: 8) {
                            AIMarkdownView(markdown: item.text, isStreaming: item.isStreaming)
                            if !item.isStreaming && !item.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                HStack {
                                    Spacer()
                                    Button {
                                        #if os(iOS)
                                        UIPasteboard.general.string = item.text
                                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                        #elseif os(macOS)
                                        NSPasteboard.general.clearContents()
                                        NSPasteboard.general.setString(item.text, forType: .string)
                                        #endif
                                    } label: {
                                        Label("Copy", systemImage: "doc.on.doc")
                                            .font(.caption2.weight(.medium))
                                            .foregroundStyle(PocketZapColors.muted)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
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
                        Task {
                            await assistant.saveProposal(item)
                            #if os(iOS)
                            UINotificationFeedbackGenerator().notificationOccurred(.success)
                            #endif
                        }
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

                TextField(i18n.t("ai.placeholder"), text: $draft, axis: .vertical)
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
                    .accessibilityLabel(i18n.t("ai.attachImage"))

                    #if os(iOS)
                    if UIImagePickerController.isSourceTypeAvailable(.camera) {
                        Button {
                            showCamera = true
                        } label: {
                            Image(systemName: "camera")
                                .font(.system(size: 17, weight: .medium))
                                .frame(width: 36, height: 36)
                        }
                        .buttonStyle(.plain)
                        .foregroundStyle(PocketZapColors.text2)
                        .accessibilityLabel(i18n.t("ai.takePhoto"))
                        .fullScreenCover(isPresented: $showCamera) {
                            CameraCaptureSheet { image in
                                showCamera = false
                                if let jpeg = image?.jpegData(compressionQuality: 0.88),
                                   let prepared = ComposerImage.prepare(jpeg) {
                                    attachment = prepared
                                }
                            }
                            .ignoresSafeArea()
                        }
                    }
                    #endif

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
            i18n.t("ai.suggestBudget"),
            i18n.t("ai.suggestSpending"),
            i18n.t("ai.suggestZaps"),
            i18n.t("ai.suggestJournal"),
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

#if os(iOS)
private struct CameraCaptureSheet: UIViewControllerRepresentable {
    let onFinish: (UIImage?) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onFinish: onFinish)
    }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.cameraCaptureMode = .photo
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let onFinish: (UIImage?) -> Void

        init(onFinish: @escaping (UIImage?) -> Void) {
            self.onFinish = onFinish
        }

        func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            let image = info[.originalImage] as? UIImage
            onFinish(image)
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            onFinish(nil)
        }
    }
}
#endif
