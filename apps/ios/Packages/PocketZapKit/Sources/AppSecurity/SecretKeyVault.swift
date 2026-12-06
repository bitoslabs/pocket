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

    func saveRemoteSession(_ session: String) throws
    func loadRemoteSession() throws -> String?
    func wipeRemoteSession() throws
    var hasStoredRemoteSession: Bool { get }

    func saveAISession(_ session: String) throws
    func loadAISession() throws -> String?
    func wipeAISession() throws
    var hasStoredAISession: Bool { get }

    func saveNwcUri(_ uri: String) throws
    func loadNwcUri() throws -> String?
    func wipeNwcUri() throws
    var hasStoredNwcUri: Bool { get }
}

public extension SecretKeyVault {
    var hasStoredRemoteSession: Bool {
        (try? loadRemoteSession())?.isEmpty == false
    }

    var hasStoredAISession: Bool {
        (try? loadAISession())?.isEmpty == false
    }

    var hasStoredNwcUri: Bool {
        (try? loadNwcUri())?.isEmpty == false
    }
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

    private var remoteAccount: String { "\(account).nip46" }
    private var aiAccount: String { "\(account).ai" }
    private var nwcAccount: String { "\(account).nwc" }

    private func baseQuery(for account: String) -> [String: Any] {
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
        try save(nsec, account: account)
    }

    public func loadNsec() throws -> String? {
        try load(account: account)
    }

    public func wipeNsec() throws {
        try wipe(account: account)
    }

    public func saveRemoteSession(_ session: String) throws {
        try save(session, account: remoteAccount)
    }

    public func loadRemoteSession() throws -> String? {
        try load(account: remoteAccount)
    }

    public func wipeRemoteSession() throws {
        try wipe(account: remoteAccount)
    }

    public func saveAISession(_ session: String) throws {
        try save(session, account: aiAccount)
    }

    public func loadAISession() throws -> String? {
        try load(account: aiAccount)
    }

    public func wipeAISession() throws {
        try wipe(account: aiAccount)
    }

    public func saveNwcUri(_ uri: String) throws {
        try save(uri, account: nwcAccount)
    }

    public func loadNwcUri() throws -> String? {
        try load(account: nwcAccount)
    }

    public func wipeNwcUri() throws {
        try wipe(account: nwcAccount)
    }

    private func save(_ value: String, account: String) throws {
        guard let data = value.data(using: .utf8) else { throw SecretVaultError.invalidData }
        let query = baseQuery(for: account)
        SecItemDelete(query as CFDictionary)

        var attributes = query
        attributes[kSecValueData as String] = data
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        attributes[kSecAttrSynchronizable as String] = kCFBooleanFalse

        let status = SecItemAdd(attributes as CFDictionary, nil)
        guard status == errSecSuccess else { throw SecretVaultError.keychain(status) }
    }

    private func load(account: String) throws -> String? {
        var query = baseQuery(for: account)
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

    private func wipe(account: String) throws {
        let status = SecItemDelete(baseQuery(for: account) as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw SecretVaultError.keychain(status)
        }
    }
}

// MARK: - In-memory fallback (previews/tests)

public final class InMemorySecretKeyVault: SecretKeyVault, @unchecked Sendable {
    private let lock = NSLock()
    private var stored: String?
    private var storedRemote: String?
    private var storedAI: String?
    private var storedNwc: String?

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

    public func saveRemoteSession(_ session: String) throws {
        lock.lock()
        storedRemote = session
        lock.unlock()
    }

    public func loadRemoteSession() throws -> String? {
        lock.lock()
        defer { lock.unlock() }
        return storedRemote
    }

    public func wipeRemoteSession() throws {
        lock.lock()
        storedRemote = nil
        lock.unlock()
    }

    public func saveAISession(_ session: String) throws {
        lock.lock()
        storedAI = session
        lock.unlock()
    }

    public func loadAISession() throws -> String? {
        lock.lock()
        defer { lock.unlock() }
        return storedAI
    }

    public func wipeAISession() throws {
        lock.lock()
        storedAI = nil
        lock.unlock()
    }

    public func saveNwcUri(_ uri: String) throws {
        lock.lock()
        storedNwc = uri
        lock.unlock()
    }

    public func loadNwcUri() throws -> String? {
        lock.lock()
        defer { lock.unlock() }
        return storedNwc
    }

    public func wipeNwcUri() throws {
        lock.lock()
        storedNwc = nil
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
        return context.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error)
    }

    /// User-facing label that reflects biometrics when enrolled, otherwise the
    /// device passcode fallback.
    public var unlockLabel: String {
        let context = LAContext()
        var error: NSError?
        let available = context.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error)
        guard available else { return "Unlock unavailable" }
        switch context.biometryType {
        case .faceID: return "Unlock with Face ID"
        case .touchID: return "Unlock with Touch ID"
        case .opticID: return "Unlock with Optic ID"
        default: return "Unlock with device passcode"
        }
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
        guard context.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error) else {
            return false
        }
        do {
            return try await context.evaluatePolicy(
                .deviceOwnerAuthentication,
                localizedReason: reason
            )
        } catch {
            return false
        }
    }
}
