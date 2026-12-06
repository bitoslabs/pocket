import SwiftUI
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

/// Masked secret display with an explicit reveal toggle. Secrets are masked by
/// default so a generated `nsec` is not exposed to shoulder-surfing or screen
/// recordings; the full value is still available through Copy.
public struct SecretRevealCard: View {
    private let secret: String
    @State private var revealed = false

    public init(secret: String) {
        self.secret = secret
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Secret key")
                .font(.caption.weight(.semibold))
                .foregroundStyle(PocketZapColors.muted)
            Text(revealed ? secret : "••••••••••••••••••••••••")
                .font(.system(.body, design: .monospaced))
                .foregroundStyle(PocketZapColors.text)
                .textSelection(.enabled)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(12)
                .background(PocketZapColors.surface2)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

            HStack(spacing: 8) {
                Button {
                    revealed.toggle()
                } label: {
                    Label(
                        revealed ? "Hide" : "Reveal",
                        systemImage: revealed ? "eye.slash" : "eye"
                    )
                }
                .buttonStyle(.bordered)

                Button {
                    copyToClipboard()
                } label: {
                    Label("Copy", systemImage: "doc.on.doc")
                }
                .buttonStyle(.bordered)
            }
        }
    }

    private func copyToClipboard() {
        #if canImport(UIKit)
        UIPasteboard.general.string = secret
        #elseif canImport(AppKit)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(secret, forType: .string)
        #endif
    }
}

/// Small sheet used after generating a key. Shows the masked secret immediately
/// and requires an explicit Reveal before the full `nsec` is rendered.
public struct SecretRevealSheet: View {
    private let title: String
    private let message: String
    private let secret: String
    private let primaryActionTitle: String
    private let secondaryActionTitle: String?
    private let onSecondaryAction: (() -> Void)?
    private let onDone: () -> Void

    @Environment(\.dismiss) private var dismiss

    public init(
        title: String,
        message: String,
        secret: String,
        primaryActionTitle: String = "I saved it — continue",
        secondaryActionTitle: String? = nil,
        onSecondaryAction: (() -> Void)? = nil,
        onDone: @escaping () -> Void = {}
    ) {
        self.title = title
        self.message = message
        self.secret = secret
        self.primaryActionTitle = primaryActionTitle
        self.secondaryActionTitle = secondaryActionTitle
        self.onSecondaryAction = onSecondaryAction
        self.onDone = onDone
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text(message)
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.zap)
                    SecretRevealCard(secret: secret)

                    Button {
                        dismiss()
                        onDone()
                    } label: {
                        Text(primaryActionTitle)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(
                                PocketZapColors.accent,
                                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                            )
                    }
                    .buttonStyle(.plain)

                    if let secondaryActionTitle, let onSecondaryAction {
                        Button {
                            dismiss()
                            onSecondaryAction()
                        } label: {
                            Text(secondaryActionTitle)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(PocketZapColors.text2)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding()
            }
            .background(PocketZapColors.bg)
            .navigationTitle(title)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done") {
                        dismiss()
                        onDone()
                    }
                }
            }
        }
    }
}
