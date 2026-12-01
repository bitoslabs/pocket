package space.bitos.pocketzap.core.rustbridge

/**
 * Typed Kotlin contract mirroring `rust-core/crates/pocketzap-ffi`.
 * Native `.so` libraries built via `scripts/build-rust-android.sh` land in `src/main/jniLibs/`.
 */
interface PocketZapCoreBridge {
    fun dashboardSnapshotJson(periodStartMs: Long, periodEndMs: Long): String
}
