package com.sky.skyshell.playback

import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.FlagSet
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.SilenceMediaSource
import com.sky.skyshell.history.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.ZoneOffset

@UnstableApi
class HistoryPlaybackTest {
    private var elapsed = 0L
    private fun stamp() = Stamp(elapsed,1_700_000_000_000L+elapsed)
    private fun source(id: String, duration: Long = 60_000) =
        SilenceMediaSource.Factory().setDurationUs(duration*1000).createMediaSource().apply {
            updateMediaItem(MediaItem.Builder().setMediaId(id).setUri("asset:///$id.wav")
                .setMediaMetadata(MediaMetadata.Builder().setTitle("Original $id")
                    .setArtist("Player").setAlbumTitle("Disk").setDurationMs(duration)
                    .setIsPlayable(true).setIsBrowsable(false).build()).build())
        }

    private suspend fun until(condition: () -> Boolean) {
        withTimeout(7000) { while (!condition()) delay(5) }
    }

    private fun session(
        ids: List<String>, duration: Long = 60_000, gap: Boolean = false,
        test: suspend (SkyPlaybackService,ExoPlayer,ListeningHistory) -> Unit
    ) = withService { service, player ->
        isolatedHistory { history ->
            val sources = ids.map { source(it,duration) }
            service.setField("cachedGaplessPlaybackEnabled", !gap)
            service.setField("cachedQueueContinuationEnabled",false)
            service.observe(player,sources.map { it.mediaItem })
            val observer = PrimaryListeningObserver(player,history,{ service.field("pendingGap") != null },::stamp)
            service.setField("listening",observer)
            try {
                player.setMediaSources(sources)
                player.prepare()
                player.play()
                until { player.isPlaying }
                test(service,player,history)
            } finally {
                if (service.field("player") != null) service.onDestroy()
            }
        }
    }

    @Test fun seeksControllersAndTaskRemovalKeepOneOccurrence() = session(listOf("a")) { service,player,h ->
        elapsed = 10000
        service.withController(player) { remote ->
            repeat(6) { remote.seekTo(if (it%2==0) 42000 else 1000) }
            until { player.isPlaying && player.currentPosition in 1000..10000 }
        }
        elapsed = 15000
        service.onTaskRemoved(null)
        assertTrue(player.isPlaying)
        assertEquals(15000L,h.page().single().activeMs)
        service.withController(player) { remote ->
            remote.pause()
            until { !player.isPlaying }
            elapsed += 50000
            remote.play()
            until { player.isPlaying }
        }
        elapsed += 15000
        service.onDestroy()
        val event = h.page().single()
        assertEquals(30000L,event.activeMs)
        assertEquals(Outcome.INTERRUPTED,event.outcome)
        assertEquals(1L,h.statistics(HistoryRange.ALL,ZoneOffset.UTC).total.plays)
    }

    @Test fun duplicateSkipsAndRefreshKeepSnapshots() = session(listOf("x","x")) { service,player,h ->
        elapsed = 1000
        player.seekToNextMediaItem()
        until { player.isPlaying && player.currentMediaItemIndex == 1 }
        elapsed += 32000
        service.scanner { emptyList() }
        service.library(true).awaitResult()
        player.pause()
        val rows = h.page()
        assertEquals(2,rows.size)
        assertNotEquals(rows[0].id,rows[1].id)
        assertEquals(rows[0].key,rows[1].key)
        assertEquals("Original x",rows.first().track.title)
        assertEquals(Outcome.SKIPPED,rows.last().outcome)
        assertNull(rows.last().qualifiedAt)
        assertNotNull(rows.first().qualifiedAt)
    }

    @Test fun naturalGapExcludesMutedTimeAndShortCompletionQualifies() =
        session(listOf("one","two"),1200,gap=true) { service,player,h ->
            elapsed = 1100
            until { service.field("pendingGap") != null }
            assertFalse(player.isPlaying)
            elapsed += 5000
            until { player.currentMediaItemIndex == 1 && player.isPlaying }
            elapsed += 500
            player.pause()
            val rows = h.page()
            assertEquals(listOf(500L,1100L),rows.map { it.activeMs })
            assertEquals(Outcome.COMPLETED,rows.last().outcome)
            assertEquals(1L,h.statistics(HistoryRange.ALL).total.plays)
        }

    @Test fun repeatOneCountsNaturalCyclesIndependently() =
        session(listOf("loop"),1100) { _,player,h ->
            var loops = 0
            player.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) loops++
                }
            })
            player.repeatMode = Player.REPEAT_MODE_ONE
            elapsed = 1000
            until { loops == 1 }
            elapsed = 2000
            player.pause()
            val rows = h.page()
            assertEquals(2,rows.size)
            assertEquals(1,rows.count { it.qualifiedAt != null })
            assertEquals(Outcome.COMPLETED,rows.last().outcome)
            assertEquals(2000L,rows.sumOf { it.activeMs })
        }

    @Test fun directSeekToEndCannotCountUnheardAudio() =
        session(listOf("short"),8000) { _,player,h ->
            elapsed = 20
            player.seekTo(8000)
            until { player.playbackState == Player.STATE_ENDED }
            val row = h.page().single()
            assertEquals(20L,row.activeMs)
            assertNull(row.qualifiedAt)
            assertNotEquals(Outcome.COMPLETED,row.outcome)
        }

    @Test fun clearAndDisableWhilePlayingInvalidatePreviousTime() =
        session(listOf("x")) { service,player,h ->
            elapsed = 17000
            service.onTaskRemoved(null)
            elapsed = 20000
            h.clearHistory()
            yield()
            elapsed = 24000
            h.setEnabled(false)
            assertEquals(4000L,h.page().single().activeMs)
            elapsed += 50000
            player.pause()
            player.play()
            assertEquals(4000L,h.page().single().activeMs)
            h.setEnabled(true)
            yield()
            elapsed += 6000
            player.pause()
            assertEquals(10000L,h.page().sumOf { it.activeMs })
            assertTrue(h.page().all { it.qualifiedAt == null })
        }

    @Test fun activeCheckpointsSurviveServiceRelease() = withService { service,player ->
        isolatedHistory { h ->
            val observer = PrimaryListeningObserver(player,h,{false},::stamp,100)
            service.setField("listening",observer)
            player.setMediaSource(source("test"))
            player.prepare()
            player.play()
            until { player.isPlaying }
            elapsed = 20000
            withTimeout(4000) { while (h.page().isEmpty()) delay(40) }
            assertEquals(20000L,h.page().single().activeMs)
            elapsed += 1500
            service.onDestroy()
            val row = h.page().single()
            assertEquals(21500L,row.activeMs)
            assertEquals(Outcome.INTERRUPTED,row.outcome)
        }
    }

    @Test fun unavailableStorageCannotInterruptThePlayer() = withService { _,player ->
        val broken = ListeningHistory { throw java.io.IOException("Storage offline") }
        val observer = PrimaryListeningObserver(player,broken,{false})
        try {
            player.setMediaSource(source("one"))
            player.prepare()
            player.play()
            until { player.isPlaying }
            assertTrue(runCatching { broken.page() }.isFailure)
            observer.flush()
            assertTrue(player.isPlaying)
        } finally {
            observer.close()
            broken.close()
        }
    }

    // Inject state boundaries into the production listener. No audio device or focus request.
    @Test fun bufferingSuppressionAndFailedPrimaryStopTime() = runBlocking(Dispatchers.Main) {
        isolatedHistory { h ->
            val item = source("focus").mediaItem
            var state = Player.STATE_READY
            var suppressed = false
            var error: PlaybackException? = null
            val player = Proxy.newProxyInstance(Player::class.java.classLoader,arrayOf(Player::class.java)) {
                _,method,_ -> when(method.name) {
                    "getApplicationLooper" -> Looper.getMainLooper()
                    "getPlaybackState" -> state
                    "getPlayerError" -> error
                    "isPlaying" -> state == Player.STATE_READY && !suppressed
                    "getCurrentMediaItem" -> item
                    "getDuration" -> 60000L
                    "addListener","removeListener" -> null
                    else -> error("Unexpected player access: ${method.name}")
                }
            } as Player
            val observer = PrimaryListeningObserver(player,h,{false},::stamp)
            fun update() = observer.onEvents(player,Player.Events(FlagSet.Builder().build()))
            try {
                elapsed += 3000
                state = Player.STATE_BUFFERING
                update()
                elapsed += 50000
                state = Player.STATE_READY
                update()
                elapsed += 4000
                suppressed = true
                update()
                elapsed += 50000
                suppressed = false
                update()
                elapsed += 5000
                error = PlaybackException("Lost media",null,PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
                observer.onPlayerError(error)
                state = Player.STATE_IDLE
                update()
                elapsed += 30000
            } finally { observer.close() }
            assertEquals(12000L,h.page().single().activeMs)
            assertEquals(Outcome.INTERRUPTED,h.page().single().outcome)
        }
    }
}
