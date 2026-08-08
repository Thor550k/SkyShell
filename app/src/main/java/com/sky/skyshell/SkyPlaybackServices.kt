package com.sky.skyshell.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import com.sky.skyshell.MainActivity
import com.sky.skyshell.library.SkyLibraryLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.pow

private const val ROOT_MEDIA_ID =
    "skyshell_root"

private const val SONGS_MEDIA_ID =
    "skyshell_songs"

private const val PLAYBACK_PREFERENCES =
    "skyshell_playback_preferences"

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

private const val QUEUE_CONTINUATION_BATCH_SIZE =
    25

@UnstableApi
class SkyPlaybackService : MediaLibraryService() {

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

    private lateinit var libraryLoader:
            SkyLibraryLoader

    private lateinit var replayGainRepository:
            ReplayGainRepository

    private lateinit var primaryGainProcessor:
            ReplayGainAudioProcessor

    private lateinit var crossfadeGainProcessor:
            ReplayGainAudioProcessor

    private val libraryLock =
        Any()

    @Volatile
    private var cachedLibrary:
            List<MediaItem> = emptyList()

    @Volatile
    private var libraryLoaded =
        false

    private var libraryLoadFuture:
            SettableFuture<List<MediaItem>>? = null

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

    private var continuationRequestInFlight =
        false

    private var preloadedCrossfadeIndex =
        C.INDEX_UNSET

    private var preloadedCrossfadeMediaId:
            String? = null

    private var crossfadeActive =
        false

    private var activeCrossfadeTargetIndex =
        C.INDEX_UNSET

    private var activeCrossfadeTargetMediaId:
            String? = null

    private var activeCrossfadeDurationMs =
        0L

    private var primaryTransitionedForCrossfade =
        false

    private var intentionalGapGeneration =
        0L

    private val transitionTicker =
        object : Runnable {
            override fun run() {
                tickPlaybackTransitions()

                mainHandler.postDelayed(
                    this,
                    CROSSFADE_TICK_MS
                )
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

                        player?.let {
                                currentPlayer ->
                            maybeAppendContinuationItems(
                                currentPlayer
                            )
                        }
                    }

                    CROSSFADE_ENABLED_KEY -> {
                        cachedCrossfadeEnabled =
                            playbackPreferences
                                .getBoolean(
                                    CROSSFADE_ENABLED_KEY,
                                    false
                                )

                        if (!cachedCrossfadeEnabled) {
                            cancelCrossfade(
                                clearPreload =
                                    true
                            )
                        }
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

                        if (!crossfadeActive) {
                            clearCrossfadePreload()
                        }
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

                        intentionalGapGeneration +=
                            1L
                    }
                }
            }

    private val playbackListener =
        object : Player.Listener {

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

                maybeAppendContinuationItems(
                    player
                )

                if (
                    crossfadeActive
                ) {
                    synchronizeCrossfadePlaybackIntent(
                        player
                    )
                }
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                val currentPlayer =
                    player
                        ?: return

                val targetMediaId =
                    activeCrossfadeTargetMediaId

                if (
                    crossfadeActive &&
                    mediaItem != null &&
                    targetMediaId != null &&
                    mediaItem.mediaId ==
                    targetMediaId &&
                    reason ==
                    Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    primaryTransitionedForCrossfade =
                        true

                    currentPlayer.volume =
                        0f

                    synchronizePrimaryToCrossfade(
                        currentPlayer
                    )
                } else if (
                    crossfadeActive
                ) {
                    cancelCrossfade(
                        clearPreload =
                            true
                    )
                }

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
                if (!crossfadeActive) {
                    return
                }

                val secondaryPlayer =
                    crossfadePlayer
                        ?: return

                if (isPlaying) {
                    secondaryPlayer.play()
                } else {
                    secondaryPlayer.pause()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()

        libraryLoader =
            SkyLibraryLoader(this)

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

        mainHandler.post(
            transitionTicker
        )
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
        val currentPlayer =
            player

        if (
            currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(
            transitionTicker
        )

        intentionalGapGeneration +=
            1L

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

        continuationRequestInFlight =
            false

        resetCrossfadeState()

        synchronized(
            libraryLock
        ) {
            libraryLoadFuture
                ?.cancel(false)

            libraryLoadFuture =
                null

            cachedLibrary =
                emptyList()

            libraryLoaded =
                false
        }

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
        val currentPlayer =
            player
                ?: return

        if (
            !isCrossfadeEnabled() ||
            currentPlayer.repeatMode ==
            Player.REPEAT_MODE_ONE
        ) {
            if (
                crossfadeActive ||
                preloadedCrossfadeIndex !=
                C.INDEX_UNSET
            ) {
                cancelCrossfade(
                    clearPreload =
                        true
                )
            }

            return
        }

        if (crossfadeActive) {
            updateActiveCrossfade(
                currentPlayer
            )

            return
        }

        if (
            !currentPlayer.isPlaying ||
            currentPlayer.mediaItemCount <
            2
        ) {
            return
        }

        val nextIndex =
            currentPlayer
                .getNextMediaItemIndex()

        if (
            nextIndex ==
            C.INDEX_UNSET
        ) {
            clearCrossfadePreload()
            return
        }

        val durationMs =
            currentPlayer.duration
                .takeIf {
                    it !=
                            C.TIME_UNSET &&
                            it > 0L
                }
                ?: return

        val remainingMs =
            (
                    durationMs -
                            currentPlayer
                                .currentPosition
                    )
                .coerceAtLeast(
                    0L
                )

        val configuredDurationMs =
            crossfadeDurationMs()

        if (
            remainingMs <=
            configuredDurationMs +
            CROSSFADE_PRELOAD_LEAD_MS
        ) {
            ensureCrossfadePreloaded(
                currentPlayer =
                    currentPlayer,
                nextIndex =
                    nextIndex
            )
        }

        val secondaryPlayer =
            crossfadePlayer
                ?: return

        if (
            remainingMs <=
            configuredDurationMs &&
            preloadedCrossfadeIndex ==
            nextIndex &&
            secondaryPlayer
                .playbackState ==
            Player.STATE_READY
        ) {
            startCrossfade(
                currentPlayer =
                    currentPlayer,
                nextIndex =
                    nextIndex,
                remainingMs =
                    remainingMs
            )
        }
    }

    private fun ensureCrossfadePreloaded(
        currentPlayer: ExoPlayer,
        nextIndex: Int
    ) {
        if (
            nextIndex !in
            0 until
            currentPlayer.mediaItemCount
        ) {
            clearCrossfadePreload()
            return
        }

        val nextItem =
            currentPlayer
                .getMediaItemAt(
                    nextIndex
                )

        if (
            preloadedCrossfadeIndex ==
            nextIndex &&
            preloadedCrossfadeMediaId ==
            nextItem.mediaId
        ) {
            return
        }

        val secondaryPlayer =
            crossfadePlayer
                ?: return

        secondaryPlayer.pause()
        secondaryPlayer.volume =
            0f
        secondaryPlayer.clearMediaItems()
        crossfadeGainProcessor
            .resetGain()

        preloadedCrossfadeIndex =
            nextIndex

        preloadedCrossfadeMediaId =
            nextItem.mediaId

        secondaryPlayer.setMediaItem(
            nextItem
        )

        secondaryPlayer.prepare()

        applyReplayGainToCrossfade(
            nextItem
        )
    }

    private fun startCrossfade(
        currentPlayer: ExoPlayer,
        nextIndex: Int,
        remainingMs: Long
    ) {
        val secondaryPlayer =
            crossfadePlayer
                ?: return

        if (
            crossfadeActive ||
            secondaryPlayer.playbackState !=
            Player.STATE_READY ||
            nextIndex !=
            preloadedCrossfadeIndex
        ) {
            return
        }

        val fadeDurationMs =
            min(
                crossfadeDurationMs(),
                remainingMs
                    .coerceAtLeast(
                        1L
                    )
            )

        crossfadeActive =
            true

        activeCrossfadeTargetIndex =
            nextIndex

        activeCrossfadeTargetMediaId =
            preloadedCrossfadeMediaId

        activeCrossfadeDurationMs =
            fadeDurationMs

        primaryTransitionedForCrossfade =
            false

        currentPlayer.volume =
            1f

        secondaryPlayer.volume =
            0f

        secondaryPlayer.seekTo(
            0L
        )

        secondaryPlayer.play()
    }

    private fun updateActiveCrossfade(
        currentPlayer: ExoPlayer
    ) {
        val secondaryPlayer =
            crossfadePlayer
                ?: run {
                    cancelCrossfade(
                        clearPreload =
                            true
                    )
                    return
                }

        val targetMediaId =
            activeCrossfadeTargetMediaId
                ?: run {
                    cancelCrossfade(
                        clearPreload =
                            true
                    )
                    return
                }

        if (
            secondaryPlayer
                .currentMediaItem
                ?.mediaId !=
            targetMediaId
        ) {
            cancelCrossfade(
                clearPreload =
                    true
            )
            return
        }

        val fadeDurationMs =
            activeCrossfadeDurationMs
                .coerceAtLeast(
                    1L
                )

        val progress =
            (
                    secondaryPlayer
                        .currentPosition
                        .toFloat() /
                            fadeDurationMs
                                .toFloat()
                    )
                .coerceIn(
                    0f,
                    1f
                )

        secondaryPlayer.volume =
            progress

        val currentMediaId =
            currentPlayer
                .currentMediaItem
                ?.mediaId

        if (
            currentMediaId ==
            targetMediaId
        ) {
            if (
                !primaryTransitionedForCrossfade
            ) {
                primaryTransitionedForCrossfade =
                    true
            }

            currentPlayer.volume =
                0f

            synchronizePrimaryToCrossfade(
                currentPlayer
            )
        } else {
            currentPlayer.volume =
                1f -
                        progress
        }

        if (
            progress >=
            1f &&
            primaryTransitionedForCrossfade &&
            currentPlayer
                .currentMediaItem
                ?.mediaId ==
            targetMediaId &&
            currentPlayer.playbackState ==
            Player.STATE_READY
        ) {
            completeCrossfadeHandoff(
                currentPlayer
            )
        }
    }

    private fun synchronizeCrossfadePlaybackIntent(
        currentPlayer: Player
    ) {
        val secondaryPlayer =
            crossfadePlayer
                ?: return

        if (
            currentPlayer.playWhenReady
        ) {
            if (
                secondaryPlayer
                    .playbackState ==
                Player.STATE_READY
            ) {
                secondaryPlayer.play()
            }
        } else {
            secondaryPlayer.pause()
        }
    }

    private fun synchronizePrimaryToCrossfade(
        currentPlayer: ExoPlayer
    ) {
        val secondaryPlayer =
            crossfadePlayer
                ?: return

        val targetIndex =
            activeCrossfadeTargetIndex

        if (
            targetIndex !in
            0 until
            currentPlayer.mediaItemCount
        ) {
            return
        }

        val secondaryPositionMs =
            secondaryPlayer
                .currentPosition
                .coerceAtLeast(
                    0L
                )

        val differenceMs =
            kotlin.math.abs(
                currentPlayer
                    .currentPosition -
                        secondaryPositionMs
            )

        if (
            differenceMs >
            160L
        ) {
            currentPlayer.seekTo(
                targetIndex,
                secondaryPositionMs
            )
        }

        currentPlayer.volume =
            0f
    }

    private fun completeCrossfadeHandoff(
        currentPlayer: ExoPlayer
    ) {
        val secondaryPlayer =
            crossfadePlayer
                ?: return

        val targetIndex =
            activeCrossfadeTargetIndex

        if (
            targetIndex !in
            0 until
            currentPlayer.mediaItemCount
        ) {
            cancelCrossfade(
                clearPreload =
                    true
            )
            return
        }

        val handoffPositionMs =
            secondaryPlayer
                .currentPosition
                .coerceAtLeast(
                    0L
                )

        currentPlayer.seekTo(
            targetIndex,
            handoffPositionMs
        )

        if (
            currentPlayer.playWhenReady
        ) {
            currentPlayer.play()
        }

        currentPlayer.volume =
            1f

        secondaryPlayer.volume =
            0f
        secondaryPlayer.pause()
        secondaryPlayer.clearMediaItems()
        crossfadeGainProcessor
            .resetGain()

        resetCrossfadeState()
    }

    private fun cancelCrossfade(
        clearPreload: Boolean
    ) {
        player?.volume =
            1f

        crossfadePlayer?.let {
                secondaryPlayer ->
            secondaryPlayer.volume =
                0f
            secondaryPlayer.pause()

            if (clearPreload) {
                secondaryPlayer
                    .clearMediaItems()
            }
        }

        if (clearPreload) {
            crossfadeGainProcessor
                .resetGain()
        }

        resetCrossfadeState()

        if (!clearPreload) {
            return
        }

        preloadedCrossfadeIndex =
            C.INDEX_UNSET

        preloadedCrossfadeMediaId =
            null
    }

    private fun clearCrossfadePreload() {
        if (crossfadeActive) {
            return
        }

        crossfadePlayer?.let {
                secondaryPlayer ->
            secondaryPlayer.volume =
                0f
            secondaryPlayer.pause()
            secondaryPlayer
                .clearMediaItems()
        }

        crossfadeGainProcessor
            .resetGain()

        preloadedCrossfadeIndex =
            C.INDEX_UNSET

        preloadedCrossfadeMediaId =
            null
    }

    private fun resetCrossfadeState() {
        crossfadeActive =
            false

        activeCrossfadeTargetIndex =
            C.INDEX_UNSET

        activeCrossfadeTargetMediaId =
            null

        activeCrossfadeDurationMs =
            0L

        primaryTransitionedForCrossfade =
            false

        preloadedCrossfadeIndex =
            C.INDEX_UNSET

        preloadedCrossfadeMediaId =
            null
    }

    private fun maybeInsertIntentionalGap(
        currentPlayer: ExoPlayer,
        mediaItem: MediaItem?,
        reason: Int
    ) {
        if (
            mediaItem == null ||
            reason !=
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            isGaplessPlaybackEnabled() ||
            isCrossfadeEnabled()
        ) {
            return
        }

        val mediaId =
            mediaItem.mediaId

        val shouldResume =
            currentPlayer.playWhenReady

        if (!shouldResume) {
            return
        }

        intentionalGapGeneration +=
            1L

        val generation =
            intentionalGapGeneration

        currentPlayer.volume =
            0f

        currentPlayer.pause()

        val index =
            currentPlayer
                .currentMediaItemIndex

        if (
            index >=
            0
        ) {
            currentPlayer.seekTo(
                index,
                0L
            )
        }

        mainHandler.postDelayed(
            {
                val activePlayer =
                    player

                if (
                    generation !=
                    intentionalGapGeneration ||
                    activePlayer == null ||
                    activePlayer
                        .currentMediaItem
                        ?.mediaId !=
                    mediaId ||
                    isGaplessPlaybackEnabled() ||
                    isCrossfadeEnabled()
                ) {
                    return@postDelayed
                }

                activePlayer.volume =
                    1f

                activePlayer.play()
            },
            GAPLESS_DISABLED_PAUSE_MS
        )
    }

    private fun applyReplayGainToPrimary(
        mediaItem: MediaItem
    ) {
        applyReplayGain(
            mediaItem =
                mediaItem,
            processor =
                primaryGainProcessor,
            stillRelevant = {
                player
                    ?.currentMediaItem
                    ?.mediaId ==
                        mediaItem.mediaId
            }
        )
    }

    private fun applyReplayGainToCrossfade(
        mediaItem: MediaItem
    ) {
        applyReplayGain(
            mediaItem =
                mediaItem,
            processor =
                crossfadeGainProcessor,
            stillRelevant = {
                crossfadePlayer
                    ?.currentMediaItem
                    ?.mediaId ==
                        mediaItem.mediaId
            }
        )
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

    private fun isQueueContinuationEnabled():
            Boolean {
        return cachedQueueContinuationEnabled
    }

    private fun maybeAppendContinuationItems(
        currentPlayer: Player
    ) {
        if (
            currentPlayer !== player ||
            !isQueueContinuationEnabled() ||
            currentPlayer.repeatMode !=
            Player.REPEAT_MODE_OFF ||
            currentPlayer.mediaItemCount == 0 ||
            currentPlayer
                .getNextMediaItemIndex() !=
            C.INDEX_UNSET ||
            continuationRequestInFlight
        ) {
            return
        }

        continuationRequestInFlight =
            true

        Futures.addCallback(
            getLibraryFuture(),
            object :
                FutureCallback<
                        List<MediaItem>
                        > {
                override fun onSuccess(
                    result:
                    List<MediaItem>?
                ) {
                    mainHandler.post {
                        continuationRequestInFlight =
                            false

                        val activePlayer =
                            player

                        if (
                            activePlayer == null ||
                            activePlayer !==
                            currentPlayer
                        ) {
                            return@post
                        }

                        appendContinuationItems(
                            currentPlayer =
                                activePlayer,
                            library =
                                result.orEmpty()
                        )
                    }
                }

                override fun onFailure(
                    throwable: Throwable
                ) {
                    mainHandler.post {
                        continuationRequestInFlight =
                            false
                    }
                }
            },
            MoreExecutors
                .directExecutor()
        )
    }

    private fun appendContinuationItems(
        currentPlayer: Player,
        library: List<MediaItem>
    ) {
        if (
            !isQueueContinuationEnabled() ||
            currentPlayer.repeatMode !=
            Player.REPEAT_MODE_OFF ||
            currentPlayer.mediaItemCount == 0 ||
            currentPlayer
                .getNextMediaItemIndex() !=
            C.INDEX_UNSET ||
            library.isEmpty()
        ) {
            return
        }

        val queuedMediaIds =
            buildSet {
                for (
                index in
                0 until
                        currentPlayer
                            .mediaItemCount
                ) {
                    currentPlayer
                        .getMediaItemAt(
                            index
                        )
                        .mediaId
                        .takeIf {
                            it.isNotBlank()
                        }
                        ?.let {
                            add(it)
                        }
                }
            }

        val currentMediaId =
            currentPlayer
                .currentMediaItem
                ?.mediaId
                .orEmpty()

        val currentLibraryIndex =
            library.indexOfFirst {
                    mediaItem ->
                mediaItem.mediaId ==
                        currentMediaId
            }

        val orderedLibrary =
            if (
                currentLibraryIndex >= 0
            ) {
                library.drop(
                    currentLibraryIndex + 1
                ) +
                        library.take(
                            currentLibraryIndex + 1
                        )
            } else {
                library
            }

        val continuationItems =
            orderedLibrary
                .asSequence()
                .filter {
                        mediaItem ->
                    mediaItem.mediaId
                        .isNotBlank() &&
                            mediaItem.mediaId !in
                            queuedMediaIds
                }
                .take(
                    QUEUE_CONTINUATION_BATCH_SIZE
                )
                .map {
                        mediaItem ->
                    addProviderArtworkUri(
                        mediaItem
                    )
                }
                .toList()

        if (
            continuationItems.isEmpty()
        ) {
            return
        }

        val playbackWasEnded =
            currentPlayer.playbackState ==
                    Player.STATE_ENDED

        val shouldResumePlayback =
            currentPlayer.playWhenReady

        currentPlayer.addMediaItems(
            continuationItems
        )

        if (
            playbackWasEnded &&
            currentPlayer
                .getNextMediaItemIndex() !=
            C.INDEX_UNSET
        ) {
            currentPlayer
                .seekToNextMediaItem()

            currentPlayer.prepare()

            if (
                shouldResumePlayback
            ) {
                currentPlayer.play()
            }
        }
    }

    private fun getLibraryFuture():
            ListenableFuture<List<MediaItem>> {
        synchronized(
            libraryLock
        ) {
            if (libraryLoaded) {
                return Futures
                    .immediateFuture(
                        cachedLibrary
                    )
            }

            libraryLoadFuture
                ?.let { activeFuture ->
                    return activeFuture
                }

            val newFuture =
                SettableFuture
                    .create<List<MediaItem>>()

            libraryLoadFuture =
                newFuture

            serviceScope.launch {
                runCatching {
                    libraryLoader
                        .scanMediaItems()
                        .map { mediaItem ->
                            mediaItem
                                .buildUpon()
                                .setMediaMetadata(
                                    mediaItem
                                        .mediaMetadata
                                        .buildUpon()
                                        .setIsBrowsable(
                                            false
                                        )
                                        .setIsPlayable(
                                            true
                                        )
                                        .build()
                                )
                                .build()
                        }
                }.onSuccess { mediaItems ->
                    synchronized(
                        libraryLock
                    ) {
                        cachedLibrary =
                            mediaItems

                        libraryLoaded =
                            true

                        libraryLoadFuture =
                            null
                    }

                    newFuture.set(
                        mediaItems
                    )
                }.onFailure { error ->
                    synchronized(
                        libraryLock
                    ) {
                        libraryLoadFuture =
                            null
                    }

                    newFuture.setException(
                        error
                    )
                }
            }

            return newFuture
        }
    }

    private fun decorateItemsWithProviderArtwork(
        mediaItems: List<MediaItem>
    ): ListenableFuture<List<MediaItem>> {
        return Futures.immediateFuture(
            mediaItems.map { mediaItem ->
                addProviderArtworkUri(
                    mediaItem
                )
            }
        )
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

            return Futures.transformAsync(
                getLibraryFuture(),
                { library ->
                    val safePage =
                        page.coerceAtLeast(
                            0
                        )

                    val safePageSize =
                        pageSize
                            .coerceAtLeast(
                                1
                            )

                    val startLong =
                        safePage.toLong() *
                                safePageSize
                                    .toLong()

                    val startIndex =
                        startLong
                            .coerceAtMost(
                                library.size
                                    .toLong()
                            )
                            .toInt()

                    val endIndex =
                        (
                                startIndex.toLong() +
                                        safePageSize
                                            .toLong()
                                )
                            .coerceAtMost(
                                library.size
                                    .toLong()
                            )
                            .toInt()

                    Futures.transform(
                        decorateItemsWithProviderArtwork(
                            library.subList(
                                startIndex,
                                endIndex
                            )
                        ),
                        { decoratedItems ->
                            LibraryResult
                                .ofItemList(
                                    ImmutableList.copyOf(
                                        decoratedItems
                                    ),
                                    params
                                )
                        },
                        MoreExecutors
                            .directExecutor()
                    )
                },
                MoreExecutors
                    .directExecutor()
            )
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

            return Futures.transformAsync(
                getLibraryFuture(),
                { library ->
                    val matchingItem =
                        library
                            .firstOrNull {
                                it.mediaId ==
                                        mediaId
                            }

                    if (
                        matchingItem != null
                    ) {
                        Futures.transform(
                            decorateItemsWithProviderArtwork(
                                listOf(
                                    matchingItem
                                )
                            ),
                            { decoratedItems ->
                                LibraryResult.ofItem(
                                    decoratedItems.first(),
                                    null
                                )
                            },
                            MoreExecutors
                                .directExecutor()
                        )
                    } else {
                        Futures.immediateFuture(
                            LibraryResult.ofItem(
                                MediaItem.Builder()
                                    .setMediaId(
                                        mediaId
                                    )
                                    .setMediaMetadata(
                                        MediaMetadata.Builder()
                                            .setTitle(
                                                "Unavailable song"
                                            )
                                            .setIsBrowsable(
                                                false
                                            )
                                            .setIsPlayable(
                                                false
                                            )
                                            .build()
                                    )
                                    .build(),
                                null
                            )
                        )
                    }
                },
                MoreExecutors
                    .directExecutor()
            )
        }

        override fun onAddMediaItems(
            mediaSession:
            MediaSession,
            controller:
            MediaSession.ControllerInfo,
            mediaItems:
            List<MediaItem>
        ): ListenableFuture<
                List<MediaItem>
                > {
            return Futures.transformAsync(
                getLibraryFuture(),
                { library ->
                    val resolvedItems =
                        mediaItems.mapNotNull {
                                requestedItem ->

                            library
                                .firstOrNull {
                                    it.mediaId ==
                                            requestedItem
                                                .mediaId
                                }
                        }

                    decorateItemsWithProviderArtwork(
                        resolvedItems
                    )
                },
                MoreExecutors
                    .directExecutor()
            )
        }
    }
}