import SwiftUI
import DesignSystem

public struct PocketZapCard<Content: View>: View {
    private let content: Content

    public init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    public var body: some View {
        content
            .padding(16)
            .background(PocketZapColors.cardDark)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
    }
}
