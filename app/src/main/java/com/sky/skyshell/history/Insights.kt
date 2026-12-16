package com.sky.skyshell.history

import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

internal fun Long.day(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
internal fun LocalDate.pretty(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

internal fun Number.countText(noun: String) = "$this " + if (toLong() == 1L) noun else "${noun}s"

internal fun duration(ms: Long): String {
    val minutes = ms / 60000
    return when {
        ms == 0L -> "0 min"
        ms < 1000 -> "<1 sec"
        minutes == 0L -> "${ms / 1000} sec"
        minutes < 60 -> "$minutes min ${ms / 1000 % 60} sec"
        minutes < 1440 -> "${minutes / 60} h ${minutes % 60} min"
        else -> "${minutes / 1440} d ${minutes / 60 % 24} h ${minutes % 60} min"
    }
}

internal enum class Section { Overview, Tracks, Artists, Albums, History, Recaps }

internal data class Focus(val section: Section, val key: String, val name: String, val subtitle: String = "") :
    java.io.Serializable {
    fun matches(recording: String, artist: String, album: Album) = when (section) {
        Section.Tracks -> key == recording
        Section.Artists -> key == artist
        Section.Albums -> key == album.artist && name == album.name
        else -> false
    }
    val title get() = name.ifBlank { if (section == Section.Albums) "Unknown album" else "Unknown artist" }
}

internal data class Ranking(val focus: Focus, val totals: ListeningTotals, val artworkKey: String?)

internal fun ListeningStats.rankings(section: Section, order: RankBy): List<Ranking> = when (section) {
    Section.Tracks -> recordings.ranked(order).map { (key, totals) ->
        val label = labels.getValue(key)
        val detail = listOf(label.artist.ifBlank { "Unknown artist" }, label.album.ifBlank { "Unknown album" })
        Ranking(Focus(section, key, label.title.ifBlank { "Unknown title" }, detail.joinToString(" · ")), totals, key)
    }
    Section.Artists -> artists.ranked(order).map { (artist, totals) ->
        Ranking(Focus(section, artist, artist), totals, null)
    }
    Section.Albums -> albums.ranked(order).map { (album, totals) ->
        Ranking(Focus(section, album.artist, album.name, album.artist.ifBlank { "Unknown artist" }),
            totals, albumCovers[album])
    }
    else -> emptyList()
}

internal fun compactDates(first: LocalDate, last: LocalDate): String {
    fun LocalDate.print(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH))
    return when {
        first.year != last.year -> "${first.print("MMM d, yyyy")} – ${last.print("MMM d, yyyy")}"
        first.month != last.month -> "${first.print("MMM d")} – ${last.print("MMM d, yyyy")}"
        else -> "${first.print("MMM d")}–${last.print("d, yyyy")}"
    }
}

internal enum class Period(val label: String) {
    Week("Week"), Month("Month"), Year("Year"), All("All Time")
}

internal data class Window(val period: Period, val back: Int, val today: LocalDate, val zone: ZoneId) {
    val range = when (period) {
        Period.Week -> HistoryRange.week(today.minusWeeks(back.toLong()), zone)
        Period.Month -> HistoryRange.month(today.minusMonths(back.toLong()), zone)
        Period.Year -> HistoryRange.year(today.minusYears(back.toLong()), zone)
        Period.All -> HistoryRange.ALL
    }
    val compact = if (period == Period.All) "All recorded dates"
        else compactDates(range.from.day(zone), (range.until - 1).day(zone))
    val label = if (period == Period.All) "All recorded dates"
        else "${range.from.day(zone).pretty()} – ${(range.until - 1).day(zone).pretty()}"
    val recapTitle: String get() {
        val date = range.from.day(zone)
        val label = if (period == Period.Year) date.year.toString()
            else date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
        return "$label · " + if (back == 0) "In progress" else "Recorded recap"
    }
    val monthly = period == Period.Year || period == Period.All

    fun activity(stats: ListeningStats): ActivitySeries {
        val first = if (period == Period.All) stats.total.first?.day(zone)?.withDayOfMonth(1)
            ?: today.withDayOfMonth(1) else range.from.day(zone)
        val end = if (period == Period.All) maxOf(today, (stats.total.last?.minus(1))?.day(zone) ?: today)
            else (range.until - 1).day(zone)
        val count = if (monthly) ChronoUnit.MONTHS.between(first, end) else ChronoUnit.DAYS.between(first, end)
        val best = if (monthly) stats.monthly.maxByOrNull { it.value.activeMs }?.key?.atDay(1)
            else stats.daily.maxByOrNull { it.value.activeMs }?.key
        return ActivitySeries(first, count.toInt() + 1, monthly, best ?: first, stats)
    }
}

internal class ActivitySeries(
    val first: LocalDate, val count: Int, val monthly: Boolean, val peak: LocalDate, val stats: ListeningStats
) {
    private val short = DateTimeFormatter.ofPattern(if (monthly) "MMM yy" else "d MMM")
    private val full = DateTimeFormatter.ofPattern(if (monthly) "MMMM yyyy" else "EEE, d MMM yyyy")
    fun date(i: Int): LocalDate = if (monthly) first.plusMonths(i.toLong()) else first.plusDays(i.toLong())
    fun label(day: LocalDate, compact: Boolean = false): String = day.format(if (compact) short else full)
    fun time(day: LocalDate) = (if (monthly) stats.monthly[YearMonth.from(day)] else stats.daily[day])?.activeMs ?: 0L
}
