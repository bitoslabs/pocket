import Foundation

/// Swift DTOs mirroring `rust-core/crates/pocketzap-domain` & `pocketzap-ffi`.
public struct DashboardSnapshotDTO: Codable, Sendable {
    public let owner: String
    public let primaryCashBalance: Double
    public let balancesByCurrency: [String: Double]
}

public protocol PocketZapCoreClient: Sendable {
    func activeOwner() async -> String
}

public actor StubPocketZapCoreClient: PocketZapCoreClient {
    public init() {}
    public func activeOwner() async -> String { "guest" }
}
