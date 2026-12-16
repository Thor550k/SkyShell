package com.sky.skyshell.history

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

internal data class Recording(
    val mediaId: String, val source: String, val title: String, val artist: String,
    val album: String, val albumArtist: String, val durationMs: Long,
    val size: Long = 0, val addedSeconds: Long = 0
) {
    // Computed only on the storage worker. A title edit should not split a tagged MediaStore row.
    val key: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
        val parts = listOf(source, mediaId, size.toString(), addedSeconds.toString(), durationMs.toString()) +
            if (size > 0 && addedSeconds > 0) emptyList() else listOf(title, artist, album)
        for (field in parts) {
            val bytes = field.toByteArray()
            digest.update(ByteBuffer.allocate(4).putInt(bytes.size).array())
            digest.update(bytes)
        }
        digest.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }
}

internal enum class Outcome { OPEN, COMPLETED, SKIPPED, INTERRUPTED }

internal object PlayPolicy {
    const val NORMAL_MS = 30_000L
    fun qualifies(listened: Long, duration: Long, outcome: Outcome): Boolean =
        listened >= NORMAL_MS || (outcome == Outcome.COMPLETED &&
            duration in 1 until NORMAL_MS && listened * 5 >= duration * 4)
}

internal data class Stamp(val elapsed: Long, val utc: Long)

// One incremental, idempotently sequenced write. No player or library objects escape to IO.
internal data class ListenDelta(
    val id: String, val sequence: Long, val track: Recording,
    val start: Long, val ms: Long, val outcome: Outcome
)

internal class ListeningMeter(private val write: (ListenDelta) -> Unit) {
    private class Session(val track: Recording) {
        val id = UUID.randomUUID().toString()
        var sequence = 0L
        var activeSince: Stamp? = null
    }

    private var current: Session? = null
    val running get() = current?.activeSince != null
    val hasSession get() = current != null

    fun resume(now: Stamp, track: () -> Recording) {
        if (running) return
        val session = current ?: Session(track()).also { current = it }
        session.activeSince = now
    }

    fun pause(now: Stamp) = commit(now, Outcome.OPEN, false)

    fun checkpoint(now: Stamp) = commit(now, Outcome.OPEN, true)

    fun finish(now: Stamp, outcome: Outcome) {
        require(outcome != Outcome.OPEN)
        commit(now, outcome, false)
    }

    fun discard() { current = null }

    private fun commit(now: Stamp, outcome: Outcome, keepRunning: Boolean) {
        val session = current ?: return
        val start = session.activeSince
        val ms = if (start == null) 0 else (now.elapsed - start.elapsed).coerceAtLeast(0)
        if (outcome != Outcome.OPEN) current = null
        // Re-anchor after a wall-clock jump. Minor clock jitter must not create gaps or overlaps.
        session.activeSince = if (keepRunning && start != null) {
            val expected = start.utc + ms
            if (kotlin.math.abs(expected - now.utc) <= 100) now.copy(utc = expected) else now
        } else null
        if (ms == 0L && (session.sequence == 0L || outcome == Outcome.OPEN)) return
        write(ListenDelta(session.id, ++session.sequence, session.track, start?.utc ?: now.utc, ms, outcome))
    }
}
