import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct DashboardView: View {
    private let ownerLabel: String

    public init(ownerLabel: String) {
        self.ownerLabel = ownerLabel
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            PocketZapCard {
                VStack(alignment: .leading, spacing: 6) {
                    Text("PocketZap")
                        .font(.title2.bold())
                        .foregroundStyle(PocketZapColors.primary)
                    Text("Workspace: \(ownerLabel)")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            Spacer()
        }
        .padding()
    }
}
