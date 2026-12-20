package com.sky.skyshell.history

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Absolute UTC milliseconds, inclusive lower and exclusive upper bound. */
internal data class HistoryRange(val from: Long, val until: Long) {
    init { require(from < until) }

    companion object {
        val ALL = HistoryRange(Long.MIN_VALUE, Long.MAX_VALUE)

        fun dates(first: LocalDate, endExclusive: LocalDate, zone: ZoneId) = HistoryRange(
            first.atStartOfDay(zone).toInstant().toEpochMilli(),
            endExclusive.atStartOfDay(zone).toInstant().toEpochMilli()
        )

        fun week(today: LocalDate, zone: ZoneId, firstDay: DayOfWeek = DayOfWeek.MONDAY): HistoryRange {
            val start = today.with(TemporalAdjusters.previousOrSame(firstDay))
            return dates(start, start.plusWeeks(1), zone)
        }

        fun month(today: LocalDate, zone: ZoneId): HistoryRange {
            val start = today.withDayOfMonth(1)
            return dates(start, start.plusMonths(1), zone)
        }

        fun year(today: LocalDate, zone: ZoneId): HistoryRange {
            val start = today.withDayOfYear(1)
            return dates(start, start.plusYears(1), zone)
        }
    }
}

internal data class Album(val artist: String, val name: String) : Comparable<Album> {
    override fun compareTo(other: Album) = compareValuesBy(this, other, Album::artist, Album::name)
}

internal data class TrackLabel(val title: String, val artist: String, val album: String, val at: Long)

internal enum class RankBy { PLAYS, DURATION }

internal class ListeningTotals {
    var activeMs = 0L
        private set
    var plays = 0L
        private set
    var completions = 0L
        private set
    var first: Long? = null
        private set
    var last: Long? = null
        private set

    internal fun add(start: Long, end: Long, qualified: Boolean, completed: Boolean = false) {
        if (completed) completions++
        activeMs += end - start
        if (qualified) plays++
        first = minOf(first ?: start, start)
        last = maxOf(last ?: end, end)
    }
}

internal fun <K : Comparable<K>> Map<K, ListeningTotals>.ranked(by: RankBy) = entries
    .filter { by == RankBy.DURATION || it.value.plays > 0 }
    .sortedWith(compareByDescending<Map.Entry<K, ListeningTotals>> {
        if (by == RankBy.PLAYS) it.value.plays else it.value.activeMs
    }.thenBy { it.key })

/** Stream the indexed intervals once. Memory follows distinct groups, not listening events. */
internal class ListeningStats(private val range: HistoryRange, private val zone: ZoneId) {
    val total = ListeningTotals()
    val albumCovers = mutableMapOf<Album, String>()
    val labels = mutableMapOf<String, TrackLabel>()
    val recordings = mutableMapOf<String, ListeningTotals>()
    val artists = mutableMapOf<String, ListeningTotals>()
    val albums = mutableMapOf<Album, ListeningTotals>()
    val daily = sortedMapOf<LocalDate, ListeningTotals>()
    val monthly = sortedMapOf<YearMonth, ListeningTotals>()

    // The qualifying millisecond belongs to one interval, even if the clock went backwards.
    fun add(key: String, artist: String, album: Album, start: Long, end: Long, qualifiedAt: Long?, completed: Boolean = false) {
        var cursor = maxOf(start, range.from)
        val stop = minOf(end, range.until)
        if (cursor >= stop) return
        val play = qualifiedAt != null && qualifiedAt in cursor until stop
        val finish = completed && stop == end
        total.add(cursor, stop, play, finish)
        recordings.getOrPut(key, ::ListeningTotals).add(cursor, stop, play, finish)
        artists.getOrPut(artist, ::ListeningTotals).add(cursor, stop, play, finish)
        albums.getOrPut(album, ::ListeningTotals).add(cursor, stop, play, finish)
        while (cursor < stop) {
            val day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
            val next = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val boundary = minOf(stop, next)
            check(boundary > cursor)
            val dayPlay = play && qualifiedAt!! in cursor until boundary
            daily.getOrPut(day, ::ListeningTotals).add(cursor, boundary, dayPlay, finish && boundary == end)
            monthly.getOrPut(YearMonth.from(day), ::ListeningTotals).add(cursor, boundary, dayPlay, finish && boundary == end)
            cursor = boundary
        }
    }
}
