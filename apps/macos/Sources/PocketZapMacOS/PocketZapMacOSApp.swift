import AppKit
import SwiftUI
import PocketZapKit
import RustBridge
import AppSecurity
import DesignSystem
import CoreUI
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings
import FeatureAssistant

@main
struct PocketZapMacOSApp: App {
    @State private var session = SessionStore()
    @State private var selection: SidebarSection? = .dashboard
    @State private var isLocked = false
    @State private var showLogin = false
    @State private var isBooting = true
    @State private var didBootstrap = false
    @State private var detailTopInset: CGFloat = 0
    @State private var sidebarBoundary: CGFloat = 0
    @StateObject private var theme = PocketZapThemeStore()
    @StateObject private var i18n = PocketZapLocalizationStore()

    init() {
        NSApplication.shared.setActivationPolicy(.regular)
        DispatchQueue.main.async {
            NSApplication.shared.activate()
        }
        if let url = Bundle.module.url(forResource: "AppIcon", withExtension: "icns"),
           let image = NSImage(contentsOf: url) {
            NSApplication.shared.applicationIconImage = image
        }
    }

    var body: some Scene {
        Window("PocketZap", id: "main") {
            ZStack {
                Group {
                    if isLocked {
                        LockScreen(
                            model: session.model,
                            vault: session.vault,
                            biometricGate: session.biometricGate,
                            onUnlock: { isLocked = false },
                            onUseSecret: {
                                isLocked = false
                                showLogin = true
                            },
                            onGuest: { isLocked = false }
                        )
                    } else {
                        splitView
                            .id(theme.accentHex)
                    }
                }
                .opacity(isBooting ? 0 : 1)
                .allowsHitTesting(!isBooting)

                if isBooting {
                    PocketZapSplashView()
                        .transition(.opacity)
                        .zIndex(1)
                }
            }
            .frame(minWidth: 960, minHeight: 640)
            .coordinateSpace(name: "window")
            .background(
                WindowChromeBorders(
                    sidebarX: sidebarBoundary,
                    titlebarHeight: detailTopInset,
                    isVisible: !isBooting && !isLocked
                )
            )
            .sheet(
                isPresented: Binding(
                    get: { showLogin && !isBooting },
                    set: { showLogin = $0 }
                )
            ) {
                LoginView(
                    model: session.model,
                    vault: session.vault,
                    biometricGate: session.biometricGate
                ) {
                    showLogin = false
                }
                .environmentObject(theme)
                .environmentObject(i18n)
                .tint(theme.accent)
            }
            .preferredColorScheme(theme.colorScheme)
            .tint(theme.accent)
            .fontDesign(theme.fontDesign)
            .environmentObject(theme)
            .environmentObject(i18n)
            .environment(\.locale, i18n.language.locale)
            .environment(\.pocketZapCompact, theme.compact)
            .task { await bootstrap() }
            .onAppear { applyWindowAppearance(theme.mode) }
            .onChange(of: theme.mode) { _, mode in
                applyWindowAppearance(mode)
            }
            .onPreferenceChange(DetailTopInsetKey.self) { detailTopInset = $0 }
            .onPreferenceChange(SidebarBoundaryKey.self) { sidebarBoundary = $0 }
            .onOpenURL { url in
                NotificationCenter.default.post(
                    name: .pocketZapExternalCallback,
                    object: url
                )
            }
        }
        .defaultSize(width: 1100, height: 720)
        .windowResizability(.contentMinSize)
        .commands {
            CommandGroup(replacing: .newItem) {}
            CommandGroup(replacing: .appSettings) {
                Button("Settings…") { selection = .settings }
                    .keyboardShortcut(",", modifiers: .command)
            }
            CommandMenu("Account") {
                Button("Sign In…") { showLogin = true }
                    .keyboardShortcut("i", modifiers: [.command, .shift])
                if session.model.authenticated {
                    Button("Lock") { isLocked = true }
                        .keyboardShortcut("l", modifiers: [.command, .shift])
                }
                Divider()
                Button("Refresh") {
                    Task { await session.model.refreshAll() }
                }
                .keyboardShortcut("r", modifiers: .command)
            }
        }
    }

    private var splitView: some View {
        NavigationSplitView {
            List(SidebarSection.allCases, selection: $selection) { section in
                Label(section.title, systemImage: section.icon)
                    .tag(section)
            }
            .listStyle(.sidebar)
            .navigationSplitViewColumnWidth(min: 200, ideal: 230, max: 320)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                accountFooter
            }
        } detail: {
            NavigationStack {
                detailView(for: selection ?? .dashboard)
                    .toolbar {
                        ToolbarItem(placement: .primaryAction) { accountMenu }
                    }
            }
            .background(
                GeometryReader { proxy in
                    Color.clear
                        .preference(key: DetailTopInsetKey.self, value: proxy.safeAreaInsets.top)
                        .preference(key: SidebarBoundaryKey.self, value: proxy.frame(in: .named("window")).minX)
                }
            )
        }
        .navigationSplitViewStyle(.balanced)
        .toolbarBackground(.hidden, for: .windowToolbar)
    }

    @ViewBuilder
    private func detailView(for section: SidebarSection) -> some View {
        switch section {
        case .dashboard:
            DashboardView(
                model: session.model,
                onOpenLedger: { selection = .transactions },
                onOpenSettings: { selection = .settings },
                onOpenBudgets: { selection = .budgets },
                onAddExpense: { selection = .transactions },
                onAddIncome: { selection = .transactions },
                onWriteJournal: { _ in selection = .journal }
            )
        case .transactions:
            TransactionsView(model: session.model)
        case .journal:
            JournalView(model: session.model)
        case .budgets:
            BudgetsView(model: session.model)
        case .assistant:
            AIAssistantView(model: session.model, vault: session.vault)
        case .settings:
            SettingsView(
                model: session.model,
                vault: session.vault,
                biometricGate: session.biometricGate
            ) {
                isLocked = true
            }
        }
    }

    private var accountFooter: some View {
        VStack(spacing: 0) {
            Divider()
            HStack(spacing: 8) {
                Image(systemName: session.model.authenticated ? "person.crop.circle.fill.badge.checkmark" : "person.crop.circle")
                    .foregroundStyle(PocketZapColors.accent)
                VStack(alignment: .leading, spacing: 1) {
                    Text(session.model.authenticated ? "Signed in" : "Guest")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(shortIdentity)
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
                Spacer()
            }
            .padding(8)
        }
    }

    private var accountMenu: some View {
        Menu {
            Button {
                showLogin = true
            } label: {
                Label(session.model.authenticated ? "Switch account" : "Sign in", systemImage: "key")
            }
            if session.model.authenticated {
                Button {
                    isLocked = true
                } label: {
                    Label("Lock", systemImage: "lock")
                }
            }
            Button {
                Task { await session.model.refreshAll() }
            } label: {
                Label("Refresh", systemImage: "arrow.clockwise")
            }
        } label: {
            Image(systemName: "person.crop.circle")
        }
        .help(session.model.authenticated ? "Account" : "Sign in")
    }

    private var shortIdentity: String {
        if let npub = session.model.npub, !npub.isEmpty {
            return npub.count > 18 ? "\(npub.prefix(12))…\(npub.suffix(4))" : npub
        }
        return session.model.owner
    }

    private func applyWindowAppearance(_ mode: PocketZapThemeMode) {
        switch mode {
        case .system:
            NSApp.appearance = nil
        case .light:
            NSApp.appearance = NSAppearance(named: .aqua)
        case .dark:
            NSApp.appearance = NSAppearance(named: .darkAqua)
        }
    }

    private func bootstrap() async {
        guard !didBootstrap else { return }
        didBootstrap = true
        async let minSplash: Void = {
            try? await Task.sleep(nanoseconds: 1_600_000_000)
        }()
        let outcome = await session.bootstrapAndUnlock()
        switch outcome {
        case .unlocked:
            break
        case .locked:
            isLocked = true
        case .needsLogin:
            showLogin = true
        }
        await minSplash
        withAnimation(.easeOut(duration: 0.3)) {
            isBooting = false
        }
    }
}

private struct WindowChromeBorders: NSViewRepresentable {
    var sidebarX: CGFloat
    var titlebarHeight: CGFloat
    var isVisible: Bool

    func makeNSView(context: Context) -> ChromeBordersNSView {
        let view = ChromeBordersNSView()
        view.update(sidebarX: sidebarX, titlebarHeight: titlebarHeight, isVisible: isVisible)
        return view
    }

    func updateNSView(_ nsView: ChromeBordersNSView, context: Context) {
        nsView.update(sidebarX: sidebarX, titlebarHeight: titlebarHeight, isVisible: isVisible)
    }
}

private final class ChromeBordersNSView: NSView {
    private var sidebarX: CGFloat = 0
    private var titlebarHeight: CGFloat = 0
    private var bordersVisible = false

    private var titlebarBackground: NonInteractiveVisualEffectView?
    private var titlebarBottomLine: SeparatorLineNSView?
    private var titlebarSidebarLine: SeparatorLineNSView?
    private var contentSidebarLine: SeparatorLineNSView?

    func update(sidebarX: CGFloat, titlebarHeight: CGFloat, isVisible: Bool) {
        guard self.sidebarX != sidebarX ||
              self.titlebarHeight != titlebarHeight ||
              self.bordersVisible != isVisible else { return }
        self.sidebarX = sidebarX
        self.titlebarHeight = titlebarHeight
        self.bordersVisible = isVisible
        updateLines()
    }

    override func viewDidMoveToWindow() {
        super.viewDidMoveToWindow()
        window?.titlebarSeparatorStyle = .none
        attachIfNeeded()
        updateLines()
    }

    override func layout() {
        super.layout()
        window?.titlebarSeparatorStyle = .none
        attachIfNeeded()
        updateLines()
    }

    private func attachIfNeeded() {
        guard let theme = window?.contentView?.superview else { return }

        if let titlebarContainer = theme.subviews.first(where: {
            String(describing: type(of: $0)).contains("TitlebarContainer")
        }) {
            if titlebarBackground == nil {
                let bg = NonInteractiveVisualEffectView()
                bg.material = .titlebar
                bg.blendingMode = .withinWindow
                bg.state = .followsWindowActiveState
                bg.autoresizingMask = [.width, .height]
                let titlebarView = titlebarContainer.subviews.first(where: {
                    String(describing: type(of: $0)).contains("TitlebarView")
                }) ?? titlebarContainer.subviews.first
                titlebarContainer.addSubview(bg, positioned: .below, relativeTo: titlebarView)
                titlebarBackground = bg
            }

            if titlebarBottomLine == nil {
                let line = SeparatorLineNSView()
                line.autoresizingMask = [.width]
                titlebarContainer.addSubview(line, positioned: .above, relativeTo: nil)
                titlebarBottomLine = line
            }

            if titlebarSidebarLine == nil {
                let line = SeparatorLineNSView()
                line.autoresizingMask = [.height]
                titlebarContainer.addSubview(line, positioned: .above, relativeTo: nil)
                titlebarSidebarLine = line
            }
        }

        if contentSidebarLine == nil {
            let line = SeparatorLineNSView()
            line.autoresizingMask = [.height]
            theme.addSubview(line, positioned: .above, relativeTo: nil)
            contentSidebarLine = line
        }
    }

    private func updateLines() {
        let hasSidebar = bordersVisible && sidebarX > 1
        let lineX = hasSidebar ? max(0, floor(sidebarX) - 1) : 0

        if let bg = titlebarBackground, let container = bg.superview {
            bg.isHidden = !bordersVisible
            if bordersVisible {
                bg.frame = NSRect(
                    x: lineX,
                    y: 0,
                    width: max(0, container.bounds.width - lineX),
                    height: container.bounds.height
                )
            }
        }

        if let bottomLine = titlebarBottomLine, let container = bottomLine.superview {
            bottomLine.isHidden = !bordersVisible
            if bordersVisible {
                let startX = hasSidebar ? lineX + 1 : 0
                bottomLine.frame = NSRect(
                    x: startX,
                    y: 0,
                    width: max(0, container.bounds.width - startX),
                    height: 1
                )
                bottomLine.needsDisplay = true
            }
        }

        if let titlebarLine = titlebarSidebarLine, let container = titlebarLine.superview {
            titlebarLine.isHidden = !hasSidebar
            if hasSidebar {
                titlebarLine.frame = NSRect(
                    x: lineX,
                    y: 0,
                    width: 1,
                    height: container.bounds.height
                )
                titlebarLine.needsDisplay = true
            }
        }

        if let contentLine = contentSidebarLine, let theme = contentLine.superview {
            contentLine.isHidden = !hasSidebar
            if hasSidebar {
                let topInset = titlebarSidebarLine?.superview?.bounds.height ?? titlebarHeight
                let contentHeight = max(0, theme.bounds.height - topInset)
                contentLine.frame = NSRect(
                    x: lineX,
                    y: 0,
                    width: 1,
                    height: contentHeight
                )
                contentLine.needsDisplay = true
            }
        }
    }
}

private final class NonInteractiveVisualEffectView: NSVisualEffectView {
    override func hitTest(_ point: NSPoint) -> NSView? { nil }
}

private final class SeparatorLineNSView: NSView {
    override var wantsUpdateLayer: Bool { true }

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
    }

    required init?(coder: NSCoder) {
        super.init(coder: coder)
        wantsLayer = true
    }

    override func hitTest(_ point: NSPoint) -> NSView? { nil }

    override func updateLayer() {
        layer?.backgroundColor = resolvedSeparatorCGColor()
    }

    override func viewDidChangeEffectiveAppearance() {
        super.viewDidChangeEffectiveAppearance()
        needsDisplay = true
    }

    private func resolvedSeparatorCGColor() -> CGColor {
        var resolved = NSColor.separatorColor.cgColor
        effectiveAppearance.performAsCurrentDrawingAppearance {
            let base = NSColor.windowBackgroundColor.usingColorSpace(.sRGB)
            let sep = NSColor.separatorColor.usingColorSpace(.sRGB)
            if let base, let sep {
                let a = sep.alphaComponent
                let r = base.redComponent * (1 - a) + sep.redComponent * a
                let g = base.greenComponent * (1 - a) + sep.greenComponent * a
                let b = base.blueComponent * (1 - a) + sep.blueComponent * a
                resolved = NSColor(srgbRed: r, green: g, blue: b, alpha: 1.0).cgColor
            } else {
                resolved = NSColor.separatorColor.cgColor
            }
        }
        return resolved
    }
}

private struct SidebarBoundaryKey: PreferenceKey {
    static let defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        let next = nextValue()
        if next > 0 { value = next }
    }
}

private struct DetailTopInsetKey: PreferenceKey {
    static let defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}

private enum SidebarSection: String, CaseIterable, Identifiable {
    case dashboard, transactions, journal, budgets, assistant, settings
    var id: String { rawValue }
    var title: String {
        switch self {
        case .dashboard: return "Dashboard"
        case .transactions: return "Ledger"
        case .journal: return "Journal"
        case .budgets: return "Budgets"
        case .assistant: return "Assistant"
        case .settings: return "Settings"
        }
    }
    var icon: String {
        switch self {
        case .dashboard: return "bolt.fill"
        case .transactions: return "list.bullet.rectangle"
        case .journal: return "lock.doc"
        case .budgets: return "chart.pie"
        case .assistant: return "sparkles"
        case .settings: return "gearshape"
        }
    }
}


