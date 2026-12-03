import SwiftUI
import DesignSystem
import CoreUI
#if os(iOS)
import UIKit
#endif

/// Dedicated Preferences → Language picker screen.
/// Selecting a language applies it immediately and pops back to Settings Home.
struct LanguagePickerDetailView: View {
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @Environment(\.dismiss) private var dismiss
    var onSelectLanguage: ((PocketZapLanguage) -> Void)? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                    Text(i18n.t("profile.languageSub").uppercased())
                        .font(.system(size: 11, weight: .bold))
                        .tracking(0.8)
                        .foregroundStyle(PocketZapColors.muted)

                    ForEach(PocketZapLanguage.allCases) { lang in
                        let selected = i18n.language == lang
                        Button {
                            #if os(iOS)
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            #endif
                            if !selected {
                                withAnimation(.easeOut(duration: 0.18)) {
                                    i18n.language = lang
                                }
                                onSelectLanguage?(lang)
                            }
                            dismiss()
                        } label: {
                            HStack(spacing: 12) {
                                Text(lang.flag)
                                    .font(.title3)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(lang.nativeLabel)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(PocketZapColors.text)
                                    Text(lang.bcp47)
                                        .font(.caption2)
                                        .foregroundStyle(PocketZapColors.muted)
                                }
                                Spacer()
                                if selected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.system(size: 18, weight: .semibold))
                                        .foregroundStyle(PocketZapColors.accent)
                                }
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .background(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .fill(selected ? PocketZapColors.accent.opacity(0.12) : PocketZapColors.surface2)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .strokeBorder(
                                        selected ? PocketZapColors.accent : PocketZapColors.borderSoft,
                                        lineWidth: selected ? 1.5 : 1
                                    )
                            )
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(PocketZapSpacing.lg)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(PocketZapColors.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
            }
            .padding(PocketZapSpacing.lg)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .navigationTitle(i18n.t("profile.language"))
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }
}
