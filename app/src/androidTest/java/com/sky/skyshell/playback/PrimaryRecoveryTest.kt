package com.sky.skyshell.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.SessionResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

internal fun File.writeTestWav(seconds: Int = 1) {
    val size = 16000 * seconds
    writeBytes(ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000)
        .putShort(2).putShort(16).put("data".toByteArray()).putInt(size).array())
}

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PrimaryRecoveryTest {
    private fun silence(id: String, ms: Long = 10_000): MediaSource =
        SilenceMediaSource.Factory().setDurationUs(ms * 1000).createMediaSource().apply {
            updateMediaItem(MediaItem.Builder().setMediaId(id).setUri("asset:///$id.wav").build())
        }

    private fun SkyPlaybackService.source(file: File, id: String = "bad"): MediaSource =
        ProgressiveMediaSource.Factory(DefaultDataSource.Factory(this)).createMediaSource(
            MediaItem.Builder().setMediaId(id).setUri(Uri.fromFile(file)).build()
        )

    private fun withRecording(test: suspend (SkyPlaybackService, ExoPlayer, File) -> Unit) =
        withService { service, player ->
            val file = File.createTempFile("primary-", ".wav", service.cacheDir)
            service.setField("cachedGaplessPlaybackEnabled", true)
            try {
                test(service, player, file)
            } finally {
                if (file.exists()) check(file.delete())
            }
        }

    private fun SkyPlaybackService.start(player: ExoPlayer, vararg sources: MediaSource) {
        observe(player, sources.map { it.mediaItem })
        player.setMediaSources(sources.toList())
        player.prepare()
        player.play()
    }

    private suspend fun until(condition: () -> Boolean) {
        withTimeout(6_000L) { while (!condition()) delay(10) }
    }

    @Test
    fun missingFileDuringAutomaticTransitionAdvances() = automaticFailure(missing = true)

    @Test
    fun corruptFileDuringAutomaticTransitionAdvances() = automaticFailure(missing = false)

    private fun brokenQueue(
        missing: Boolean = true,
        test: suspend (SkyPlaybackService, ExoPlayer, MediaSource, File) -> Unit
    ) = withRecording { service, player, bad ->
        if (missing) check(bad.delete()) else bad.writeBytes(ByteArray(8192) { 0x37 })
        val first = File.createTempFile("start-", ".wav", service.cacheDir)
        try {
            // A real PCM source also exercises renderer drain before an unprepared successor.
            first.writeTestWav()
            test(service, player, service.source(first, "first"), bad)
        } finally {
            check(first.delete())
        }
    }

    private fun automaticFailure(missing: Boolean) = brokenQueue(missing) { service, player, first, bad ->
        val failures = mutableListOf<Int>()
        val periods = mutableListOf<Int>()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failures.add(error.errorCode)
                (error as? ExoPlaybackException)?.mediaPeriodId?.periodUid?.let {
                    periods.add(player.currentTimeline.getIndexOfPeriod(it))
                }
            }
        })
        service.setField("cachedGaplessPlaybackEnabled", !missing)
        player.volume = 0.53f
        service.start(player, first, service.source(bad), silence("last"))
        until { player.currentMediaItemIndex == 2 && player.isPlaying }
        assertEquals(if (missing) PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
            else PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED, failures.single())
        assertEquals(listOf(1), periods)
        assertEquals(3, player.mediaItemCount)
        assertEquals(0.53f, player.volume, 0f)
        assertNull(service.field("pendingGap"))
    }

    @Test
    fun threeConsecutiveBadOccurrencesStopBeforeHealthyFourth() = brokenQueue { service, player, first, bad ->
        val visits = mutableListOf<Int>()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { visits.add(player.currentMediaItemIndex) }
        })
        service.start(player, first, service.source(bad), service.source(bad),
            service.source(bad), silence("healthy"))
        until { player.playerError != null && !player.playWhenReady }
        assertEquals(listOf(1, 2, 3), visits)
        assertEquals(3, player.currentMediaItemIndex)
        assertEquals(5, player.mediaItemCount)
    }

    @Test
    fun shuffleUsesActualNextWindowIncludingSameIdDuplicate() = brokenQueue { service, player, first, bad ->
        val sources = listOf(first, silence("copy"), service.source(bad, "copy"))
        service.observe(player, sources.map { it.mediaItem })
        player.setMediaSources(sources)
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(0, 2, 1), 71L))
        player.shuffleModeEnabled = true
        val target = player.currentTimeline.getWindow(1, Timeline.Window()).uid
        player.prepare()
        player.play()
        until { player.currentMediaItemIndex == 1 && player.isPlaying }
        assertEquals(target, player.currentTimeline.getWindow(1, Timeline.Window()).uid)
        assertEquals(2, player.previousMediaItemIndex)
        assertFalse(player.hasNextMediaItem())
    }

    @Test
    fun repeatAllWrapsPastBadTailWithoutExtendingPlaylist() = brokenQueue { service, player, first, bad ->
        player.repeatMode = Player.REPEAT_MODE_ALL
        var errors = 0
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { errors++ }
        })
        service.start(player, first, service.source(bad))
        until { errors == 1 && player.currentMediaItemIndex == 0 && player.isPlaying }
        assertEquals(2, player.mediaItemCount)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
    }

    @Test
    fun failedTailJoinsRefreshAndConsumesFailedMediaId() = brokenQueue { service, player, first, bad ->
        val release = CompletableDeferred<Unit>()
        val broken = service.source(bad)
        val replacement = first.mediaItem.buildUpon().setMediaId("new").build()
        service.scanner {
            release.await()
            listOf(first.mediaItem, broken.mediaItem, replacement)
        }
        try {
            val refresh = service.library(refresh = true)
            service.start(player, first, broken)
            until { player.playerError != null }
            delay(50)
            release.complete(Unit)
            refresh.awaitResult()
            until { player.currentMediaItem?.mediaId == "new" && player.isPlaying }
            until { player.playbackState == Player.STATE_ENDED }
            assertEquals(3, player.mediaItemCount)
            assertFalse(player.hasNextMediaItem())
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun removedSuccessorIsNotRecreatedAfterBadTail() = brokenQueue { service, player, first, bad ->
        service.start(player, first, service.source(bad), silence("removed"))
        player.removeMediaItem(2)
        until { player.playerError != null && !player.playWhenReady }
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(2, player.mediaItemCount)
    }

    @Test
    fun explicitBrokenStartDoesNotSubstituteUpcomingTrack() = withRecording { service, player, file ->
        check(file.delete())
        service.start(player, service.source(file), silence("healthy"))
        until { player.playerError != null && !player.playWhenReady }
        assertEquals(0, player.currentMediaItemIndex)
        assertEquals(2, player.mediaItemCount)
    }

    // Fault injection at DataSource.open still uses Media3 loading, error delivery and
    // re-prepare. Disable only the test source's loader retries to count service attempts.
    private fun fault(
        failCount: Int = 1,
        permission: Boolean = false,
        repeatOne: Boolean = false,
        test: suspend (SkyPlaybackService, ExoPlayer, AtomicInteger) -> Unit
    ) = withRecording { service, player, file ->
        file.writeTestWav(5)
        val opens = AtomicInteger()
        val factory = DataSource.Factory {
            val real = FileDataSource()
            object : DataSource by real {
                override fun open(dataSpec: DataSpec): Long {
                    if (opens.incrementAndGet() <= failCount) {
                        if (permission) throw DataSourceException(
                            SecurityException(), PlaybackException.ERROR_CODE_IO_NO_PERMISSION)
                        throw DataSourceException(SocketTimeoutException(), PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
                    }
                    return real.open(dataSpec)
                }
            }
        }
        val source = ProgressiveMediaSource.Factory(factory)
            .setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy() {
                override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo) = C.TIME_UNSET
            })
            .createMediaSource(service.source(file, "same").mediaItem)
        if (repeatOne) player.repeatMode = Player.REPEAT_MODE_ONE
        service.start(player, source, silence("next"))
        until { player.playerError != null }
        test(service, player, opens)
    }

    @Test
    fun timeoutRetriesOnceAndPlaysTheSameOccurrence() = fault { _, player, opens ->
        val uid = player.currentTimeline.getWindow(0, Timeline.Window()).uid
        until { player.isPlaying }
        assertEquals(2, opens.get())
        assertEquals(0, player.currentMediaItemIndex)
        assertEquals(uid, player.currentTimeline.getWindow(0, Timeline.Window()).uid)
    }

    @Test
    fun secondTimeoutStopsWithoutLoopOrSubstitution() = fault(failCount = 10) { _, player, opens ->
        until { !player.playWhenReady && player.playerError != null }
        delay(400)
        assertEquals(2, opens.get())
        assertEquals(0, player.currentMediaItemIndex)
    }

    @Test
    fun repeatOneStopsEvenForTransientError() = fault(repeatOne = true) { _, player, opens ->
        delay(450)
        assertFalse(player.playWhenReady)
        assertEquals(1, opens.get())
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
    }

    @Test
    fun accessDenialNeverRetriesOrSkips() = fault(permission = true) { _, player, opens ->
        delay(450)
        assertEquals(PlaybackException.ERROR_CODE_IO_NO_PERMISSION, player.playerError?.errorCode)
        assertFalse(player.playWhenReady)
        assertEquals(1, opens.get())
        assertEquals(0, player.currentMediaItemIndex)
    }

    @Test
    fun pauseDuringRetryPreventsReopenUntilFreshPlay() = fault { service, player, opens ->
        service.withController(player) { remote ->
            remote.pause()
            until { !player.playWhenReady }
            delay(400)
            assertEquals(1, opens.get())
            remote.play()
            until { player.isPlaying }
            assertEquals(2, opens.get())
        }
    }

    @Test
    fun sameIdQueueReplacementCannotInheritRetry() = fault { _, player, opens ->
        player.setMediaSource(silence("same"), 470L)
        delay(450)
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertEquals(470L, player.currentPosition)
        assertEquals(1, opens.get())
    }

    @Test
    fun routeLossDuringRetryRevokesReopen() = fault { service, player, opens ->
        val listener = service.field("playbackListener") as Player.Listener
        listener.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
        delay(450)
        assertEquals(1, opens.get())
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    @Test
    fun transientSuppressionDuringRetryRevokesReopen() = fault { _, player, opens ->
        player.setScrubbingModeEnabled(true)
        player.setScrubbingModeEnabled(false)
        delay(450)
        assertEquals(1, opens.get())
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    @Test
    fun serviceDestructionRetiresRetry() = fault { service, _, opens ->
        service.onDestroy()
        delay(450)
        assertEquals(1, opens.get())
        assertNull(service.field("player"))
    }

    @Test
    fun phoneSelectionProbesOnlyTheRequestedLibraryOrQueueOccurrence() =
        brokenQueue { service, player, first, bad ->
            val missing = service.source(bad, "copy").mediaItem
            val available = first.mediaItem.buildUpon().setMediaId("copy").build()
            service.observe(player, listOf(missing))
            player.setMediaItems(listOf(first.mediaItem, missing, available), 0, 253L)
            val uid = player.currentTimeline.getWindow(2, Timeline.Window()).uid
            service.withController(player) { remote ->
                suspend fun select(index: Int?): Int {
                    val args = Bundle().apply {
                        putString("mediaId", "copy")
                        if (index != null) putInt("queueIndex", index)
                    }
                    return remote.sendCustomCommand(if (index == null) playLibraryCommand else playQueueCommand,
                        args).awaitResult().resultCode
                }
                for (index in listOf(null, 1)) {
                    assertTrue(select(index) < 0)
                    assertEquals(0, player.currentMediaItemIndex)
                    assertEquals(253L, player.currentPosition)
                    assertFalse(player.playWhenReady)
                    assertEquals(3, player.mediaItemCount)
                }
                assertEquals(SessionResult.RESULT_SUCCESS, select(2))
                until { player.isPlaying }
                assertEquals(2, player.currentMediaItemIndex)
                assertEquals(uid, player.currentTimeline.getWindow(2, Timeline.Window()).uid)
            }
        }

    @Test
    fun clearUpNextDuringTailRecoveryPreventsLateRefreshFromAdvancing() =
        brokenQueue { service, player, first, bad ->
            val release = CompletableDeferred<Unit>()
            service.scanner {
                release.await()
                listOf(first.mediaItem.buildUpon().setMediaId("extra").build())
            }
            service.withController(player) { remote ->
                try {
                    val refresh = service.library(refresh = true)
                    service.start(player, first, service.source(bad))
                    until { player.playerError != null }
                    val response = remote.sendCustomCommand(clearUpNextCommand, Bundle.EMPTY).awaitResult()
                    assertEquals(SessionResult.RESULT_SUCCESS, response.resultCode)
                    release.complete(Unit)
                    refresh.awaitResult()
                    delay(150)
                    assertEquals(2, player.mediaItemCount)
                    assertEquals(1, player.currentMediaItemIndex)
                    assertEquals(Player.STATE_IDLE, player.playbackState)
                    assertFalse(player.playWhenReady)
                } finally {
                    release.complete(Unit)
                }
            }
        }

    @Test
    fun refreshAfterRecoveryDeadlineCannotStartAudio() = brokenQueue { service, player, first, bad ->
        val release = CompletableDeferred<Unit>()
        service.scanner {
            release.await()
            listOf(first.mediaItem.buildUpon().setMediaId("late").build())
        }
        try {
            val refresh = service.library(refresh = true)
            service.start(player, first, service.source(bad))
            until { player.playerError != null }
            assertTrue(player.playWhenReady)
            withTimeout(8_000L) { while (player.playWhenReady) delay(20) }
            release.complete(Unit)
            refresh.awaitResult()
            until { player.hasNextMediaItem() }
            assertEquals(1, player.currentMediaItemIndex)
            assertFalse(player.playWhenReady)
            assertEquals(Player.STATE_IDLE, player.playbackState)
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun newerSelectionRevokesRetryEvenIfNewSelectionIsMissing() = fault { service, player, opens ->
        service.withController(player) { remote ->
            val args = Bundle().apply { putString("mediaId", "absent") }
            assertTrue(remote.sendCustomCommand(playLibraryCommand, args).awaitResult().resultCode < 0)
            delay(450)
            assertEquals(1, opens.get())
            assertFalse(player.playWhenReady)
            assertEquals(0, player.currentMediaItemIndex)
        }
    }

    @Test
    fun failedCrossfadePreloadAndPrimaryOpenAdvanceOnlyOnceWithVolumeIntact() =
        brokenQueue { service, player, first, bad ->
            val secondary = ExoPlayer.Builder(service.applicationContext).build()
            try {
                var preloadErrors = 0
                secondary.volume = 0f
                secondary.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) { preloadErrors++ }
                })
                service.setField("crossfadePlayer", secondary)
                service.setField("crossfadeGainProcessor", ReplayGainAudioProcessor())
                service.setField("cachedCrossfadeEnabled", true)
                player.volume = 0.41f
                service.start(player, first, service.source(bad), silence("last"))
                until { player.isPlaying }
                val fade = service.field("crossfade") as CrossfadeController
                fade.tick(player, secondary, 1_000L, 2_000L)
                until { player.currentMediaItemIndex == 2 && player.isPlaying }
                assertEquals(1, preloadErrors)
                assertNull(fade.owner)
                assertEquals(0f, secondary.volume, 0f)
                assertFalse(secondary.playWhenReady)
                assertEquals(0.41f, player.volume, 0f)
            } finally {
                service.setField("crossfadePlayer", null)
                secondary.release()
            }
        }

    @Test
    fun controllerStopCancelsPendingRetry() = fault { service, player, opens ->
        service.withController(player) { remote ->
            remote.stop()
            delay(450)
            assertEquals(Player.STATE_IDLE, player.playbackState)
            assertEquals(1, opens.get())
        }
    }

    @Test
    fun changingRepeatModeCancelsPendingRetry() = fault { _, player, opens ->
        player.repeatMode = Player.REPEAT_MODE_ONE
        delay(450)
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertEquals(1, opens.get())
    }

    @Test
    fun controllerPlayAfterD1ExhaustionRestartsOnlyFinalRecording() = withService { service, player ->
        service.setField("cachedGaplessPlaybackEnabled", true)
        val sources = listOf(silence("a", 800), silence("b", 300))
        service.observe(player, sources.map { it.mediaItem })
        service.withController(player) { controller ->
            player.setMediaSources(sources, 1, 0L)
            player.prepare()
            player.play()
            until { controller.playbackState == Player.STATE_ENDED }
            assertEquals("a", player.currentMediaItem?.mediaId)
            val uid = player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).uid
            assertFalse(player.hasNextMediaItem())
            controller.play()
            until { player.isPlaying && player.currentPosition < 600 }
            assertEquals(uid, player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).uid)
            assertEquals(2, player.mediaItemCount)
            assertFalse(player.hasNextMediaItem())
        }
    }
}
