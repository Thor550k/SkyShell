package com.sky.skyshell.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeTimingTest {
    @Test
    fun ordinaryTracksRetainConfiguredOverlap() {
        assertEquals(5_000L, CrossfadeTiming.limit(5_000, 180_000, 120_000))
    }

    @Test
    fun bothRecordingsNeedRoomOutsideTheFade() {
        assertEquals(1_000L, CrossfadeTiming.limit(12_000, 1_500, 60_000))
        assertEquals(1_000L, CrossfadeTiming.limit(12_000, 60_000, 1_500))
        assertEquals(500L, CrossfadeTiming.limit(12_000, 1_000, 1_000))
    }

    @Test
    fun unknownOrVeryShortDurationFallsBackToPrimary() {
        for (duration in listOf(Long.MIN_VALUE + 1, -1L, 0L, 350L, 999L)) {
            assertEquals(0L, CrossfadeTiming.limit(4_000, duration, 8_000))
            assertEquals(0L, CrossfadeTiming.limit(4_000, 8_000, duration))
        }
    }

    @Test
    fun frozenPlayheadHasBoundedRecoveryEvenAfterInitialProgress() {
        val progress = CrossfadeTiming.Progress(10_000, 5_000)
        assertFalse(progress.expired(11_000, 980))
        assertFalse(progress.expired(12_499, 980))
        assertTrue(progress.expired(12_500, 980))
    }

    @Test
    fun occasionalProgressCannotExtendOverlapIndefinitely() {
        val progress = CrossfadeTiming.Progress(0, 2_500)
        assertFalse(progress.expired(1_000, 10))
        assertFalse(progress.expired(2_000, 20))
        assertFalse(progress.expired(3_000, 30))
        assertTrue(progress.expired(4_000, 40))
    }
}
