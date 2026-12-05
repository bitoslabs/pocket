import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
#if os(iOS)
import UIKit
#endif

// MARK: - Distraction-Free Journal Editor

private enum EditorPanel {
    case none
    case mood
    case tags
    case templates
    case transaction
}

struct JournalEditorView: View {
    let model: AppModel
    let existing: JournalEntryDTO?

    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

    @State private var entryTitle = ""
    @State private var text = ""
    @State private var entryDate: Date
    @State private var tags: [String] = []
    @State private var customTag = ""
    @State private var mood = ""
    @State private var linkedTransactionId: String?
    @State private var isSaving = false
    @State private var activePanel: EditorPanel = .none
    @State private var showDatePicker = false

    private let moodOptions = [
        "grateful", "peaceful", "inspired", "energized", "reflective", "tired",
    ]
    private let quickTagOptions = ["personal", "financial", "goals", "reflection", "idea"]

    init(model: AppModel, existing: JournalEntryDTO?, initialDate: Date? = nil, initialMood: String? = nil) {
        self.model = model
        self.existing = existing
        if let existing {
            _entryTitle = State(initialValue: existing.title)
            _text = State(initialValue: existing.text)
            let initialTags = existing.tags.isEmpty
                ? (existing.tag.isEmpty ? [] : [existing.tag])
                : existing.tags
            _tags = State(initialValue: initialTags)
            _mood = State(initialValue: existing.mood ?? "")
            _linkedTransactionId = State(initialValue: existing.linkedTransaction)
            _entryDate = State(
                initialValue: existing.createdAt > 0
                    ? Date(timeIntervalSince1970: TimeInterval(existing.createdAt))
                    : Date()
            )
        } else {
            _mood = State(initialValue: initialMood ?? "")
            _entryDate = State(initialValue: initialDate ?? Date())
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            if !mood.isEmpty || !tags.isEmpty || linkedTransactionId != nil {
                metadataBar
            }

            if let error = model.errorMessage {
                PocketZapErrorBanner(message: error) { model.clearError() }
                    .padding(.horizontal, PocketZapSpacing.lg)
                    .padding(.top, PocketZapSpacing.xs)
            }

            writingCanvas
        }
        .background(PocketZapColors.bg)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            VStack(spacing: 0) {
                if activePanel != .none {
                    panelTray
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
                editorAccessoryToolbar
            }
        }
        .sheet(isPresented: $showDatePicker) {
            datePickerSheet
        }
    }

    private var topBar: some View {
        HStack {
            Button {
                save()
            } label: {
                if isSaving {
                    ProgressView()
                        .controlSize(.small)
                        .frame(width: 36, height: 36)
                } else {
                    Image(systemName: "checkmark")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(isValid ? PocketZapColors.accent : PocketZapColors.muted.opacity(0.5))
                        .frame(width: 36, height: 36)
                        .contentShape(Rectangle())
                }
            }
            .buttonStyle(.plain)
            .disabled(!isValid || isSaving)
            .accessibilityLabel(i18n.t("composer.saveEntry"))

            Spacer()

            Button {
                showDatePicker = true
            } label: {
                HStack(spacing: 4) {
                    Text(Self.headerDateFormatter.string(from: entryDate).uppercased())
                        .font(.caption.weight(.bold))
                        .tracking(0.8)
                    Image(systemName: "chevron.down")
                        .font(.system(size: 10, weight: .bold))
                }
                .foregroundStyle(PocketZapColors.accent)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(PocketZapColors.accent.opacity(0.10), in: Capsule())
            }
            .buttonStyle(.plain)

            Spacer()

            Button {
                dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(PocketZapColors.text2)
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Close editor")
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 10)
        .background(PocketZapColors.surface)
        .overlay(alignment: .bottom) {
            Rectangle()
                .fill(PocketZapColors.borderSoft)
                .frame(height: 1)
        }
    }

    private var metadataBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if !mood.isEmpty {
                    Button {
                        withAnimation(.easeInOut(duration: 0.18)) {
                            activePanel = activePanel == .mood ? .none : .mood
                        }
                    } label: {
                        Text("\(journalMoodEmoji(mood)) \(mood.capitalized)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.accent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(PocketZapColors.accent.opacity(0.14), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if let txId = linkedTransactionId,
                   let tx = model.transactions.first(where: { $0.id == txId }) {
                    Button {
                        linkedTransactionId = nil
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "bolt.fill")
                                .font(.system(size: 10, weight: .bold))
                            Text(txLabel(tx))
                            Image(systemName: "xmark")
                                .font(.system(size: 8, weight: .bold))
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(PocketZapColors.accent.opacity(0.14), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }

                ForEach(tags, id: \.self) { tag in
                    Button {
                        tags.removeAll { $0 == tag }
                    } label: {
                        HStack(spacing: 4) {
                            Text("#\(tag)")
                            Image(systemName: "xmark")
                                .font(.system(size: 8, weight: .bold))
                        }
                        .font(.caption.weight(.medium))
                        .foregroundStyle(PocketZapColors.text2)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(PocketZapColors.surface2, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, 8)
        }
    }

    private var writingCanvas: some View {
        VStack(alignment: .leading, spacing: 8) {
            TextField("Title", text: $entryTitle)
                .textFieldStyle(.plain)
                .font(.title2.weight(.bold))
                .foregroundStyle(PocketZapColors.text)
                .padding(.horizontal, PocketZapSpacing.lg)
                .padding(.top, PocketZapSpacing.md)

            Divider()
                .overlay(PocketZapColors.borderSoft.opacity(0.6))
                .padding(.horizontal, PocketZapSpacing.lg)

            ZStack(alignment: .topLeading) {
                TextEditor(text: $text)
                    .font(.body)
                    .lineSpacing(6)
                    .foregroundStyle(PocketZapColors.text)
                    .scrollContentBackground(.hidden)
                    .padding(.horizontal, PocketZapSpacing.md)
                    .padding(.top, 4)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                if text.isEmpty {
                    HStack(spacing: 6) {
                        Text("Start writing or choose a")
                            .font(.body)
                            .foregroundStyle(PocketZapColors.muted)
                        Button {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                activePanel = activePanel == .templates ? .none : .templates
                            }
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: "square.grid.2x2")
                                    .font(.caption.weight(.semibold))
                                Text("Template")
                                    .font(.subheadline.weight(.semibold))
                            }
                            .foregroundStyle(PocketZapColors.accent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(
                                PocketZapColors.accent.opacity(0.14),
                                in: Capsule()
                            )
                            .overlay(
                                Capsule().strokeBorder(PocketZapColors.accent.opacity(0.25), lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.horizontal, PocketZapSpacing.lg)
                    .padding(.top, 12)
                }
            }
        }
    }

    @ViewBuilder
    private var panelTray: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            switch activePanel {
            case .mood:
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(moodOptions, id: \.self) { option in
                            let selected = mood == option
                            Button {
                                mood = selected ? "" : option
                            } label: {
                                Text("\(journalMoodEmoji(option)) \(option.capitalized)")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(selected ? .white : PocketZapColors.text)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(
                                        selected ? PocketZapColors.accent : PocketZapColors.surface2,
                                        in: Capsule()
                                    )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, PocketZapSpacing.md)
                }
            case .tags:
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 8) {
                        Text("#")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(PocketZapColors.accent)
                        TextField("Add custom tag…", text: $customTag)
                            .textFieldStyle(.plain)
                            .font(.subheadline)
                            .foregroundStyle(PocketZapColors.text)
                            .onSubmit { addCustomTag() }
                        Button("Add") { addCustomTag() }
                            .font(.caption.weight(.bold))
                            .foregroundStyle(customTag.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? PocketZapColors.muted : .white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(
                                customTag.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                    ? PocketZapColors.borderSoft
                                    : PocketZapColors.accent,
                                in: Capsule()
                            )
                            .buttonStyle(.plain)
                            .disabled(customTag.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    .padding(.leading, 14)
                    .padding(.trailing, 6)
                    .padding(.vertical, 6)
                    .background(PocketZapColors.surface2, in: Capsule())
                    .overlay(
                        Capsule().strokeBorder(
                            customTag.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                ? PocketZapColors.borderSoft
                                : PocketZapColors.accent.opacity(0.6),
                            lineWidth: 1
                        )
                    )
                    .padding(.horizontal, PocketZapSpacing.md)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(quickTagOptions, id: \.self) { option in
                                let selected = tags.contains(option)
                                Button {
                                    if selected {
                                        tags.removeAll { $0 == option }
                                    } else {
                                        tags.append(option)
                                    }
                                } label: {
                                    Text("#\(option)")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(selected ? .white : PocketZapColors.text2)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(
                                            selected ? PocketZapColors.accent : PocketZapColors.surface2,
                                            in: Capsule()
                                        )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, PocketZapSpacing.md)
                    }
                }
            case .templates:
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(journalTemplates) { template in
                            Button {
                                if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                    text = template.body
                                } else {
                                    text += "\n\n" + template.body
                                }
                                withAnimation(.easeInOut(duration: 0.18)) {
                                    activePanel = .none
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack(spacing: 6) {
                                        Image(systemName: template.icon)
                                            .font(.caption.weight(.bold))
                                            .foregroundStyle(PocketZapColors.accent)
                                        Text(template.title)
                                            .font(.caption.weight(.bold))
                                            .foregroundStyle(PocketZapColors.text)
                                    }
                                    Text(template.subtitle)
                                        .font(.caption2)
                                        .foregroundStyle(PocketZapColors.muted)
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 10)
                                .background(PocketZapColors.surface2, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, PocketZapSpacing.md)
                }
            case .transaction:
                if model.transactions.isEmpty {
                    Text("No recent transactions to link yet.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                        .padding(.horizontal, PocketZapSpacing.md)
                        .padding(.vertical, 6)
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(model.transactions.prefix(15)) { tx in
                                let selected = linkedTransactionId == tx.id
                                Button {
                                    linkedTransactionId = selected ? nil : tx.id
                                    if !selected {
                                        withAnimation(.easeInOut(duration: 0.18)) {
                                            activePanel = .none
                                        }
                                    }
                                } label: {
                                    HStack(spacing: 6) {
                                        Image(systemName: "bolt.fill")
                                            .font(.caption2.weight(.bold))
                                        Text(txLabel(tx))
                                            .font(.caption.weight(.semibold))
                                            .lineLimit(1)
                                    }
                                    .foregroundStyle(selected ? .white : PocketZapColors.text)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(
                                        selected ? PocketZapColors.accent : PocketZapColors.surface2,
                                        in: Capsule()
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, PocketZapSpacing.md)
                    }
                }
            case .none:
                EmptyView()
            }
        }
        .padding(.vertical, 10)
        .background(PocketZapColors.surface)
        .overlay(alignment: .top) {
            Rectangle()
                .fill(PocketZapColors.borderSoft)
                .frame(height: 1)
        }
    }

    private var editorAccessoryToolbar: some View {
        HStack(spacing: 4) {
            toolbarIconButton(
                systemImage: "square.grid.2x2",
                active: activePanel == .templates,
                label: "Templates"
            ) {
                togglePanel(.templates)
            }
            toolbarIconButton(
                systemImage: "face.smiling",
                active: activePanel == .mood || !mood.isEmpty,
                label: "Mood"
            ) {
                togglePanel(.mood)
            }
            toolbarIconButton(
                systemImage: "tag",
                active: activePanel == .tags || !tags.isEmpty,
                label: "Tags"
            ) {
                togglePanel(.tags)
            }
            toolbarIconButton(
                systemImage: "bolt.fill",
                active: activePanel == .transaction || linkedTransactionId != nil,
                label: "Link transaction"
            ) {
                togglePanel(.transaction)
            }
            toolbarIconButton(
                systemImage: "list.bullet",
                active: false,
                label: "Insert bullet"
            ) {
                text += text.isEmpty || text.hasSuffix("\n") ? "• " : "\n• "
            }
            toolbarIconButton(
                systemImage: "clock",
                active: false,
                label: "Insert timestamp"
            ) {
                let stamp = Self.timeStampFormatter.string(from: Date())
                text += text.isEmpty || text.hasSuffix("\n") ? "\(stamp) — " : "\n\(stamp) — "
            }

            Spacer()

            Text("\(wordCount)w")
                .font(.caption.monospacedDigit().weight(.medium))
                .foregroundStyle(PocketZapColors.muted)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(PocketZapColors.surface2, in: Capsule())
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 8)
        .background(PocketZapColors.surface)
        .overlay(alignment: .top) {
            Rectangle()
                .fill(PocketZapColors.borderSoft)
                .frame(height: 1)
        }
    }

    private func toolbarIconButton(
        systemImage: String,
        active: Bool,
        label: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(active ? PocketZapColors.accent : PocketZapColors.text2)
                .frame(width: 38, height: 36)
                .background(
                    active ? PocketZapColors.accent.opacity(0.14) : Color.clear,
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                )
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private var datePickerSheet: some View {
        NavigationStack {
            VStack {
                DatePicker(
                    "Entry date",
                    selection: $entryDate,
                    displayedComponents: [.date, .hourAndMinute]
                )
                .datePickerStyle(.graphical)
                .padding()
                Spacer()
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Entry Date")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { showDatePicker = false }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func togglePanel(_ panel: EditorPanel) {
        withAnimation(.easeInOut(duration: 0.18)) {
            activePanel = activePanel == panel ? .none : panel
        }
    }

    private func addCustomTag() {
        let cleaned = customTag
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "#", with: "")
            .lowercased()
        guard !cleaned.isEmpty else { return }
        if !tags.contains(cleaned) {
            tags.append(cleaned)
        }
        customTag = ""
    }

    private var wordCount: Int {
        text.split { $0.isWhitespace || $0.isNewline }.count
    }

    private var isValid: Bool {
        !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || !entryTitle.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private func title(from text: String) -> String {
        let firstLine = text
            .split(separator: "\n", omittingEmptySubsequences: false)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .first { !$0.isEmpty } ?? ""
        return String(firstLine.prefix(60))
    }

    private func save() {
        var entry = existing ?? JournalEntryDTO()
        let trimmedText = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedTitle = entryTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let derivedTitle = trimmedTitle.isEmpty ? title(from: trimmedText) : trimmedTitle
        entry.title = derivedTitle.isEmpty ? "Journal entry" : derivedTitle
        entry.text = trimmedText
        let normalizedTags = Array(Set(tags.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty })).sorted()
        entry.tag = normalizedTags.first ?? "personal"
        entry.tags = normalizedTags
        entry.mood = mood.isEmpty ? nil : mood
        entry.linkedTransaction = linkedTransactionId
        entry.createdAt = Int64(entryDate.timeIntervalSince1970)
        entry.updatedAt = zapNowMs()
        isSaving = true
        Task {
            let saved = await model.saveJournal(entry)
            isSaving = false
            if saved {
                #if os(iOS)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                #endif
                dismiss()
            }
        }
    }

    private func txLabel(_ tx: TransactionDTO) -> String {
        let name = (tx.description?.isEmpty == false ? tx.description : tx.category) ?? tx.type.capitalized
        let amt = tx.amount.truncatingRemainder(dividingBy: 1) == 0
            ? String(format: "%.0f", tx.amount)
            : String(format: "%.2f", tx.amount)
        return "\(name) · \(amt) \(tx.unit)"
    }

    private static let headerDateFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "d MMMM yyyy"
        return f
    }()

    private static let timeStampFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f
    }()
}
