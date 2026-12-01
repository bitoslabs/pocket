import Foundation

#if canImport(PocketZapCoreFFI)
import PocketZapCoreFFI

/// The Swift bridge resolves the Rust core through `dlsym(RTLD_DEFAULT, ...)`.
/// Referencing the exported ABI here forces the linker to pull the object files
/// out of the static `PocketZapCoreFFI.xcframework` so those symbols exist in
/// the final executable. When the framework is not present this file compiles
/// to nothing and the app uses the graceful "core not bundled" fallback.
enum RustCoreLinkAnchor {
    static let abiVersion: UInt32 = pocketzap_abi_version()
}
#endif
