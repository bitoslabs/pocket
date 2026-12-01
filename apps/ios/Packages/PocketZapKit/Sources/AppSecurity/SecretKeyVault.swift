import Foundation
import LocalAuthentication
import Security

public enum SecretVaultError: Error, Sendable, LocalizedError, Equatable {
    case keychain(Int32)
    case invalidData
    case unavailable(String)

    public var errorDescription: String? {
        switch self {
        case .keychain(let status):
            let message = SecCopyErrorMessageString(status, nil) as String? ?? "status \(status)"
            return "Keychain error: \(message)"
        case .invalidData:
            return "Stored secret could not be read as UTF-8."
        case .unavailable(let reason):
            return reason
        }
    }
}

/// Hardware-backed storage contract for the Nostr `nsec` signing key.
public protocol SecretKeyVault: Sendable {
    func saveNsec(_ nsec: String) throws
    func loadNsec() throws -> String?
    func wipeNsec() throws
    var hasStoredNsec: Bool { get }
}

// MARK: - Keychain implementation

/// Keychain-backed vault. The secret is stored as a generic password scoped to
/// this device only and readable only while the device is unlocked.
public final class KeychainSecretVault: SecretKeyVault, @unchecked Sendable {
    public static let service = "space.bitos.pocketzap"
    private let account: String

    public init(account: String = "nostr.nsec") {
        self.account = account
    }

    private var baseQuery: [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Self.service,
            kSecAttrAccount as String: account,
        ]
    }

    public var hasStoredNsec: Bool {
        (try? loadNsec())?.isEmpty == false
    }

    public func saveNsec(_ nsec: String) throws {
        guard let data = nsec.data(using: .utf8) else { throw SecretVaultError.invalidData }
        SecItemDelete(baseQuery as CFDictionary)

        var attributes = baseQuery
        attributes[kSecValueData as String] = data
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        attributes[kSecAttrSynchronizable as String] = kCFBooleanFalse

        let status = SecItemAdd(attributes as CFDictionary, nil)
        guard status == errSecSuccess else { throw SecretVaultError.keychain(status) }
    }

    public func loadNsec() throws -> String? {
        var query = baseQuery
        query[kSecReturnData as String] = kCFBooleanTrue
        query[kSecMatchLimit as String] = kSecMatchLimitOne

        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw SecretVaultError.keychain(status) }
        guard let data = item as? Data, let secret = String(data: data, encoding: .utf8) else {
            throw SecretVaultError.invalidData
        }
        return secret
    }

    public func wipeNsec() throws {
        let status = SecItemDelete(baseQuery as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw SecretVaultError.keychain(status)
        }
    }
}

// MARK: - In-memory fallback (previews/tests)

public final class InMemorySecretKeyVault: SecretKeyVault, @unchecked Sendable {
    private let lock = NSLock()
    private var stored: String?

    public init(nsec: String? = nil) {
        self.stored = nsec
    }

    public var hasStoredNsec: Bool {
        lock.lock()
        defer { lock.unlock() }
        return stored?.isEmpty == false
    }

    public func saveNsec(_ nsec: String) throws {
        lock.lock()
        stored = nsec
        lock.unlock()
    }

    public func loadNsec() throws -> String? {
        lock.lock()
        defer { lock.unlock() }
        return stored
    }

    public func wipeNsec() throws {
        lock.lock()
        stored = nil
        lock.unlock()
    }
}

// MARK: - Biometrics

/// Face ID / Touch ID gate used before reading the `nsec` from the vault.
public struct BiometricGate: Sendable {
    public init() {}

    public var isAvailable: Bool {
        let context = LAContext()
        var error: NSError?
        return context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
    }

    public var biometryLabel: String {
        let context = LAContext()
        _ = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        switch context.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        case .opticID: return "Optic ID"
        default: return "Biometrics"
        }
    }

    /// Returns `true` only after the user successfully authenticates.
    public func authenticate(reason: String = "Unlock your PocketZap signing key") async -> Bool {
        let context = LAContext()
        context.localizedFallbackTitle = "Use passcode"
        var error: NSError?
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error) else {
            return false
        }
        do {
            return try await context.evaluatePolicy(
                .deviceOwnerAuthenticationWithBiometrics,
                localizedReason: reason
            )
        } catch {
            return false
        }
    }
}
