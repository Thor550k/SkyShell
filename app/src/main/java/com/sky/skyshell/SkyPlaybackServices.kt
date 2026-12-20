package com.sky.skyshell.playback

import com.sky.skyshell.history.withRecordingKey
import com.sky.skyshell.history.EXTRA_RECORDING
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import com.sky.skyshell.MainActivity
import com.sky.skyshell.history.ListeningHistory
import com.sky.skyshell.history.PrimaryListeningObserver
import com.sky.skyshell.library.SkyLibraryLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

private const val PLAYBACK_LOG_TAG = "SkyShellPlayback"

private const val ROOT_MEDIA_ID =
    "skyshell_root"

internal const val SONGS_MEDIA_ID =
    "skyshell_songs"

private const val PLAYBACK_PREFERENCES =
    "skyshell_playback_preferences"

private const val SHUFFLE_ENABLED_KEY = "shuffle_enabled"
private const val REPEAT_MODE_KEY = "repeat_mode"

private const val QUEUE_CONTINUATION_ENABLED_KEY =
    "queue_continuation_enabled"

private const val GAPLESS_PLAYBACK_ENABLED_KEY =
    "gapless_playback_enabled"

private const val CROSSFADE_ENABLED_KEY =
    "crossfade_enabled"

private const val CROSSFADE_DURATION_MS_KEY =
    "crossfade_duration_ms"

private const val REPLAY_GAIN_MODE_KEY =
    "replay_gain_mode"

private const val PREVENT_REPLAY_GAIN_CLIPPING_KEY =
    "prevent_replay_gain_clipping"

private const val DEFAULT_CROSSFADE_DURATION_MS =
    5_000L

private const val MIN_CROSSFADE_DURATION_MS =
    1_000L

private const val MAX_CROSSFADE_DURATION_MS =
    12_000L

private const val CROSSFADE_PRELOAD_LEAD_MS =
    2_000L

private const val CROSSFADE_TICK_MS =
    40L

private const val GAPLESS_DISABLED_PAUSE_MS =
    180L

internal val clearUpNextCommand =
    SessionCommand("com.sky.skyshell.CLEAR_UP_NEXT", Bundle.EMPTY)

internal val refreshLibraryCommand = SessionCommand("com.sky.skyshell.REFRESH_LIBRARY", Bundle.EMPTY)
internal val playLibraryCommand = SessionCommand("com.sky.skyshell.PLAY_LIBRARY_ITEM", Bundle.EMPTY)
internal val playCollectionCommand = SessionCommand("com.sky.skyshell.PLAY_COLLECTION", Bundle.EMPTY)
internal val playQueueCommand = SessionCommand("com.sky.skyshell.PLAY_QUEUE_ITEM", Bundle.EMPTY)

internal class LibrarySnapshot(val items: List<MediaItem>) {
    val byId: Map<String, MediaItem> = buildMap {
        for (item in items) putIfAbsent(item.mediaId, item)
    }
}

@UnstableApi
class SkyPlaybackService : MediaLibraryService() {
    private var listening: PrimaryListeningObserver? = null

    private var player:
            ExoPlayer? = null

    private var crossfadePlayer:
            ExoPlayer? = null

    private var mediaLibrarySession:
            MediaLibrarySession? = null

    private val serviceScope =
        CoroutineScope(
            SupervisorJob() +
                    Dispatchers.IO
        )

    private var scanLibrary: suspend () -> List<MediaItem> = {
        SkyLibraryLoader(this).scanMediaItems()
    }

    private lateinit var replayGainRepository:
            ReplayGainRepository

    private lateinit var primaryGainProcessor:
            ReplayGainAudioProcessor

    private lateinit var crossfadeGainProcessor:
            ReplayGainAudioProcessor

    // Published and read on the session looper. Only discovery/indexing runs on IO.
    private var cachedLibrary: LibrarySnapshot? = null
    private var libraryLoadFuture: SettableFuture<LibrarySnapshot>? = null
    private var rescanRequested = false
    private var libraryGeneration = 0L
    private var libraryClosed = false
    private var pendingContinuation: Long? = null
    private var playRequest = 0L

    private lateinit var playbackPreferences:
            SharedPreferences

    private var cachedQueueContinuationEnabled =
        false

    private var cachedGaplessPlaybackEnabled =
        true

    private var cachedCrossfadeEnabled =
        false

    private var cachedCrossfadeDurationMs =
        DEFAULT_CROSSFADE_DURATION_MS

    private var cachedReplayGainMode =
        ReplayGainMode.OFF

    private var cachedPreventReplayGainClipping =
        true

    private val mainHandler =
        Handler(
            Looper.getMainLooper()
        )

    private val continuation = QueueContinuation()
    private var editingQueue = false
    private val recovery = PrimaryRecovery(mainHandler, { player }) { owner ->
        // Join the existing queue-continuation tail request, including a refresh already in flight.
        maybeAppendContinuationItems(owner)
        atContinuationBoundary(owner) && pendingContinuation?.let(continuation::isCurrent) == true
    }

    private val crossfade = CrossfadeController(
        applyGain = ::applyReplayGainToCrossfade,
        resetGain = { crossfadeGainProcessor.resetGain() }
    )

    // Confined to the primary player's main looper. The pending runnable is also
    // the ownership token, so an obsolete timer cannot finish another gap.
    private var pendingGap: IntentionalGap? = null

    private inner class IntentionalGap(
        val owner: ExoPlayer,
        val windowUid: Any,
        val mediaId: String
    ) : Runnable {
        val originalVolume = owner.volume
        var ownsMute = true
        var expectingPause = true

        fun stillCurrent(): Boolean =
            owner === player && owner.currentMediaItem?.mediaId == mediaId &&
                currentWindowUid(owner) == windowUid

        override fun run() = finishIntentionalGap(this, allowResume = true)
    }

    private val transitionTicker =
        object : Runnable {
            override fun run() {
                if (!cachedCrossfadeEnabled || player == null) return

                tickPlaybackTransitions()

                if (cachedCrossfadeEnabled && player != null) {
                    mainHandler.postDelayed(this, CROSSFADE_TICK_MS)
                }
            }
        }

    private fun updateTransitionTicker() {
        mainHandler.removeCallbacks(transitionTicker)
        if (cachedCrossfadeEnabled && player != null) {
            mainHandler.post(transitionTicker)
        }
    }

    private val playbackPreferenceListener =
        SharedPreferences
            .OnSharedPreferenceChangeListener {
                    _,
                    key ->

                when (key) {
                    QUEUE_CONTINUATION_ENABLED_KEY -> {
                        cachedQueueContinuationEnabled =
                            playbackPreferences
                                .getBoolean(
                                    QUEUE_CONTINUATION_ENABLED_KEY,
                                    false
                                )

                        continuation.preferenceChanged(cachedQueueContinuationEnabled)
                    recovery.revoke()
                        player?.let {
                                currentPlayer ->
                            maybeAppendContinuationItems(
                                currentPlayer
                            )
                        }
                    }

                    CROSSFADE_ENABLED_KEY -> {
                        cancelIntentionalGap()
                        cachedCrossfadeEnabled =
                            playbackPreferences
                                .getBoolean(
                                    CROSSFADE_ENABLED_KEY,
                                    false
                                )

                        if (!cachedCrossfadeEnabled) crossfade.cancel()
                        updateTransitionTicker()
                    }

                    CROSSFADE_DURATION_MS_KEY -> {
                        cachedCrossfadeDurationMs =
                            playbackPreferences
                                .getLong(
                                    CROSSFADE_DURATION_MS_KEY,
                                    DEFAULT_CROSSFADE_DURATION_MS
                                )
                                .coerceIn(
                                    MIN_CROSSFADE_DURATION_MS,
                                    MAX_CROSSFADE_DURATION_MS
                                )

                        // A running overlap keeps its duration. A preload uses the
                        // new setting on the next tick.
                    }

                    REPLAY_GAIN_MODE_KEY -> {
                        cachedReplayGainMode =
                            readReplayGainModePreference()

                        player
                            ?.currentMediaItem
                            ?.let {
                                    mediaItem ->
                                applyReplayGainToPrimary(
                                    mediaItem
                                )
                            }

                        crossfadePlayer
                            ?.currentMediaItem
                            ?.let {
                                    mediaItem ->
                                applyReplayGainToCrossfade(
                                    mediaItem
                                )
                            }
                    }

                    PREVENT_REPLAY_GAIN_CLIPPING_KEY -> {
                        cachedPreventReplayGainClipping =
                            playbackPreferences
                                .getBoolean(
                                    PREVENT_REPLAY_GAIN_CLIPPING_KEY,
                                    true
                                )

                        player
                            ?.currentMediaItem
                            ?.let {
                                    mediaItem ->
                                applyReplayGainToPrimary(
                                    mediaItem
                                )
                            }

                        crossfadePlayer
                            ?.currentMediaItem
                            ?.let {
                                    mediaItem ->
                                applyReplayGainToCrossfade(
                                    mediaItem
                                )
                            }
                    }

                    GAPLESS_PLAYBACK_ENABLED_KEY -> {
                        cachedGaplessPlaybackEnabled =
                            playbackPreferences
                                .getBoolean(
                                    GAPLESS_PLAYBACK_ENABLED_KEY,
                                    true
                                )

                        cancelIntentionalGap()
                    }
                }
            }

    private val playbackListener =
        object : Player.Listener {

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                // Continuation can move the current window without replacing it.
                if (pendingGap?.stillCurrent() == false) cancelIntentionalGap()
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    crossfade.validateQueue()
                }
                if (!editingQueue && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    recovery.cancel()
                    recordPlaylist(timeline, internalEdit = false)
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (::playbackPreferences.isInitialized) {
                    playbackPreferences.edit().putInt(REPEAT_MODE_KEY, repeatMode).apply()
                }
                recovery.revoke()
                continuation.invalidate()
                crossfade.validateQueue()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (::playbackPreferences.isInitialized) {
                    playbackPreferences.edit().putBoolean(SHUFFLE_ENABLED_KEY, shuffleModeEnabled).apply()
                }
                recovery.revoke()
                continuation.invalidate()
                crossfade.validateQueue()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
                ) playRequest++
                if (!playWhenReady) {
                    recovery.cancel()
                    crossfade.cancel()
                }
                val gap = pendingGap ?: return
                // Our own pause may be delivered after the transition listener returns.
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST &&
                    gap.expectingPause
                ) {
                    gap.expectingPause = false
                    return
                }
                // Includes focus loss and AUDIO_BECOMING_NOISY, even when already paused.
                cancelIntentionalGap()
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    // Do not pause established playback. Media3 owns transient focus recovery.
                    playRequest++
                    recovery.revoke()
                    crossfade.cancel()
                    cancelIntentionalGap()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                crossfade.cancel()
                cancelIntentionalGap()
                recovery.onError(error)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_IDLE) recovery.cancel()
                if (playbackState != Player.STATE_READY) crossfade.cancel()
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    cancelIntentionalGap()
                }
            }

            override fun onVolumeChanged(volume: Float) {
                crossfade.volumeChanged()
                if (volume != 0f) pendingGap?.ownsMute = false
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                recovery.onDiscontinuity(oldPosition, reason)
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) crossfade.cancel()
                if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex) return
                val departed = oldPosition.mediaItem?.mediaId
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    continuation.consumed(departed)
                } else if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    // Rapid skips can leave a buffering track before it ever reports isPlaying.
                    continuation.seekFrom(departed, player?.playWhenReady == true)
                }
            }

            override fun onEvents(
                player: Player,
                events: Player.Events
            ) {
                if (
                    player !==
                    this@SkyPlaybackService.player
                ) {
                    return
                }

                logPlaybackEvents(player, events)

                if (player.playerError == null) maybeAppendContinuationItems(player)

                if (!player.isPlaying) crossfade.cancel() else crossfade.validateQueue()
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                val currentPlayer =
                    player
                        ?: return

                cancelIntentionalGap()
                recovery.onTransition(currentPlayer, reason)
                continuation.invalidate()
                if (currentPlayer.isPlaying) continuation.consumed(mediaItem?.mediaId)

                crossfade.onTransition(currentPlayer, reason)

                mediaItem?.let {
                    applyReplayGainToPrimary(
                        it
                    )
                } ?: primaryGainProcessor
                    .resetGain()

                maybeInsertIntentionalGap(
                    currentPlayer =
                        currentPlayer,
                    mediaItem =
                        mediaItem,
                    reason =
                        reason
                )
            }

            override fun onIsPlayingChanged(
                isPlaying: Boolean
            ) {
                player?.let { recovery.onPlaying(it, isPlaying) }
                if (isPlaying) continuation.consumed(player?.currentMediaItem?.mediaId)
                if (!isPlaying) crossfade.cancel()
            }
        }

    private fun logPlaybackEvents(currentPlayer: Player, events: Player.Events) {
        if (
            !events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
            !events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) &&
            !events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) &&
            !events.contains(Player.EVENT_PLAYER_ERROR) &&
            !events.contains(Player.EVENT_TIMELINE_CHANGED) &&
            !events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) &&
            !events.contains(Player.EVENT_REPEAT_MODE_CHANGED) &&
            !events.contains(Player.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED) &&
            !events.contains(Player.EVENT_IS_PLAYING_CHANGED)
        ) return

        val state = when (currentPlayer.playbackState) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            else -> "UNKNOWN"
        }
        val nextIndex = currentPlayer.getNextMediaItemIndex()
        val previousIndex = currentPlayer.getPreviousMediaItemIndex()
        val error = currentPlayer.playerError

        val message = "state=$state" +
                " | playing=${currentPlayer.isPlaying}" +
                " | playWhenReady=${currentPlayer.playWhenReady}" +
                " | index=${currentPlayer.currentMediaItemIndex}" +
                " | next=$nextIndex" +
                " | previous=$previousIndex" +
                " | count=${currentPlayer.mediaItemCount}" +
                " | positionMs=${currentPlayer.currentPosition}" +
                " | durationMs=${currentPlayer.duration}" +
                " | shuffle=${currentPlayer.shuffleModeEnabled}" +
                " | repeat=${currentPlayer.repeatMode}" +
                " | continuation=$cachedQueueContinuationEnabled" +
                " | gapless=$cachedGaplessPlaybackEnabled" +
                " | crossfadeEnabled=$cachedCrossfadeEnabled" +
                " | crossfadeActive=${crossfade.active}" +
                " | replayGain=$cachedReplayGainMode" +
                " | suppression=${currentPlayer.playbackSuppressionReason}" +
                " | volume=${currentPlayer.volume}" +
                " | error=${error?.errorCodeName}"

        if (error != null) {
            Log.e(PLAYBACK_LOG_TAG, message)
        } else if (currentPlayer.playbackState == Player.STATE_ENDED) {
            Log.i(PLAYBACK_LOG_TAG, message)
        } else {
            Log.d(PLAYBACK_LOG_TAG, message)
        }
    }

    override fun onCreate() {
        super.onCreate()

        replayGainRepository =
            ReplayGainRepository(this)

        primaryGainProcessor =
            ReplayGainAudioProcessor()

        crossfadeGainProcessor =
            ReplayGainAudioProcessor()

        playbackPreferences =
            getSharedPreferences(
                PLAYBACK_PREFERENCES,
                Context.MODE_PRIVATE
            )

        cachedQueueContinuationEnabled =
            playbackPreferences
                .getBoolean(
                    QUEUE_CONTINUATION_ENABLED_KEY,
                    false
                )

        cachedGaplessPlaybackEnabled =
            playbackPreferences
                .getBoolean(
                    GAPLESS_PLAYBACK_ENABLED_KEY,
                    true
                )

        cachedCrossfadeEnabled =
            playbackPreferences
                .getBoolean(
                    CROSSFADE_ENABLED_KEY,
                    false
                )

        cachedCrossfadeDurationMs =
            playbackPreferences
                .getLong(
                    CROSSFADE_DURATION_MS_KEY,
                    DEFAULT_CROSSFADE_DURATION_MS
                )
                .coerceIn(
                    MIN_CROSSFADE_DURATION_MS,
                    MAX_CROSSFADE_DURATION_MS
                )

        cachedReplayGainMode =
            readReplayGainModePreference()

        cachedPreventReplayGainClipping =
            playbackPreferences
                .getBoolean(
                    PREVENT_REPLAY_GAIN_CLIPPING_KEY,
                    true
                )

        playbackPreferences
            .registerOnSharedPreferenceChangeListener(
                playbackPreferenceListener
            )

        val audioAttributes =
            AudioAttributes.Builder()
                .setContentType(
                    C.AUDIO_CONTENT_TYPE_MUSIC
                )
                .setUsage(
                    C.USAGE_MEDIA
                )
                .build()

        val newPlayer =
            createAudioPlayer(
                audioAttributes =
                    audioAttributes,
                gainProcessor =
                    primaryGainProcessor,
                handlesAudioFocus =
                    true,
                handleAudioBecomingNoisy =
                    true
            ).apply {
                // Restore before publishing the session, even if the first client is a car.
                // Only subsequent changes on the primary player are persisted.
                shuffleModeEnabled = playbackPreferences.getBoolean(SHUFFLE_ENABLED_KEY, false)
                repeatMode = when (val saved = playbackPreferences.getInt(REPEAT_MODE_KEY, Player.REPEAT_MODE_OFF)) {
                    Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> saved
                    else -> Player.REPEAT_MODE_OFF
                }
                addListener(
                    playbackListener
                )
            }

        val newCrossfadePlayer =
            createAudioPlayer(
                audioAttributes =
                    audioAttributes,
                gainProcessor =
                    crossfadeGainProcessor,
                handlesAudioFocus =
                    false,
                handleAudioBecomingNoisy =
                    false
            ).apply {
                volume =
                    0f
            }

        player =
            newPlayer

        crossfadePlayer =
            newCrossfadePlayer

        listening = try {
            PrimaryListeningObserver(newPlayer, ListeningHistory.get(this), inGap = { pendingGap != null })
        } catch (failure: Exception) {
            Log.w(PLAYBACK_LOG_TAG, "Listening history unavailable", failure)
            null
        }

        val openSkyShellIntent =
            Intent(
                this,
                MainActivity::class.java
            ).apply {
                flags =
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

        val sessionActivity =
            PendingIntent.getActivity(
                this,
                0,
                openSkyShellIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )

        mediaLibrarySession =
            MediaLibrarySession.Builder(
                this,
                newPlayer,
                LibraryCallback()
            )
                .setSessionActivity(
                    sessionActivity
                )
                .build()

        updateTransitionTicker()
    }

    private fun createAudioPlayer(
        audioAttributes:
        AudioAttributes,
        gainProcessor:
        ReplayGainAudioProcessor,
        handlesAudioFocus: Boolean,
        handleAudioBecomingNoisy: Boolean
    ): ExoPlayer {
        val renderersFactory =
            object :
                DefaultRenderersFactory(
                    this
                ) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput:
                    Boolean,
                    enableAudioOutputPlaybackParams:
                    Boolean
                ): AudioSink {
                    return DefaultAudioSink
                        .Builder(
                            context
                        )
                        .setEnableFloatOutput(
                            false
                        )
                        .setAudioProcessors(
                            arrayOf(
                                gainProcessor
                            )
                        )
                        .build()
                }
            }

        return ExoPlayer.Builder(
            this,
            renderersFactory
        )
            .build()
            .apply {
                setAudioAttributes(
                    audioAttributes,
                    handlesAudioFocus
                )

                setHandleAudioBecomingNoisy(
                    handleAudioBecomingNoisy
                )
            }
    }

    override fun onGetSession(
        controllerInfo:
        MediaSession.ControllerInfo
    ): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(
        rootIntent: Intent?
    ) {
        listening?.flush()
        // The gap owns a temporary pause. A transport pause or stop revokes it.
        pendingGap?.let { if (it.stillCurrent() && canUseIntentionalGap(it.owner)) return }
        val currentPlayer =
            player

        if (
            currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0
        ) {
            cancelIntentionalGap()
            crossfade.cancel()
            stopSelf()
        }
    }

    override fun onDestroy() {
        listening?.close()
        listening = null
        recovery.cancel()
        mainHandler.removeCallbacks(
            transitionTicker
        )

        cancelIntentionalGap()
        crossfade.cancel()

        libraryClosed = true
        libraryGeneration++
        libraryLoadFuture?.cancel(false)
        libraryLoadFuture = null
        cachedLibrary = null
        serviceScope.cancel()

        if (
            ::playbackPreferences
                .isInitialized
        ) {
            playbackPreferences
                .unregisterOnSharedPreferenceChangeListener(
                    playbackPreferenceListener
                )
        }

        mediaLibrarySession?.release()
        mediaLibrarySession = null

        player?.removeListener(
            playbackListener
        )

        crossfadePlayer?.release()
        crossfadePlayer = null

        player?.release()
        player = null

        continuation.invalidate()

        super.onDestroy()
    }

    private fun isGaplessPlaybackEnabled():
            Boolean {
        return cachedGaplessPlaybackEnabled
    }

    private fun isCrossfadeEnabled():
            Boolean {
        return cachedCrossfadeEnabled
    }

    private fun crossfadeDurationMs():
            Long {
        return cachedCrossfadeDurationMs
    }

    private fun replayGainMode():
            ReplayGainMode {
        return cachedReplayGainMode
    }

    private fun preventReplayGainClipping():
            Boolean {
        return cachedPreventReplayGainClipping
    }

    private fun readReplayGainModePreference():
            ReplayGainMode {
        if (
            !::playbackPreferences
                .isInitialized
        ) {
            return ReplayGainMode.OFF
        }

        return runCatching {
            ReplayGainMode.valueOf(
                playbackPreferences
                    .getString(
                        REPLAY_GAIN_MODE_KEY,
                        ReplayGainMode.OFF.name
                    )
                    .orEmpty()
            )
        }.getOrDefault(
            ReplayGainMode.OFF
        )
    }

    private fun tickPlaybackTransitions() {
        val primary = player ?: return
        if (!isCrossfadeEnabled() || pendingGap != null) {
            crossfade.cancel()
            return
        }
        crossfade.tick(primary, crossfadePlayer, crossfadeDurationMs(), CROSSFADE_PRELOAD_LEAD_MS)
    }

    private fun currentWindowUid(owner: Player, index: Int = owner.currentMediaItemIndex): Any? {
        val timeline = owner.currentTimeline
        if (index !in 0 until timeline.windowCount) return null
        return timeline.getWindow(index, Timeline.Window()).uid
    }

    private fun canUseIntentionalGap(owner: Player): Boolean =
        !isGaplessPlaybackEnabled() && !isCrossfadeEnabled() &&
            owner.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            owner.playerError == null && owner.playbackState != Player.STATE_ENDED

    private fun maybeInsertIntentionalGap(
        currentPlayer: ExoPlayer,
        mediaItem: MediaItem?,
        reason: Int
    ) {
        if (currentPlayer !== player || mediaItem == null ||
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            !currentPlayer.playWhenReady || !canUseIntentionalGap(currentPlayer)
        ) return

        val uid = currentWindowUid(currentPlayer) ?: return
        cancelIntentionalGap()
        val gap = IntentionalGap(currentPlayer, uid, mediaItem.mediaId)
        pendingGap = gap
        try {
            currentPlayer.volume = 0f
            if (pendingGap !== gap) return
            currentPlayer.pause()
            if (pendingGap !== gap) return
            currentPlayer.seekTo(currentPlayer.currentMediaItemIndex, 0L)
            if (pendingGap === gap && !mainHandler.postDelayed(gap, GAPLESS_DISABLED_PAUSE_MS)) {
                cancelIntentionalGap()
            }
        } catch (error: RuntimeException) {
            finishIntentionalGap(gap, allowResume = false)
            throw error
        }
    }

    private fun cancelIntentionalGap() {
        pendingGap?.let { finishIntentionalGap(it, allowResume = false) }
    }

    private fun finishIntentionalGap(gap: IntentionalGap, allowResume: Boolean) {
        if (pendingGap !== gap) return
        pendingGap = null
        mainHandler.removeCallbacks(gap)

        // Always relinquish our temporary mute, including on invalidation. A later
        // volume command belongs to its caller, even if the requested level was zero.
        val owner = gap.owner
        if (gap.ownsMute && owner.volume == 0f) owner.volume = gap.originalVolume

        if (allowResume && pendingGap == null && gap.stillCurrent() &&
            !owner.playWhenReady && canUseIntentionalGap(owner)
        ) {
            owner.play()
        }
    }

    private fun applyReplayGainToPrimary(mediaItem: MediaItem) {
        val owner = player ?: return
        val uid = currentWindowUid(owner)
        applyReplayGain(mediaItem, primaryGainProcessor) {
            player === owner && currentWindowUid(owner) == uid &&
                owner.currentMediaItem?.mediaId == mediaItem.mediaId
        }
    }

    private fun applyReplayGainToCrossfade(mediaItem: MediaItem) {
        val attempt = crossfade.owner ?: return
        applyReplayGain(mediaItem, crossfadeGainProcessor) {
            crossfade.owner === attempt && crossfadePlayer?.currentMediaItem == mediaItem
        }
    }

    private fun applyReplayGain(
        mediaItem: MediaItem,
        processor:
        ReplayGainAudioProcessor,
        stillRelevant: () -> Boolean
    ) {
        val mode =
            replayGainMode()

        if (
            mode ==
            ReplayGainMode.OFF
        ) {
            processor.resetGain()
            return
        }

        val contentUri =
            mediaItem
                .localConfiguration
                ?.uri
                ?: run {
                    processor.resetGain()
                    return
                }

        val mediaId =
            mediaItem.mediaId

        val preventClipping =
            preventReplayGainClipping()

        processor.resetGain()

        serviceScope.launch {
            val values =
                replayGainRepository
                    .getReplayGain(
                        mediaId =
                            mediaId,
                        contentUri =
                            contentUri
                    )

            val gainFactor =
                calculateReplayGainFactor(
                    mode =
                        mode,
                    values =
                        values,
                    preventClipping =
                        preventClipping
                )

            mainHandler.post {
                if (
                    stillRelevant() &&
                    replayGainMode() ==
                    mode
                ) {
                    processor.setGainFactor(
                        gainFactor
                    )
                }
            }
        }
    }

    private fun calculateReplayGainFactor(
        mode: ReplayGainMode,
        values: ReplayGainValues,
        preventClipping: Boolean
    ): Float {
        val gainDb =
            when (mode) {
                ReplayGainMode.TRACK ->
                    values.trackGainDb

                ReplayGainMode.ALBUM ->
                    values.albumGainDb
                        ?: values.trackGainDb

                ReplayGainMode.OFF ->
                    null
            }
                ?: return 1f

        val peak =
            when (mode) {
                ReplayGainMode.TRACK ->
                    values.trackPeak

                ReplayGainMode.ALBUM ->
                    values.albumPeak
                        ?: values.trackPeak

                ReplayGainMode.OFF ->
                    null
            }

        val requestedGain =
            10.0
                .pow(
                    gainDb
                        .toDouble() /
                            20.0
                )
                .toFloat()
                .takeIf {
                    it.isFinite()
                }
                ?: 1f

        if (
            !preventClipping ||
            peak == null ||
            !peak.isFinite() ||
            peak <=
            0f
        ) {
            return requestedGain
        }

        val clippingSafeMaximum =
            1f /
                    peak

        return min(
            requestedGain,
            clippingSafeMaximum
        )
    }

    private fun recordPlaylist(timeline: Timeline, internalEdit: Boolean) {
        val window = Timeline.Window()
        val entries = HashMap<Any, String>(timeline.windowCount)
        for (index in 0 until timeline.windowCount) {
            timeline.getWindow(index, window)
            entries[window.uid] = window.mediaItem.mediaId
        }
        continuation.playlistChanged(entries, internalEdit)
    }

    private fun readPlaybackOrder(currentPlayer: Player): List<Int> {
        val timeline = currentPlayer.currentTimeline
        val shuffle = currentPlayer.shuffleModeEnabled
        if (timeline.windowCount != currentPlayer.mediaItemCount) return emptyList()
        return playbackOrder(timeline.windowCount, timeline.getFirstWindowIndex(shuffle)) {
            timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, shuffle)
        }
    }

    // ExoPlayer dispatches playlist changes during edits. Observe only the completed queue
    // so a clear cannot refill between ranges and a move cannot look like a user removal.
    private inline fun editQueue(currentPlayer: Player, edit: () -> Unit) {
        editingQueue = true
        try {
            edit()
        } finally {
            editingQueue = false
            recordPlaylist(currentPlayer.currentTimeline, internalEdit = true)
        }
    }

    private fun clearUpNext(currentPlayer: Player) {
        val order = readPlaybackOrder(currentPlayer)
        val current = order.indexOf(currentPlayer.currentMediaItemIndex)
        if (current < 0) return
        continuation.clearUpNext()
        val upcoming = order.drop(current + 1).sortedDescending()
        editQueue(currentPlayer) {
            var i = 0
            while (i < upcoming.size) {
                val high = upcoming[i++]
                var low = high
                while (i < upcoming.size && upcoming[i] == low - 1) low = upcoming[i++]
                currentPlayer.removeMediaItems(low, high + 1)
            }
        }
    }

    private fun atContinuationBoundary(currentPlayer: Player): Boolean =
        !editingQueue && currentPlayer === player && currentPlayer.mediaItemCount > 0 &&
            continuation.eligible(
                enabled = cachedQueueContinuationEnabled,
                repeating = currentPlayer.repeatMode != Player.REPEAT_MODE_OFF,
                hasNext = currentPlayer.nextMediaItemIndex != C.INDEX_UNSET
            )

    private fun maybeAppendContinuationItems(currentPlayer: Player) {
        if (libraryClosed || !atContinuationBoundary(currentPlayer)) return
        val request = continuation.request() ?: return
        pendingContinuation = request
        Futures.addCallback(
            getLibraryFuture(),
            object : FutureCallback<LibrarySnapshot> {
                override fun onSuccess(result: LibrarySnapshot) {
                    mainHandler.post {
                        if (libraryClosed || !continuation.isCurrent(request)) return@post
                        pendingContinuation = null
                        appendContinuationItems(currentPlayer, result.items)
                        recovery.continuationFinished()
                    }
                }

                override fun onFailure(throwable: Throwable) {
                    mainHandler.post {
                        if (pendingContinuation == request) {
                            pendingContinuation = null
                            recovery.continuationFinished()
                        }
                        continuation.failed(request)
                    }
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    private fun appendContinuationItems(currentPlayer: Player, library: List<MediaItem>) {
        if (!atContinuationBoundary(currentPlayer) || library.isEmpty()) return
        val primary = player ?: return
        val order = readPlaybackOrder(primary)
        val playlist = List(primary.mediaItemCount) { primary.getMediaItemAt(it).mediaId }
        val plan = continuation.plan(
            library = library.map { it.mediaId },
            playlist = playlist,
            order = order,
            current = primary.currentMediaItemIndex,
            shuffle = primary.shuffleModeEnabled
        ) ?: return

        val wasEnded = primary.playbackState == Player.STATE_ENDED
        val resume = primary.playWhenReady
        val additions = plan.additions.map { addProviderArtworkUri(library[it]) }
        editQueue(primary) {
            if (additions.isNotEmpty()) primary.addMediaItems(additions)
            val shuffled = plan.shuffledOrder
            if (shuffled != null) {
                // DefaultShuffleOrder can insert new items *before* the current window.
                primary.setShuffleOrder(
                    ShuffleOrder.DefaultShuffleOrder(shuffled.toIntArray(), Random.nextLong())
                )
            } else {
                plan.moveToEnd(primary.mediaItemCount, primary::moveMediaItems)
            }
        }

        // Re-read the actual repeat-off traversal before advancing an already ended player.
        val actual = readPlaybackOrder(primary)
        val position = actual.indexOf(primary.currentMediaItemIndex)
        if (position < 0 || actual.size - position - 1 != plan.tail.size ||
            (plan.shuffledOrder != null && actual != plan.shuffledOrder) ||
            actual.getOrNull(position + 1) != primary.nextMediaItemIndex
        ) {
            Log.w(PLAYBACK_LOG_TAG, "Continuation order changed during the queue edit")
            return
        }

        if (wasEnded) {
            recovery.seekAutomatically(primary, primary.nextMediaItemIndex)
            primary.prepare()
            if (resume && primary.playWhenReady) primary.play()
        }
    }

    private fun getLibraryFuture(refresh: Boolean = false): ListenableFuture<LibrarySnapshot> {
        if (libraryClosed) return Futures.immediateCancelledFuture()
        libraryLoadFuture?.let { running ->
            // A cursor may already be open. Fold overlapping requests into one
            // trailing scan and let every waiter observe only its result.
            if (refresh) rescanRequested = true
            return Futures.nonCancellationPropagating(running)
        }
        if (!refresh) cachedLibrary?.let { return Futures.immediateFuture(it) }

        val result = SettableFuture.create<LibrarySnapshot>()
        libraryLoadFuture = result
        val generation = ++libraryGeneration

        if (refresh) {
            // Invalidate only the outstanding lookup, never the queue-continuation history or clear flag.
            // A pending tail must join this scan. An exhausted tail waits for a player event.
            val rejoin = pendingContinuation?.let(continuation::isCurrent) == true
            pendingContinuation = null
            continuation.invalidate()
            if (rejoin) player?.let(::maybeAppendContinuationItems)
        }

        serviceScope.launch(Dispatchers.Main.immediate) {
            try {
                var notifyBrowsers = refresh
                while (true) {
                    rescanRequested = false
                    val attempt = runCatching {
                        withContext(Dispatchers.IO) {
                            LibrarySnapshot(scanLibrary().map { addProviderArtworkUri(it).withRecordingKey() })
                        }
                    }
                    if (libraryClosed || generation != libraryGeneration || libraryLoadFuture !== result) {
                        return@launch
                    }
                    if (rescanRequested) {
                        notifyBrowsers = true
                        continue
                    }
                    val snapshot = attempt.getOrThrow()
                    cachedLibrary = snapshot
                    libraryLoadFuture = null
                    result.set(snapshot)
                    if (notifyBrowsers && !libraryClosed) {
                        mediaLibrarySession?.notifyChildrenChanged(SONGS_MEDIA_ID, snapshot.items.size, null)
                    }
                    break
                }
            } catch (error: Exception) {
                if (libraryLoadFuture !== result) return@launch
                libraryLoadFuture = null
                // Keep the last successful snapshot on a failed scan, including permission loss.
                result.setException(error)
            }
        }
        // A canceled browser request must not cancel the shared scan.
        return Futures.nonCancellationPropagating(result)
    }

    private fun addProviderArtworkUri(
        mediaItem: MediaItem
    ): MediaItem {
        val metadata =
            mediaItem.mediaMetadata

        val currentArtworkUri =
            metadata.artworkUri

        if (
            currentArtworkUri
                ?.authority ==
            "$packageName.artwork"
        ) {
            return mediaItem
        }

        val providerArtworkUri =
            runCatching {
                SkyArtworkProvider.artworkUri(
                    context =
                        this,
                    mediaId =
                        mediaItem.mediaId
                )
            }.getOrNull()
                ?: return mediaItem

        return mediaItem
            .buildUpon()
            .setMediaMetadata(
                metadata
                    .buildUpon()
                    .setArtworkUri(
                        providerArtworkUri
                    )
                    .build()
            )
            .build()
    }

    private inner class LibraryCallback :
        MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            if (controller.packageName == packageName) {
                result.setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(clearUpNextCommand)
                        .add(refreshLibraryCommand)
                        .add(playLibraryCommand)
                        .add(playCollectionCommand)
                        .add(playQueueCommand)
                        .build()
                )
            }
            return result.build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (controller.packageName != packageName) {
                return super.onCustomCommand(session, controller, customCommand, args)
            }
            val success = SessionResult(SessionResult.RESULT_SUCCESS)
            return when (customCommand) {
                clearUpNextCommand -> {
                    playRequest++
                    recovery.revoke()
                    clearUpNext(session.player)
                    Futures.immediateFuture(success)
                }
                refreshLibraryCommand -> Futures.catching(
                    Futures.transform(getLibraryFuture(refresh = true), { success }, MoreExecutors.directExecutor()),
                    Exception::class.java,
                    { SessionResult(SessionError(SessionError.ERROR_IO, "Unable to refresh the music library.")) },
                    MoreExecutors.directExecutor()
                )
                playLibraryCommand, playQueueCommand, playCollectionCommand -> {
                    val collection = customCommand == playCollectionCommand
                    val keys = args.getStringArrayList("recordings").orEmpty()
                    val shuffle = collection && args.getBoolean("shuffle")
                    if (collection && (keys.size !in 1..100 || keys.distinct().size != keys.size)) {
                        return Futures.immediateFuture(SessionResult(SessionError(
                            SessionError.ERROR_BAD_VALUE, "Invalid generated playlist.")))
                    }
                    // Resolve and play as one operation. A separate play() after a failed
                    // setMediaItems would start the previous queue.
                    recovery.revoke()
                    val request = ++playRequest
                    val id = args.getString("mediaId").orEmpty()
                    // Media3 1.10.1 drops RESULT_INFO_SKIPPED in fromBundle. Return
                    // the same quiet cancellation for both successful and failed stale reads.
                    val superseded = SessionResult(SessionError(
                        SessionError.ERROR_INVALID_STATE, "Playback selection was superseded."
                    ))
                    val queueIndex = if (customCommand == playQueueCommand) {
                        args.getInt("queueIndex", C.INDEX_UNSET)
                    } else null
                    val uid = queueIndex?.let { currentWindowUid(session.player, it) }
                    val queued = queueIndex?.let {
                        if (uid == null) return Futures.immediateFuture(superseded)
                        session.player.getMediaItemAt(it).takeIf { item -> item.mediaId == id }
                            ?: return Futures.immediateFuture(superseded)
                    }
                    fun stale() = libraryClosed || session !== mediaLibrarySession ||
                        request != playRequest || (queueIndex != null &&
                            (currentWindowUid(session.player, queueIndex) != uid ||
                                session.player.getMediaItemAt(queueIndex) != queued))
                    val traversal = if (shuffle) keys.indices.shuffled() else emptyList()
                    val result = resolveForController(session, controller, queued, ::stale, collection) { snapshot ->
                        if (collection) {
                            val available = snapshot.items.associateBy { it.mediaMetadata.extras?.getString(EXTRA_RECORDING) }
                            val items = keys.map { key ->
                                val item = available[key]
                                require(item != null && item.mediaMetadata.isPlayable != false) {
                                    "Playlist changed. Check the updated preview."
                                }
                                item
                            }
                            return@resolveForController LibrarySelection(items, traversal.firstOrNull() ?: 0)
                        }
                        val index = snapshot.items.indexOfFirst { it.mediaId == id }
                        require(index >= 0) { "This recording is unavailable. Rescan the music library." }
                        LibrarySelection(snapshot.items, index)
                    }
                    val start = Futures.transform(result, { resolved ->
                        if (stale() ||
                            session.player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                        ) {
                            superseded
                        } else {
                            cancelIntentionalGap()
                            if (queueIndex == null) {
                                session.player.setMediaItems(resolved.items, resolved.startIndex, 0L)
                                if (collection) {
                                    // Start on the first actual shuffled window. Media3's default
                                    // insertion order can otherwise strand songs behind the start.
                                    if (shuffle) player?.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(
                                        traversal.toIntArray(), Random.nextLong()))
                                    session.player.shuffleModeEnabled = shuffle
                                }
                            } else {
                                session.player.seekToDefaultPosition(queueIndex)
                            }
                            if (session.player.playbackState == Player.STATE_IDLE) session.player.prepare()
                            session.player.play()
                            success
                        }
                    }, MoreExecutors.directExecutor())
                    Futures.catching(start, Exception::class.java, { error ->
                        if (stale()) superseded else throw error
                    }, MoreExecutors.directExecutor())
                }
                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        override fun onPlayerInteractionFinished(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            playerCommands: Player.Commands
        ) {
            // A later transport action supersedes a pending library selection,
            // even when pausing an already paused player produces no event.
            if (playerCommands.containsAny(
                    Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_MEDIA_ITEM, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD
                )
            ) {
                playRequest++
                recovery.cancel()
            }
            if (playerCommands.contains(Player.COMMAND_SET_VOLUME)) {
                pendingGap?.ownsMute = false
                crossfade.volumeChanged(explicitCommand = true)
            }
            if (playerCommands.contains(Player.COMMAND_PLAY_PAUSE) ||
                playerCommands.contains(Player.COMMAND_STOP)
            ) {
                cancelIntentionalGap()
            }
            // A paused "Next" is a deliberate skip. A direct queue selection before
            // playback starts must not consume the initially cued track or its neighbors.
            continuation.interactionFinished(
                skipped = playerCommands.contains(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM) ||
                    playerCommands.contains(Player.COMMAND_SEEK_TO_NEXT)
            )
        }

        private val rootItem =
            MediaItem.Builder()
                .setMediaId(
                    ROOT_MEDIA_ID
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(
                            "SkyShell"
                        )
                        .setIsBrowsable(
                            true
                        )
                        .setIsPlayable(
                            false
                        )
                        .build()
                )
                .build()

        private val songsItem =
            MediaItem.Builder()
                .setMediaId(
                    SONGS_MEDIA_ID
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(
                            "Songs"
                        )
                        .setSubtitle(
                            "Browse your local SkyShell library"
                        )
                        .setIsBrowsable(
                            true
                        )
                        .setIsPlayable(
                            false
                        )
                        .build()
                )
                .build()

        override fun onGetLibraryRoot(
            session:
            MediaLibrarySession,
            browser:
            MediaSession.ControllerInfo,
            params:
            LibraryParams?
        ): ListenableFuture<
                LibraryResult<MediaItem>
                > {
            return Futures
                .immediateFuture(
                    LibraryResult.ofItem(
                        rootItem,
                        params
                    )
                )
        }

        override fun onGetChildren(
            session:
            MediaLibrarySession,
            browser:
            MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params:
            LibraryParams?
        ): ListenableFuture<
                LibraryResult<
                        ImmutableList<MediaItem>
                        >
                > {
            if (
                parentId ==
                ROOT_MEDIA_ID
            ) {
                return Futures
                    .immediateFuture(
                        LibraryResult
                            .ofItemList(
                                ImmutableList.of(
                                    songsItem
                                ),
                                params
                            )
                    )
            }

            if (
                parentId !=
                SONGS_MEDIA_ID
            ) {
                return Futures
                    .immediateFuture(
                        LibraryResult
                            .ofItemList(
                                ImmutableList.copyOf(
                                    emptyList<MediaItem>()
                                ),
                                params
                            )
                    )
            }

            return Futures.transform(getLibraryFuture(), { snapshot ->
                val items = snapshot.items
                val size = pageSize.coerceAtLeast(1)
                val start = (page.coerceAtLeast(0).toLong() * size)
                    .coerceAtMost(items.size.toLong()).toInt()
                val end = (start.toLong() + size).coerceAtMost(items.size.toLong()).toInt()
                LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params)
            }, MoreExecutors.directExecutor())
        }

        override fun onGetItem(
            session:
            MediaLibrarySession,
            browser:
            MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<
                LibraryResult<MediaItem>
                > {
            if (
                mediaId ==
                ROOT_MEDIA_ID
            ) {
                return Futures
                    .immediateFuture(
                        LibraryResult.ofItem(
                            rootItem,
                            null
                        )
                    )
            }

            if (
                mediaId ==
                SONGS_MEDIA_ID
            ) {
                return Futures
                    .immediateFuture(
                        LibraryResult.ofItem(
                            songsItem,
                            null
                        )
                    )
            }

            return Futures.transform(getLibraryFuture(), { snapshot ->
                snapshot.byId[mediaId]?.let { LibraryResult.ofItem(it, null) }
                    ?: LibraryResult.ofError<MediaItem>(SessionError.ERROR_BAD_VALUE)
            }, MoreExecutors.directExecutor())
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // Replacement may resolve asynchronously, after the gap timer would have fired.
            recovery.revoke()
            cancelIntentionalGap()
            crossfade.cancel()
            val request = ++playRequest
            if (mediaItems.isEmpty()) {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)
                )
            }
            val result = resolveForController(mediaSession, controller, stale = { request != playRequest }) { snapshot ->
                resolveLibrarySelection(snapshot.byId, mediaItems.map { it.mediaId }, startIndex)
            }
            return Futures.transform(result, { selection ->
                check(request == playRequest) { "Playback selection was superseded." }
                MediaSession.MediaItemsWithStartPosition(
                    selection.items, selection.startIndex, startPositionMs
                )
            }, MoreExecutors.directExecutor())
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            val result = resolveForController(mediaSession, controller) { snapshot ->
                resolveLibrarySelection(snapshot.byId, mediaItems.map { it.mediaId }, startIndex = null)
            }
            return Futures.transform(result, { it.items }, MoreExecutors.directExecutor())
        }
    }

    private fun resolveForController(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        queued: MediaItem? = null,
        stale: () -> Boolean = { false },
        collection: Boolean = false,
        select: (LibrarySnapshot) -> LibrarySelection<MediaItem>
    ): ListenableFuture<LibrarySelection<MediaItem>> {
        val result = SettableFuture.create<LibrarySelection<MediaItem>>()
        // The queue can contain duplicates and items absent from a newer catalog.
        // Probe exactly the captured resource without replacing the active playlist.
        val library = if (queued == null) getLibraryFuture(refresh = collection)
            else Futures.immediateFuture(LibrarySnapshot(listOf(queued)))
        val generation = libraryGeneration
        fun connected() = !libraryClosed && session === mediaLibrarySession &&
            session.player === player && controller in session.connectedControllers

        fun fail(error: Throwable) {
            // A successful empty result would clear the current queue. Reject the
            // command and report the reason even for void MediaController methods.
            if (connected() && !stale()) {
                val reason = when (error) {
                    is IllegalArgumentException ->
                        SessionError(SessionError.ERROR_BAD_VALUE, error.message ?: "Unavailable recording.")
                    is SecurityException -> SessionError(SessionError.ERROR_IO, PrimaryFailure.PERMISSION.message)
                    else -> SessionError(SessionError.ERROR_IO, "Unable to read the recording. Rescan the music library.")
                }
                session.sendError(controller, reason)
            }
            result.setException(error)
        }

        Futures.addCallback(library, object : FutureCallback<LibrarySnapshot> {
            override fun onFailure(t: Throwable) = fail(t)

            override fun onSuccess(snapshot: LibrarySnapshot) {
                val job = serviceScope.launch(Dispatchers.Main.immediate) {
                    try {
                        val selection = withContext(Dispatchers.IO) {
                            select(snapshot).also { resolved ->
                                // Generated lists are bounded to 100. Verify the whole preview
                                // before replacing anything. Other commands still probe only the start.
                                val probes = if (collection) resolved.items else
                                    listOfNotNull(resolved.items.getOrNull(resolved.startIndex.coerceAtLeast(0)))
                                for (item in probes) {
                                    val uri = item.localConfiguration?.uri ?: throw java.io.FileNotFoundException()
                                    if (uri.authority == MediaStore.AUTHORITY || uri.scheme == "file") {
                                        contentResolver.openAssetFileDescriptor(uri, "r")?.use { }
                                            ?: throw java.io.FileNotFoundException()
                                    }
                                }
                            }
                        }
                        if (result.isCancelled || !connected()) {
                            result.cancel(false)
                        } else if (queued == null && (generation != libraryGeneration || snapshot !== cachedLibrary)) {
                            fail(IllegalArgumentException("Music library changed. Select the recording again."))
                        } else {
                            result.set(selection)
                        }
                    } catch (error: Exception) {
                        fail(error)
                    }
                }
                job.invokeOnCompletion { if (it != null) result.cancel(false) }
            }
        }, MoreExecutors.directExecutor())
        return result
    }
}
