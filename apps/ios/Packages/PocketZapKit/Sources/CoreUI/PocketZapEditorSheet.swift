import SwiftUI
import DesignSystem

/// Shared chrome for modal form editors.
///
/// On iOS the form lives inside a `NavigationStack` and uses toolbar actions.
/// macOS sheets do not provide a navigation bar, so the title and actions are
/// rendered explicitly. This also gives the sheet a usable minimum width,
/// which prevents long labels such as "Tags (comma separated)" from clipping.
public struct PocketZapEditorSheet<Content: View>: View {
    private let title: String
    private let saveTitle: String
    private let isSaveDisabled: Bool
    private let onCancel: () -> Void
    private let onSave: () -> Void
    @ViewBuilder private let content: () -> Content

    public init(
        title: String,
        saveTitle: String = "Save",
        isSaveDisabled: Bool = false,
        onCancel: @escaping () -> Void,
        onSave: @escaping () -> Void,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.title = title
        self.saveTitle = saveTitle
        self.isSaveDisabled = isSaveDisabled
        self.onCancel = onCancel
        self.onSave = onSave
        self.content = content
    }

    public var body: some View {
        #if os(macOS)
        VStack(spacing: 0) {
            Text(title)
                .font(.headline)
                .foregroundStyle(PocketZapColors.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, PocketZapSpacing.lg)
                .padding(.top, PocketZapSpacing.lg)
                .padding(.bottom, PocketZapSpacing.md)

            Divider()

            Form {
                content()
            }
            .formStyle(.grouped)
            .scrollContentBackground(.hidden)
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            Divider()

            HStack(spacing: PocketZapSpacing.sm) {
                Spacer()
                Button("Cancel", action: onCancel)
                    .keyboardShortcut(.cancelAction)
                Button(saveTitle, action: onSave)
                    .keyboardShortcut(.defaultAction)
                    .disabled(isSaveDisabled)
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, PocketZapSpacing.md)
        }
        .frame(
            minWidth: 560,
            idealWidth: 600,
            maxWidth: 680,
            minHeight: 480,
            idealHeight: 560,
            maxHeight: 640
        )
        .background(PocketZapColors.surface)
        #else
        NavigationStack {
            Form {
                content()
            }
            .navigationTitle(title)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel", action: onCancel)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(saveTitle, action: onSave)
                        .disabled(isSaveDisabled)
                }
            }
        }
        #endif
    }
}
