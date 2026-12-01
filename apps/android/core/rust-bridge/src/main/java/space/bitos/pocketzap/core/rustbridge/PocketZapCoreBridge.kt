package space.bitos.pocketzap.core.rustbridge

import com.sun.jna.Pointer

/**
 * Typed Kotlin contract mirroring `rust-core/crates/pocketzap-ffi`.
 *
 * Native `.so` libraries built via `scripts/build-rust-android.sh` land in
 * `src/main/jniLibs/`. The JNA bridge is loaded defensively because the native
 * library is optional at build time.
 */
interface PocketZapCoreBridge {
    val available: Boolean
    val loadError: String?

    fun coreNew(configJson: String): Pointer?
    fun invoke(handle: Pointer, requestJson: String): String
    fun stringFree(pointer: Pointer)
    fun coreFree(handle: Pointer)
    fun abiVersion(): Int
}
