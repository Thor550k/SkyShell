package com.sky.skyshell.playback

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline

/**
 * Main-looper owner of a single preload or overlap. The primary alone advances the queue.
 * An attempt owns its secondary listener, gain lookup and temporary volume changes.
 */
internal class CrossfadeController(
    private val applyGain: (MediaItem) -> Unit,
    private val resetGain: () -> Unit
) {
    private data class Occurrence(val uid: Any, val item: MediaItem)
    private data class Pairing(val source: Occurrence, val target: Occurrence)

    private var current: Attempt? = null
    private var declined: Pairing? = null
    val active: Boolean get() = current?.progress != null
    val owner: Any? get() = current

    private fun Player.occurrence(index: Int): Occurrence? {
        val timeline = currentTimeline
        if (index !in 0 until timeline.windowCount) return null
        val window = timeline.getWindow(index, Timeline.Window())
        return Occurrence(window.uid, window.mediaItem)
    }

    private fun Player.pairing(): Pairing? {
        if (repeatMode == Player.REPEAT_MODE_ONE || mediaItemCount < 2) return null
        val source = occurrence(currentMediaItemIndex) ?: return null
        val target = occurrence(nextMediaItemIndex) ?: return null
        if (source.uid == target.uid) return null
        return Pairing(source, target)
    }

    private fun Player.permitsAudio() = playWhenReady && isPlaying &&
        playbackState == Player.STATE_READY && playerError == null &&
        playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

    fun tick(
        primary: Player,
        secondary: Player?,
        configured: Long,
        lead: Long,
        now: Long = SystemClock.elapsedRealtime()
    ) {
        if (secondary == null || !primary.permitsAudio()) {
            cancel()
            return
        }
        val duration = primary.duration
        if (!CrossfadeTiming.supportsOverlap(duration)) {
            cancel()
            return
        }
        val remaining = duration - primary.currentPosition
        val attempt = current
        if (attempt != null) {
            if (primary !== attempt.primary || secondary !== attempt.secondary ||
                primary.pairing() != attempt.pair || !attempt.hasTarget()
            ) {
                cancel()
                return
            }
            attempt.update(now, configured, remaining)
            return
        }
        if (remaining !in CrossfadeTiming.MIN_OVERLAP..(configured + lead)) return
        val pair = primary.pairing() ?: return
        if (declined == pair || pair.target.item.localConfiguration == null) return
        val next = Attempt(primary, secondary, pair, now)
        current = next
        next.prepare()
    }

    fun validateQueue() {
        val attempt = current ?: return
        if (attempt.primary.pairing() != attempt.pair) cancel()
    }

    fun volumeChanged(explicitCommand: Boolean = false) {
        val attempt = current ?: return
        if (active && (explicitCommand || attempt.primary.volume != attempt.writtenVolume)) {
            attempt.finish(restoreVolume = false)
        }
    }

    fun cancel() {
        current?.finish()
    }

    fun onTransition(primary: Player, reason: Int) {
        val attempt = current
        if (attempt != null) {
            // Only a real automatic advance authorizes alignment. Never seek by a
            // captured index, or issue play() to the primary during recovery.
            val position = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                primary === attempt.primary && primary.permitsAudio() &&
                primary.occurrence(primary.currentMediaItemIndex) == attempt.pair.target
            ) attempt.handoffPosition() else null
            attempt.finish(alignTo = position)
        }
        declined = null
    }

    private inner class Attempt(
        val primary: Player,
        val secondary: Player,
        val pair: Pairing,
        val preparedAt: Long
    ) : Player.Listener {
        var progress: CrossfadeTiming.Progress? = null
        private var secondaryWindow: Occurrence? = null
        private var originalVolume = 0f
        var writtenVolume = 0f

        fun prepare() {
            try {
                secondary.volume = 0f
                secondary.pause()
                secondary.setMediaItem(pair.target.item)
                secondaryWindow = secondary.occurrence(secondary.currentMediaItemIndex)
                secondary.addListener(this)
                secondary.prepare()
                if (current === this) applyGain(pair.target.item)
            } catch (error: RuntimeException) {
                Log.w("SkyShellPlayback", "Crossfade preparation failed", error)
                finish()
            }
        }

        fun hasTarget() = secondaryWindow != null &&
            secondaryWindow == secondary.occurrence(secondary.currentMediaItemIndex) &&
            secondary.currentMediaItem == pair.target.item

        fun update(now: Long, configured: Long, remaining: Long) {
            if (secondary.playerError != null || secondary.playbackState == Player.STATE_ENDED ||
                secondary.playbackState == Player.STATE_IDLE
            ) {
                finish()
                return
            }
            val fade = progress
            if (fade == null) {
                if ((secondary.playbackState != Player.STATE_READY &&
                        now - preparedAt >= CrossfadeTiming.PREPARE_TIMEOUT) ||
                    now - preparedAt >= configured + CrossfadeTiming.PREPARE_TIMEOUT ||
                    remaining < CrossfadeTiming.MIN_OVERLAP
                ) {
                    finish()
                    return
                }
                if (secondary.playbackState != Player.STATE_READY) return
                val limit = CrossfadeTiming.limit(configured, primary.duration, secondary.duration)
                if (limit == 0L || secondary.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    finish()
                    return
                }
                if (remaining > limit) return
                originalVolume = primary.volume
                writtenVolume = originalVolume
                progress = CrossfadeTiming.Progress(now, remaining)
                try {
                    secondary.play()
                } catch (error: RuntimeException) {
                    Log.w("SkyShellPlayback", "Secondary playback failed", error)
                    finish()
                }
                return
            }
            val position = secondary.currentPosition
            if (!secondary.permitsAudio() || fade.expired(now, position) ||
                position >= secondary.duration || primary.volume != writtenVolume
            ) {
                finish()
                return
            }
            val fraction = (position.toFloat() / fade.duration).coerceIn(0f, 1f)
            secondary.volume = originalVolume * fraction
            if (current !== this) return
            writtenVolume = originalVolume * (1f - fraction)
            primary.volume = writtenVolume
        }

        fun handoffPosition(): Long? {
            val fade = progress ?: return null
            val position = secondary.currentPosition
            return position.takeIf {
                secondary.permitsAudio() && hasTarget() && it > 0 && it < secondary.duration &&
                    !fade.expired(SystemClock.elapsedRealtime(), it)
            }
        }

        override fun onPlayerError(error: PlaybackException) = finish()

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE ||
                (progress != null && playbackState != Player.STATE_READY)
            ) finish()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && progress != null) finish()
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) finish()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (current === this && !hasTarget()) finish()
        }

        fun finish(restoreVolume: Boolean = true, alignTo: Long? = null) {
            if (current !== this) return
            current = null
            // A failed/stopped overlap falls back to the primary for this pair.
            // Another occurrence, even of the same recording, remains eligible.
            declined = pair
            try {
                secondary.removeListener(this)
                secondary.volume = 0f
                secondary.pause()
                secondary.stop()
                secondary.clearMediaItems()
                resetGain()
                // Align before restoring gain so the target's opening is not
                // briefly replayed at full volume.
                if (alignTo != null && current == null && primary.permitsAudio() &&
                    primary.occurrence(primary.currentMediaItemIndex) == pair.target
                ) primary.seekTo(alignTo)
            } finally {
                if (current == null && progress != null && restoreVolume && primary.volume == writtenVolume) {
                    primary.volume = originalVolume
                }
            }
        }
    }
}
