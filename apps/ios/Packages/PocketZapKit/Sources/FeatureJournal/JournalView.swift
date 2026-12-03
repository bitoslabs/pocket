import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct JournalView: View {
    @Environment(\.pocketZapCompact) private var compact
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>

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

    public init(model: AppModel, intent: Binding<PocketZapIntent?> = .constant(nil)) {
        self.model = model
        self.intent = intent
    }

    public var body: some View {
        ZStack(alignment: .bottomTrailing) {
            VStack(spacing: 0) {
                topPillBar
                if isSearchExpanded {
                    searchField
                        .transition(.move(edge: .top).combined(with: .opacity))
                }
                content
            }
            .background(PocketZapColors.bg)

            if model.isAvailable {
                newEntryFab
                    .padding(.trailing, PocketZapSpacing.lg)
                    .padding(.bottom, PocketZapSpacing.lg)
            }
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
        case .create(let initialDate):
            JournalEditorView(model: model, existing: nil, initialDate: initialDate)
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

            Spacer()

            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isCalendarMode.toggle()
                    if !isCalendarMode { selectedCalendarDay = nil }
                }
            } label: {
                Image(systemName: isCalendarMode ? "list.bullet" : "calendar")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(isCalendarMode ? PocketZapColors.accent : PocketZapColors.text2)
                    .frame(width: 34, height: 34)
                    .background(
                        (isCalendarMode ? PocketZapColors.accent.opacity(0.14) : PocketZapColors.surface2.opacity(0.7)),
                        in: Circle()
                    )
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isCalendarMode ? "Show timeline" : "Show calendar")

            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isSearchExpanded.toggle()
                    if !isSearchExpanded { searchText = "" }
                }
            } label: {
                Image(systemName: isSearchExpanded ? "xmark" : "magnifyingglass")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(isSearchExpanded ? PocketZapColors.accent : PocketZapColors.text2)
                    .frame(width: 34, height: 34)
                    .background(
                        PocketZapColors.surface2.opacity(0.7),
                        in: Circle()
                    )
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isSearchExpanded ? "Close search" : "Search journal")
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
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
        } else {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
                    if let error = model.errorMessage {
                        PocketZapErrorBanner(message: error) { model.clearError() }
                            .padding(.horizontal, PocketZapSpacing.lg)
                    }

                    if isCalendarMode {
                        calendarSection
                            .padding(.horizontal, PocketZapSpacing.lg)
                    } else {
                        storiesSection
                    }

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
                            VStack(spacing: PocketZapSpacing.sm) {
                                Text(group.headerTitle)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.muted)
                                    .frame(maxWidth: .infinity, alignment: .center)
                                    .padding(.top, 4)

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
                        }
                    }
                }
                .padding(.top, PocketZapSpacing.xs)
                .padding(.bottom, 96)
            }
            .refreshable { await model.refreshAll() }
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

    // MARK: - Floating Action Button

    private var newEntryFab: some View {
        Button {
            sheet = .create(Date())
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "plus")
                    .font(.system(size: 15, weight: .bold))
                Text("New Entry")
                    .font(.subheadline.weight(.semibold))
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 18)
            .padding(.vertical, 14)
            .background(
                PocketZapTheme.accentGradient,
                in: RoundedRectangle(cornerRadius: 16, style: .continuous)
            )
            .shadow(color: PocketZapColors.accent.opacity(0.32), radius: 12, y: 6)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("New journal entry")
    }

    // MARK: - Helpers & Grouping

    private func consumeIntent() {
        guard intent.wrappedValue == .newJournal else { return }
        sheet = .create(Date())
        intent.wrappedValue = nil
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

private struct JournalDayGroup: Identifiable {
    let day: Date
    let headerTitle: String
    let entries: [JournalEntryDTO]
    var id: Date { day }
}

private enum JournalSheet: Identifiable {
    case create(Date)
    case edit(JournalEntryDTO)

    var id: String {
        switch self {
        case .create: return "create"
        case .edit(let entry): return "edit-\(entry.id)"
        }
    }
}

private struct JournalTemplate: Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let icon: String
    let body: String
}

private let journalTemplates: [JournalTemplate] = [
    JournalTemplate(
        id: "reflection",
        title: "Daily Reflection",
        subtitle: "Gratitude, highlight & lesson",
        icon: "sparkles",
        body: "Daily Reflection\n\n• Grateful for:\n• Highlight of today:\n• One lesson learned:\n"
    ),
    JournalTemplate(
        id: "money",
        title: "Money Check-in",
        subtitle: "Mindful spending & goals",
        icon: "bolt.fill",
        body: "Money Check-in\n\n• Smart financial win today:\n• Impulse avoided:\n• Focus for tomorrow:\n"
    ),
    JournalTemplate(
        id: "morning",
        title: "Morning Intentions",
        subtitle: "Top 3 priorities for today",
        icon: "sun.max.fill",
        body: "Morning Intentions\n\n1. \n2. \n3. \n\nHow I want to feel today:\n"
    ),
    JournalTemplate(
        id: "gratitude",
        title: "3 Good Things",
        subtitle: "Quick positivity log",
        icon: "heart.fill",
        body: "3 Good Things Today\n\n• \n• \n• \n"
    ),
]

private func journalMoodEmoji(_ mood: String) -> String {
    switch mood.lowercased() {
    case "grateful": return "😊"
    case "peaceful": return "🌿"
    case "inspired": return "✨"
    case "energized": return "⚡"
    case "reflective": return "🌙"
    case "tired": return "😴"
    case "great": return "😄"
    case "good": return "🙂"
    case "neutral": return "😐"
    case "stressed": return "😣"
    default: return "📝"
    }
}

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

    init(model: AppModel, existing: JournalEntryDTO?, initialDate: Date? = nil) {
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
            .accessibilityLabel("Save entry")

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
            if saved { dismiss() }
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
