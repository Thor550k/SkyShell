package com.sky.skyshell.history

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.sky.skyshell.library.EXTRA_ADDED
import com.sky.skyshell.library.EXTRA_ALBUM_ARTIST
import com.sky.skyshell.library.EXTRA_SIZE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Observes only the primary application looper. Owns no transport commands. */
internal class PrimaryListeningObserver(
    private val player: Player,
    private val history: ListeningHistory,
    private val inGap: () -> Boolean,
    private val clock: () -> Stamp = { Stamp(SystemClock.elapsedRealtime(), System.currentTimeMillis()) },
    private val intervalMs: Long = 20_000L
) : Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(player.applicationLooper)
    private var gate = history.gate.value
    private val meter = ListeningMeter { history.submit(gate, it) }
    private var failed = false
    private var soughtEnd = false
    private var closed = false
    private val checkpoint = object : Runnable {
        override fun run() = observe {
            meter.checkpoint(clock())
            if (meter.running) handler.postDelayed(this, intervalMs)
        }
    }

    init {
        player.addListener(this)
        history.observer = this
        scope.launch {
            history.gate.collect { observe { sync() } }
        }
    }

    private inline fun observe(block: () -> Unit) {
        if (closed) return
        try {
            val latest = history.gate.value
            if (gate != latest) {
                handler.removeCallbacks(checkpoint)
                meter.discard()
                gate = latest
                failed = false
                soughtEnd = false
            }
            if (gate.enabled) block()
        } catch (failure: Exception) {
            handler.removeCallbacks(checkpoint)
            meter.discard()
            Log.w("History", "Unable to sample primary player", failure)
        }
    }

    private fun sync() {
        if (player.playbackState == Player.STATE_ENDED) {
            finish(if (soughtEnd || failed) Outcome.INTERRUPTED else Outcome.COMPLETED)
        } else if (player.playbackState == Player.STATE_IDLE && player.playerError == null && !failed) {
            finish(Outcome.INTERRUPTED)
        } else if (player.isPlaying && player.playerError == null && !inGap()) {
            failed = false
            if (meter.running) return
            val item = player.currentMediaItem ?: return
            meter.resume(clock()) { item.snapshot(player.duration) }
            handler.postDelayed(checkpoint, intervalMs)
        } else pause()
    }

    private fun pause() {
        if (meter.running) {
            handler.removeCallbacks(checkpoint)
            meter.pause(clock())
        }
    }

    private fun finish(reason: Outcome) {
        handler.removeCallbacks(checkpoint)
        if (meter.hasSession) meter.finish(clock(), reason)
    }

    override fun onPlayerError(error: PlaybackException) = observe {
        failed = true
        pause() // Recovery of this window resumes the same occurrence.
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int
    ) = observe {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            val duration = player.duration
            // Media3 can clamp a request for the exact end to the last millisecond
            // and then emit a seek adjustment. That adjustment is not a second user seek.
            soughtEnd = duration > 0 && newPosition.positionMs >= duration - 1
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = observe {
        val outcome = when {
            failed || soughtEnd -> Outcome.INTERRUPTED
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> Outcome.COMPLETED
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> Outcome.SKIPPED
            else -> Outcome.INTERRUPTED
        }
        finish(outcome)
        failed = false
        soughtEnd = false
        // Wait for onEvents to see the final state after gap insertion and fade alignment.
    }

    // The batched onEvents can arrive a looper turn later. Capture pause/stop boundaries
    // immediately, including a pause followed by another play command in that turn.
    override fun onIsPlayingChanged(isPlaying: Boolean) = observe {
        if (!isPlaying) pause() else sync()
    }

    override fun onPlaybackStateChanged(playbackState: Int) = observe {
        if (playbackState == Player.STATE_ENDED) sync()
    }

    override fun onEvents(player: Player, events: Player.Events) = observe { sync() }

    fun flush() = observe { meter.checkpoint(clock()) }

    fun close() {
        observe { finish(Outcome.INTERRUPTED) }
        if (history.observer === this) history.observer = null
        closed = true
        scope.cancel()
        handler.removeCallbacks(checkpoint)
        player.removeListener(this)
    }

}

internal const val EXTRA_RECORDING = "com.sky.skyshell.extra.RECORDING"

// Media3 can strip localConfiguration when sending library rows to a browser.
internal fun MediaItem.withRecordingKey(): MediaItem {
    val extras = android.os.Bundle(mediaMetadata.extras ?: android.os.Bundle.EMPTY)
    extras.putString(EXTRA_RECORDING, snapshot(0).key)
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

internal fun MediaItem.snapshot(playerDuration: Long): Recording {
    val info = mediaMetadata
    val extras = info.extras
    val uri = localConfiguration?.uri?.toString().orEmpty()
    val albumArtist = extras?.getString(EXTRA_ALBUM_ARTIST)
        ?: info.albumArtist?.takeIf { it != info.artist }?.toString()
    return Recording(
        mediaId, uri, info.title?.toString().orEmpty(), info.artist?.toString().orEmpty(),
        info.albumTitle?.toString().orEmpty(), albumArtist.orEmpty(),
        info.durationMs?.takeIf { it > 0 } ?: playerDuration.coerceAtLeast(0),
        extras?.getLong(EXTRA_SIZE) ?: 0L, extras?.getLong(EXTRA_ADDED) ?: 0L
    )
}
