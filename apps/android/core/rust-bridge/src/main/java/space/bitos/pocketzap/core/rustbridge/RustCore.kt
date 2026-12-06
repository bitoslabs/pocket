package space.bitos.pocketzap.core.rustbridge

import android.content.Context
import com.sun.jna.Pointer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class RustCoreException(message: String) : Exception(message)

/**
 * Process-wide owner of the Rust core handle and the JSON request/response
 * envelope. All ledger state and calculations stay inside the Rust core.
 */
object RustCore {
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val bridgeRef: PocketZapCoreBridge by lazy { JnaPocketZapCoreBridge.load() }
    private val closed = AtomicBoolean(false)
    private val handleLock = ReentrantReadWriteLock()

    @Volatile
    private var handle: Pointer? = null

    @Volatile
    private var configJson: String = "{}"

    val bridge: PocketZapCoreBridge get() = bridgeRef
    val available: Boolean get() = bridgeRef.available && !closed.get()
    val loadError: String? get() = bridgeRef.loadError
    val abiVersion: Int get() = if (bridgeRef.available) bridgeRef.abiVersion() else 0

    /** Configure the SQLite database path and default relays from the app context. */
    fun initialize(context: Context) {
        val dbFile = File(context.applicationContext.filesDir, "pocketzap.db")
        configJson = buildJsonObject {
            put("dbPath", dbFile.absolutePath)
            putJsonArray("relayUrls") {
                add("wss://nostr-01.yakihonne.com")
                add("wss://relay.bitos.space")
                add("wss://relay.damus.io")
                add("wss://nos.lol")
            }
        }.toString()
        closed.set(false)
    }

    /** Override the core config (used by previews/tests). */
    fun configure(rawConfigJson: String) {
        handleLock.write {
            closeHandleLocked()
            configJson = rawConfigJson
            closed.set(false)
        }
    }

    /**
     * Invoke a contract method and decode the `data` member with [serializer].
     * Throws [RustCoreException] when the core is unavailable or returns ok=false.
     */
    fun <T> invoke(
        method: String,
        params: JsonObject,
        serializer: DeserializationStrategy<T>,
    ): T {
        val raw = invokeRaw(method, params)
        val root = json.parseToJsonElement(raw).jsonObject
        val ok = root["ok"]?.jsonPrimitive?.booleanOrNull ?: false
        if (!ok) {
            val error = root["error"]?.jsonPrimitive?.contentOrNull ?: "core call $method failed"
            throw RustCoreException(error)
        }
        val data = root["data"]
            ?: throw RustCoreException("core call $method returned no data")
        return json.decodeFromJsonElement(serializer, data)
    }

    fun invokeUnit(method: String, params: JsonObject = JsonObject(emptyMap())) {
        val raw = invokeRaw(method, params)
        val root = json.parseToJsonElement(raw).jsonObject
        val ok = root["ok"]?.jsonPrimitive?.booleanOrNull ?: false
        if (!ok) {
            val error = root["error"]?.jsonPrimitive?.contentOrNull ?: "core call $method failed"
            throw RustCoreException(error)
        }
    }

    fun invokeRaw(method: String, params: JsonObject = JsonObject(emptyMap())): String {
        if (!available) throw RustCoreException(JnaPocketZapCoreBridge.FALLBACK_ERROR)
        val request = buildJsonObject {
            put("method", method)
            if (params.isNotEmpty()) put("params", params)
        }.toString()
        // Use a read lock so concurrent FFI calls (e.g. local SQLite dashboard
        // reads alongside background Nostr network sync) never block each other.
        // PocketZapCore is internally thread-safe (RwLock + Mutex); only
        // handle creation/teardown requires the write lock.
        return handleLock.read {
            val existing = handle
            if (existing != null && !closed.get()) {
                return@read bridgeRef.invoke(existing, request)
            }
            null
        } ?: run {
            ensureHandle()
            handleLock.read {
                val coreHandle = handle
                    ?: throw RustCoreException("rust core handle could not be created (${loadError ?: "unknown"})")
                bridgeRef.invoke(coreHandle, request)
            }
        }
    }

    fun shutdown() {
        handleLock.write {
            if (closed.getAndSet(true)) return
            closeHandleLocked()
        }
    }

    private fun ensureHandle(): Pointer? = handleLock.write {
        if (closed.get()) return null
        val existing = handle
        if (existing != null) return existing
        if (!bridgeRef.available) return null
        val created = bridgeRef.coreNew(configJson)
        handle = created
        created
    }

    private fun closeHandleLocked() {
        handle?.let { bridgeRef.coreFree(it) }
        handle = null
    }
}
