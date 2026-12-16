package com.sky.skyshell.history

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId

internal data class HistoryGate(val enabled: Boolean, val generation: Long)

/**
 * One ordered IO owner per process. Player callbacks only offer immutable work.
 * The worker outlives services so a final checkpoint survives service teardown.
 */
internal class ListeningHistory(private val path: () -> File) {
    companion object {
        @Volatile private var instance: ListeningHistory? = null
        fun get(context: Context): ListeningHistory = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                ListeningHistory { File(app.noBackupFilesDir, "skyshell-listens.sqlite") }
                    .also { instance = it }
            }
        }
    }

    private val mode = MutableStateFlow(HistoryGate(false,0))
    // Bound and cleared by the service on the main looper, never by controllers.
    internal var observer: PrimaryListeningObserver? = null
    val gate = mode.asStateFlow()
    // Owned by the same ordered worker as the database. Never cache the occurrence log.
    private data class Query(val range: HistoryRange, val zone: ZoneId, val focus: Focus?)
    private val cache = LinkedHashMap<Query, ListeningStats>(4, .75f, true)
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()
    private val resets = MutableStateFlow(0L)
    val reset = resets.asStateFlow()

    private fun invalidate(immediate: Boolean = false) {
        cache.clear()
        if (immediate) resets.value++
        changes.value++
    }

    private val queue = Channel<suspend () -> Unit>(256)
    private var store: HistoryStore? = null
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            runCatching { database() }.onFailure { Log.w("History", "Storage unavailable", it) }
            for (task in queue) task()
        } finally {
            store?.close()
        }
    }

    private fun database(): HistoryStore {
        store?.let { return it }
        val opened = HistoryStore(path())
        try {
            mode.value = HistoryGate(opened.enabled(), mode.value.generation + 1)
            store = opened
            return opened
        } catch (e: Exception) {
            opened.close()
            throw e
        }
    }

    internal fun submit(owner: HistoryGate, delta: ListenDelta) {
        if (!owner.enabled || owner != gate.value) return
        val result = queue.trySend {
            if (owner == mode.value) {
                for (attempt in 0..2) {
                    try {
                        database().append(delta)
                        invalidate()
                        break
                    } catch (failure: Exception) {
                        if (attempt < 2) delay(100L shl attempt)
                        else Log.w("History", "Dropped history checkpoint", failure)
                    }
                }
            }
        }
        if (!result.isSuccess) Log.w("History", "Storage queue full, checkpoint dropped")
    }

    private suspend fun <T> request(readOnly: Boolean = false, action: HistoryStore.() -> T): T {
        val done = CompletableDeferred<T>()
        val caller = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        queue.send {
            if (readOnly && caller?.isActive == false) return@send
            try {
                done.complete(database().action())
            } catch (failure: Exception) {
                done.completeExceptionally(failure)
            }
        }
        return done.await()
    }

    suspend fun enabled(): Boolean = request { enabled() }

    suspend fun setEnabled(value: Boolean) {
        if (!value) withContext(Dispatchers.Main.immediate) { observer?.flush() }
        request {
            if (value != mode.value.enabled) {
                enable(value)
                invalidate()
                mode.value = HistoryGate(value, mode.value.generation + 1)
            }
        }
    }

    suspend fun clearHistory() = request {
        clear()
        invalidate(immediate = true)
        mode.value = mode.value.copy(generation = mode.value.generation + 1)
    }

    suspend fun statistics(range: HistoryRange, zone: ZoneId = ZoneId.systemDefault(), focus: Focus? = null) =
        request(readOnly = true) {
            val key = Query(range, zone, focus)
            cache.getOrPut(key) {
                if (cache.size >= 3) cache.remove(cache.keys.first())
                stats(range, zone, focus)
            }
        }

    suspend fun page(range: HistoryRange = HistoryRange.ALL, search: String = "",
                     before: HistoryPageKey? = null, limit: Int = 100) =
        request(readOnly = true) { history(range, search, before, limit) }

    // Streams are owned by the caller. Validation never commits imported data.
    suspend fun exportTo(output: OutputStream) {
        withContext(Dispatchers.Main.immediate) { observer?.flush() }
        request { export(output) }
    }
    suspend fun validate(input: InputStream) = request { restore(input, true) }
    suspend fun merge(input: InputStream) = request { restore(input, false).also { invalidate(immediate = true) } }

    internal suspend fun close() {
        queue.close()
        worker.join()
    }
}
