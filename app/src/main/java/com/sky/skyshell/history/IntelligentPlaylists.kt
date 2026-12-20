package com.sky.skyshell.history

internal enum class CollectionKind(val title: String, val period: Period, val limit: Int) {
    Week("Top 50 This Week", Period.Week, 50),
    Month("Top 50 This Month", Period.Month, 50),
    All("Top 100 All Time", Period.All, 100),
    Rediscover("Rediscover Forgotten Favorites", Period.All, 50);

    companion object {
        const val MIN_PLAYS = 3
        const val INACTIVE_DAYS = 90L
    }

    /** Input is the selected collection's calendar range. Any recent listen resets inactivity. */
    fun preview(stats: ListeningStats, available: Set<String>, now: Long): List<Ranking> {
        val cutoff = now - INACTIVE_DAYS * 86_400_000L
        return stats.rankings(Section.Tracks, RankBy.PLAYS).asSequence()
            .filter { it.focus.key in available }
            .filter { this != Rediscover ||
                it.totals.plays >= MIN_PLAYS && it.totals.last!! <= cutoff }
            .take(limit).toList()
    }
}
