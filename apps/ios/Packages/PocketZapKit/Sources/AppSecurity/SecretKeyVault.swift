import Foundation

/// Hardware-backed Keychain + Biometric (Face ID / Touch ID) storage contract.
public protocol SecretKeyVault: Sendable {
    func saveNsec(_ nsec: String) throws
    func loadNsec() throws -> String?
    func wipeNsec() throws
}
