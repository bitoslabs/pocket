import Foundation
import SwiftUI

/// Supported PocketZap app languages in canonical display order (`lo`, `th`, `en`),
/// matching `docs/i18n-contract.md`.
public enum PocketZapLanguage: String, CaseIterable, Identifiable, Sendable {
    case lo
    case th
    case en

    public var id: String { rawValue }

    public var nativeLabel: String {
        switch self {
        case .lo: return "ລາວ"
        case .th: return "ไทย"
        case .en: return "English"
        }
    }

    public var flag: String {
        switch self {
        case .lo: return "🇱🇦"
        case .th: return "🇹🇭"
        case .en: return "🇺🇸"
        }
    }

    public var bcp47: String {
        switch self {
        case .lo: return "lo-LA"
        case .th: return "th-TH"
        case .en: return "en-US"
        }
    }

    public var locale: Locale {
        if self == .th {
            return Locale(identifier: "th-TH-u-ca-gregory")
        }
        return Locale(identifier: bcp47)
    }

    public static func fromCode(_ code: String?) -> PocketZapLanguage? {
        guard let code else { return nil }
        switch code.lowercased().prefix(2) {
        case "lo": return .lo
        case "th": return .th
        case "en": return .en
        default: return nil
        }
    }

    public static var deviceDefault: PocketZapLanguage {
        for preferred in Locale.preferredLanguages {
            if let match = fromCode(preferred) {
                return match
            }
        }
        return .en
    }
}

/// Reactive i18n store persisted under `UserDefaults["app_lang"]`.
@MainActor
public final class PocketZapLocalizationStore: ObservableObject {
    private static let storageKey = "app_lang"

    @Published public var language: PocketZapLanguage {
        didSet {
            UserDefaults.standard.set(language.rawValue, forKey: Self.storageKey)
        }
    }

    public init() {
        let saved = UserDefaults.standard.string(forKey: Self.storageKey)
        self.language = PocketZapLanguage.fromCode(saved) ?? PocketZapLanguage.deviceDefault
    }

    /// Translate a dot-path key with mandatory `active -> en -> key` fallback and `{token}` interpolation.
    public func t(_ key: String, _ args: [String: String] = [:]) -> String {
        let map: [String: String]
        switch language {
        case .lo: map = PocketZapI18nCatalog.lo
        case .th: map = PocketZapI18nCatalog.th
        case .en: map = PocketZapI18nCatalog.en
        }
        var value = map[key] ?? PocketZapI18nCatalog.en[key] ?? key
        for (token, replacement) in args {
            value = value.replacingOccurrences(of: "{\(token)}", with: replacement)
        }
        return value
    }
}
