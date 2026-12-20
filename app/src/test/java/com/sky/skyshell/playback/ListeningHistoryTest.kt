package com.sky.skyshell.playback

import com.sky.skyshell.history.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ListeningHistoryTest {
    private val track = Recording("7","content://audio/7","Birds","One","Sky","Band",60_000,1200,123)
    private val writes = mutableListOf<ListenDelta>()
    private val meter = ListeningMeter { writes.add(it) }
    private fun at(ms: Long) = Stamp(ms,1_700_000_000_000L + ms)
    private val ny = ZoneId.of("America/New_York")
    private fun utc(s: String) = Instant.parse(s).toEpochMilli()

    @Test fun normalThresholdDoesNotDiscardBriefListening() {
        meter.resume(at(0)) { track }
        meter.finish(at(29999),Outcome.SKIPPED)
        assertEquals(29999L,writes.single().ms)
        assertFalse(PlayPolicy.qualifies(29999,60000,Outcome.SKIPPED))
        assertTrue(PlayPolicy.qualifies(30000,60000,Outcome.SKIPPED))
        assertTrue(PlayPolicy.qualifies(30000,0,Outcome.INTERRUPTED))
        assertFalse(PlayPolicy.qualifies(29999,30000,Outcome.COMPLETED))
    }

    @Test fun shortRequiresNaturalFinishAndFourFifths() {
        assertFalse(PlayPolicy.qualifies(1,15000,Outcome.COMPLETED))
        assertFalse(PlayPolicy.qualifies(12000,15000,Outcome.INTERRUPTED))
        assertFalse(PlayPolicy.qualifies(12000,15001,Outcome.COMPLETED))
        assertTrue(PlayPolicy.qualifies(12001,15001,Outcome.COMPLETED))
        assertTrue(PlayPolicy.qualifies(12000,15000,Outcome.COMPLETED))
        assertFalse(PlayPolicy.qualifies(12000,0,Outcome.COMPLETED))
    }

    @Test fun activeIntervalsExcludeEveryPauseAndResumeOnce() {
        meter.resume(at(0)) { track }
        meter.checkpoint(at(10000))
        meter.pause(at(15000))
        meter.pause(at(35000))
        meter.checkpoint(at(50000))
        meter.resume(at(60000)) { error("lost session") }
        meter.resume(at(63000)) { error("duplicate") }
        meter.finish(at(75000),Outcome.COMPLETED)
        assertEquals(listOf(1L,2L,3L),writes.map { it.sequence })
        assertEquals(1,writes.map { it.id }.distinct().size)
        assertEquals(30000L,writes.sumOf { it.ms })
    }

    @Test fun clockCorrectionsCannotAddOrSubtractActiveTime() {
        meter.resume(Stamp(0,50000)) { track }
        meter.checkpoint(Stamp(5000,100))
        meter.checkpoint(Stamp(9000,99999999))
        meter.finish(Stamp(10000,1),Outcome.INTERRUPTED)
        assertEquals(10000L,writes.sumOf { it.ms })
        assertEquals(listOf(50000L,100L,99999999L),writes.map { it.start })
    }

    @Test fun duplicateAndRepeatCyclesHaveSeparateIdsAndNoPhantomPreload() {
        meter.pause(at(0))
        meter.finish(at(9000),Outcome.SKIPPED)
        repeat(3) {
            val start = 10000L + it * 40000L
            meter.resume(at(start)) { track }
            meter.finish(at(start+40000),Outcome.COMPLETED)
        }
        assertEquals(3,writes.map { it.id }.distinct().size)
        assertEquals(120000L,writes.sumOf { it.ms })
    }

    @Test fun discardRetiresTheEntirePreviousOccurrence() {
        meter.resume(at(0)) { track }
        meter.discard()
        meter.resume(at(5000)) { track }
        meter.finish(at(5100),Outcome.SKIPPED)
        assertEquals(100L,writes.single().ms)
    }

    @Test fun titleIsNeitherASourceIdNorTheOnlyIdentitySignal() {
        assertEquals(track.key,track.copy(title="Renamed").key)
        assertNotEquals(track.key,track.copy(size=2300).key)
        assertNotEquals(track.key,track.copy(addedSeconds=124).key)
        assertNotEquals(track.key,track.copy(source="content://audio/99").key)
        val fallback = track.copy(size=0)
        assertNotEquals(fallback.key,fallback.copy(artist="Different").key)
    }

    private val album = Album("Ensemble","Record")
    @Test fun emptyStatsAndDeterministicRankings() {
        val stats = ListeningStats(HistoryRange.ALL,ny)
        assertNull(stats.total.first)
        assertNull(stats.total.last)
        assertTrue(stats.recordings.ranked(RankBy.PLAYS).isEmpty())
        for (id in listOf("b","a","c")) {
            stats.add(id,id,album,1000,if (id=="c") 90000 else 41000,if (id=="c") null else 30999L)
        }
        assertEquals(listOf("a","b"),stats.recordings.ranked(RankBy.PLAYS).map { it.key })
        assertEquals(listOf("c","a","b"),stats.artists.ranked(RankBy.DURATION).map { it.key })
        assertEquals(2L,stats.albums.getValue(album).plays)
        assertEquals(169000L,stats.total.activeMs)
        assertEquals(1000L,stats.total.first)
        assertEquals(90000L,stats.total.last)
    }

    @Test fun yearAndMonthBoundaryAllocateOnePlayAndSplitTime() {
        val start = utc("2026-12-31T23:59:40Z")
        val next = LocalDate.of(2027,1,1)
        fun stats(range: HistoryRange) = ListeningStats(range,ZoneOffset.UTC).also {
            it.add("k","one",album,start,start+60000,start+29999)
        }
        val all = stats(HistoryRange.ALL)
        assertEquals(listOf(20000L,40000L),all.daily.values.map { it.activeMs })
        assertEquals(listOf(0L,1L),all.monthly.values.map { it.plays })
        assertEquals(40000L,stats(HistoryRange.month(next,ZoneOffset.UTC)).total.activeMs)
        assertEquals(20000L,stats(HistoryRange.year(next.minusDays(1),ZoneOffset.UTC)).total.activeMs)
        assertEquals(60000L,stats(HistoryRange.week(next,ZoneOffset.UTC)).total.activeMs)
        assertEquals(0L,stats(HistoryRange(start+30000,start+31000)).total.plays)
    }

    @Test fun calendarDaysHandleBothDstTransitions() {
        for ((date,hours) in listOf("2026-03-08" to 23,"2026-11-01" to 25)) {
            val day = LocalDate.parse(date)
            val r = HistoryRange.dates(day,day.plusDays(1),ny)
            val stats = ListeningStats(r,ny)
            stats.add("a","a",album,r.from-5000,r.until+5000,r.from-1)
            assertEquals(hours*3600000L,stats.daily.getValue(day).activeMs)
            assertEquals(0L,stats.total.plays)
        }
    }

    @Test fun changingTimeZoneRegroupsTheSameAbsoluteIntervals() {
        val start = utc("2026-02-01T00:00:00Z")
        fun day(zone: ZoneId) = ListeningStats(HistoryRange.ALL,zone).apply {
            add("a","a",album,start,start+1000,null)
        }.daily.keys.single()
        assertEquals("2026-01-31",day(ny).toString())
        assertEquals("2026-02-01",day(ZoneOffset.UTC).toString())
    }

    @Test fun largeHistoryAccumulatesWithoutRetainingRows() {
        val stats = ListeningStats(HistoryRange.ALL,ny)
        repeat(100000) { i ->
            val start = 1700000000000L + i*200000L
            stats.add((i%5000).toString(),(i%250).toString(),album,start,start+180000,start+29999)
        }
        assertEquals(18000000000L,stats.total.activeMs)
        assertEquals(100000L,stats.total.plays)
        assertEquals(5000,stats.recordings.size)
        assertEquals(250,stats.artists.size)
        assertEquals(20L,stats.recordings.getValue("10").plays)
    }
}
