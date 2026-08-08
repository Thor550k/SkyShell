package com.sky.skyshell.playback

import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.sky.skyshell.library.SkyLibraryLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PLAYBACK_PREFERENCES =
    "skyshell_playback_preferences"

private const val SHUFFLE_ENABLED_KEY =
    "shuffle_enabled"

private const val REPEAT_MODE_KEY =
    "repeat_mode"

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

class PlaybackViewModel(
    application: android.app.Application
) : AndroidViewModel(application) {

    private val _uiState =
        MutableStateFlow(
            PlaybackUiState()
        )

    val uiState: StateFlow<PlaybackUiState> =
        _uiState.asStateFlow()

    private val _artworkCacheStats =
        MutableStateFlow(
            ArtworkCacheStats(
                itemCount = 0,
                currentSizeKilobytes = 0,
                maxSizeKilobytes = 0
            )
        )

    val artworkCacheStats:
            StateFlow<ArtworkCacheStats> =
        _artworkCacheStats.asStateFlow()

    private val artworkLoader =
        ArtworkLoader(application)

    private val libraryLoader =
        SkyLibraryLoader(application)

    private var libraryMediaItems:
            List<MediaItem> = emptyList()

    private var cachedLibraryUiModels:
            List<SongUiModel> = emptyList()

    private var cachedLibraryCurrentMediaId:
            String? = null

    private val playbackPreferences =
        application.getSharedPreferences(
            PLAYBACK_PREFERENCES,
            Context.MODE_PRIVATE
        )

    private var mediaController:
            MediaController? = null

    private var progressJob:
            Job? = null

    private var artworkJob:
            Job? = null

    private var loadedArtworkMediaId:
            String? = null

    private var libraryLoadStarted =
        false

    private val playerConnection =
        SkyPlayerConnection(
            context = application,
            listener =
                object : SkyPlayerConnection.Listener {

                    override fun onConnected(
                        controller: MediaController
                    ) {
                        mediaController =
                            controller

                        restorePlaybackModes(
                            controller
                        )

                        _uiState.value =
                            _uiState.value.copy(
                                isConnected = true,
                                errorMessage = null
                            )

                        updatePlaybackState(
                            controller
                        )

                        startProgressUpdates()
                        loadLibraryOnce()
                    }

                    override fun onPlayerChanged(
                        controller: MediaController
                    ) {
                        updatePlaybackState(
                            controller
                        )
                    }

                    override fun onConnectionFailed(
                        error: Throwable
                    ) {
                        mediaController =
                            null

                        _uiState.value =
                            _uiState.value.copy(
                                isConnected = false,
                                isLoadingLibrary = false,
                                errorMessage =
                                    error.message
                                        ?: "Unable to connect to playback service."
                            )
                    }
                }
        )

    init {
        refreshArtworkCacheStats()
        playerConnection.connect()
    }

    fun refreshArtworkCacheStats() {
        _artworkCacheStats.value =
            artworkLoader.cacheStats()
    }

    fun clearArtworkCache() {
        artworkLoader.clear()
        refreshArtworkCacheStats()
    }

    fun playPause() {
        val controller =
            mediaController ?: return

        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun play() {
        mediaController?.play()
    }

    fun pause() {
        mediaController?.pause()
    }

    fun skipToNext() {
        mediaController
            ?.seekToNextMediaItem()
    }

    fun skipToPrevious() {
        mediaController
            ?.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        val controller =
            mediaController ?: return

        setShuffleEnabled(
            !controller.shuffleModeEnabled
        )
    }

    fun setShuffleEnabled(
        enabled: Boolean
    ) {
        val controller =
            mediaController ?: return

        controller.shuffleModeEnabled =
            enabled

        playbackPreferences
            .edit()
            .putBoolean(
                SHUFFLE_ENABLED_KEY,
                enabled
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                isShuffleEnabled = enabled
            )

        updatePlaybackState(
            controller
        )
    }

    fun cycleRepeatMode() {
        val controller =
            mediaController ?: return

        val nextMode =
            when (
                normalizeRepeatMode(
                    controller.repeatMode
                )
            ) {
                Player.REPEAT_MODE_OFF ->
                    Player.REPEAT_MODE_ALL

                Player.REPEAT_MODE_ALL ->
                    Player.REPEAT_MODE_ONE

                else ->
                    Player.REPEAT_MODE_OFF
            }

        setRepeatMode(
            nextMode
        )
    }

    fun setRepeatMode(
        repeatMode: Int
    ) {
        val controller =
            mediaController ?: return

        val safeRepeatMode =
            normalizeRepeatMode(
                repeatMode
            )

        controller.repeatMode =
            safeRepeatMode

        playbackPreferences
            .edit()
            .putInt(
                REPEAT_MODE_KEY,
                safeRepeatMode
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                repeatMode =
                    safeRepeatMode
            )

        updatePlaybackState(
            controller
        )
    }

    fun setQueueContinuationEnabled(
        enabled: Boolean
    ) {
        playbackPreferences
            .edit()
            .putBoolean(
                QUEUE_CONTINUATION_ENABLED_KEY,
                enabled
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                queueContinuationEnabled =
                    enabled
            )
    }

    fun setGaplessPlaybackEnabled(
        enabled: Boolean
    ) {
        playbackPreferences
            .edit()
            .putBoolean(
                GAPLESS_PLAYBACK_ENABLED_KEY,
                enabled
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                gaplessPlaybackEnabled =
                    enabled
            )
    }

    fun setCrossfadeEnabled(
        enabled: Boolean
    ) {
        playbackPreferences
            .edit()
            .putBoolean(
                CROSSFADE_ENABLED_KEY,
                enabled
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                crossfadeEnabled =
                    enabled
            )
    }

    fun setCrossfadeDurationMs(
        durationMs: Long
    ) {
        val safeDurationMs =
            durationMs.coerceIn(
                MIN_CROSSFADE_DURATION_MS,
                MAX_CROSSFADE_DURATION_MS
            )

        playbackPreferences
            .edit()
            .putLong(
                CROSSFADE_DURATION_MS_KEY,
                safeDurationMs
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                crossfadeDurationMs =
                    safeDurationMs
            )
    }

    fun setReplayGainMode(
        mode: ReplayGainMode
    ) {
        playbackPreferences
            .edit()
            .putString(
                REPLAY_GAIN_MODE_KEY,
                mode.name
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                replayGainMode =
                    mode
            )
    }

    fun setPreventReplayGainClipping(
        enabled: Boolean
    ) {
        playbackPreferences
            .edit()
            .putBoolean(
                PREVENT_REPLAY_GAIN_CLIPPING_KEY,
                enabled
            )
            .apply()

        _uiState.value =
            _uiState.value.copy(
                preventReplayGainClipping =
                    enabled
            )
    }

    private fun restorePlaybackModes(
        controller: MediaController
    ) {
        val savedShuffleEnabled =
            playbackPreferences
                .getBoolean(
                    SHUFFLE_ENABLED_KEY,
                    false
                )

        val savedRepeatMode =
            normalizeRepeatMode(
                playbackPreferences
                    .getInt(
                        REPEAT_MODE_KEY,
                        Player.REPEAT_MODE_OFF
                    )
            )

        val savedQueueContinuationEnabled =
            playbackPreferences
                .getBoolean(
                    QUEUE_CONTINUATION_ENABLED_KEY,
                    false
                )

        val savedGaplessPlaybackEnabled =
            playbackPreferences
                .getBoolean(
                    GAPLESS_PLAYBACK_ENABLED_KEY,
                    true
                )

        val savedCrossfadeEnabled =
            playbackPreferences
                .getBoolean(
                    CROSSFADE_ENABLED_KEY,
                    false
                )

        val savedCrossfadeDurationMs =
            playbackPreferences
                .getLong(
                    CROSSFADE_DURATION_MS_KEY,
                    DEFAULT_CROSSFADE_DURATION_MS
                )
                .coerceIn(
                    MIN_CROSSFADE_DURATION_MS,
                    MAX_CROSSFADE_DURATION_MS
                )

        val savedReplayGainMode =
            normalizeReplayGainMode(
                playbackPreferences
                    .getString(
                        REPLAY_GAIN_MODE_KEY,
                        ReplayGainMode.OFF.name
                    )
            )

        val savedPreventReplayGainClipping =
            playbackPreferences
                .getBoolean(
                    PREVENT_REPLAY_GAIN_CLIPPING_KEY,
                    true
                )

        controller.shuffleModeEnabled =
            savedShuffleEnabled

        controller.repeatMode =
            savedRepeatMode

        _uiState.value =
            _uiState.value.copy(
                isShuffleEnabled =
                    savedShuffleEnabled,
                repeatMode =
                    savedRepeatMode,
                queueContinuationEnabled =
                    savedQueueContinuationEnabled,
                gaplessPlaybackEnabled =
                    savedGaplessPlaybackEnabled,
                crossfadeEnabled =
                    savedCrossfadeEnabled,
                crossfadeDurationMs =
                    savedCrossfadeDurationMs,
                replayGainMode =
                    savedReplayGainMode,
                preventReplayGainClipping =
                    savedPreventReplayGainClipping
            )
    }

    private fun normalizeRepeatMode(
        repeatMode: Int
    ): Int {
        return when (repeatMode) {
            Player.REPEAT_MODE_ONE ->
                Player.REPEAT_MODE_ONE

            Player.REPEAT_MODE_ALL ->
                Player.REPEAT_MODE_ALL

            else ->
                Player.REPEAT_MODE_OFF
        }
    }

    private fun normalizeReplayGainMode(
        value: String?
    ): ReplayGainMode {
        return runCatching {
            ReplayGainMode.valueOf(
                value.orEmpty()
            )
        }.getOrDefault(
            ReplayGainMode.OFF
        )
    }

    fun seekTo(
        positionMs: Long
    ) {
        val controller =
            mediaController ?: return

        val safeDuration =
            controller.duration
                .takeIf {
                    it != C.TIME_UNSET &&
                            it > 0L
                }

        val safePosition =
            if (safeDuration != null) {
                positionMs.coerceIn(
                    0L,
                    safeDuration
                )
            } else {
                positionMs
                    .coerceAtLeast(0L)
            }

        controller.seekTo(
            safePosition
        )

        _uiState.value =
            _uiState.value.copy(
                positionMs =
                    safePosition
            )
    }

    fun playQueueItem(
        index: Int
    ) {
        val controller =
            mediaController ?: return

        if (
            index !in
            0 until controller.mediaItemCount
        ) {
            return
        }

        controller.seekToDefaultPosition(
            index
        )

        controller.play()
    }

    fun playLibraryItem(
        mediaId: String
    ) {
        val controller =
            mediaController ?: return

        if (
            !controller.isCommandAvailable(
                Player.COMMAND_CHANGE_MEDIA_ITEMS
            )
        ) {
            return
        }

        val selectedIndex =
            libraryMediaItems
                .indexOfFirst { mediaItem ->
                    mediaItem.mediaId ==
                            mediaId
                }

        if (selectedIndex < 0) {
            return
        }

        controller.setMediaItems(
            libraryMediaItems,
            selectedIndex,
            0L
        )

        controller.prepare()
        controller.play()

        updatePlaybackState(
            controller
        )
    }

    fun addLibraryItemToQueue(
        mediaId: String
    ) {
        val controller =
            mediaController ?: return

        if (
            !controller.isCommandAvailable(
                Player.COMMAND_CHANGE_MEDIA_ITEMS
            )
        ) {
            return
        }

        val mediaItem =
            libraryMediaItems
                .firstOrNull { item ->
                    item.mediaId ==
                            mediaId
                }
                ?: return

        val alreadyQueued =
            (0 until controller.mediaItemCount)
                .any { index ->
                    controller
                        .getMediaItemAt(
                            index
                        )
                        .mediaId ==
                            mediaId
                }

        if (alreadyQueued) {
            return
        }

        controller.addMediaItem(
            mediaItem
        )

        if (
            controller.playbackState ==
            Player.STATE_IDLE
        ) {
            controller.prepare()
        }

        updatePlaybackState(
            controller
        )
    }

    fun moveQueueItem(
        fromIndex: Int,
        toIndex: Int
    ) {
        val controller =
            mediaController ?: return

        if (
            !controller.isCommandAvailable(
                Player.COMMAND_CHANGE_MEDIA_ITEMS
            )
        ) {
            return
        }

        val itemCount =
            controller.mediaItemCount

        if (
            fromIndex !in
            0 until itemCount ||
            toIndex !in
            0 until itemCount ||
            fromIndex == toIndex
        ) {
            return
        }

        val currentIndex =
            controller.currentMediaItemIndex

        val crossesCurrentItem =
            currentIndex >= 0 &&
                    (
                            fromIndex < currentIndex &&
                                    toIndex > currentIndex ||
                                    fromIndex > currentIndex &&
                                    toIndex < currentIndex
                            )

        if (
            fromIndex == currentIndex ||
            toIndex == currentIndex ||
            crossesCurrentItem
        ) {
            return
        }

        controller.moveMediaItem(
            fromIndex,
            toIndex
        )

        updatePlaybackState(
            controller
        )
    }

    fun removeQueueItem(
        index: Int
    ) {
        val controller =
            mediaController ?: return

        if (
            !controller.isCommandAvailable(
                Player.COMMAND_CHANGE_MEDIA_ITEMS
            )
        ) {
            return
        }

        if (
            index !in
            0 until controller.mediaItemCount
        ) {
            return
        }

        if (
            index ==
            controller.currentMediaItemIndex
        ) {
            return
        }

        controller.removeMediaItem(
            index
        )

        updatePlaybackState(
            controller
        )
    }

    fun clearAfterCurrent() {
        val controller =
            mediaController ?: return

        if (
            !controller.isCommandAvailable(
                Player.COMMAND_CHANGE_MEDIA_ITEMS
            )
        ) {
            return
        }

        val currentIndex =
            controller.currentMediaItemIndex

        if (
            currentIndex < 0 ||
            currentIndex >=
            controller.mediaItemCount
        ) {
            return
        }

        val firstIndexToRemove =
            currentIndex + 1

        if (
            firstIndexToRemove >=
            controller.mediaItemCount
        ) {
            return
        }

        controller.removeMediaItems(
            firstIndexToRemove,
            controller.mediaItemCount
        )

        updatePlaybackState(
            controller
        )
    }

    fun refreshLibrary() {
        if (mediaController == null) {
            return
        }

        libraryLoadStarted =
            false

        loadLibraryOnce(
            replaceQueue = false
        )
    }

    private fun loadLibraryOnce(
        replaceQueue: Boolean = false
    ) {
        val controller =
            mediaController ?: return

        if (libraryLoadStarted) {
            return
        }

        libraryLoadStarted =
            true

        viewModelScope.launch {
            _uiState.value =
                _uiState.value.copy(
                    isLoadingLibrary = true,
                    errorMessage = null
                )

            try {
                val scannedItems =
                    withContext(
                        Dispatchers.IO
                    ) {
                        libraryLoader
                            .scanMediaItems()
                    }

                libraryMediaItems =
                    scannedItems

                val currentMediaId =
                    controller
                        .currentMediaItem
                        ?.mediaId

                val shouldReplaceQueue =
                    replaceQueue ||
                            controller.mediaItemCount == 0

                if (
                    shouldReplaceQueue &&
                    scannedItems.isNotEmpty() &&
                    controller.isCommandAvailable(
                        Player.COMMAND_CHANGE_MEDIA_ITEMS
                    )
                ) {
                    val restoredIndex =
                        currentMediaId
                            ?.let { mediaId ->
                                scannedItems
                                    .indexOfFirst {
                                        it.mediaId ==
                                                mediaId
                                    }
                            }
                            ?.takeIf {
                                it >= 0
                            }
                            ?: 0

                    controller.setMediaItems(
                        scannedItems,
                        restoredIndex,
                        0L
                    )

                    controller.prepare()
                }

                val updatedCurrentMediaId =
                    controller
                        .currentMediaItem
                        ?.mediaId

                _uiState.value =
                    _uiState.value.copy(
                        isLoadingLibrary = false,
                        librarySize =
                            scannedItems.size,
                        library =
                            rebuildLibraryCache(
                                currentMediaId =
                                    updatedCurrentMediaId
                            ),
                        errorMessage = null
                    )

                updatePlaybackState(
                    controller
                )
            } catch (
                cancellation:
                CancellationException
            ) {
                throw cancellation
            } catch (error: Exception) {
                libraryLoadStarted =
                    false

                _uiState.value =
                    _uiState.value.copy(
                        isLoadingLibrary = false,
                        errorMessage =
                            error.message
                                ?: "Unable to load music library."
                    )
            }
        }
    }

    private fun updatePlaybackState(
        controller: MediaController
    ) {
        val currentItem =
            controller.currentMediaItem

        val metadata =
            controller.mediaMetadata

        val duration =
            controller.duration
                .takeIf {
                    it != C.TIME_UNSET &&
                            it > 0L
                }
                ?: 0L

        val position =
            controller.currentPosition
                .coerceAtLeast(0L)

        val currentIndex =
            if (
                controller.mediaItemCount > 0
            ) {
                controller.currentMediaItemIndex
            } else {
                -1
            }

        val queue =
            buildQueue(
                controller =
                    controller,
                currentIndex =
                    currentIndex
            )

        val library =
            libraryUiModelsFor(
                currentMediaId =
                    currentItem?.mediaId
            )

        val shuffleEnabled =
            controller.shuffleModeEnabled

        val repeatMode =
            normalizeRepeatMode(
                controller.repeatMode
            )

        val previousState =
            _uiState.value

        if (
            previousState.isShuffleEnabled !=
            shuffleEnabled ||
            previousState.repeatMode !=
            repeatMode
        ) {
            playbackPreferences
                .edit()
                .putBoolean(
                    SHUFFLE_ENABLED_KEY,
                    shuffleEnabled
                )
                .putInt(
                    REPEAT_MODE_KEY,
                    repeatMode
                )
                .apply()
        }

        _uiState.value =
            previousState.copy(
                isConnected = true,
                library =
                    library,
                queue =
                    queue,
                librarySize =
                    libraryMediaItems.size,
                currentIndex =
                    currentIndex,
                title =
                    metadata.title
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: if (
                            currentItem != null
                        ) {
                            "Unknown title"
                        } else {
                            "No music selected"
                        },
                artist =
                    metadata.artist
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: metadata
                            .albumArtist
                            ?.toString()
                            ?.takeIf {
                                it.isNotBlank()
                            }
                        ?: if (
                            currentItem != null
                        ) {
                            "Unknown artist"
                        } else {
                            "Choose something from your SkyShell library"
                        },
                album =
                    metadata.albumTitle
                        ?.toString()
                        .orEmpty(),
                isPlaying =
                    controller.isPlaying,
                isShuffleEnabled =
                    shuffleEnabled,
                repeatMode =
                    repeatMode,
                positionMs =
                    position,
                durationMs =
                    duration,
                errorMessage =
                    controller.playerError
                        ?.message
            )

        loadArtworkFor(
            currentItem
        )
    }

    private fun buildLibraryUiModels(
        mediaItems: List<MediaItem>,
        currentMediaId: String?
    ): List<SongUiModel> {
        return mediaItems.mapIndexed {
                index,
                mediaItem ->

            val metadata =
                mediaItem.mediaMetadata

            SongUiModel(
                mediaId =
                    mediaItem.mediaId
                        .ifBlank {
                            index.toString()
                        },
                title =
                    metadata.title
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: "Unknown title",
                artist =
                    metadata.artist
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: metadata
                            .albumArtist
                            ?.toString()
                            ?.takeIf {
                                it.isNotBlank()
                            }
                        ?: "Unknown artist",
                album =
                    metadata.albumTitle
                        ?.toString()
                        .orEmpty(),
                durationMs = 0L,
                isCurrent =
                    mediaItem.mediaId ==
                            currentMediaId,
                artworkUri =
                    metadata.artworkUri
                        ?.toString()
            )
        }
    }

    private fun rebuildLibraryCache(
        currentMediaId: String?
    ): List<SongUiModel> {
        cachedLibraryUiModels =
            buildLibraryUiModels(
                mediaItems =
                    libraryMediaItems,
                currentMediaId =
                    currentMediaId
            )

        cachedLibraryCurrentMediaId =
            currentMediaId

        return cachedLibraryUiModels
    }

    private fun libraryUiModelsFor(
        currentMediaId: String?
    ): List<SongUiModel> {
        if (
            cachedLibraryUiModels.size !=
            libraryMediaItems.size
        ) {
            return rebuildLibraryCache(
                currentMediaId
            )
        }

        if (
            cachedLibraryCurrentMediaId ==
            currentMediaId
        ) {
            return cachedLibraryUiModels
        }

        cachedLibraryUiModels =
            cachedLibraryUiModels.map { song ->
                val isCurrent =
                    song.mediaId ==
                            currentMediaId

                if (
                    song.isCurrent ==
                    isCurrent
                ) {
                    song
                } else {
                    song.copy(
                        isCurrent =
                            isCurrent
                    )
                }
            }

        cachedLibraryCurrentMediaId =
            currentMediaId

        return cachedLibraryUiModels
    }

    private fun buildQueue(
        controller: MediaController,
        currentIndex: Int
    ): List<SongUiModel> {
        return List(
            controller.mediaItemCount
        ) { index ->
            val mediaItem =
                controller.getMediaItemAt(
                    index
                )

            val metadata =
                mediaItem.mediaMetadata

            SongUiModel(
                mediaId =
                    mediaItem.mediaId
                        .ifBlank {
                            index.toString()
                        },
                title =
                    metadata.title
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: "Unknown title",
                artist =
                    metadata.artist
                        ?.toString()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?: metadata
                            .albumArtist
                            ?.toString()
                            ?.takeIf {
                                it.isNotBlank()
                            }
                        ?: "Unknown artist",
                album =
                    metadata.albumTitle
                        ?.toString()
                        .orEmpty(),
                durationMs = 0L,
                isCurrent =
                    index == currentIndex,
                artworkUri =
                    metadata.artworkUri
                        ?.toString()
            )
        }
    }
    private fun loadArtworkFor(
        mediaItem: MediaItem?
    ) {
        val mediaId =
            mediaItem?.mediaId

        if (mediaItem == null) {
            loadedArtworkMediaId =
                null

            artworkJob?.cancel()

            _uiState.value =
                _uiState.value.copy(
                    albumArt = null
                )

            return
        }

        if (
            mediaId ==
            loadedArtworkMediaId
        ) {
            return
        }

        loadedArtworkMediaId =
            mediaId

        artworkJob?.cancel()

        _uiState.value =
            _uiState.value.copy(
                albumArt = null
            )

        val artworkUri =
            mediaItem.mediaMetadata
                .artworkUri

        artworkJob =
            viewModelScope.launch {
                val bitmap =
                    artworkLoader.load(
                        artworkUri
                    )

                refreshArtworkCacheStats()

                if (
                    loadedArtworkMediaId ==
                    mediaId
                ) {
                    _uiState.value =
                        _uiState.value.copy(
                            albumArt =
                                bitmap
                        )
                }
            }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()

        progressJob =
            viewModelScope.launch {
                while (isActive) {
                    val controller =
                        mediaController

                    if (controller != null) {
                        val position =
                            controller.currentPosition
                                .coerceAtLeast(0L)

                        val duration =
                            controller.duration
                                .takeIf {
                                    it != C.TIME_UNSET &&
                                            it > 0L
                                }
                                ?: 0L

                        val isPlaying =
                            controller.isPlaying

                        val isShuffleEnabled =
                            controller
                                .shuffleModeEnabled

                        val repeatMode =
                            normalizeRepeatMode(
                                controller.repeatMode
                            )

                        val previousState =
                            _uiState.value

                        if (
                            previousState.positionMs !=
                            position ||
                            previousState.durationMs !=
                            duration ||
                            previousState.isPlaying !=
                            isPlaying ||
                            previousState.isShuffleEnabled !=
                            isShuffleEnabled ||
                            previousState.repeatMode !=
                            repeatMode
                        ) {
                            _uiState.value =
                                previousState.copy(
                                    positionMs =
                                        position,
                                    durationMs =
                                        duration,
                                    isPlaying =
                                        isPlaying,
                                    isShuffleEnabled =
                                        isShuffleEnabled,
                                    repeatMode =
                                        repeatMode
                                )
                        }
                    }

                    delay(
                        if (
                            controller?.playbackState ==
                            Player.STATE_READY &&
                            controller.isPlaying
                        ) {
                            500L
                        } else {
                            1_000L
                        }
                    )
                }
            }
    }

    override fun onCleared() {
        progressJob?.cancel()
        artworkJob?.cancel()

        playerConnection.release()
        artworkLoader.clear()

        mediaController =
            null

        super.onCleared()
    }
}