package com.sky.skyshell.playback

/** Milliseconds. Short files need room outside the overlap and time for the primary to take over. */
internal object CrossfadeTiming {
    const val MIN_OVERLAP = 500L
    const val PREPARE_TIMEOUT = 4_000L
    private const val SOLO_TIME = 500L
    private const val STALL_TIMEOUT = 1_500L

    // Unknown durations (including Media3 TIME_UNSET) are ineligible.
    fun supportsOverlap(duration: Long) = duration >= SOLO_TIME + MIN_OVERLAP

    fun limit(configured: Long, source: Long, target: Long): Long {
        if (!supportsOverlap(minOf(source, target))) return 0L
        return minOf(configured, source - SOLO_TIME, target - SOLO_TIME)
            .takeIf { it >= MIN_OVERLAP } ?: 0L
    }

    class Progress(private val startedAt: Long, val duration: Long) {
        private var advancedAt = startedAt
        private var lastPosition = 0L

        fun expired(now: Long, position: Long): Boolean {
            // Even slow progress cannot extend an overlap indefinitely.
            if (now - startedAt >= duration + STALL_TIMEOUT ||
                now - advancedAt >= STALL_TIMEOUT
            ) return true
            if (position > lastPosition) {
                lastPosition = position
                advancedAt = now
            }
            return false
        }
    }
}
