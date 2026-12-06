package space.bitos.pocketzap.core.rustbridge

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

data class AutoSyncEvent(
    val published: Int = 0,
    val merged: Int = 0,
)

/**
 * Coordinates debounced background relay sync after local mutations and
 * post-authentication sync (flush claimed guest records + pull remote state).
 *
 * Network failures are intentionally swallowed because the Rust outbox already
 * persists pending mutations with exponential backoff for later retries.
 */
object AutoSyncCoordinator {
    private const val FLUSH_DEBOUNCE_MS = 800L
    private const val FOREGROUND_SYNC_MIN_INTERVAL_MS = 120_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var flushJob: Job? = null
    private var authSyncJob: Job? = null
    private var lastForegroundSyncAtMs: Long = 0L

    private val _events = MutableSharedFlow<AutoSyncEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<AutoSyncEvent> = _events.asSharedFlow()

    /** Debounce and push pending outbox entries to configured Nostr relays. */
    fun scheduleFlush(core: RustCore = RustCore, debounceMs: Long = FLUSH_DEBOUNCE_MS) {
        if (!core.available) return
        synchronized(lock) {
            flushJob?.cancel()
            flushJob = scope.launch {
                if (debounceMs > 0L) delay(debounceMs)
                val report = runCatching {
                    core.invoke("sync.flush", JsonObject(emptyMap()), FlushReport.serializer())
                }.getOrNull() ?: return@launch
                _events.tryEmit(AutoSyncEvent(published = report.published))
            }
        }
    }

    /** Push any claimed guest records and pull remote NIP-78 state after login. */
    fun triggerAuthSync(core: RustCore = RustCore) {
        if (!core.available) return
        synchronized(lock) {
            authSyncJob?.cancel()
            authSyncJob = scope.launch {
                val flushReport = runCatching {
                    core.invoke("sync.flush", JsonObject(emptyMap()), FlushReport.serializer())
                }.getOrNull()
                val pullReport = runCatching {
                    core.invoke("sync.pull", JsonObject(emptyMap()), PullReport.serializer())
                }.getOrNull()
                val zapsReport = runCatching {
                    core.invoke("sync.pullZaps", JsonObject(emptyMap()), PullReport.serializer())
                }.getOrNull()
                val published = flushReport?.published ?: 0
                val merged = (pullReport?.merged ?: 0) + (zapsReport?.merged ?: 0)
                if (flushReport != null || pullReport != null || zapsReport != null) {
                    _events.tryEmit(AutoSyncEvent(published = published, merged = merged))
                }
            }
        }
    }

    /** Throttled background pull when the app returns to the foreground. */
    fun triggerForegroundSyncIfDue(core: RustCore = RustCore) {
        if (!core.available) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (now - lastForegroundSyncAtMs < FOREGROUND_SYNC_MIN_INTERVAL_MS) return
            if (authSyncJob?.isActive == true) return
            lastForegroundSyncAtMs = now
        }
        triggerAuthSync(core)
    }

    /** Cancel any queued background sync jobs (e.g. on logout or data erase). */
    fun cancelPending() {
        synchronized(lock) {
            flushJob?.cancel()
            flushJob = null
            authSyncJob?.cancel()
            authSyncJob = null
        }
    }
}
