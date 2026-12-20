package com.sky.skyshell.playback

import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaBrowser
import com.sky.skyshell.library.toMediaItem
import com.sky.skyshell.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TrackDurationTest {
    private fun track(id: Long, ms: Long) = Song(
        id, "Track $id", "Artist", "Album", ms, Uri.parse("asset:///test-$id.mp3"), null
    ).toMediaItem()

    @Test
    fun songMapperKeepsExactMilliseconds() {
        assertEquals(183_456L, track(2, 183_456L).mediaMetadata.durationMs)
    }

    @Test
    fun unavailableDurationIsOmittedFromMedia3Metadata() {
        for (missing in listOf(0L, -1L, androidx.media3.common.C.TIME_UNSET)) {
            assertNull(track(2, missing).mediaMetadata.durationMs)
        }
    }

    @Test
    fun refreshUpdatesBothCopiesWithoutReplacingWindowsOrChangingPosition() =
        withQueue { service, player, model, browser ->
            val original = player.windows()
            assertEquals(listOf(90_000L, 183_456L, 0L), model.uiState.value.library.map { it.durationMs })
            assertEquals(listOf(90_000L, 183_456L, 183_456L, 0L), model.uiState.value.queue.map { it.durationMs })
            assertEquals(183_456L, player.getMediaItemAt(2).mediaMetadata.durationMs)
            assertEquals(183_456L, browser.getItem("2").awaitResult().value!!.mediaMetadata.durationMs)

            service.scanner { listOf(track(1, 90_000), track(2, 207_123), track(3, 0)) }
            model.refreshLibrary()
            waitFor { !model.uiState.value.isLoadingLibrary }
            assertEquals(207_123L, model.uiState.value.library[1].durationMs)
            assertEquals(listOf(90_000L, 207_123L, 207_123L, 0L), model.uiState.value.queue.map { it.durationMs })
            assertEquals(207_123L, browser.getItem("2").awaitResult().value!!.mediaMetadata.durationMs)
            assertEquals(original, player.windows())
            assertEquals(1, model.uiState.value.currentIndex)
            assertEquals(456L, player.currentPosition)
            assertFalse(player.playWhenReady)

            service.scanner { listOf(track(2, -1), track(3, 0)) }
            model.refreshLibrary()
            waitFor { !model.uiState.value.isLoadingLibrary }
            // The removed first recording retains its own metadata. A now unknown
            // duration for a present recording must not retain a stale value.
            assertEquals(listOf(90_000L, 0L, 0L, 0L), model.uiState.value.queue.map { it.durationMs })
            assertEquals(original, player.windows())
        }

    @Test
    fun normalMovePreservesCurrentAndMovesOnlyTheRequestedDuplicate() =
        withQueue { _, player, model, _ ->
            val original = player.windows()
            model.moveQueueItem(0, 2)
            model.moveQueueItem(1, 3)
            model.moveQueueItem(2, 3)
            waitFor { player.getMediaItemAt(2).mediaId == "3" }
            assertEquals(listOf(0, 1, 3, 2).map(original::get), player.windows())
            assertEquals(1, player.currentMediaItemIndex)
            assertEquals(listOf(90_000L, 183_456L, 0L, 183_456L), model.uiState.value.queue.map { it.durationMs })
        }

    private fun ExoPlayer.windows() = List(mediaItemCount) {
        currentTimeline.getWindow(it, Timeline.Window()).uid
    }

    private suspend fun waitFor(condition: () -> Boolean) = withTimeout(5_000L) {
        while (!condition()) delay(10)
    }

    private fun withQueue(
        test: suspend (SkyPlaybackService, ExoPlayer, PlaybackViewModel, MediaBrowser) -> Unit
    ) = withService { service, player ->
        service.scanner { listOf(track(1, 90_000), track(2, 183_456), track(3, 0)) }
        service.withSession(player) { session ->
            val app = ControllerQueueRegressionTest.PendingBindingApplication(service.applicationContext)
            val store = ViewModelStore()
            val browser = MediaBrowser.Builder(service, session.token).buildAsync().awaitResult()
            try {
                val ids = listOf("9", "1", "2", "2", "3")
                browser.setMediaItems(ids.map { MediaItem.Builder().setMediaId(it).build() }, 2, 456L)
                waitFor { player.mediaItemCount == 4 }
                val factory = ViewModelProvider.AndroidViewModelFactory(app)
                val model = ViewModelProvider(store, factory)[PlaybackViewModel::class.java]
                val connection = model.javaClass.getDeclaredField("playerConnection")
                    .apply { isAccessible = true }.get(model) as SkyPlayerConnection
                connection.release()
                connection.javaClass.getDeclaredField("sessionToken")
                    .apply { isAccessible = true }.set(connection, session.token)
                connection.connect()
                waitFor { model.uiState.value.library.size == 3 && model.uiState.value.queue.size == 4 }
                test(service, player, model, browser)
            } finally {
                store.clear()
                browser.release()
            }
        }
    }
}
