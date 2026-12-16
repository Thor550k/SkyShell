package com.sky.skyshell

import com.sky.skyshell.playback.SongUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM coverage of the rows consumed by QueueList, after Media3 order has been resolved. */
class QueueEntriesTest {
    @Test
    fun emptyQueueHasNoRows() {
        assertTrue(rows(emptyList()).isEmpty())
    }

    @Test
    fun displayedIndicesPreserveEveryPermutationIncludingTheActiveRow() {
        val playlist = listOf(song("A"), song("B", current = true), song("C"))
        for (first in playlist.indices) {
            for (second in playlist.indices.filter { it != first }) {
                val third = playlist.indices.single { it != first && it != second }
                val order = listOf(first, second, third)
                val result = rows(order.map(playlist::get))

                assertEquals(order.size, result.size)
                order.forEachIndexed { row, index ->
                    assertSame("order=$order row=$row", playlist[index], result[row].song)
                }
                assertEquals(order.indexOf(1), result.indexOfFirst { it.song.isCurrent })
            }
        }
    }

    @Test
    fun identicalOccurrencesHaveDistinctKeysEvenWithDelimiterLikeIds() {
        val shared = song("A")
        val input = listOf(shared, song("A:1"), shared, song("1:A:0"), shared, song("A:1"))
        val result = rows(input)

        assertEquals(input.size, result.map { it.key }.toSet().size)
        input.indices.forEach { assertSame(input[it], result[it].song) }
    }

    @Test
    fun movingPlaybackBetweenDuplicatesDoesNotChangeRowKeys() {
        val queue = listOf(song("A", current = true), song("B"), song("A"))
        val updated = queue.mapIndexed { index, song -> song.copy(isCurrent = index == 2) }
        val before = rows(queue)
        val after = rows(updated)

        assertEquals(before.map { it.key }, after.map { it.key })
        assertEquals(after.last(), after.single { it.song.isCurrent })
    }

    @Test
    fun reorderingUnrelatedSongsPreservesKeysForEachOccurrence() {
        val before = rows(listOf(song("A"), song("B"), song("A"), song("C")))
        val after = rows(listOf(song("C"), song("A"), song("A"), song("B")))

        assertEquals(listOf(3, 0, 2, 1).map { before[it].key }, after.map { it.key })
    }

    private fun song(id: String, current: Boolean = false) =
        SongUiModel(id, "Shared title", "Artist", "Album", 0L, current)

    private data class Row(val key: String, val song: SongUiModel)

    // Keep access to the private top-level production function in one place.
    // These tests deliberately do not prescribe a key encoding or recreate the algorithm.
    private fun rows(queue: List<SongUiModel>): List<Row> {
        val build = Class.forName("com.sky.skyshell.QueueScreenKt")
            .getDeclaredMethod("buildQueueEntries", List::class.java)
            .apply { isAccessible = true }
        val entries = build.invoke(null, queue) as List<*>
        return entries.map { entry ->
            val type = requireNotNull(entry).javaClass
            Row(
                type.getDeclaredMethod("getKey").invoke(entry) as String,
                type.getDeclaredMethod("getSong").invoke(entry) as SongUiModel
            )
        }
    }
}
