package com.sky.skyshell.playback

import com.sky.skyshell.history.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.LocalDate

class InsightsTest {
    private val zone = ZoneId.of("America/New_York")
    private val date = LocalDate.of(2026, 1, 1)

    @Test fun calendarSeriesHasEmptyDaysAndExcludesCompletionInNextPeriod() {
        val month = Window(Period.Month, 1, date, zone)
        val stats = ListeningStats(month.range, zone)
        val end = month.range.until
        stats.add("a", "One", Album("Band", "Live"), end - 10000, end + 1, end - 1, true)
        val series = month.activity(stats)
        assertEquals(31, series.count)
        assertEquals(0L, series.time(series.first))
        assertEquals(10000L, series.time(series.peak))
        assertEquals(0L, stats.total.completions)
        assertEquals(1L, stats.total.plays)
        assertEquals(12, Window(Period.Year, 1, date, zone).activity(stats).count)
    }

    @Test fun durationDisplaysBriefListensAndLargeTotals() {
        assertEquals("<1 sec", duration(1))
        assertEquals("3 min 2 sec", duration(182000))
        assertEquals("1 h 11 min", duration(4260000))
        assertEquals("10000 d 1 h 0 min", duration(864003600000))
    }
    private val now = 1800000000000L
    private fun playlistStats() = ListeningStats(HistoryRange.ALL, zone).apply {
        for ((key, plays) in listOf("a" to 4, "b" to 4, "c" to 10, "d" to 2, "e" to 0)) {
            labels[key] = TrackLabel("Same title", "Singer", "Live", now)
            repeat(plays + 1) { n ->
                val end = if (key == "a" && n == plays) now else now - 90 * 86400000L
                add(key, "Singer", Album("Band","Live"), end - 35000, end, if (n == plays) null else end - 1)
            }
        }
    }

    @Test fun previewIsStableExcludesMissingAndNeverDuplicatesTiedTitles() {
        val stats = playlistStats()
        val keys = setOf("a","b","d","e")
        for (kind in listOf(CollectionKind.Week, CollectionKind.Month, CollectionKind.All)) {
            assertEquals(listOf("a","b","d"), kind.preview(stats, keys, now).map { it.focus.key })
            assertTrue(kind.preview(stats, emptySet(), now).isEmpty())
        }
        assertEquals("c", stats.rankings(Section.Tracks, RankBy.DURATION).first().focus.key)
        assertEquals(5, stats.rankings(Section.Tracks, RankBy.DURATION).size)
    }

    @Test fun rediscoveryNeedsThreePlaysAndEvenBriefActivityBreaksInactivity() {
        val stats = playlistStats()
        val keys = setOf("a","b","d","e")
        assertEquals(listOf("b"), CollectionKind.Rediscover.preview(stats, keys, now).map { it.focus.key })
        assertTrue(CollectionKind.Rediscover.preview(stats, keys, now - 1).isEmpty())
    }
}
