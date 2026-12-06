package space.bitos.pocketzap.core.rustbridge

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer

internal interface PocketZapFfiLibrary : Library {
    fun pocketzap_core_new(configJson: String): Pointer?
    fun pocketzap_invoke(handle: Pointer?, requestJson: String): Pointer?
    fun pocketzap_string_free(pointer: Pointer?)
    fun pocketzap_core_free(handle: Pointer?)
    fun pocketzap_abi_version(): Int
}

/**
 * JNA-backed [PocketZapCoreBridge]. Loading is best-effort: when the
 * `libpocketzap_ffi.so` is not packaged the bridge marks itself unavailable and
 * returns an empty, clearly marked error envelope instead of crashing.
 */
class JnaPocketZapCoreBridge private constructor(
    private val library: PocketZapFfiLibrary?,
    override val loadError: String?,
) : PocketZapCoreBridge {

    override val available: Boolean get() = library != null

    override fun coreNew(configJson: String): Pointer? =
        library?.pocketzap_core_new(configJson)

    override fun invoke(handle: Pointer, requestJson: String): String {
        val lib = library ?: return unavailableEnvelope()
        return try {
            val result = lib.pocketzap_invoke(handle, requestJson) ?: return unavailableEnvelope()
            try {
                result.getString(0, "UTF-8")
            } finally {
                lib.pocketzap_string_free(result)
            }
        } catch (t: Throwable) {
            """{"ok":false,"error":"rust core invoke failed: ${escape(t.message)}"}"""
        }
    }

    override fun stringFree(pointer: Pointer) {
        library?.pocketzap_string_free(pointer)
    }

    override fun coreFree(handle: Pointer) {
        library?.pocketzap_core_free(handle)
    }

    override fun abiVersion(): Int = library?.pocketzap_abi_version() ?: 0

    private fun unavailableEnvelope(): String = """{"ok":false,"error":"$FALLBACK_ERROR"}"""

    companion object {
        const val LIBRARY_NAME = "pocketzap_ffi"
        const val FALLBACK_ERROR =
            "rust core unavailable: package libpocketzap_ffi.so in apps/android/core/rust-bridge/src/main/jniLibs/<abi>/"

        fun load(): JnaPocketZapCoreBridge {
            return try {
                val library = Native.load(LIBRARY_NAME, PocketZapFfiLibrary::class.java)
                JnaPocketZapCoreBridge(library, null)
            } catch (t: Throwable) {
                JnaPocketZapCoreBridge(null, t.message ?: t::class.java.simpleName)
            }
        }

        private fun escape(raw: String?): String =
            (raw ?: "unknown").replace("\\", "\\\\").replace("\"", "\\\"")
    }
}
