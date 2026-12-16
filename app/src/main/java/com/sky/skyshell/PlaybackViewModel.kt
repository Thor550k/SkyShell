package com.sky.skyshell.playback

import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private val mainExecutor = ContextCompat.getMainExecutor(application)
    private var libraryRead = 0L
    private var initialQueuePending = false
    private var connectedBefore = false
    private var backgrounded = false
    private var released = false
    private var libraryError: String? = null

    private val catalog = MutableStateFlow<List<MediaItem>>(emptyList())
    internal val insightCatalog = catalog.asStateFlow()
    internal suspend fun insightArtwork(uri: android.net.Uri) = artworkLoader.load(uri)

    private var libraryMediaItems:
            List<MediaItem> = emptyList()

    private var libraryDurationsMs: Map<String, Long> = emptyMap()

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

    // Queue rows use playback-order indices; controller commands use timeline indices.
    private var cachedQueueTimeline: Timeline? = null
    private var cachedQueueShuffle = false
    private var cachedQueueCurrentIndex = C.INDEX_UNSET
    private var cachedQueueIndices: List<Int> = emptyList()
    private var cachedQueueModels: List<SongUiModel> = emptyList()

    private var progressJob:
            Job? = null

    private var artworkJob:
            Job? = null

    private var loadedArtworkMediaId:
            String? = null

    private val playerConnection: SkyPlayerConnection =
        SkyPlayerConnection(
            context = application,
            listener =
                object : SkyPlayerConnection.Listener {

                    override fun onConnected(
                        controller: MediaBrowser
                    ) {
                        mediaController =
                            controller

                        libraryRead++
                        libraryError = null
                        cachedQueueTimeline = null
                        readPlaybackSettings()

                        _uiState.value =
                            _uiState.value.copy(
                                isConnected = true,
                                canRetryConnection = false,
                                errorMessage = null
                            )

                        updatePlaybackState(
                            controller
                        )

                        startProgressUpdates()
                        initialQueuePending = !connectedBefore && controller.mediaItemCount == 0
                        connectedBefore = true
                        _uiState.value = _uiState.value.copy(isLoadingLibrary = true)
                        // Media3 sends the initial children notification on subscription.
                        observeResult(controller, controller.subscribe(SONGS_MEDIA_ID, null)) { result ->
                            if (result.resultCode != SessionResult.RESULT_SUCCESS) {
                                showLibraryError("Unable to subscribe to the music library.")
                            }
                        }
                    }

                    override fun onLibraryChanged(browser: MediaBrowser) {
                        readLibrary(browser)
                    }

                    override fun onSessionError(message: String) {
                        showLibraryError(message)
                    }

                    override fun onPlayerChanged(
                        controller: MediaController
                    ) {
                        if (controller.mediaItemCount > 0) initialQueuePending = false
                        updatePlaybackState(
                            controller
                        )
                    }

                    override fun onConnectionFailed(
                        error: Throwable
                    ) {
                        progressJob?.cancel()
                        libraryRead++
                        mediaController =
                            null

                        _uiState.value =
                            _uiState.value.copy(
                                isConnected = false,
                                isPlaying = false,
                                canRetryConnection = retriesExhausted(),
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

    private fun retriesExhausted() = playerConnection.exhausted

    fun retryPlaybackConnection() {
        if (released || !playerConnection.exhausted) return
        _uiState.value = _uiState.value.copy(canRetryConnection = false, errorMessage = null)
        playerConnection.connect()
    }

    fun onAppBackgrounded() {
        backgrounded = true
    }

    fun onAppForegrounded() {
        if (!backgrounded) return
        backgrounded = false
        retryPlaybackConnection()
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

        if (controller.playWhenReady && controller.playbackState != Player.STATE_ENDED &&
            controller.playbackState != Player.STATE_IDLE
        ) {
            controller.pause()
        } else {
            play()
        }
    }

    fun play() {
        val controller = mediaController ?: return
        // Only retry on an explicit user play action; do not auto-resume errors or pauses.
        if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
            controller.prepare()
        }
        controller.play()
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

    private fun readPlaybackSettings() {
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

        _uiState.value =
            _uiState.value.copy(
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

    fun playQueueItem(index: Int) {
        val controller = mediaController ?: return
        val playerIndex = resolveDisplayedIndex(controller, index) ?: return
        if (!controller.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)) return

        requestPlayback(controller, controller.getMediaItemAt(playerIndex).mediaId, playerIndex)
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

        requestPlayback(controller, mediaId, queueIndex = null)
    }

    internal fun playCollection(keys: List<String>, shuffle: Boolean, done: (Boolean) -> Unit) {
        val controller = mediaController
        if (controller == null || !controller.isSessionCommandAvailable(playCollectionCommand) ||
            !controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)
        ) return done(false)
        val args = Bundle().apply {
            putStringArrayList("recordings", ArrayList(keys))
            putBoolean("shuffle", shuffle)
        }
        val result = controller.sendCustomCommand(playCollectionCommand, args)
        result.addListener({
            done(controller === mediaController && controller.isConnected &&
                runCatching { result.get().resultCode == SessionResult.RESULT_SUCCESS }.getOrDefault(false))
        }, mainExecutor)
    }

    private fun requestPlayback(controller: MediaController, mediaId: String, queueIndex: Int?) {
        libraryError = null
        val command = if (queueIndex == null) playLibraryCommand else playQueueCommand
        val args = Bundle().apply {
            putString("mediaId", mediaId)
            if (queueIndex != null) putInt("queueIndex", queueIndex)
        }
        observeResult(controller, controller.sendCustomCommand(command, args)) { result ->
            // A more recent transport command intentionally canceled this selection.
            if (result.resultCode == SessionResult.RESULT_ERROR_INVALID_STATE) return@observeResult
            if (result.resultCode < 0 && libraryError == null) {
                showLibraryError("This recording is unavailable. Rescan the music library.")
            }
        }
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

        val mediaItem = libraryMediaItems.firstOrNull { it.mediaId == mediaId }
        if (mediaItem == null) {
            showLibraryError("This recording is unavailable. Rescan the music library.")
            return
        }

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

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return
        if (fromIndex == toIndex) return

        val from = resolveDisplayedIndex(controller, fromIndex) ?: return
        val to = resolveDisplayedIndex(controller, toIndex) ?: return
        val current = controller.currentMediaItemIndex
        if (from == current || to == current ||
            (from < current && to > current) ||
            (from > current && to < current)
        ) return

        // Native playlist moves do not reliably reorder ExoPlayer's shuffle order.
        // Guard this until the service supports an explicit shuffled-order edit.
        if (controller.shuffleModeEnabled) {
            android.util.Log.d("SkyShellPlayback", "Shuffled queue reorder requires service support")
            return
        }

        controller.moveMediaItem(from, to)
        updatePlaybackState(controller)
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return
        val playerIndex = resolveDisplayedIndex(controller, index) ?: return
        if (playerIndex == controller.currentMediaItemIndex) return

        controller.removeMediaItem(playerIndex)
        updatePlaybackState(controller)
    }

    fun clearAfterCurrent() {
        val controller = mediaController ?: return
        if (!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return
        if (!controller.isSessionCommandAvailable(clearUpNextCommand)) return
        // The service suppresses continuation before removing the actual upcoming windows.
        controller.sendCustomCommand(clearUpNextCommand, android.os.Bundle.EMPTY)
    }

    fun refreshLibrary() {
        val controller = mediaController ?: return
        val request = ++libraryRead
        libraryError = null
        _uiState.value = _uiState.value.copy(isLoadingLibrary = true, errorMessage = null)
        val response = controller.sendCustomCommand(refreshLibraryCommand, Bundle.EMPTY)
        // Success is delivered to all subscribed browsers, including this one.
        observeResult(controller, response, request) { result ->
            if (result.resultCode != SessionResult.RESULT_SUCCESS) {
                showLibraryError("Unable to refresh the music library.")
            }
        }
    }

    private fun readLibrary(browser: MediaBrowser) {
        val request = ++libraryRead
        val children = browser.getChildren(SONGS_MEDIA_ID, 0, Int.MAX_VALUE, null)
        observeResult(browser, children, request) { result ->
            val items = result.value
            if (items == null || result.resultCode != SessionResult.RESULT_SUCCESS) {
                showLibraryError("Unable to load the music library.")
                return@observeResult
            }
            libraryError = null
            libraryMediaItems = items
            catalog.value = items
            // A rescan updates row durations without replacing the player's existing windows.
            libraryDurationsMs = items.associate { it.mediaId to it.displayDurationMs() }
            cachedQueueTimeline = null
            // Only the initial connection may cue an empty player. Later refreshes
            // update the catalog even if the user has since emptied the queue.
            val cue = initialQueuePending && browser.mediaItemCount == 0 && !browser.playWhenReady
            initialQueuePending = false
            if (cue && items.isNotEmpty() &&
                browser.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)
            ) {
                browser.setMediaItems(items, 0, 0L)
                browser.prepare()
            }
            _uiState.value = _uiState.value.copy(
                isLoadingLibrary = false,
                librarySize = items.size,
                library = rebuildLibraryCache(browser.currentMediaItem?.mediaId),
                errorMessage = null
            )
            updatePlaybackState(browser)
        }
    }

    private fun <T> observeResult(
        controller: MediaController,
        future: ListenableFuture<T>,
        read: Long? = null,
        accept: (T) -> Unit
    ) {
        future.addListener({
            if (controller !== mediaController || !controller.isConnected ||
                (read != null && read != libraryRead)
            ) return@addListener
            val result = try {
                future.get()
            } catch (error: Exception) {
                showLibraryError("Unable to access the music library.")
                return@addListener
            }
            accept(result)
        }, mainExecutor)
    }

    private fun showLibraryError(message: String) {
        libraryError = message
        _uiState.value = _uiState.value.copy(isLoadingLibrary = false, errorMessage = message)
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

        val playerIndex = if (controller.mediaItemCount > 0) {
            controller.currentMediaItemIndex
        } else {
            C.INDEX_UNSET
        }
        val queue = buildQueue(controller, playerIndex)
        val currentIndex = cachedQueueIndices.indexOf(playerIndex)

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
                        ?.let { classifyPrimaryFailure(it.errorCode, it.cause).message }
                        ?: libraryError
            )

        loadArtworkFor(
            currentItem
        )
    }

    private fun MediaItem.displayDurationMs(): Long =
        mediaMetadata.durationMs?.takeIf { it > 0L } ?: 0L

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
                durationMs = mediaItem.displayDurationMs(),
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

    /** Read a single finite pass through the player's actual playback order. */
    private fun readQueueOrder(controller: MediaController): List<Int> {
        if (!controller.isCommandAvailable(Player.COMMAND_GET_TIMELINE)) return emptyList()
        val timeline = controller.currentTimeline
        val count = controller.mediaItemCount
        if (count == 0 || timeline.windowCount != count) return emptyList()
        val shuffle = controller.shuffleModeEnabled
        if (!shuffle) return (0 until count).toList()

        val indices = ArrayList<Int>(count)
        val seen = BooleanArray(count)
        var index = timeline.getFirstWindowIndex(true)
        while (index in 0 until count && !seen[index]) {
            indices.add(index)
            seen[index] = true
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        // Never substitute playlist order for an incomplete shuffled timeline.
        return if (indices.size == count) indices else emptyList()
    }

    private fun resolveDisplayedIndex(controller: MediaController, index: Int): Int? {
        if (!controller.isCommandAvailable(Player.COMMAND_GET_TIMELINE)) return null
        val playerIndex = cachedQueueIndices.getOrNull(index) ?: return null
        if (playerIndex !in 0 until controller.mediaItemCount) return null
        if (controller.currentTimeline !== cachedQueueTimeline ||
            controller.shuffleModeEnabled != cachedQueueShuffle
        ) {
            // A stale row must never operate on a different track.
            if (readQueueOrder(controller) != cachedQueueIndices) return null
            val expected = cachedQueueModels.getOrNull(index)?.mediaId ?: return null
            val actual = controller.getMediaItemAt(playerIndex).mediaId.ifBlank { playerIndex.toString() }
            if (expected != actual) return null
        }
        return playerIndex
    }

    private fun buildQueue(
        controller: MediaController,
        currentIndex: Int
    ): List<SongUiModel> {
        val timeline = controller.currentTimeline
        val shuffle = controller.shuffleModeEnabled
        if (timeline === cachedQueueTimeline && shuffle == cachedQueueShuffle &&
            cachedQueueIndices.size == controller.mediaItemCount
        ) {
            if (currentIndex == cachedQueueCurrentIndex) return cachedQueueModels
            cachedQueueModels = cachedQueueModels.mapIndexed { row, song ->
                val isCurrent = cachedQueueIndices[row] == currentIndex
                if (song.isCurrent == isCurrent) song else song.copy(isCurrent = isCurrent)
            }
            cachedQueueCurrentIndex = currentIndex
            return cachedQueueModels
        }
        val indices = readQueueOrder(controller)
        val models = indices.map { index ->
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
                durationMs = libraryDurationsMs[mediaItem.mediaId] ?: mediaItem.displayDurationMs(),
                isCurrent =
                    index == currentIndex,
                artworkUri =
                    metadata.artworkUri
                        ?.toString()
            )
        }
        cachedQueueTimeline = timeline
        cachedQueueShuffle = shuffle
        cachedQueueCurrentIndex = currentIndex
        cachedQueueIndices = indices
        cachedQueueModels = models
        return models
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
        released = true
        libraryRead++
        progressJob?.cancel()
        artworkJob?.cancel()

        playerConnection.release()
        artworkLoader.clear()

        mediaController =
            null

        super.onCleared()
    }
}
