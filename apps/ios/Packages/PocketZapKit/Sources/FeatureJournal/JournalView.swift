import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct JournalView: View {
    private let model: AppModel

    @State private var searchText = ""
    @State private var selectedTag: String?
    @State private var sheet: JournalSheet?

    public init(model: AppModel) {
        self.model = model
    }

    public var body: some View {
        VStack(spacing: 0) {
            header
            tagSummary
            searchField
            content
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
        .sheet(item: $sheet) { destination in
            switch destination {
            case .create:
                JournalEditorView(model: model, existing: nil)
            case .edit(let entry):
                JournalEditorView(model: model, existing: entry)
            }
        }
    }

    private var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("Journal")
                    .font(.largeTitle.bold())
                    .foregroundStyle(PocketZapColors.text)
                Text("Private notes, encrypted when synced")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Button {
                sheet = .create
            } label: {
                Image(systemName: "square.and.pencil")
                    .font(.title2)
                    .foregroundStyle(PocketZapColors.accent)
            }
            .buttonStyle(.plain)
        }
        .padding(PocketZapSpacing.base)
    }

    @ViewBuilder
    private var tagSummary: some View {
        if !model.journalTags.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: PocketZapSpacing.sm) {
                    tagChip(title: "All", count: model.journal.count, active: selectedTag == nil) {
                        selectedTag = nil
                    }
                    ForEach(model.journalTags.sorted(by: { $0.value > $1.value }), id: \.key) { entry in
                        tagChip(title: entry.key, count: entry.value, active: selectedTag == entry.key) {
                            selectedTag = selectedTag == entry.key ? nil : entry.key
                        }
                    }
                }
                .padding(.horizontal, PocketZapSpacing.base)
            }
            .padding(.bottom, PocketZapSpacing.sm)
        }
    }

    private func tagChip(title: String, count: Int, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text("#\(title)")
                Text("\(count)")
                    .font(.caption2)
                    .foregroundStyle(active ? Color.white.opacity(0.8) : PocketZapColors.muted)
            }
            .font(.caption.weight(.semibold))
            .padding(.horizontal, PocketZapSpacing.md)
            .padding(.vertical, 6)
            .background(active ? PocketZapColors.accent : PocketZapColors.surface2)
            .foregroundStyle(active ? Color.white : PocketZapColors.text2)
            .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var searchField: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(PocketZapColors.muted)
            TextField("Search title or text", text: $searchText)
                .textFieldStyle(.plain)
                .foregroundStyle(PocketZapColors.text)
            if !searchText.isEmpty {
                Button {
                    searchText = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(PocketZapColors.muted)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(PocketZapSpacing.sm)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous))
        .padding(.horizontal, PocketZapSpacing.base)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    @ViewBuilder
    private var content: some View {
        if !model.isAvailable {
            ScrollView {
                VStack(spacing: PocketZapSpacing.base) {
                    PocketZapUnavailableBanner()
                    PocketZapEmptyState(
                        title: "No journal data",
                        message: "Entries are served by the shared Rust core.",
                        systemImage: "lock.doc"
                    )
                }
                .padding(PocketZapSpacing.base)
            }
        } else {
            ScrollView {
                LazyVStack(spacing: PocketZapSpacing.sm) {
                    if let error = model.errorMessage {
                        PocketZapErrorBanner(message: error) { model.clearError() }
                    }
                    if filteredEntries.isEmpty {
                        PocketZapEmptyState(
                            title: "Nothing here yet",
                            message: "Write a private note to get started.",
                            systemImage: "lock.doc"
                        )
                    }
                    ForEach(filteredEntries) { entry in
                        journalCard(entry)
                            .contentShape(Rectangle())
                            .onTapGesture { sheet = .edit(entry) }
                            .contextMenu {
                                Button {
                                    sheet = .edit(entry)
                                } label: {
                                    Label("Edit", systemImage: "pencil")
                                }
                                Button(role: .destructive) {
                                    Task { await model.deleteJournal(entry) }
                                } label: {
                                    Label("Delete", systemImage: "trash")
                                }
                            }
                    }
                }
                .padding(.horizontal, PocketZapSpacing.base)
                .padding(.bottom, PocketZapSpacing.xl)
            }
        }
    }

    private func journalCard(_ entry: JournalEntryDTO) -> some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(entry.title.isEmpty ? "Untitled" : entry.title)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text(PocketZapFormat.dateTime(seconds: entry.createdAt))
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                if let mood = entry.mood, !mood.isEmpty {
                    PocketZapBadge(mood.capitalized, tint: PocketZapColors.accent)
                }
            }
            if !entry.text.isEmpty {
                Text(entry.text)
                    .font(.subheadline)
                    .foregroundStyle(PocketZapColors.text2)
                    .lineLimit(4)
            }
            if !entryTags(entry).isEmpty {
                HStack(spacing: 4) {
                    ForEach(entryTags(entry), id: \.self) { tag in
                        Text("#\(tag)")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.accent)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
    }

    private var filteredEntries: [JournalEntryDTO] {
        let needle = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return model.journal.filter { entry in
            if let selectedTag, !entryTags(entry).contains(selectedTag) { return false }
            guard !needle.isEmpty else { return true }
            let haystack = ([entry.title, entry.text] + entryTags(entry)).joined(separator: " ").lowercased()
            return haystack.contains(needle)
        }
    }

    private func entryTags(_ entry: JournalEntryDTO) -> [String] {
        if entry.tags.isEmpty {
            return entry.tag.isEmpty ? [] : [entry.tag]
        }
        return entry.tags
    }
}

private enum JournalSheet: Identifiable {
    case create
    case edit(JournalEntryDTO)

    var id: String {
        switch self {
        case .create: return "create"
        case .edit(let entry): return "edit-\(entry.id)"
        }
    }
}

struct JournalEditorView: View {
    let model: AppModel
    let existing: JournalEntryDTO?

    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var text = ""
    @State private var tag = "personal"
    @State private var tagsText = ""
    @State private var mood = ""
    @State private var isSaving = false

    private let moodOptions = ["", "great", "good", "neutral", "stressed", "reflective"]
    private let tagOptions = ["personal", "financial", "goals", "reflection", "idea"]

    init(model: AppModel, existing: JournalEntryDTO?) {
        self.model = model
        self.existing = existing
        if let existing {
            _title = State(initialValue: existing.title)
            _text = State(initialValue: existing.text)
            _tag = State(initialValue: existing.tag)
            _tagsText = State(initialValue: existing.tags.joined(separator: ", "))
            _mood = State(initialValue: existing.mood ?? "")
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Entry") {
                    TextField("Title", text: $title)
                    TextEditor(text: $text)
                        .frame(minHeight: 140)
                }
                Section("Organization") {
                    Picker("Primary tag", selection: $tag) {
                        ForEach(tagOptions, id: \.self) { option in
                            Text(option.capitalized).tag(option)
                        }
                    }
                    TextField("Tags (comma separated)", text: $tagsText)
                    Picker("Mood", selection: $mood) {
                        Text("None").tag("")
                        ForEach(moodOptions.filter { !$0.isEmpty }, id: \.self) { option in
                            Text(option.capitalized).tag(option)
                        }
                    }
                }
                if let error = model.errorMessage {
                    Section {
                        Text(error)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.expense)
                    }
                }
            }
            .navigationTitle(existing == nil ? "New Entry" : "Edit Entry")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save() }
                        .disabled(!isValid || isSaving)
                }
            }
        }
    }

    private var parsedTags: [String] {
        var result = tagsText
            .split(whereSeparator: { $0 == "," || $0 == " " })
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        if !tag.isEmpty && !result.contains(tag) {
            result.insert(tag, at: 0)
        }
        return Array(Set(result)).sorted()
    }

    private var isValid: Bool {
        !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private func save() {
        var entry = existing ?? JournalEntryDTO()
        entry.title = title
        entry.text = text
        entry.tag = tag
        entry.tags = parsedTags
        entry.mood = mood.isEmpty ? nil : mood
        entry.updatedAt = zapNowMs()
        if entry.createdAt == 0 {
            entry.createdAt = Int64(Date().timeIntervalSince1970)
        }
        isSaving = true
        Task {
            let saved = await model.saveJournal(entry)
            isSaving = false
            if saved { dismiss() }
        }
    }
}
