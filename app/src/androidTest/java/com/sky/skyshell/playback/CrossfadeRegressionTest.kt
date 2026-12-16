package com.sky.skyshell.playback

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.session.SessionResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sky.skyshell.history.Outcome
import com.sky.skyshell.history.PrimaryListeningObserver
import com.sky.skyshell.history.Stamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
@RunWith(AndroidJUnit4::class)
class CrossfadeRegressionTest {
    @Test
    fun historyCountsOnlyThePrimaryAcrossShuffledHandoffAndContinuation() =
        withFade(ids = listOf("3","1","2"), startIndex = 1, remaining = 2200L) {
            isolatedHistory { history ->
                var time = 0L
                val observer = PrimaryListeningObserver(primary, history, { false },
                    { Stamp(time, 1700000000000L + time) })
                try {
                    primary.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(0,1,2),51L))
                    primary.shuffleModeEnabled = true
                    service.setField("cachedQueueContinuationEnabled",true)
                    enableTicker()
                    waitUntil { secondary.isPlaying }
                    time = 1000L
                    observer.flush()
                    assertEquals("1",history.page().single().track.mediaId)
                    time = 2000L
                    waitUntil { primary.currentMediaItem?.mediaId == "2" && primary.isPlaying &&
                        primary.hasNextMediaItem() }
                    time = 3000L
                    primary.seekToNextMediaItem()
                    waitUntil { primary.isPlaying && primary.currentMediaItem?.mediaId == "3" }
                    time = 4000L
                    primary.pause()
                    val rows = history.page()
                    assertEquals(listOf("3","2","1"),rows.map { it.track.mediaId })
                    assertEquals(listOf(1000L,1000L,2000L),rows.map { it.activeMs })
                    assertEquals(Outcome.COMPLETED,rows.last().outcome)
                } finally { observer.close() }
            }
        }

    @Test
    fun historyDoesNotCreditFailedSecondaryPreload() = withFade(remaining = 5500L) {
        isolatedHistory { history ->
            var time = 0L
            val observer = PrimaryListeningObserver(primary,history,{false},{ Stamp(time,100000L+time) })
            try {
                tick()
                waitUntil { controller.owner != null }
                (controller.owner as Player.Listener).onPlayerError(
                    PlaybackException("Rejected preload",null,PlaybackException.ERROR_CODE_DECODING_FAILED))
                time = 700L
                observer.flush()
                val row = history.page().single()
                assertEquals("1",row.track.mediaId)
                assertEquals(700L,row.activeMs)
                assertTrue(primary.isPlaying)
            } finally { observer.close() }
        }
    }

    @Test
    fun duplicateTargetDoesNotTriggerEarlyHandoff() = withFade(ids = listOf("1", "1", "3")) {
        val original = primary.uid()
        start()
        waitUntil { secondary.currentPosition >= 220L }
        tick()
        assertEquals("Still on first occurrence", 0, primary.currentMediaItemIndex)
        assertEquals(original, primary.uid())
        assertTrue(primary.volume > 0f && secondary.volume > 0f)
    }

    @Test
    fun suppressionStopsSecondaryDespitePlayIntent() = withFade {
        start()
        primary.setScrubbingModeEnabled(true)
        assertTrue(primary.playWhenReady)
        assertFalse(primary.isPlaying)
        delay(100) // Let the service's batched onEvents callback run.
        tick()
        assertFalse("Secondary restarted during suppression", secondary.playWhenReady)
        assertEquals(0f, secondary.volume, 0f)
        assertEquals(1f, primary.volume, 0f)
    }

    @Test
    fun prematureSecondaryEndRestoresPrimaryAndDoesNotRetry() = withFade {
        start()
        secondary.seekTo(secondary.duration)
        waitUntil { secondary.playbackState == Player.STATE_ENDED || secondary.mediaItemCount == 0 }
        repeat(4) { tick() }
        assertEquals("Primary left muted after secondary ended", 1f, primary.volume, 0f)
        assertEquals(0, secondary.mediaItemCount)
        assertTrue(primary.isPlaying)
        assertEquals(0, primary.currentMediaItemIndex)
    }

    @Test
    fun naturalHandoffAtIncomingPositionKeepsVolumeAndPreviousOccurrence() =
        withFade(ids = listOf("7", "7", "8"), remaining = 1_800L, volume = 0.42f) {
            val original = primary.uid()
            val incoming = primary.uid(1)
            enableTicker()
            waitUntil { secondary.isPlaying && secondary.volume > 0.03f }
            assertEquals(original, primary.uid())
            assertEquals(0.42f, primary.volume + secondary.volume, 0.001f)
            waitUntil { primary.uid() == incoming && primary.isPlaying && controller.owner == null }
            assertTrue("Target restarted at zero", primary.currentPosition > 500)
            assertRetired(0.42f)
            primary.seekToPreviousMediaItem()
            assertEquals(original, primary.uid())
        }

    @Test
    fun removingPreloadedTargetDiscardsItAndAllowsReplacement() = withFade(remaining = 5_700L) {
        tick()
        waitUntil { secondary.playbackState == Player.STATE_READY }
        assertFalse(secondary.playWhenReady)
        primary.removeMediaItem(1)
        assertRetired()
        tick()
        assertEquals("3", secondary.currentMediaItem?.mediaId)
        assertFalse(secondary.playWhenReady)
    }

    @Test
    fun removingActiveTargetNeverSeeksToItemThatInheritsItsIndex() = withFade(volume = 0.58f) {
        service.setField("cachedQueueContinuationEnabled", true)
        val original = primary.uid()
        mix()
        primary.removeMediaItem(1)
        assertRetired(0.58f)
        assertEquals(original, primary.uid())
        assertEquals("3", primary.getMediaItemAt(primary.nextMediaItemIndex).mediaId)
        assertTrue(primary.isPlaying)
        primary.seekToNextMediaItem()
        waitUntil { primary.isPlaying }
        delay(100) // Drain the pending continuation on the service looper.
        assertEquals("3", primary.currentMediaItem?.mediaId)
        assertFalse(primary.hasNextMediaItem())
        assertEquals(2, primary.mediaItemCount)
    }

    @Test
    fun movingSameIdDuplicateAheadOfTargetInvalidatesActiveFade() =
        withFade(ids = listOf("1", "2", "2")) {
            mix()
            val target = primary.uid(1)
            primary.moveMediaItem(2, 1)
            assertTrue(primary.uid(1) != target)
            assertRetired()
            assertEquals(0, primary.currentMediaItemIndex)
        }

    @Test
    fun indexChangeWithSamePairPreservesOwnershipAndHandoff() =
        withFade(ids = listOf("0", "1", "2"), startIndex = 1, remaining = 1_900L) {
            val target = primary.uid(2)
            mix()
            val owner = controller.owner
            primary.removeMediaItem(0)
            assertTrue(controller.owner === owner)
            assertEquals(1, primary.nextMediaItemIndex)
            enableTicker()
            waitUntil { primary.uid() == target && primary.isPlaying }
            assertTrue(primary.currentPosition > 500L)
            assertRetired()
            assertEquals(0, primary.previousMediaItemIndex)
        }

    @Test
    fun obsoleteSecondaryCallbacksCannotFinishANewerSameIdTransition() = withFade {
        mix()
        val old = controller.owner as Player.Listener
        val first = primary.uid()
        primary.setMediaItems(items, 0, 4_500L)
        assertRetired()
        assertTrue(first != primary.uid())
        waitUntil { primary.isPlaying }
        mix()
        val next = controller.owner
        val volume = primary.volume
        old.onPlaybackStateChanged(Player.STATE_ENDED)
        old.onPlayerError(PlaybackException("Obsolete", null, PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertTrue(next != null && controller.owner === next)
        assertEquals(volume, primary.volume, 0f)
        assertTrue(secondary.isPlaying)
    }

    @Test
    fun repeatOneCancelsOverlapAndForbidsPreloading() = withFade {
        mix()
        primary.repeatMode = Player.REPEAT_MODE_ONE
        tick()
        assertRetired()
        assertTrue(primary.isPlaying)
    }

    @Test
    fun shuffleRevalidatesActualUpcomingOccurrence() = withFade {
        primary.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(0, 2, 1), 45L))
        mix()
        primary.shuffleModeEnabled = true
        assertRetired()
        tick()
        assertEquals(2, primary.nextMediaItemIndex)
        assertEquals("3", secondary.currentMediaItem?.mediaId)
    }

    @Test
    fun manualSelectionAndRapidSkipsCannotInheritIncomingPosition() = withFade {
        mix()
        primary.seekTo(1, 1_100L)
        assertRetired()
        assertEquals(1_100L, primary.currentPosition)
        primary.seekToNextMediaItem()
        primary.seekToPreviousMediaItem()
        primary.seekToNextMediaItem()
        tick()
        assertEquals(2, primary.currentMediaItemIndex)
        assertRetired()
    }

    @Test
    fun seekWithinOutgoingWindowCancelsFadeAndPreservesRequestedPosition() = withFade {
        mix()
        primary.seekTo(450L)
        assertRetired()
        assertEquals(450L, primary.currentPosition)
        tick()
        assertRetired()
    }

    @Test
    fun controllerPauseAndLaterPlayLeaveSecondarySilent() = withFade(volume = 0.49f) {
        service.withController(primary) { remote ->
            mix()
            remote.pause()
            waitUntil { !primary.playWhenReady }
            assertRetired(0.49f)
            remote.play()
            waitUntil { primary.isPlaying }
            tick()
            assertRetired(0.49f)
        }
    }

    @Test
    fun volumeChangeDuringFadeWinsOverSavedLevelAndOldCallbacks() = withFade(volume = 0.58f) {
        mix()
        val old = controller.owner as Player.Listener
        primary.volume = 0.23f
        assertRetired(0.23f)
        old.onPlaybackStateChanged(Player.STATE_ENDED)
        tick()
        assertRetired(0.23f)
    }

    @Test
    fun controllerMuteDuringFadeStaysMuted() = withFade(volume = 0.63f) {
        service.withController(primary) { remote ->
            mix()
            remote.volume = 0f
            waitUntil { primary.volume == 0f }
            tick()
            assertRetired(0f)
        }
    }

    @Test
    fun focusLossAndNoisyRouteCallbacksRevokeSecondaryOwnership() {
        for (reason in listOf(
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
        )) {
            withFade(volume = 0.62f) {
                mix()
                // Inject just Media3's notification. No device audio routing is changed.
                listener.onPlayWhenReadyChanged(false, reason)
                listener.onIsPlayingChanged(true)
                tick()
                assertRetired(0.62f)
            }
        }
    }

    @Test
    fun primaryBufferingWithPlayIntentCannotAuthorizeSecondary() = withFade {
        mix()
        assertTrue(primary.playWhenReady)
        listener.onPlaybackStateChanged(Player.STATE_BUFFERING)
        listener.onPlaybackStateChanged(Player.STATE_READY)
        tick()
        assertRetired()
    }

    @Test
    fun lossOfSecondaryAndPrimaryErrorBothReleaseTheOverlap() {
        withFade(volume = 0.34f) {
            mix()
            service.setField("crossfadePlayer", null)
            try {
                tick()
                assertRetired(0.34f)
            } finally {
                service.setField("crossfadePlayer", secondary)
            }
        }
        withFade(volume = 0.53f) {
            mix()
            listener.onPlayerError(
                PlaybackException("Controlled primary error", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
            )
            tick()
            assertRetired(0.53f)
        }
    }

    @Test
    fun veryShortPrimaryUsesOrdinaryAutomaticAdvance() =
        withFade(sourceDuration = 900L, remaining = 850L, volume = 0.37f) {
            tick()
            assertRetired(0.37f)
            waitUntil { primary.currentMediaItemIndex == 1 }
            assertEquals("2", primary.currentMediaItem?.mediaId)
            assertRetired(0.37f)
        }

    @Test
    fun veryShortSecondaryIsNotSkippedOrRepeatedlyPrepared() =
        withFade(remaining = 1_900L, targetDuration = 600L) {
            var preparations = 0
            secondary.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (mediaItem != null) preparations++
                }
            })
            tick()
            waitUntil { secondary.playbackState == Player.STATE_READY }
            repeat(4) { tick() }
            assertRetired()
            assertEquals(1, preparations)
            waitUntil { primary.currentMediaItemIndex == 1 }
            assertEquals("2", primary.currentMediaItem?.mediaId)
        }

    @Test
    fun shortTargetDelaysOverlapUntilThereIsRoomForHandoff() =
        withFade(remaining = 2_500L, targetDuration = 1_700L) {
            tick()
            waitUntil { secondary.playbackState == Player.STATE_READY }
            tick()
            assertFalse(secondary.playWhenReady)
            start()
            assertTrue(primary.duration - primary.currentPosition <= 1_200L)
            assertTrue(primary.duration > primary.currentPosition)
        }

    @Test
    fun missingSecondaryFileDoesNotPreventPrimaryFromPlayingThatOccurrence() =
        withFade(volume = 0.64f) {
            // The primary has a functioning resource. A second open of the URI fails.
            val missing = items[1].buildUpon()
                .setUri(Uri.fromFile(File(service.cacheDir, "absent-${System.nanoTime()}.wav"))).build()
            val sources = listOf(items[0], missing).map {
                SilenceMediaSource.Factory().setDurationUs(2_500_000L).createMediaSource()
                    .apply { updateMediaItem(it) }
            }
            primary.setMediaSources(sources)
            primary.prepare()
            waitUntil { primary.isPlaying }
            var errors = 0
            secondary.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { errors++ }
            })
            tick()
            waitUntil { errors > 0 }
            repeat(4) { tick() }
            assertEquals(1, errors)
            assertRetired(0.64f)
            waitUntil { primary.currentMediaItemIndex == 1 && primary.isPlaying }
            assertEquals("2", primary.currentMediaItem?.mediaId)
        }

    @Test
    fun decoderErrorAndSecondaryRebufferBothRestoreVolume() {
        for (decoderFailure in listOf(true, false)) {
            withFade(volume = 0.45f) {
                mix()
                val callbacks = controller.owner as Player.Listener
                if (decoderFailure) {
                    callbacks.onPlayerError(
                        PlaybackException("Controlled decode failure", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
                    )
                } else {
                    callbacks.onPlaybackStateChanged(Player.STATE_BUFFERING)
                }
                tick()
                assertRetired(0.45f)
                assertTrue(primary.isPlaying)
            }
        }
    }

    @Test
    fun preparationTimeoutStopsBufferingWithoutRetries() = withFade {
        tick()
        assertEquals(Player.STATE_BUFFERING, secondary.playbackState)
        controller.tick(primary, secondary, 4_000L, 2_000L, SystemClock.elapsedRealtime() + 4_100L)
        tick()
        assertRetired()
    }

    @Test
    fun stalledOverlapRestoresVolumeAndLeavesPrimaryRunning() = withFade(volume = 0.38f) {
        mix()
        // Advance only the monotonic watchdog input, not either media position.
        controller.tick(primary, secondary, 4_000L, 2_000L, SystemClock.elapsedRealtime() + 1_600L)
        tick()
        assertRetired(0.38f)
        assertTrue(primary.isPlaying)
    }

    @Test
    fun shuffledContinuationReusesEarlierOccurrenceAcrossHandoffAndExhaustsLibrary() =
        withFade(ids = listOf("3", "1", "2"), startIndex = 1, remaining = 1_900L) {
            val reusable = primary.uid(0)
            val from = primary.uid(1)
            val to = primary.uid(2)
            primary.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(0, 1, 2), 51L))
            primary.shuffleModeEnabled = true
            service.setField("cachedQueueContinuationEnabled", true)
            enableTicker()
            waitUntil { secondary.isPlaying }
            waitUntil { primary.uid() == to && primary.isPlaying && primary.hasNextMediaItem() }
            assertTrue(primary.currentPosition > 500L)
            assertEquals(from, primary.uid(primary.previousMediaItemIndex))
            assertEquals(reusable, primary.uid(primary.nextMediaItemIndex))
            primary.seekToNextMediaItem()
            waitUntil { primary.isPlaying }
            assertEquals(reusable, primary.uid())
            assertFalse(primary.hasNextMediaItem())
            assertEquals(3, primary.mediaItemCount)
            primary.seekToPreviousMediaItem()
            assertEquals(to, primary.uid())
        }

    @Test
    fun clearUpNextCancelsFadeAndSuppressesContinuationAfterLibraryRefresh() = withFade {
        service.setField("cachedQueueContinuationEnabled", true)
        service.withController(primary) { remote ->
            mix()
            val result = remote.sendCustomCommand(clearUpNextCommand, Bundle.EMPTY).awaitResult()
            assertEquals(SessionResult.RESULT_SUCCESS, result.resultCode)
            assertRetired()
            service.scanner { items }
            service.library(refresh = true).awaitResult()
            primary.pause()
            primary.play()
            waitUntil { primary.isPlaying }
            tick()
            assertEquals(1, primary.mediaItemCount)
            assertRetired()
        }
    }

    @Test
    fun catalogRefreshDuringPreloadAndOverlapKeepsOpenResourcesAndQueue() =
        withFade(remaining = 5_200L, volume = 0.55f) {
            val source = primary.uid()
            val target = primary.uid(1)
            tick()
            waitUntil { secondary.playbackState == Player.STATE_READY }
            val owner = controller.owner
            assertTrue(owner != null)
            service.scanner { listOf(items[0], items[2]) }
            service.library(refresh = true).awaitResult()
            assertTrue(controller.owner === owner)
            mix()
            service.scanner { listOf(items[2]) }
            service.library(refresh = true).awaitResult()
            service.withController(primary) { remote ->
                service.scanner { throw SecurityException("Denied refresh") }
                val failed = remote.sendCustomCommand(refreshLibraryCommand, Bundle.EMPTY).awaitResult()
                assertTrue(failed.resultCode < 0)
            }
            tick()
            assertTrue(controller.owner === owner)
            assertTrue(secondary.isPlaying)
            assertEquals(source, primary.uid())
            assertEquals(target, primary.uid(primary.nextMediaItemIndex))
            assertEquals(3, primary.mediaItemCount)
            assertEquals(0.55f, primary.volume + secondary.volume, 0.001f)
        }

    @Test
    fun disablingCrossfadeReleasesOnlyItsOwnVolume() = withFade(volume = 0.44f) {
        val context = InstrumentationRegistry.getInstrumentation().context
        val name = "crossfade-test-${System.nanoTime()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        service.setField("playbackPreferences", prefs)
        try {
            mix()
            val callback = service.field("playbackPreferenceListener") as
                SharedPreferences.OnSharedPreferenceChangeListener
            // Default for the empty, isolated preferences is disabled.
            callback.onSharedPreferenceChanged(prefs, "crossfade_enabled")
            tick()
            assertRetired(0.44f)
            assertTrue(primary.isPlaying)
            assertNull(service.field("pendingGap"))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test
    fun serviceDestroyRestoresVolumeAndRetiresAllFadeCallbacks() = withFade(volume = 0.39f) {
        mix()
        val saved = controller.owner as Player.Listener
        val volumes = mutableListOf<Float>()
        val intents = mutableListOf<Boolean>()
        primary.addListener(object : Player.Listener {
            override fun onVolumeChanged(volume: Float) { volumes.add(volume) }
        })
        secondary.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                intents.add(playWhenReady)
            }
        })
        service.onDestroy()
        saved.onPlaybackStateChanged(Player.STATE_IDLE)
        tick()
        assertNull(controller.owner)
        assertNull(service.field("crossfadePlayer"))
        assertNull(service.field("player"))
        assertEquals(listOf(0.39f), volumes)
        assertEquals(listOf(false), intents)
    }

    private class Fade(
        val service: SkyPlaybackService,
        val primary: ExoPlayer,
        val secondary: ExoPlayer,
        val items: List<MediaItem>,
        val listener: Player.Listener
    ) {
        private val transitionTick = service.javaClass.getDeclaredMethod("tickPlaybackTransitions")
            .apply { isAccessible = true }

        fun tick() { transitionTick.invoke(service) }

        suspend fun waitUntil(condition: () -> Boolean) {
            withTimeout(5_000L) {
                while (!condition()) {
                    primary.playerError?.let { throw it }
                    delay(10)
                }
            }
        }

        suspend fun start() {
            waitUntil {
                tick()
                secondary.playerError?.let { throw it }
                secondary.isPlaying
            }
        }

        val controller get() = service.field("crossfade") as CrossfadeController

        fun enableTicker() {
            service.javaClass.getDeclaredMethod("updateTransitionTicker")
                .apply { isAccessible = true }.invoke(service)
        }

        suspend fun mix() {
            start()
            waitUntil { secondary.currentPosition > 80 }
            tick()
            assertTrue(secondary.volume > 0f)
        }

        fun assertRetired(volume: Float = 1f) {
            assertNull(controller.owner)
            assertFalse(secondary.playWhenReady)
            assertEquals(0f, secondary.volume, 0f)
            assertEquals(0, secondary.mediaItemCount)
            assertEquals(volume, primary.volume, 0f)
        }

        fun Player.uid(index: Int = currentMediaItemIndex) =
            currentTimeline.getWindow(index, Timeline.Window()).uid
    }

    private fun withFade(
        ids: List<String> = listOf("1", "2", "3"),
        remaining: Long = 3_500L,
        startIndex: Int = 0,
        sourceDuration: Long = 8_000L,
        targetDuration: Long = 8_000L,
        volume: Float = 1f,
        test: suspend Fade.() -> Unit
    ) = withService { service, primary ->
        // Match the service's initial level even when a very short source
        // bypasses preloading and the secondary is never touched by a tick.
        val secondary = ExoPlayer.Builder(service.applicationContext).build().apply { this.volume = 0f }
        val files = mutableListOf<File>()
        try {
            val items = withContext(Dispatchers.IO) {
                val standard = silentWav(service.cacheDir, sourceDuration, files)
                val target = if (targetDuration == sourceDuration) standard
                    else silentWav(service.cacheDir, targetDuration, files)
                ids.mapIndexed { index, id ->
                    MediaItem.Builder().setMediaId(id)
                        .setUri(if (index == startIndex + 1) target else standard).build()
                }
            }
            service.setField("crossfadePlayer", secondary)
            service.setField("crossfadeGainProcessor", ReplayGainAudioProcessor())
            service.setField("cachedCrossfadeEnabled", true)
            service.setField("cachedCrossfadeDurationMs", 4_000L)
            service.setField("cachedQueueContinuationEnabled", false)
            val listener = service.observe(primary, items)
            primary.volume = volume
            primary.setMediaItems(items, startIndex, sourceDuration - remaining)
            primary.prepare()
            primary.play()
            val fade = Fade(service, primary, secondary, items, listener)
            fade.waitUntil { primary.isPlaying }
            fade.test()
        } finally {
            if (service.field("player") != null) service.onDestroy()
            withContext(Dispatchers.IO) {
                files.forEach { check(it.delete() || !it.exists()) }
            }
        }
    }

    // Silent mono PCM files exercise actual preparation, duration, decoding and completion.
    private fun silentWav(dir: File, durationMs: Long, files: MutableList<File>): Uri {
        val file = File.createTempFile("crossfade-", ".wav", dir)
        files.add(file)
        val size = durationMs.toInt() * 16
        val wav = ByteBuffer.allocate(size + 44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
        file.writeBytes(wav.array())
        return Uri.fromFile(file)
    }
}
