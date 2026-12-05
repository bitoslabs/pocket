import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
#if os(iOS)
import UIKit
#endif

public struct JournalView: View {
    @Environment(\.pocketZapCompact) private var compact
    @Environment(\.pocketZapLayoutMode) private var layoutMode
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>
    private let onOpenAssistant: () -> Void
    private let onOpenSettings: () -> Void

    @State private var searchText = ""
    @State private var isSearchExpanded = false
    @State private var isCalendarMode = false
    @State private var calendarMonth = Date()
    @State private var selectedCalendarDay: Date?
    @State private var isFilterExpanded = false
    @State private var sortAscending = false
    @State private var selectedTag: String?
    @State private var sheet: JournalSheet?
    @State private var pendingDelete: JournalEntryDTO?

    public init(
        model: AppModel,
        intent: Binding<PocketZapIntent?> = .constant(nil),
        onOpenAssistant: @escaping () -> Void = {},
        onOpenSettings: @escaping () -> Void = {}
    ) {
        self.model = model
        self.intent = intent
        self.onOpenAssistant = onOpenAssistant
        self.onOpenSettings = onOpenSettings
    }

    public var body: some View {
        VStack(spacing: 0) {
            topPillBar
            if isSearchExpanded {
                searchField
                    .transition(.move(edge: .top).combined(with: .opacity))
            }
            content
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
        .onAppear { consumeIntent() }
        .onChange(of: intent.wrappedValue) { _, _ in consumeIntent() }
        #if os(iOS)
        .fullScreenCover(item: $sheet) { destination in
            editorDestination(destination)
        }
        #else
        .sheet(item: $sheet) { destination in
            editorDestination(destination)
                .frame(minWidth: 520, minHeight: 560)
        }
        #endif
        .confirmationDialog(
            "Delete journal entry?",
            isPresented: Binding(
                get: { pendingDelete != nil },
                set: { if !$0 { pendingDelete = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                if let entry = pendingDelete {
                    Task { await model.deleteJournal(entry) }
                }
                pendingDelete = nil
            }
            Button("Cancel", role: .cancel) { pendingDelete = nil }
        } message: {
            Text("This private note will be removed on every synced device.")
        }
    }

    @ViewBuilder
    private func editorDestination(_ destination: JournalSheet) -> some View {
        switch destination {
        case .create(let initialDate, let initialMood):
            JournalEditorView(model: model, existing: nil, initialDate: initialDate, initialMood: initialMood)
        case .edit(let entry):
            JournalEditorView(model: model, existing: entry, initialDate: nil)
        }
    }

    // MARK: - Top Pill Header

    private var topPillBar: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: "book.closed.fill")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(PocketZapColors.accent)
                .frame(width: 34, height: 34)
                .background(
                    PocketZapColors.accent.opacity(0.14),
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                )

            VStack(alignment: .leading, spacing: 2) {
                Text("Journal")
                    .font(.headline.weight(.bold))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)

                HStack(spacing: 4) {
                    Image(systemName: "lock.fill")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundStyle(PocketZapColors.accent)
                    Text(model.authenticated ? "Private" : "Local")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                    Text("· \(model.journal.count) \(model.journal.count == 1 ? "entry" : "entries")")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            HStack(spacing: 6) {
                PocketZapHeaderIconButton(
                    systemImage: isCalendarMode ? "list.bullet" : "calendar",
                    label: isCalendarMode ? "Show timeline" : "Show calendar",
                    active: isCalendarMode
                ) {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isCalendarMode.toggle()
                        if !isCalendarMode { selectedCalendarDay = nil }
                    }
                }

                PocketZapHeaderIconButton(
                    systemImage: isSearchExpanded ? "xmark" : "magnifyingglass",
                    label: isSearchExpanded ? "Close search" : "Search journal",
                    active: isSearchExpanded || !searchText.isEmpty
                ) {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isSearchExpanded.toggle()
                        if !isSearchExpanded { searchText = "" }
                    }
                }

                PocketZapHeaderTrailingActions(
                    authenticated: model.authenticated,
                    owner: model.owner,
                    onOpenAssistant: onOpenAssistant,
                    onOpenSettings: onOpenSettings
                )
            }
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.top, PocketZapSpacing.sm)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    private var privacyPill: some View {
        HStack(spacing: 4) {
            Image(systemName: "lock.fill")
                .font(.system(size: 9, weight: .bold))
            Text(model.authenticated ? "Private" : "Local")
                .font(.caption2.bold())
        }
        .foregroundStyle(PocketZapColors.accent)
        .padding(.horizontal, 8)
        .padding(.vertical, 3)
        .background(PocketZapColors.accent.opacity(0.12), in: Capsule())
    }

    private var searchField: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(PocketZapColors.muted)
            TextField("Search titles, text, or #tags", text: $searchText)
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
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 10)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    // MARK: - Main Content

    @ViewBuilder
    private var content: some View {
        if !model.isAvailable {
            ScrollView {
                VStack(spacing: PocketZapSpacing.lg) {
                    PocketZapUnavailableBanner()
                    PocketZapEmptyState(
                        title: "No journal data",
                        message: "Entries are served by the shared Rust core.",
                        systemImage: "book.closed"
                    )
                }
                .padding(PocketZapSpacing.lg)
            }
        } else if layoutMode == .twoPane {
            PocketZapTwoPane(spacing: PocketZapSpacing.md) {
                ScrollView {
                    overviewPane
                        .padding(.top, PocketZapSpacing.xs)
                        .padding(.bottom, PocketZapSpacing.xl)
                }
                .refreshable { await model.refreshAll() }
            } secondary: {
                ScrollView {
                    timelinePane
                        .padding(.top, PocketZapSpacing.xs)
                        .padding(.bottom, PocketZapSpacing.xl)
                }
                .refreshable { await model.refreshAll() }
            }
        } else {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: PocketZapSpacing.lg, pinnedViews: [.sectionHeaders]) {
                    overviewPane
                    timelinePane
                }
                .padding(.top, PocketZapSpacing.xs)
                .padding(.bottom, PocketZapSpacing.xl)
            }
            .refreshable { await model.refreshAll() }
        }
    }

    @ViewBuilder
    private var overviewPane: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
            if let error = model.errorMessage {
                PocketZapErrorBanner(message: error) { model.clearError() }
                    .padding(.horizontal, PocketZapSpacing.lg)
            }

            if isCalendarMode {
                calendarSection
                    .padding(.horizontal, PocketZapSpacing.lg)
            } else {
                storiesSection
                if !hasEntryToday {
                    writeTodayPromptPill
                        .padding(.horizontal, PocketZapSpacing.lg)
                }
            }
        }
    }

    @ViewBuilder
    private var timelinePane: some View {
        LazyVStack(alignment: .leading, spacing: PocketZapSpacing.lg, pinnedViews: [.sectionHeaders]) {
            entriesSectionHeader

            if isFilterExpanded || selectedTag != nil {
                filterStrip
            }

            if groupedEntries.isEmpty {
                PocketZapEmptyState(
                    title: searchText.isEmpty && selectedTag == nil ? "Nothing here yet" : "No matching entries",
                    message: searchText.isEmpty && selectedTag == nil
                        ? "Capture a quick thought or reflection to start your timeline."
                        : "Try clearing your search or tag filter.",
                    systemImage: "book.closed",
                    actionTitle: searchText.isEmpty && selectedTag == nil ? "New Entry" : "Clear filters",
                    action: {
                        if searchText.isEmpty && selectedTag == nil {
                            sheet = .create(Date())
                        } else {
                            searchText = ""
                            selectedTag = nil
                        }
                    }
                )
                .padding(.horizontal, PocketZapSpacing.lg)
            } else {
                ForEach(groupedEntries) { group in
                    Section {
                        VStack(spacing: PocketZapSpacing.sm) {
                            ForEach(group.entries) { entry in
                                journalTimelineCard(entry)
                                    .contentShape(Rectangle())
                                    .onTapGesture { sheet = .edit(entry) }
                                    .contextMenu {
                                        Button {
                                            sheet = .edit(entry)
                                        } label: {
                                            Label("Edit", systemImage: "pencil")
                                        }
                                        Button(role: .destructive) {
                                            pendingDelete = entry
                                        } label: {
                                            Label("Delete", systemImage: "trash")
                                        }
                                    }
                            }
                        }
                        .padding(.horizontal, PocketZapSpacing.lg)
                    } header: {
                        Text(group.headerTitle)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.muted)
                            .frame(maxWidth: .infinity, alignment: .center)
                            .padding(.vertical, 6)
                            .background(PocketZapColors.bg)
                    }
                }
            }
        }
    }

    // MARK: - Calendar Heatmap Section

    private var calendarSection: some View {
        let calendar = Calendar.current
        let daysWithEntries = Set(model.journal.map {
            calendar.startOfDay(for: Date(timeIntervalSince1970: TimeInterval($0.createdAt)))
        })
        let monthStart = calendar.date(from: calendar.dateComponents([.year, .month], from: calendarMonth)) ?? calendarMonth
        let weekdayOffset = (calendar.component(.weekday, from: monthStart) - calendar.firstWeekday + 7) % 7
        let daysInMonth = calendar.range(of: .day, in: .month, for: monthStart)?.count ?? 30
        let totalCells = weekdayOffset + daysInMonth
        let columns = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
        let weekdaySymbols = calendar.veryShortWeekdaySymbols

        return VStack(spacing: PocketZapSpacing.md) {
            HStack {
                Button {
                    if let prev = calendar.date(byAdding: .month, value: -1, to: calendarMonth) {
                        calendarMonth = prev
                    }
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text2)
                        .frame(width: 32, height: 32)
                        .background(PocketZapColors.surface2, in: Circle())
                }
                .buttonStyle(.plain)

                Spacer()

                Text(Self.monthTitleFormatter.string(from: monthStart))
                    .font(.headline.weight(.bold))
                    .foregroundStyle(PocketZapColors.text)

                Spacer()

                Button {
                    if let next = calendar.date(byAdding: .month, value: 1, to: calendarMonth) {
                        calendarMonth = next
                    }
                } label: {
                    Image(systemName: "chevron.right")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text2)
                        .frame(width: 32, height: 32)
                        .background(PocketZapColors.surface2, in: Circle())
                }
                .buttonStyle(.plain)
            }

            LazyVGrid(columns: columns, spacing: 6) {
                ForEach(Array(weekdaySymbols.enumerated()), id: \.offset) { _, sym in
                    Text(sym)
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(PocketZapColors.muted)
                }

                ForEach(0..<totalCells, id: \.self) { index in
                    if index < weekdayOffset {
                        Color.clear.frame(height: 36)
                    } else {
                        let dayNum = index - weekdayOffset + 1
                        let cellDate = calendar.date(byAdding: .day, value: dayNum - 1, to: monthStart) ?? monthStart
                        let startOfCell = calendar.startOfDay(for: cellDate)
                        let hasEntry = daysWithEntries.contains(startOfCell)
                        let isSelected = selectedCalendarDay.map { calendar.isDate($0, inSameDayAs: startOfCell) } ?? false
                        let isToday = calendar.isDateInToday(startOfCell)

                        Button {
                            if isSelected {
                                selectedCalendarDay = nil
                            } else {
                                selectedCalendarDay = startOfCell
                            }
                        } label: {
                            VStack(spacing: 3) {
                                Text("\(dayNum)")
                                    .font(.footnote.weight(isSelected || isToday ? .bold : .medium))
                                    .foregroundStyle(
                                        isSelected ? .white : (isToday ? PocketZapColors.accent : PocketZapColors.text)
                                    )
                                Circle()
                                    .fill(hasEntry ? (isSelected ? Color.white : PocketZapColors.accent) : Color.clear)
                                    .frame(width: 5, height: 5)
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 36)
                            .background(
                                isSelected
                                    ? PocketZapColors.accent
                                    : (hasEntry ? PocketZapColors.accent.opacity(0.10) : Color.clear),
                                in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            if let selectedCalendarDay {
                HStack {
                    Text(Self.storyDateFormatter.string(from: selectedCalendarDay))
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text2)
                    Spacer()
                    Button("Clear") {
                        self.selectedCalendarDay = nil
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
                    Button("Write for day") {
                        sheet = .create(selectedCalendarDay)
                    }
                    .font(.caption.weight(.bold))
                    .foregroundStyle(PocketZapColors.accent)
                }
                .padding(.top, 2)
            }
        }
        .padding(PocketZapSpacing.md)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    // MARK: - Stories Section

    private var hasEntryToday: Bool {
        let cal = Calendar.current
        return model.journal.contains { entry in
            let date = Date(timeIntervalSince1970: TimeInterval(entry.createdAt) / 1000)
            return cal.isDateInToday(date)
        }
    }

    private var writeTodayPromptPill: some View {
        Button {
            sheet = .create(Date())
        } label: {
            HStack(spacing: 10) {
                Image(systemName: "square.and.pencil")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.accent)
                VStack(alignment: .leading, spacing: 1) {
                    Text(i18n.t("privacy.writeTodayTitle"))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(i18n.t("privacy.writeTodaySub"))
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(PocketZapColors.accent.opacity(0.10))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(PocketZapColors.accent.opacity(0.24), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private var storiesSection: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            Text("STORIES")
                .font(.caption.weight(.bold))
                .tracking(1.2)
                .foregroundStyle(PocketZapColors.muted)
                .padding(.horizontal, PocketZapSpacing.lg)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: PocketZapSpacing.md) {
                    todayStoryCard
                    throwbackStoryCard
                    streakStoryCard
                }
                .padding(.horizontal, PocketZapSpacing.lg)
            }
        }
    }

    private var todayStoryCard: some View {
        let count = todayEntriesCount
        return Button {
            sheet = .create(Date())
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                Spacer()
                Image(systemName: "bookmark.fill")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.9))
                Text("Today")
                    .font(.headline.weight(.bold))
                    .foregroundStyle(.white)
                Text(count > 0 ? "\(count) \(count == 1 ? "entry" : "entries") · \(todayFormatted)" : todayFormatted)
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.78))
                    .lineLimit(2)
            }
            .frame(width: 148, height: 142, alignment: .bottomLeading)
            .padding(PocketZapSpacing.md)
            .background(
                LinearGradient(
                    colors: [
                        PocketZapColors.accent.opacity(0.75),
                        PocketZapColors.accent.opacity(0.42),
                    ],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            )
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.14), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private var throwbackStoryCard: some View {
        let memory = throwbackEntry
        return Button {
            if let memory {
                sheet = .edit(memory)
            }
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                Spacer()
                Image(systemName: "clock.arrow.circlepath")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(memory != nil ? PocketZapColors.accent : PocketZapColors.muted)
                Text("Throwback")
                    .font(.headline.weight(.bold))
                    .foregroundStyle(PocketZapColors.text)
                Text(
                    memory.map { entry in
                        let year = Calendar.current.component(.year, from: Date(timeIntervalSince1970: TimeInterval(entry.createdAt)))
                        return "\(year) · \(entry.title.isEmpty ? "Memory" : entry.title)"
                    } ?? "No throwback today"
                )
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
                .lineLimit(2)
            }
            .frame(width: 148, height: 142, alignment: .bottomLeading)
            .padding(PocketZapSpacing.md)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
        .disabled(memory == nil)
    }

    private var streakStoryCard: some View {
        let streak = currentStreakDays
        return VStack(alignment: .leading, spacing: 6) {
            Spacer()
            Image(systemName: "flame.fill")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(PocketZapColors.accent)
            Text(streak > 0 ? "\(streak)d Streak" : "Start Streak")
                .font(.headline.weight(.bold))
                .foregroundStyle(PocketZapColors.text)
            Text("\(model.journal.count) total \(model.journal.count == 1 ? "entry" : "entries")")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
                .lineLimit(2)
        }
        .frame(width: 140, height: 142, alignment: .bottomLeading)
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    // MARK: - Entries Header & Filter Strip

    private var entriesSectionHeader: some View {
        HStack {
            HStack(spacing: 8) {
                Text("ENTRIES")
                    .font(.caption.weight(.bold))
                    .tracking(1.2)
                    .foregroundStyle(PocketZapColors.muted)
                if let selectedTag {
                    Button {
                        self.selectedTag = nil
                    } label: {
                        HStack(spacing: 4) {
                            Text("#\(selectedTag)")
                            Image(systemName: "xmark")
                                .font(.system(size: 9, weight: .bold))
                        }
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(PocketZapColors.accent, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
            Spacer()
            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isFilterExpanded.toggle()
                }
            } label: {
                Image(systemName: "line.3.horizontal.decrease")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(isFilterExpanded || selectedTag != nil ? PocketZapColors.accent : PocketZapColors.text2)
                    .frame(width: 34, height: 34)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Filter and sort entries")
        }
        .padding(.horizontal, PocketZapSpacing.lg)
    }

    private var filterStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: PocketZapSpacing.sm) {
                Button {
                    sortAscending.toggle()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: sortAscending ? "arrow.up" : "arrow.down")
                            .font(.caption2.weight(.bold))
                        Text(sortAscending ? "Oldest" : "Newest")
                    }
                    .font(.caption.weight(.semibold))
                    .padding(.horizontal, PocketZapSpacing.md)
                    .padding(.vertical, 6)
                    .background(PocketZapColors.surface2)
                    .foregroundStyle(PocketZapColors.text)
                    .clipShape(Capsule())
                }
                .buttonStyle(.plain)

                tagChip(title: "All", count: model.journal.count, active: selectedTag == nil) {
                    selectedTag = nil
                }
                ForEach(model.journalTags.sorted(by: { $0.value > $1.value }), id: \.key) { entry in
                    tagChip(title: entry.key, count: entry.value, active: selectedTag == entry.key) {
                        selectedTag = selectedTag == entry.key ? nil : entry.key
                    }
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
        }
    }

    private func tagChip(title: String, count: Int, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text(title == "All" ? "All" : "#\(title)")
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

    // MARK: - Timeline Entry Card

    private func journalTimelineCard(_ entry: JournalEntryDTO) -> some View {
        let preview = bodyPreview(for: entry)
        let tags = entryTags(entry)
        return HStack(alignment: .top, spacing: PocketZapSpacing.md) {
            VStack(alignment: .leading, spacing: 6) {
                Text(Self.timeFormatter.string(from: Date(timeIntervalSince1970: TimeInterval(entry.createdAt))))
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(PocketZapColors.text)

                Text(entry.title.isEmpty ? "Untitled" : entry.title)
                    .font(.body.weight(.medium))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(2)

                if !preview.isEmpty {
                    Text(preview)
                        .font(.footnote)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(2)
                }

                HStack(spacing: 8) {
                    Circle()
                        .fill(model.authenticated ? PocketZapColors.income : PocketZapColors.accent)
                        .frame(width: 7, height: 7)
                    if let tx = linkedTransaction(for: entry) {
                        HStack(spacing: 3) {
                            Image(systemName: "bolt.fill")
                                .font(.system(size: 9, weight: .bold))
                            Text(txSummaryLabel(tx))
                                .lineLimit(1)
                        }
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(PocketZapColors.accent.opacity(0.12), in: Capsule())
                    }
                    if !tags.isEmpty {
                        Text(tags.prefix(3).map { "#\($0)" }.joined(separator: "  "))
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(PocketZapColors.muted)
                            .lineLimit(1)
                    }
                }
                .padding(.top, 2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            if let mood = entry.mood, !mood.isEmpty {
                VStack(spacing: 4) {
                    Text(journalMoodEmoji(mood))
                        .font(.system(size: 24))
                    Text(mood.capitalized)
                        .font(.system(size: 9, weight: .semibold))
                        .foregroundStyle(PocketZapColors.text2)
                        .lineLimit(1)
                }
                .frame(width: 64, height: 64)
                .background(
                    PocketZapColors.surface2,
                    in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
            }
        }
        .padding(compact ? 12 : PocketZapSpacing.md)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    // MARK: - Helpers & Grouping

    private func consumeIntent() {
        switch intent.wrappedValue {
        case .newJournal:
            sheet = .create(Date(), nil)
            intent.wrappedValue = nil
        case .newJournalWithMood(let mood):
            sheet = .create(Date(), mood)
            intent.wrappedValue = nil
        default:
            break
        }
    }

    private var filteredEntries: [JournalEntryDTO] {
        let needle = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let calendar = Calendar.current
        let list = model.journal.filter { entry in
            if let selectedCalendarDay {
                let entryDate = Date(timeIntervalSince1970: TimeInterval(entry.createdAt))
                if !calendar.isDate(entryDate, inSameDayAs: selectedCalendarDay) { return false }
            }
            if let selectedTag, !entryTags(entry).contains(selectedTag) { return false }
            guard !needle.isEmpty else { return true }
            let haystack = ([entry.title, entry.text] + entryTags(entry)).joined(separator: " ").lowercased()
            return haystack.contains(needle)
        }
        return list.sorted { lhs, rhs in
            sortAscending ? lhs.createdAt < rhs.createdAt : lhs.createdAt > rhs.createdAt
        }
    }

    private func linkedTransaction(for entry: JournalEntryDTO) -> TransactionDTO? {
        guard let txId = entry.linkedTransaction, !txId.isEmpty else { return nil }
        return model.transactions.first { $0.id == txId }
    }

    private func txSummaryLabel(_ tx: TransactionDTO) -> String {
        let name = (tx.description?.isEmpty == false ? tx.description : tx.category) ?? tx.type.capitalized
        let amt = tx.amount.truncatingRemainder(dividingBy: 1) == 0
            ? String(format: "%.0f", tx.amount)
            : String(format: "%.2f", tx.amount)
        return "\(name) · \(amt) \(tx.unit)"
    }

    private var groupedEntries: [JournalDayGroup] {
        let calendar = Calendar.current
        let grouped = Dictionary(grouping: filteredEntries) { entry in
            calendar.startOfDay(for: Date(timeIntervalSince1970: TimeInterval(entry.createdAt)))
        }
        return grouped
            .map { day, entries in
                JournalDayGroup(
                    day: day,
                    headerTitle: Self.dayHeaderFormatter.string(from: day),
                    entries: entries.sorted { sortAscending ? $0.createdAt < $1.createdAt : $0.createdAt > $1.createdAt }
                )
            }
            .sorted { sortAscending ? $0.day < $1.day : $0.day > $1.day }
    }

    private var todayEntriesCount: Int {
        let calendar = Calendar.current
        return model.journal.filter {
            calendar.isDateInToday(Date(timeIntervalSince1970: TimeInterval($0.createdAt)))
        }.count
    }

    private var throwbackEntry: JournalEntryDTO? {
        let calendar = Calendar.current
        let now = Date()
        let nowComponents = calendar.dateComponents([.year, .month, .day], from: now)
        return model.journal.first { entry in
            let date = Date(timeIntervalSince1970: TimeInterval(entry.createdAt))
            let comps = calendar.dateComponents([.year, .month, .day], from: date)
            return comps.day == nowComponents.day
                && comps.month == nowComponents.month
                && comps.year != nowComponents.year
        } ?? model.journal.first { entry in
            let date = Date(timeIntervalSince1970: TimeInterval(entry.createdAt))
            let comps = calendar.dateComponents([.year, .month, .day], from: date)
            return comps.day == nowComponents.day && comps.month != nowComponents.month
        }
    }

    private var currentStreakDays: Int {
        let calendar = Calendar.current
        let uniqueDays = Set(model.journal.map {
            calendar.startOfDay(for: Date(timeIntervalSince1970: TimeInterval($0.createdAt)))
        })
        guard !uniqueDays.isEmpty else { return 0 }
        var day = calendar.startOfDay(for: Date())
        if !uniqueDays.contains(day),
           let yesterday = calendar.date(byAdding: .day, value: -1, to: day),
           uniqueDays.contains(yesterday) {
            day = yesterday
        }
        var streak = 0
        while uniqueDays.contains(day) {
            streak += 1
            guard let prev = calendar.date(byAdding: .day, value: -1, to: day) else { break }
            day = prev
        }
        return streak
    }

    private var todayFormatted: String {
        Self.storyDateFormatter.string(from: Date())
    }

    private func bodyPreview(for entry: JournalEntryDTO) -> String {
        let lines = entry.text
            .split(separator: "\n", omittingEmptySubsequences: true)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        guard lines.count > 1 else {
            return entry.text == entry.title ? "" : entry.text
        }
        return lines.dropFirst().joined(separator: " ")
    }

    private func entryTags(_ entry: JournalEntryDTO) -> [String] {
        if entry.tags.isEmpty {
            return entry.tag.isEmpty ? [] : [entry.tag]
        }
        return entry.tags
    }

    private static let dayHeaderFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "d MMMM yyyy · EEE"
        return f
    }()

    private static let storyDateFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "d MMMM yyyy"
        return f
    }()

    private static let monthTitleFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "MMMM yyyy"
        return f
    }()

    private static let timeFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f
    }()
}

private enum JournalSheet: Identifiable {
    case create(Date, String? = nil)
    case edit(JournalEntryDTO)

    var id: String {
        switch self {
        case .create: return "create"
        case .edit(let entry): return "edit-\(entry.id)"
        }
    }
}
