package com.sky.skyshell.playback

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer

private const val SOURCE_RETRY_DELAY_MS = 300L
private const val CONTINUATION_WAIT_MS = 5_000L

/** Main-looper recovery for the primary player only. Never issues a play command. */
@UnstableApi
internal class PrimaryRecovery(
    private val handler: Handler,
    private val player: () -> ExoPlayer?,
    private val awaitContinuation: (Player) -> Boolean
) {
    private val policy = PrimaryRecoveryPolicy()
    private var automatic = false
    private var automaticSeek = false
    private var playingUid: Any? = null
    private var playingFrom = 0L
    private var pending: Attempt? = null

    private fun Player.uid(index: Int = currentMediaItemIndex): Any? {
        val timeline = currentTimeline
        if (index !in 0 until timeline.windowCount) return null
        return timeline.getWindow(index, Timeline.Window()).uid
    }

    fun cancel() {
        pending?.let(handler::removeCallbacks)
        pending = null
    }

    // A failed, idle player can still have playWhenReady set. Retire only this
    // error's intent, never an established player undergoing temporary focus loss.
    fun revoke() {
        val attempt = pending ?: return
        cancel()
        val owner = player() ?: return
        if (attempt.owner === owner && owner.playerError === attempt.error &&
            owner.uid() == attempt.uid && owner.playbackState == Player.STATE_IDLE && owner.playWhenReady
        ) owner.pause()
    }

    fun onTransition(owner: Player, reason: Int) {
        cancel()
        automatic = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || automaticSeek
        if (!automatic) policy.reset()
        playingUid = null
        if (owner.isPlaying) onPlaying(owner, true)
    }

    fun onDiscontinuity(old: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            recordProgress(old.windowUid, old.positionMs, completed = true)
        } else if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            cancel()
        }
        // In particular, do not count the distance jumped by a seek as playback.
        playingUid = null
        player()?.takeIf { it.isPlaying }?.let { onPlaying(it, true) }
    }

    private fun recordProgress(uid: Any?, position: Long, completed: Boolean) {
        if (uid == null || playingUid != uid) return
        val progress = position - playingFrom
        policy.played(uid, progress, completed)
        if (progress >= 1_000) automatic = true
    }

    fun onPlaying(owner: Player, playing: Boolean) {
        if (playing) {
            playingUid = owner.uid()
            playingFrom = owner.currentPosition
        } else {
            recordProgress(owner.uid(), owner.currentPosition, completed = false)
            playingUid = null
        }
    }

    // A queue-continuation append after STATE_ENDED and an error skip are both service advances.
    // Other seeks (including a direct selection of another copy) are explicit.
    fun seekAutomatically(owner: Player, next: Int) {
        automaticSeek = true
        try {
            owner.seekToDefaultPosition(next)
        } finally {
            automaticSeek = false
        }
    }

    fun onError(error: PlaybackException) {
        val owner = player() ?: return
        if (owner.playerError !== error) return
        cancel()
        val uid = owner.uid() ?: return
        val period = (error as? ExoPlaybackException)?.mediaPeriodId?.periodUid
        // A renderer may be reading ahead. Never attribute its failure to another window.
        val current = period == null || owner.currentTimeline.getIndexOfPeriod(period) == owner.currentPeriodIndex
        recordProgress(uid, owner.currentPosition, completed = false)
        playingUid = null
        val action = policy.decide(
            uid, classifyPrimaryFailure(error.errorCode, error.cause),
            authorized = current && owner.authorized(),
            automatic = automatic,
            repeatOne = owner.repeatMode == Player.REPEAT_MODE_ONE
        )
        if (action == RecoveryAction.STOP) {
            if (owner.playWhenReady) owner.pause()
            return
        }
        val attempt = Attempt(owner, uid, error, action)
        pending = attempt
        handler.postDelayed(attempt, if (action == RecoveryAction.RETRY) SOURCE_RETRY_DELAY_MS else 0L)
    }

    private fun Player.authorized() = playWhenReady &&
        playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

    fun continuationFinished() {
        pending?.takeIf { it.waiting }?.let { handler.post(it) }
    }

    // Object identity is the recovery generation. Explicit queue changes invalidate
    // it. A queue-continuation edit can move the failed window, so resolve its successor afresh.
    private inner class Attempt(
        val owner: ExoPlayer,
        val uid: Any,
        val error: PlaybackException,
        val action: RecoveryAction
    ) : Runnable {
        val item = owner.currentMediaItem
        val repeat = owner.repeatMode
        val shuffle = owner.shuffleModeEnabled
        var waiting = false

        override fun run() {
            if (pending !== this) return
            if (owner !== player() || owner.uid() != uid || owner.currentMediaItem != item ||
                owner.playerError !== error || owner.playbackState != Player.STATE_IDLE ||
                !owner.authorized() || owner.repeatMode != repeat || owner.shuffleModeEnabled != shuffle
            ) {
                cancel()
                return
            }
            if (action == RecoveryAction.ADVANCE) {
                val next = owner.nextMediaItemIndex
                if (next == C.INDEX_UNSET && !waiting && awaitContinuation(owner)) {
                    waiting = true
                    // A blocked scan must not keep playback authorized indefinitely.
                    // A completed scan wakes us earlier and cancel() removes the deadline.
                    handler.postDelayed(this, CONTINUATION_WAIT_MS)
                    return
                }
                val target = owner.uid(next)
                if (target == null || target == uid || !policy.canAdvanceTo(target)) {
                    cancel()
                    owner.pause()
                    return
                }
                cancel()
                seekAutomatically(owner, next)
                if (player() !== owner || owner.uid() != target) return
            } else {
                cancel()
            }
            if (owner.authorized() && owner.playbackState == Player.STATE_IDLE) owner.prepare()
        }
    }
}
