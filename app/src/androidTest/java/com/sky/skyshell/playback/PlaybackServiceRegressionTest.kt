package com.sky.skyshell.playback

import com.sky.skyshell.history.EXTRA_RECORDING
import com.sky.skyshell.history.snapshot
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.provider.MediaStore
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * Exercises the service's actual decisions on Android's main looper. No service startup,
 * or persistent media changes. Only the MediaStore test creates a temporary audio file.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackServiceRegressionTest {
    @Test
    fun continuationWrapsFromLibraryEndAndKeepsManualDuplicates() = withService { service, player ->
        player.setMediaItems(listOf(track(4), track(4)), 1, 0L)
        service.append(player, (1..4).map(::track))

        assertEquals(listOf("4", "4", "1", "2", "3"), player.ids())
        assertEquals(1, player.currentMediaItemIndex)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun continuationWaitsForUpcomingEntriesAndRespectsRepeatModes() = withService { service, player ->
        val library = (1..4).map(::track)
        service.observe(player, library)
        player.setMediaItems(library.take(2), 0, 0L)
        service.append(player, library)
        assertEquals(listOf("1", "2"), player.ids())

        // Skip 1 with play intent set. A direct selection while paused leaves 1 eligible.
        player.playWhenReady = true
        player.seekToNextMediaItem()
        player.pause()
        for (mode in listOf(Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL)) {
            player.repeatMode = mode
            service.append(player, library)
            assertEquals(listOf("1", "2"), player.ids())
        }
        player.repeatMode = Player.REPEAT_MODE_OFF
        service.append(player, library)
        assertEquals(listOf("1", "2", "3", "4"), player.ids())
    }

    @Test
    fun disablingContinuationBeforeTheLibraryReturnsPreventsAnAppend() = withService { service, player ->
        player.setMediaItem(track(1))
        service.setField("cachedQueueContinuationEnabled", false)
        service.append(player, listOf(track(1), track(2)))
        assertEquals(listOf("1"), player.ids())
    }

    @Test
    fun shuffledContinuationIsReachableInThePlayerTimeline() = withService { service, player ->
        player.setMediaItems(listOf(track(2), track(4), track(1)), 1, 0L)
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(2, 0, 1), 42L))
        player.shuffleModeEnabled = true
        assertFalse(player.hasNextMediaItem())
        service.append(player, (1..5).map(::track))

        assertEquals(5, player.mediaItemCount)
        assertEquals("4", player.currentMediaItem?.mediaId)
        val timeline = player.currentTimeline
        var index = player.currentMediaItemIndex
        val upcoming = mutableListOf<String>()
        repeat(4) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
            assertTrue(index in 0 until player.mediaItemCount)
            if (it == 0) assertEquals(player.nextMediaItemIndex, index)
            upcoming.add(player.getMediaItemAt(index).mediaId)
        }
        assertEquals(setOf("1", "2", "3", "5"), upcoming.toSet())
        assertEquals(C.INDEX_UNSET, timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true))

        for (id in upcoming) {
            player.seekToNextMediaItem()
            assertEquals(id, player.currentMediaItem?.mediaId)
        }
        assertFalse(player.hasNextMediaItem())
        for (id in upcoming.dropLast(1).asReversed() + "4") {
            player.seekToPreviousMediaItem()
            assertEquals(id, player.currentMediaItem?.mediaId)
        }
    }

    @Test
    fun automaticPlaybackWrapsOnceAndStopsWithoutGrowingTheQueue() = checkPlayback(gapless = true)

    @Test
    fun intentionalGapsSurviveContinuationMovingTheCurrentWindow() = checkPlayback(gapless = false)

    private fun checkPlayback(gapless: Boolean) = withService { service, player ->
        val library = (1..5).map(::track)
        val sources = library.map { item ->
            SilenceMediaSource.Factory().setDurationUs(400_000L).createMediaSource()
                .apply { updateMediaItem(item) }
        }
        service.setField("cachedGaplessPlaybackEnabled", gapless)
        service.observe(player, library)
        player.volume = 0.42f
        val levels = mutableListOf<Float>()
        val visited = mutableListOf<String>()
        player.addListener(object : Player.Listener {
            override fun onVolumeChanged(volume: Float) {
                levels.add(volume)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.let { visited.add(it.mediaId) }
            }
        })
        player.setMediaSources(sources, 3, 0L)
        player.prepare()
        player.play()
        withTimeout(15_000L) {
            while (player.playbackState != Player.STATE_ENDED && player.playerError == null) delay(25)
        }
        player.playerError?.let { throw it }
        yield()
        assertEquals(listOf("4", "5", "1", "2", "3"), visited)
        assertEquals(Player.STATE_ENDED, player.playbackState)
        assertFalse(player.hasNextMediaItem())
        assertEquals(5, player.mediaItemCount)
        val expectedLevels = if (gapless) emptyList() else List(4) { listOf(0f, 0.42f) }.flatten()
        assertEquals(expectedLevels, levels)
    }

    @Test
    fun missingPredecessorKeepsSelectedDuplicateAndPosition() = withService { service, player ->
        // Isolate start-index resolution from automatic extension of a wrongly selected tail.
        service.setField("cachedQueueContinuationEnabled", false)
        service.observe(player, listOf(track(2), track(3)))
        service.withController(player) { controller ->
            controller.setMediaItems(listOf(track(9), track(2), track(2), track(3)), 2, 123L)
            withTimeout(5_000L) {
                while (player.mediaItemCount != 3) delay(10)
            }
            assertEquals(listOf("2", "2", "3"), player.ids())
            assertEquals("Selected recording", "2", player.currentMediaItem?.mediaId)
            assertEquals("Second occurrence", 1, player.currentMediaItemIndex)
            assertEquals(123L, player.currentPosition)
        }
    }

    @Test
    fun controllerClearsShuffledUpNextAndPreservesPrevious() = withService { service, player ->
        val library = (1..5).map(::track)
        service.observe(player, library)
        player.setMediaItems(library, 3, 0L)
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(2, 3, 1, 4, 0), 42L))
        player.shuffleModeEnabled = true
        service.withController(player) { controller ->
            assertTrue(controller.isSessionCommandAvailable(clearUpNextCommand))
            val response = controller.sendCustomCommand(clearUpNextCommand, Bundle.EMPTY)
            val result = withContext(Dispatchers.IO) { response.get(5, TimeUnit.SECONDS) }
            assertEquals(SessionResult.RESULT_SUCCESS, result.resultCode)
            service.append(player, library)
            assertEquals(listOf("3", "4"), player.ids())
            assertEquals("4", player.currentMediaItem?.mediaId)
            assertFalse(player.hasNextMediaItem())
            player.seekToPreviousMediaItem()
            assertEquals("3", player.currentMediaItem?.mediaId)
        }
    }

    @Test fun generatedCollectionValidatesAllItemsAndTraversesActualShuffle() = withService { service, player ->
        val file = java.io.File.createTempFile("phase11-", ".wav", service.cacheDir)
        try {
            file.writeTestWav(5)
            val songs = (1..4).map { song(it).buildUpon().setUri(android.net.Uri.fromFile(file)).build() }
            val keys = songs.map { it.snapshot(0).key }
            var missing = false
            service.scanner { if (missing) songs.dropLast(1) else songs }
            player.setMediaItem(track(9), 100L)
            service.withBrowser(player) { browser ->
                browser.refresh()
                val catalog = browser.getChildren(SONGS_MEDIA_ID, 0, 10, null).awaitResult().value!!
                assertEquals(keys, catalog.map { it.mediaMetadata.extras!!.getString(EXTRA_RECORDING) })
                assertEquals(listOf("9"), player.ids())
                assertFalse(player.playWhenReady)
                suspend fun request(shuffle: Boolean) = browser.sendCustomCommand(playCollectionCommand,
                    Bundle().apply {
                        putStringArrayList("recordings", ArrayList(keys))
                        putBoolean("shuffle", shuffle)
                    }).awaitResult()
                missing = true
                assertTrue(request(false).resultCode < 0)
                assertEquals(listOf("9"), player.ids())
                assertFalse(player.playWhenReady)
                missing = false
                assertEquals(SessionResult.RESULT_SUCCESS, request(true).resultCode)
                assertTrue(player.shuffleModeEnabled)
                assertTrue(player.playWhenReady)
                val timeline = player.currentTimeline
                var index = player.currentMediaItemIndex
                val seen = mutableSetOf<Int>()
                while (index != C.INDEX_UNSET) {
                    assertTrue(seen.add(index))
                    index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
                }
                assertEquals(keys.indices.toSet(), seen)
                assertEquals(SessionResult.RESULT_SUCCESS, request(false).resultCode)
                assertFalse(player.shuffleModeEnabled)
                assertEquals(listOf("1","2","3","4"), player.ids())
                player.pause()
            }
        } finally { file.delete() }
    }

    private fun song(id: Int, title: String = "Song $id") = track(id).buildUpon()
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setIsPlayable(true).setIsBrowsable(false).build()
        ).build()

    private suspend fun SkyPlaybackService.withBrowser(
        player: ExoPlayer,
        listener: MediaBrowser.Listener = object : MediaBrowser.Listener {},
        test: suspend (MediaBrowser) -> Unit
    ) = withSession(player) { session ->
        val future = MediaBrowser.Builder(this, session.token).setListener(listener).buildAsync()
        try {
            test(future.awaitResult())
        } finally {
            MediaController.releaseFuture(future)
        }
    }

    private suspend fun MediaBrowser.refresh() {
        val response = sendCustomCommand(refreshLibraryCommand, Bundle.EMPTY).awaitResult()
        assertEquals(SessionResult.RESULT_SUCCESS, response.resultCode)
    }

    @Test
    fun phoneAndBrowserShareOneScanAndSeeEditsWithoutReplacingTheQueue() = withService { service, player ->
        var scans = 0
        service.scanner {
            check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
            when (++scans) {
                1 -> listOf(song(1), song(2))
                2 -> listOf(song(1), song(2), song(3))
                3 -> listOf(song(2), song(3))
                4 -> listOf(song(2, "Retitled"), song(3))
                else -> error("Unexpected scan $scans")
            }
        }
        player.setMediaItems(listOf(track(1), track(1)), 1, 456L)
        service.withSession(player) { session ->
            val app = ControllerQueueRegressionTest.PendingBindingApplication(service.applicationContext)
            val store = ViewModelStore()
            val external = MediaBrowser.Builder(service, session.token).buildAsync()
            try {
                val browser = external.awaitResult()
                val factory = ViewModelProvider.AndroidViewModelFactory(app)
                val model = ViewModelProvider(store, factory)[PlaybackViewModel::class.java]
                // Direct the production connection at this isolated session instead of
                // creating a second, Android-managed playback service.
                val connection = model.javaClass.getDeclaredField("playerConnection")
                    .apply { isAccessible = true }.get(model) as SkyPlayerConnection
                connection.release()
                connection.javaClass.getDeclaredField("sessionToken")
                    .apply { isAccessible = true }.set(connection, session.token)
                connection.connect()

                suspend fun verify(vararg titles: String) {
                    withTimeout(5_000L) {
                        while (model.uiState.value.library.map { it.title } != titles.toList()) {
                            model.uiState.value.errorMessage?.let { error(it) }
                            delay(10)
                        }
                    }
                    assertFalse(model.uiState.value.isLoadingLibrary)
                    val songs = browser.getChildren(SONGS_MEDIA_ID, 0, Int.MAX_VALUE, null).awaitResult()
                    assertEquals(titles.toList(), songs.value!!.map { it.mediaMetadata.title.toString() })
                }

                verify("Song 1", "Song 2")
                model.refreshLibrary()
                verify("Song 1", "Song 2", "Song 3")
                model.refreshLibrary()
                verify("Song 2", "Song 3")
                model.refreshLibrary()
                verify("Retitled", "Song 3")
                assertEquals(4, scans)
                assertEquals("Retitled", browser.getItem("2").awaitResult().value!!.mediaMetadata.title)
                assertTrue(browser.getItem("1").awaitResult().resultCode < 0)
                assertEquals(listOf("1", "1"), player.ids())
                assertEquals(1, player.currentMediaItemIndex)
                assertEquals(456L, player.currentPosition)
                assertFalse(player.playWhenReady)
                model.playLibraryItem("1")
                withTimeout(5_000L) {
                    while (model.uiState.value.errorMessage == null) delay(10)
                }
                assertEquals(listOf("1", "1"), player.ids())
                assertFalse(player.playWhenReady)
                model.playLibraryItem("3")
                withTimeout(5_000L) {
                    while (player.currentMediaItem?.mediaId != "3") delay(10)
                }
                assertEquals(listOf("2", "3"), player.ids())
                assertEquals(1, player.currentMediaItemIndex)
                assertTrue(player.playWhenReady)
            } finally {
                store.clear()
                MediaController.releaseFuture(external)
            }
        }
    }

    @Test
    fun subscribedBrowserSeesNewPagesArtworkAndEmptyCatalog() = withService { service, player ->
        var contents = listOf(song(1))
        service.scanner { contents }
        val counts = mutableListOf<Int>()
        val listener = object : MediaBrowser.Listener {
            override fun onChildrenChanged(
                browser: MediaBrowser, parentId: String, itemCount: Int, params: LibraryParams?
            ) {
                if (parentId == SONGS_MEDIA_ID) counts.add(itemCount)
            }
        }
        service.withBrowser(player, listener) { browser ->
            val root = browser.getLibraryRoot(null).awaitResult().value!!
            val folder = browser.getChildren(root.mediaId, 0, 1, null).awaitResult().value!!.single()
            assertEquals(SONGS_MEDIA_ID, folder.mediaId)
            assertEquals(0, browser.subscribe(SONGS_MEDIA_ID, null).awaitResult().resultCode)
            withTimeout(5_000L) { while (counts.isEmpty()) delay(10) }
            counts.clear()
            assertEquals("1", browser.getItem("1").awaitResult().value!!.mediaId)
            contents = listOf(song(1), song(2), song(3))
            browser.refresh()
            withTimeout(5_000L) { while (counts.isEmpty()) delay(10) }
            val page = browser.getChildren(SONGS_MEDIA_ID, 1, 2, null).awaitResult().value!!
            assertEquals("3", page.single().mediaId)
            assertEquals("${service.packageName}.artwork", page.single().mediaMetadata.artworkUri?.authority)
            assertTrue(browser.getChildren(SONGS_MEDIA_ID, 2, 2, null).awaitResult().value!!.isEmpty())
            browser.setMediaItem(track(3))
            withTimeout(5_000L) { while (player.mediaItemCount == 0) delay(10) }
            assertEquals("Song 3", player.currentMediaItem!!.mediaMetadata.title)
            contents = emptyList()
            browser.refresh()
            withTimeout(5_000L) { while (counts.size < 2) delay(10) }
            assertEquals(listOf(3, 0), counts)
            assertTrue(browser.getChildren(SONGS_MEDIA_ID, 0, 5, null).awaitResult().value!!.isEmpty())
            assertEquals("3", player.currentMediaItem!!.mediaId)
        }
    }

    @Test
    fun missingAndUnreadableStartsAndFailedAddLeaveExistingSessionAlone() = withService { service, player ->
        val unreadable = song(7).buildUpon().setUri("content://media/external/audio/media/9223372036854775806").build()
        service.scanner { listOf(song(2), unreadable) }
        player.setMediaItem(track(1), 123L)
        val errors = mutableListOf<SessionError>()
        val listener = object : MediaBrowser.Listener {
            override fun onError(controller: MediaController, sessionError: SessionError) {
                errors.add(sessionError)
            }
        }
        service.withBrowser(player, listener) { browser ->
            suspend fun verifyFailure(count: Int) {
                withTimeout(5_000L) { while (errors.size < count) delay(10) }
                assertTrue(errors.last().message.isNotEmpty())
                assertEquals(listOf("1"), player.ids())
                assertEquals(123L, player.currentPosition)
                assertFalse(player.playWhenReady)
            }
            browser.setMediaItems(listOf(track(2), track(9), track(2)), 1, 0L)
            verifyFailure(1)
            browser.setMediaItem(track(7))
            verifyFailure(2)
            browser.addMediaItems(listOf(track(2), track(9)))
            verifyFailure(3)
        }
    }

    @Test
    fun overlappingRefreshDiscardsOldCursorAndSharesOneTrailingScan() = withService { service, _ ->
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var scans = 0
        service.scanner {
            if (++scans == 1) {
                started.complete(Unit)
                release.await()
                listOf(song(1))
            } else {
                listOf(song(2))
            }
        }
        val initial = service.library()
        withTimeout(5_000L) { started.await() }
        val first = service.library(refresh = true)
        val second = service.library(refresh = true)
        val canceled = service.library()
        canceled.cancel(false)
        assertNull(service.field("cachedLibrary"))
        assertEquals(1, scans)
        release.complete(Unit)
        val snapshot = initial.awaitResult()
        assertEquals(listOf("2"), snapshot.items.map { it.mediaId })
        assertTrue(first.awaitResult() === snapshot)
        assertTrue(second.awaitResult() === snapshot)
        assertTrue(service.library().awaitResult() === snapshot)
        assertEquals(2, scans)
    }

    @Test
    fun failedRefreshKeepsLastSnapshotAndAllowsRetry() = withService { service, player ->
        service.scanner { listOf(song(1)) }
        service.withBrowser(player) { browser ->
            assertEquals("1", browser.getItem("1").awaitResult().value!!.mediaId)
            service.scanner { throw SecurityException("Scan permission denied") }
            val failed = browser.sendCustomCommand(refreshLibraryCommand, Bundle.EMPTY).awaitResult()
            assertTrue(failed.resultCode < 0)
            assertEquals("1", browser.getItem("1").awaitResult().value!!.mediaId)
            service.scanner { listOf(song(2)) }
            browser.refresh()
            assertEquals("2", browser.getItem("2").awaitResult().value!!.mediaId)
            assertTrue(browser.getItem("1").awaitResult().resultCode < 0)
        }
    }

    @Test
    fun releasedServiceCannotPublishALateScan() = withService { service, _ ->
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        service.scanner {
            withContext(NonCancellable) {
                started.complete(Unit)
                release.await()
                finished.complete(Unit)
                listOf(song(1))
            }
        }
        val loading = service.library(refresh = true)
        withTimeout(5_000L) { started.await() }
        service.onDestroy()
        release.complete(Unit)
        withTimeout(5_000L) {
            finished.await()
            val scope = service.field("serviceScope") as kotlinx.coroutines.CoroutineScope
            scope.coroutineContext[kotlinx.coroutines.Job]!!.join()
        }
        assertTrue(loading.isCancelled)
        assertNull(service.field("cachedLibrary"))
        assertTrue(service.library().isCancelled)
    }

    @Test
    fun refreshPreservesPlayingWindowPositionShuffleAndDuplicatesEvenWhenRemoved() =
        withService { service, player ->
            val original = listOf(song(1), song(2), song(2), song(3))
            service.setField("cachedGaplessPlaybackEnabled", true)
            service.observe(player, original)
            val sources = original.map { item ->
                SilenceMediaSource.Factory().setDurationUs(30_000_000L).createMediaSource()
                    .apply { updateMediaItem(item) }
            }
            player.setMediaSources(sources, 2, 3_000L)
            player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(1, 2, 0, 3), 42L))
            player.shuffleModeEnabled = true
            player.prepare()
            player.play()
            withTimeout(5_000L) { while (!player.isPlaying) delay(10) }
            val timeline = player.currentTimeline
            val position = player.currentPosition
            val uid = timeline.getWindow(2, Timeline.Window()).uid
            val interruptions = mutableListOf<Boolean>()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { interruptions.add(isPlaying) }
            })
            service.scanner { listOf(song(1), song(3), song(4)) }
            service.library(refresh = true).awaitResult()
            yield()
            assertTrue(interruptions.isEmpty())
            assertTrue(player.isPlaying)
            assertTrue(player.currentPosition >= position)
            assertEquals(uid, player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).uid)
            assertEquals(listOf("1", "2", "2", "3"), player.ids())
            assertTrue(player.shuffleModeEnabled)
            assertEquals(1, player.previousMediaItemIndex)
            assertEquals(0, player.nextMediaItemIndex)
        }

    @Test
    fun pendingContinuationRejoinsRefreshAndExcludesRemovedAndSkippedSongs() =
        withService { service, player ->
            service.observe(player, listOf(song(1), song(2), song(3)))
            service.scanner { listOf(song(1), song(2), song(4)) }
            val refreshing = CompletableDeferred<ListenableFuture<LibrarySnapshot>>()
            // ExoPlayer batches onEvents. Run just after the service listener posts
            // its cached tail result and before the main queue can apply it.
            player.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (!refreshing.isCompleted && service.field("pendingContinuation") != null) {
                        refreshing.complete(service.library(refresh = true))
                    }
                }
            })
            player.setMediaItems(listOf(track(1), track(2)))
            player.playWhenReady = true
            player.seekToNextMediaItem()
            withTimeout(5_000L) { refreshing.await() }.awaitResult()
            withTimeout(5_000L) { while (player.mediaItemCount == 2) delay(10) }
            assertEquals(listOf("1", "2", "4"), player.ids())
            assertEquals("2", player.currentMediaItem?.mediaId)
            assertEquals(0, player.previousMediaItemIndex)
        }

    @Test
    fun refreshDuringIntentionalGapKeepsTimerAndRestoresOriginalVolume() =
        withService { service, player ->
            service.observe(player, listOf(song(1), song(2)))
            service.scanner { listOf(song(2), song(3)) }
            player.volume = 0.47f
            service.startGap(player)
            val timer = service.field("pendingGap")
            val refresh = service.library(refresh = true)
            assertTrue(timer != null && service.field("pendingGap") === timer)
            refresh.awaitResult()
            waitForGapCallback()
            assertTrue(player.playWhenReady)
            assertEquals(0.47f, player.volume, 0f)
            assertEquals(listOf("1", "2"), player.ids())
            assertEquals(0, player.currentMediaItemIndex)
        }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun realMediaStoreAdditionPlaysAndDeletionRefreshKeepsOpenRecording() =
        withService { service, player ->
            // Only touch the row returned from this insert. No library-wide grants
            // or changes to existing media are necessary with scoped storage.
            val resolver = service.contentResolver
            service.withBrowser(player) { browser ->
                val initial = browser.getChildren(SONGS_MEDIA_ID, 0, Int.MAX_VALUE, null).awaitResult()
                assertEquals(0, initial.resultCode)
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, "SkyShell-D3-${System.nanoTime()}.wav")
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = withContext(Dispatchers.IO) {
                    checkNotNull(resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values))
                }
                var deleted = false
                try {
                    withContext(Dispatchers.IO) {
                        // 12 seconds of silent mono PCM, 8 kHz, 16 bit.
                        val size = 12 * 8000 * 2
                        val wav = ByteBuffer.allocate(size + 44).order(ByteOrder.LITTLE_ENDIAN)
                            .put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray())
                            .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000)
                            .putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
                        checkNotNull(resolver.openOutputStream(uri)).use { it.write(wav.array()) }
                        val publish = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                        assertEquals(1, resolver.update(uri, publish, null, null))
                    }
                    val id = ContentUris.parseId(uri).toString()
                    assertTrue(browser.getItem(id).awaitResult().resultCode < 0)
                    browser.refresh()
                    val discovered = browser.getItem(id).awaitResult().value!!
                    assertEquals(id, discovered.mediaId)
                    assertEquals(12_000L, discovered.mediaMetadata.durationMs)
                    browser.setMediaItem(MediaItem.Builder().setMediaId(id).build())
                    browser.prepare()
                    browser.play()
                    withTimeout(5_000L) {
                        while (!player.isPlaying) {
                            player.playerError?.let { throw it }
                            delay(10)
                        }
                    }
                    assertEquals(id, player.currentMediaItem?.mediaId)
                    assertEquals(12_000L, player.currentMediaItem?.mediaMetadata?.durationMs)
                    val before = player.currentPosition
                    deleted = withContext(Dispatchers.IO) { resolver.delete(uri, null, null) == 1 }
                    assertTrue(deleted)
                    browser.refresh()
                    assertTrue(browser.getItem(id).awaitResult().resultCode < 0)
                    assertTrue(player.isPlaying)
                    assertEquals(id, player.currentMediaItem?.mediaId)
                    assertTrue(player.currentPosition >= before)
                } finally {
                    if (!deleted) withContext(Dispatchers.IO) { resolver.delete(uri, null, null) }
                }
            }
        }

    @Test
    fun disconnectedBrowserCannotStartPlaybackWhenItsScanFinishes() = withService { service, player ->
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        service.scanner {
            started.complete(Unit)
            release.await()
            listOf(song(2))
        }
        player.setMediaItem(track(1))
        service.withSession(player) { session ->
            val browser = MediaBrowser.Builder(service, session.token).buildAsync().awaitResult()
            try {
                browser.sendCustomCommand(playLibraryCommand, Bundle().apply { putString("mediaId", "2") })
                withTimeout(5_000L) { started.await() }
                browser.release()
                withTimeout(5_000L) { while (session.connectedControllers.isNotEmpty()) delay(10) }
                release.complete(Unit)
                service.library().awaitResult()
                val scope = service.field("serviceScope") as kotlinx.coroutines.CoroutineScope
                withTimeout(5_000L) {
                    scope.coroutineContext[kotlinx.coroutines.Job]!!.children.forEach { it.join() }
                }
                assertEquals(listOf("1"), player.ids())
                assertFalse(player.playWhenReady)
            } finally {
                release.complete(Unit)
                browser.release()
            }
        }
    }

    private fun delayedSelection(
        selected: String = "2",
        interrupt: suspend (SkyPlaybackService, ExoPlayer, Player.Listener, MediaBrowser) -> Unit
    ) = withService { service, player ->
        service.setField("cachedQueueContinuationEnabled", false)
        val listener = service.observe(player, emptyList())
        player.setMediaItems(listOf(track(1), track(4)), 0, 321L)
        val release = CompletableDeferred<Unit>()
        service.scanner {
            release.await()
            listOf(song(2), song(3))
        }
        val errors = mutableListOf<SessionError>()
        val observer = object : MediaBrowser.Listener {
            override fun onError(controller: MediaController, sessionError: SessionError) {
                errors.add(sessionError)
            }
        }
        service.withBrowser(player, observer) { browser ->
            try {
                val scan = service.library(refresh = true)
                val before = service.field("playRequest")
                val selection = browser.select(selected)
                withTimeout(5_000L) { while (service.field("playRequest") == before) delay(5) }
                interrupt(service, player, listener, browser)
                release.complete(Unit)
                if (service.field("player") == null) {
                    assertTrue(scan.isCancelled)
                    assertTrue(service.field("libraryClosed") as Boolean)
                    return@withBrowser
                }
                scan.awaitResult()
                assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, selection.awaitResult().resultCode)
                assertTrue("Obsolete selection reported ${errors.map { it.message }}", errors.isEmpty())
                assertEquals(listOf("1", "4"), player.ids())
                assertEquals(321L, player.currentPosition)
                assertFalse(player.playWhenReady)
            } finally {
                release.complete(Unit)
            }
        }
    }

    private fun MediaBrowser.select(id: String) =
        sendCustomCommand(playLibraryCommand, Bundle().apply { putString("mediaId", id) })

    @Test
    fun noisyRouteRevokesPendingSelection() = delayedSelection { _, _, listener, _ ->
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
    }

    @Test
    fun permanentFocusLossRevokesPendingSelection() = delayedSelection { _, _, listener, _ ->
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
    }

    @Test
    fun evenResolvedSuppressionRevokesPendingSelection() = delayedSelection { _, player, _, _ ->
        player.setScrubbingModeEnabled(true)
        assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING, player.playbackSuppressionReason)
        player.setScrubbingModeEnabled(false)
    }

    @Test
    fun revokedMissingSelectionDoesNotSendUnavailableError() = delayedSelection("99") { _, _, listener, _ ->
        listener.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
    }

    @Test
    fun controllerStopRevokesPendingSelection() = delayedSelection { service, _, _, browser ->
        val request = service.field("playRequest")
        browser.stop()
        withTimeout(5_000L) { while (service.field("playRequest") == request) delay(5) }
    }

    @Test
    fun destructionRetiresPendingSelection() = delayedSelection { service, _, _, _ ->
        service.onDestroy()
    }

    @Test
    fun freshSelectionAfterInterruptionWinsOverOlderRequest() = withService { service, player ->
        val listener = service.observe(player, emptyList())
        val release = CompletableDeferred<Unit>()
        val audio = java.io.File.createTempFile("selection-", ".wav", service.cacheDir)
        audio.writeTestWav(5)
        service.scanner {
            release.await()
            listOf(song(2), song(3).buildUpon().setUri(android.net.Uri.fromFile(audio)).build())
        }
        service.withBrowser(player) { browser ->
            try {
                service.library(refresh = true)
                val older = browser.select("2")
                withTimeout(5_000L) { while (service.field("playRequest") == 0L) delay(5) }
                listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
                val request = service.field("playRequest")
                val newer = browser.select("3")
                withTimeout(5_000L) { while (service.field("playRequest") == request) delay(5) }
                release.complete(Unit)
                assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, older.awaitResult().resultCode)
                assertEquals(SessionResult.RESULT_SUCCESS, newer.awaitResult().resultCode)
                assertEquals("3", player.currentMediaItem?.mediaId)
                withTimeout(5_000L) { while (!player.isPlaying) delay(10) }
            } finally {
                check(audio.delete())
                release.complete(Unit)
            }
        }
    }

    @Test
    fun taskRemovalCallbackDuringOwnedGapRetainsResumeAndVolume() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        player.volume = 0.45f
        service.startGap(player)
        service.onTaskRemoved(null)
        assertEquals(0f, player.volume, 0f)
        waitForGapCallback()
        assertTrue(player.playWhenReady)
        assertEquals(0.45f, player.volume, 0f)
    }

    @Test
    fun taskRemovalCannotReviveGapAfterControllerPause() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        service.withController(player) { controller ->
            service.startGap(player)
            controller.pause()
            withTimeout(5_000L) { while (service.field("pendingGap") != null) delay(5) }
            service.onTaskRemoved(null)
            waitForGapCallback()
            assertFalse(player.playWhenReady)
            assertEquals(1f, player.volume, 0f)
        }
    }

    @Test
    fun gapPauseAndResumeAreNotExternalInterruptions() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        val request = service.field("playRequest")
        service.startGap(player)
        waitForGapCallback()
        assertEquals(request, service.field("playRequest"))
        assertTrue(player.playWhenReady)
        player.setScrubbingModeEnabled(true)
        player.setScrubbingModeEnabled(false)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun laterPauseSupersedesPendingPhonePlayDuringRefresh() = withService { service, player ->
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        service.scanner {
            started.complete(Unit)
            release.await()
            listOf(song(2))
        }
        player.setMediaItem(track(1))
        service.withBrowser(player) { browser ->
            val refreshing = browser.sendCustomCommand(refreshLibraryCommand, Bundle.EMPTY)
            withTimeout(5_000L) { started.await() }
            val request = browser.sendCustomCommand(
                playLibraryCommand, Bundle().apply { putString("mediaId", "2") }
            )
            withTimeout(5_000L) { while (service.field("playRequest") == 0L) delay(10) }
            browser.pause()
            withTimeout(5_000L) { while (service.field("playRequest") == 1L) delay(10) }
            release.complete(Unit)
            assertEquals(SessionResult.RESULT_SUCCESS, refreshing.awaitResult().resultCode)
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, request.awaitResult().resultCode)
            assertEquals(listOf("1"), player.ids())
            assertFalse(player.playWhenReady)
        }
    }

    @Test
    fun removalAndClearHaveDifferentEffectsUntilANewSession() = withService { service, player ->
        val library = (1..4).map(::track)
        service.observe(player, library)
        player.setMediaItems(library.take(2), 0, 0L)
        player.removeMediaItem(1)
        service.append(player, library)
        assertEquals(listOf("1", "3", "4"), player.ids())

        service.javaClass.getDeclaredMethod("clearUpNext", Player::class.java)
            .apply { isAccessible = true }.invoke(service, player)
        service.append(player, library)
        assertEquals(listOf("1"), player.ids())
        player.setMediaItem(track(1))
        service.append(player, library)
        assertEquals(listOf("1", "2", "3", "4"), player.ids())
    }

    @Test
    fun delayedLibraryResultCannotAppendToAReplacementQueue() = withService { service, player ->
        val old = SettableFuture.create<LibrarySnapshot>()
        val fresh = SettableFuture.create<LibrarySnapshot>()
        service.observe(player, emptyList())
        service.setField("cachedLibrary", null)
        service.setField("libraryLoadFuture", old)
        player.setMediaItem(track(1))
        yield()
        service.setField("libraryLoadFuture", fresh)
        player.setMediaItem(track(2))
        yield()
        old.set(LibrarySnapshot(listOf(track(1), track(4))))
        yield()
        assertEquals(listOf("2"), player.ids())
        fresh.set(LibrarySnapshot(listOf(track(2), track(3))))
        yield()
        assertEquals(listOf("2", "3"), player.ids())
    }

    @Test
    fun uninterruptedGapRestoresVolumeAndPlayIntent() = withService { service, player ->
        service.startGap(player)
        waitForGapCallback()
        assertEquals(1f, player.volume, 0f)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun d1_directSelectionOfLastSongLeavesUnplayedSongsEligible() {
        withService { service, player ->
            val library = (1..4).map(::track)
            player.setMediaItems(library, 3, 0L)
            service.append(player, library)
            assertTrue("Earlier songs were never played", player.hasNextMediaItem())
            assertEquals("4", player.currentMediaItem?.mediaId)
            assertEquals(listOf("4", "1", "2", "3"), player.ids())
        }
    }

    @Test
    fun d2_changingTrackDuringGapRestoresVolumeWithoutResuming() {
        withService { service, player ->
            service.startGap(player)
            player.seekToDefaultPosition(1)
            waitForGapCallback()
            assertEquals("2", player.currentMediaItem?.mediaId)
            assertFalse(player.playWhenReady)
            assertEquals("Canceled gap left the player muted", 1f, player.volume, 0f)
        }
    }

    @Test
    fun controllerPauseWhileAlreadyPausedRevokesResume() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        service.withController(player) { controller ->
            player.volume = 0.35f
            service.startGap(player)
            controller.pause()
            waitForGapCallback()
            assertFalse(player.playWhenReady)
            assertEquals(0.35f, player.volume, 0f)
            assertNull(service.field("pendingGap"))
        }
    }

    @Test
    fun controllerMuteDuringTemporaryMuteIsNotUndone() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        service.withController(player) { controller ->
            service.startGap(player)
            controller.volume = 0f
            waitForGapCallback()
            assertTrue(player.playWhenReady)
            assertEquals(0f, player.volume, 0f)
        }
    }

    @Test
    fun laterVolumeAdjustmentAndExplicitPlayTakeEffectImmediately() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        service.startGap(player)
        player.volume = 0.27f
        player.play()
        assertNull(service.field("pendingGap"))
        assertEquals(0.27f, player.volume, 0f)
        player.pause()
        waitForGapCallback()
        assertFalse(player.playWhenReady)
        assertEquals(0.27f, player.volume, 0f)
    }

    @Test
    fun rapidSkipsAndStaleTimerCannotFinishANewerGap() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        player.volume = 0.6f
        service.startGap(player)
        val oldTimer = service.field("pendingGap") as Runnable
        player.seekToNextMediaItem()
        assertEquals(0.6f, player.volume, 0f)
        player.seekToPreviousMediaItem()
        player.seekToNextMediaItem()
        player.volume = 0.4f
        service.startGap(player)
        oldTimer.run()
        assertEquals(0f, player.volume, 0f)
        assertFalse(player.playWhenReady)
        waitForGapCallback()
        assertTrue(player.playWhenReady)
        assertEquals(0.4f, player.volume, 0f)
    }

    @Test
    fun sameIdQueueReplacementRestoresVolumeAndStaysPaused() = withService { service, player ->
        service.observe(player, (1..3).map(::track))
        player.volume = 0.7f
        service.startGap(player)
        player.setMediaItems(listOf(track(1), track(3)), 0, 0L)
        assertEquals(0.7f, player.volume, 0f)
        waitForGapCallback()
        assertFalse(player.playWhenReady)
        assertEquals(listOf("1", "3"), player.ids())
    }

    @Test
    fun switchingTransitionPreferencesCancelsWithoutRestarting() = withService { service, player ->
        val prefs = InstrumentationRegistry.getInstrumentation().context
            .getSharedPreferences("test_gap_modes", Context.MODE_PRIVATE)
        service.setField("playbackPreferences", prefs)
        val callback = service.field("playbackPreferenceListener") as
            SharedPreferences.OnSharedPreferenceChangeListener
        service.observe(player, listOf(track(1), track(2)))
        player.volume = 0.55f
        for (key in listOf("gapless_playback_enabled", "crossfade_enabled")) {
            service.setField("cachedGaplessPlaybackEnabled", false)
            service.startGap(player)
            prefs.edit().putBoolean(key, true).apply()
            callback.onSharedPreferenceChanged(prefs, key)
            assertEquals(0.55f, player.volume, 0f)
            waitForGapCallback()
            assertFalse(player.playWhenReady)
        }
    }

    @Test
    fun focusLossAndNoisyRouteCallbacksCancelEvenWhilePaused() = withService { service, player ->
        val listener = service.observe(player, listOf(track(1), track(2)))
        player.volume = 0.5f
        for (reason in listOf(
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
        )) {
            service.startGap(player)
            listener.onPlayWhenReadyChanged(false, reason)
            assertEquals(0.5f, player.volume, 0f)
            waitForGapCallback()
            assertFalse(player.playWhenReady)
        }
    }

    @Test
    fun transientSuppressionCancelsEvenWhenClearedBeforeTimeout() = withService { service, player ->
        service.observe(player, listOf(track(1), track(2)))
        service.startGap(player)
        player.setScrubbingModeEnabled(true)
        assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING, player.playbackSuppressionReason)
        assertEquals(1f, player.volume, 0f)
        player.setScrubbingModeEnabled(false)
        waitForGapCallback()
        assertFalse(player.playWhenReady)
    }

    @Test
    fun destroyingServiceRestoresVolumeBeforeReleaseAndRetiresTimer() = withService { service, player ->
        val levels = mutableListOf<Float>()
        player.volume = 0.65f
        player.addListener(object : Player.Listener {
            override fun onVolumeChanged(volume: Float) {
                levels.add(volume)
            }
        })
        service.startGap(player)
        val timer = service.field("pendingGap") as Runnable
        service.onDestroy()
        assertNull(service.field("pendingGap"))
        assertNull(service.field("player"))
        assertEquals(listOf(0f, 0.65f), levels)
        timer.run()
        waitForGapCallback()
        assertEquals(listOf(0f, 0.65f), levels)
    }

    private fun SkyPlaybackService.append(player: Player, library: List<MediaItem>) {
        javaClass.getDeclaredMethod("appendContinuationItems", Player::class.java, List::class.java)
            .apply { isAccessible = true }.invoke(this, player, library)
    }

    private fun SkyPlaybackService.startGap(player: ExoPlayer) {
        player.setMediaItems(listOf(track(1), track(2)), 0, 0L)
        player.playWhenReady = true
        javaClass.getDeclaredMethod(
            "maybeInsertIntentionalGap", ExoPlayer::class.java, MediaItem::class.java, Integer.TYPE
        ).apply { isAccessible = true }.invoke(
            this, player, player.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        )
        assertFalse(player.playWhenReady)
        assertEquals(0f, player.volume, 0f)
    }

    private suspend fun waitForGapCallback() {
        // Resume on the same main queue after the service's 180 ms callback, without blocking it.
        delay(250L)
    }

    private fun Player.ids() = (0 until mediaItemCount).map { getMediaItemAt(it).mediaId }
    private fun track(id: Int) = MediaItem.Builder().setMediaId(id.toString())
        .setUri("asset:///test-$id.mp3").build()
}
