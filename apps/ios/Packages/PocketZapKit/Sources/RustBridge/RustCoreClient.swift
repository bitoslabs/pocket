import Foundation
#if canImport(Darwin)
import Darwin
#endif

// C ABI signatures from `rust-core/crates/pocketzap-ffi/src/c_api.rs`.
typealias PZCoreNewFn = @convention(c) (UnsafePointer<CChar>?) -> UnsafeMutableRawPointer?
typealias PZCoreFreeFn = @convention(c) (UnsafeMutableRawPointer?) -> Void
typealias PZStringFreeFn = @convention(c) (UnsafeMutablePointer<CChar>?) -> Void
typealias PZInvokeFn = @convention(c) (UnsafeRawPointer?, UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar>?
typealias PZAbiVersionFn = @convention(c) () -> UInt32

private struct CoreAPI {
    let coreNew: PZCoreNewFn
    let coreFree: PZCoreFreeFn
    let stringFree: PZStringFreeFn
    let invoke: PZInvokeFn
    let abiVersion: PZAbiVersionFn
}

/// Runtime-loaded client for the shared Rust core.
///
/// The `libpocketzap_ffi` dylib is **not** linked at build time. It is loaded
/// lazily with `dlopen`/`dlsym` from `POCKETZAP_CORE_LIB`, the app bundle, or a
/// development build directory. All ledger math remains in Rust; when the
/// library is missing the client reports `isAvailable == false` and throws
/// `.unavailable` instead of reimplementing business logic.
public actor RustCoreClient: PocketZapCoreClient {
    private var libraryHandle: UnsafeMutableRawPointer?
    private var coreHandle: UnsafeMutableRawPointer?
    private var api: CoreAPI?
    private var loadAttempted = false
    private var loadError: String?

    public init() {}

    public var isAvailable: Bool {
        loadIfNeeded()
    }

    public func shutdown() {
        if let api, let coreHandle {
            api.coreFree(coreHandle)
        }
        coreHandle = nil
        api = nil
        if let libraryHandle {
            dlclose(libraryHandle)
        }
        libraryHandle = nil
        loadAttempted = true
    }

    public func invoke(method: String, params: sending [String: Any]) async throws -> sending Any {
        guard loadIfNeeded(), let api, let coreHandle else {
            throw PocketZapCoreError.unavailable(loadError ?? "libpocketzap_ffi.dylib was not found")
        }

        let request: [String: Any] = ["method": method, "params": params]
        let requestData: Data
        do {
            requestData = try JSONSerialization.data(withJSONObject: request)
        } catch {
            throw PocketZapCoreError.encoding(error.localizedDescription)
        }
        let requestString = String(decoding: requestData, as: UTF8.self)

        let responsePtr: UnsafeMutablePointer<CChar>? = requestString.withCString { pointer in
            api.invoke(UnsafeRawPointer(coreHandle), pointer)
        }
        guard let responsePtr else {
            throw PocketZapCoreError.invalidResponse("core returned a null pointer")
        }
        defer { api.stringFree(responsePtr) }

        let responseString = String(cString: responsePtr)
        guard let responseData = responseString.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: responseData) as? [String: Any] else {
            throw PocketZapCoreError.invalidResponse(responseString)
        }

        if let ok = object["ok"] as? Bool, ok {
            let payload: Any = object["data"] ?? NSNull()
            return payload
        }
        let message = object["error"] as? String ?? "unknown core error"
        throw PocketZapCoreError.core(message)
    }

    // MARK: - Loading

    @discardableResult
    private func loadIfNeeded() -> Bool {
        if loadAttempted {
            return coreHandle != nil
        }
        loadAttempted = true

        // 1. Statically linked core. The iOS app target links
        // `PocketZapCoreFFI.xcframework`, so the exported C symbols live in the
        // main executable and are reachable through `dlsym(RTLD_DEFAULT, ...)`.
        if let api = Self.resolveAPIFromDefault() {
            if api.abiVersion() == 2,
               let core = Self.createCore(api: api, databasePath: Self.databasePath()) {
                self.api = api
                coreHandle = core
                loadError = nil
                return true
            }
        }

        // 2. Runtime-loaded dylib (macOS development / embedded frameworks).
        for candidate in Self.libraryCandidates() {
            guard let library = Self.openLibrary(candidate) else { continue }
            guard let api = Self.resolveAPI(in: library) else {
                dlclose(library)
                continue
            }
            guard api.abiVersion() == 2 else {
                dlclose(library)
                loadError = "ABI version mismatch (expected 2)"
                continue
            }
            guard let core = Self.createCore(api: api, databasePath: Self.databasePath()) else {
                dlclose(library)
                loadError = "pocketzap_core_new returned null"
                continue
            }
            libraryHandle = library
            self.api = api
            coreHandle = core
            loadError = nil
            return true
        }

        if loadError == nil {
            loadError = "libpocketzap_ffi.dylib was not found in any search path"
        }
        return false
    }

    private static func openLibrary(_ path: String) -> UnsafeMutableRawPointer? {
        path.withCString { dlopen($0, RTLD_NOW) }
    }

    private static func resolveAPIFromDefault() -> CoreAPI? {
        // Darwin's RTLD_DEFAULT is (void *)-2; dlsym searches every loaded
        // image, including symbols statically linked into the app executable.
        guard let defaultHandle = UnsafeMutableRawPointer(bitPattern: -2) else {
            return nil
        }
        guard let newSym = dlsym(defaultHandle, "pocketzap_core_new"),
              let freeSym = dlsym(defaultHandle, "pocketzap_core_free"),
              let stringSym = dlsym(defaultHandle, "pocketzap_string_free"),
              let invokeSym = dlsym(defaultHandle, "pocketzap_invoke"),
              let abiSym = dlsym(defaultHandle, "pocketzap_abi_version")
        else { return nil }

        return CoreAPI(
            coreNew: unsafeBitCast(newSym, to: PZCoreNewFn.self),
            coreFree: unsafeBitCast(freeSym, to: PZCoreFreeFn.self),
            stringFree: unsafeBitCast(stringSym, to: PZStringFreeFn.self),
            invoke: unsafeBitCast(invokeSym, to: PZInvokeFn.self),
            abiVersion: unsafeBitCast(abiSym, to: PZAbiVersionFn.self)
        )
    }

    private static func resolveAPI(in library: UnsafeMutableRawPointer) -> CoreAPI? {
        guard let newSym = dlsym(library, "pocketzap_core_new"),
              let freeSym = dlsym(library, "pocketzap_core_free"),
              let stringSym = dlsym(library, "pocketzap_string_free"),
              let invokeSym = dlsym(library, "pocketzap_invoke"),
              let abiSym = dlsym(library, "pocketzap_abi_version")
        else { return nil }

        return CoreAPI(
            coreNew: unsafeBitCast(newSym, to: PZCoreNewFn.self),
            coreFree: unsafeBitCast(freeSym, to: PZCoreFreeFn.self),
            stringFree: unsafeBitCast(stringSym, to: PZStringFreeFn.self),
            invoke: unsafeBitCast(invokeSym, to: PZInvokeFn.self),
            abiVersion: unsafeBitCast(abiSym, to: PZAbiVersionFn.self)
        )
    }

    private static func createCore(api: CoreAPI, databasePath: String) -> UnsafeMutableRawPointer? {
        let config: [String: Any] = ["dbPath": databasePath]
        guard let data = try? JSONSerialization.data(withJSONObject: config) else { return nil }
        let json = String(decoding: data, as: UTF8.self)
        return json.withCString { api.coreNew($0) }
    }

    private static func databasePath() -> String {
        let fileManager = FileManager.default
        let base = (try? fileManager.url(
            for: .applicationSupportDirectory,
            in: .userDomainMask,
            appropriateFor: nil,
            create: true
        )) ?? URL(fileURLWithPath: NSTemporaryDirectory(), isDirectory: true)
        let directory = base.appendingPathComponent("PocketZap", isDirectory: true)
        try? fileManager.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory.appendingPathComponent("pocketzap.sqlite").path
    }

    private static func libraryCandidates() -> [String] {
        var candidates: [String] = []

        if let override = ProcessInfo.processInfo.environment["POCKETZAP_CORE_LIB"],
           !override.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            candidates.append(override)
        }

        candidates.append("libpocketzap_ffi.dylib")
        candidates.append("@executable_path/libpocketzap_ffi.dylib")
        candidates.append("@loader_path/libpocketzap_ffi.dylib")

        let bundle = Bundle.main
        if let frameworks = bundle.privateFrameworksURL {
            candidates.append(frameworks.appendingPathComponent("libpocketzap_ffi.dylib").path)
        }
        if let resources = bundle.resourceURL {
            candidates.append(resources.appendingPathComponent("libpocketzap_ffi.dylib").path)
        }
        if let executable = bundle.executableURL?.deletingLastPathComponent() {
            candidates.append(executable.appendingPathComponent("libpocketzap_ffi.dylib").path)
        }

        let workingDirectory = URL(fileURLWithPath: FileManager.default.currentDirectoryPath, isDirectory: true)
        candidates.append(workingDirectory.appendingPathComponent("rust-core/target/debug/libpocketzap_ffi.dylib").path)
        candidates.append(workingDirectory.appendingPathComponent("rust-core/target/release/libpocketzap_ffi.dylib").path)

        // Development fallback derived from this source file's compile-time path.
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<7 { root.deleteLastPathComponent() }
        candidates.append(root.appendingPathComponent("rust-core/target/debug/libpocketzap_ffi.dylib").path)
        candidates.append(root.appendingPathComponent("rust-core/target/release/libpocketzap_ffi.dylib").path)

        var seen = Set<String>()
        return candidates.filter { seen.insert($0).inserted }
    }
}

/// Explicitly unavailable fallback used for previews and when the Rust dylib
/// cannot be loaded. It returns empty data rather than reimplementing the ledger.
public actor UnavailableCoreClient: PocketZapCoreClient {
    private let reason: String

    public init(reason: String = "The shared Rust core is not available in this build.") {
        self.reason = reason
    }

    public nonisolated var isAvailable: Bool { false }

    public func invoke(method: String, params: sending [String: Any]) async throws -> sending Any {
        throw PocketZapCoreError.unavailable(reason)
    }
}

public enum PocketZapCoreClientFactory {
    /// Probes the Rust dylib once and returns it, or the empty fallback.
    public static func make() async -> any PocketZapCoreClient {
        let client = RustCoreClient()
        if await client.isAvailable {
            return client
        }
        return UnavailableCoreClient(reason: "libpocketzap_ffi.dylib was not found.")
    }
}
