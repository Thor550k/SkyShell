package com.sky.skyshell.playback

import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueContinuationTest {
    private val cycle = QueueContinuation()
    private val library = listOf("A", "B", "C", "D", "E")

    @Test
    fun d1StartingOnLastSongReusesTheUnheardPrefixWithoutGrowingThePlaylist() {
        assertEquals(listOf("E", "A", "B", "C", "D"), continueFrom(library))
    }

    @Test
    fun startingMidLibraryKeepsPreviousTrackAndStopsAfterOnePass() {
        cycle.consumed("D")
        cycle.consumed("E")
        val result = continueFrom(library)
        assertEquals(listOf("D", "E", "A", "B", "C"), result)
        listOf("A", "B", "C").forEach(cycle::consumed)
        assertNull(plan(result))
    }

    @Test
    fun repeatOrExistingUpcomingTracksBlockContinuation() {
        assertFalse(cycle.eligible(enabled = false, repeating = false, hasNext = false))
        assertFalse(cycle.eligible(enabled = true, repeating = true, hasNext = false))
        assertFalse(cycle.eligible(enabled = true, repeating = false, hasNext = true))
        assertTrue(cycle.eligible(enabled = true, repeating = false, hasNext = false))
        assertNull(cycle.plan(library, library, library.indices.toList(), 2, false))
    }

    @Test
    fun explicitSkipsCountEvenWhenPausedOrStillBuffering() {
        cycle.seekFrom("A", playWhenReady = false)
        cycle.interactionFinished(skipped = true)
        cycle.seekFrom("B", playWhenReady = true)
        cycle.interactionFinished(skipped = true)
        assertEquals(listOf("A", "B", "E", "C", "D"), continueFrom(library))
    }

    @Test
    fun selectingAnItemFromIdleDoesNotConsumeTheInitiallyCuedSongOrInterveningRows() {
        cycle.seekFrom("A", playWhenReady = false)
        cycle.interactionFinished(skipped = false)
        assertEquals(listOf("E", "A", "B", "C", "D"), continueFrom(library))
    }

    @Test
    fun playlistMovesRetainHistoryAndExplicitRemovalsStayExcluded() {
        cycle.playlistChanged(mapOf(1 to "A", 2 to "B", 3 to "C", 4 to "D"))
        cycle.consumed("A")
        cycle.playlistChanged(mapOf(3 to "C", 1 to "A", 4 to "D"))
        assertEquals(listOf("A", "D", "E", "C"), continueFrom(listOf("C", "A", "D")))
    }

    @Test
    fun clearSuppressesEvenAcrossEditsAndReactivationPreservesHistory() {
        cycle.playlistChanged(mapOf(1 to "A", 2 to "B", 3 to "C"))
        cycle.consumed("A")
        val pending = requireNotNull(cycle.request())
        cycle.clearUpNext()
        cycle.playlistChanged(mapOf(1 to "A", 2 to "B"), internalEdit = true)
        cycle.playlistChanged(mapOf(1 to "A", 2 to "B", 4 to "D"))
        assertFalse(cycle.isCurrent(pending))
        assertNull(cycle.request())
        assertNull(plan(listOf("A", "B", "D")))
        cycle.preferenceChanged(false)
        assertNull(cycle.request())
        cycle.preferenceChanged(true)
        assertNotNull(cycle.request())
        assertEquals(listOf("A", "D", "E", "B", "C"), continueFrom(listOf("A", "B", "D")))
    }

    @Test
    fun replacingAllOccurrencesStartsANewSessionEvenForSameMediaIds() {
        cycle.playlistChanged(mapOf(1 to "A", 2 to "B", 3 to "C"))
        cycle.consumed("A")
        cycle.playlistChanged(mapOf(1 to "A", 3 to "C"))
        cycle.clearUpNext()
        cycle.playlistChanged(mapOf(4 to "A", 5 to "B", 6 to "C"))
        assertEquals(listOf("C", "D", "E", "A", "B"), continueFrom(listOf("A", "B", "C")))
    }

    @Test
    fun staleSuccessAndFailureCannotInterfereWithANewerTailRequest() {
        val old = requireNotNull(cycle.request())
        assertNull(cycle.request())
        cycle.playlistChanged(mapOf(1 to "B"))
        val recent = requireNotNull(cycle.request())
        cycle.failed(old)
        assertFalse(cycle.isCurrent(old))
        assertTrue(cycle.isCurrent(recent))
        assertNull(cycle.request())
        cycle.failed(recent)
        val retry = requireNotNull(cycle.request())
        cycle.invalidate() // selection or mode change
        assertFalse(cycle.isCurrent(retry))
        val pending = requireNotNull(cycle.request())
        cycle.preferenceChanged(false)
        cycle.preferenceChanged(true)
        assertFalse(cycle.isCurrent(pending))
    }

    @Test
    fun manualDuplicatesSurviveAndLibraryDuplicatesCannotGenerateExtraCopies() {
        val playlist = listOf("B", "A", "A", "C")
        val catalog = listOf("", "A", "A", "B", "C", "D", "D")
        assertEquals(listOf("A", "C", "D", "A", "B"), continueFrom(playlist, catalog))
    }

    @Test
    fun singleSongAndEmptyCatalogsTerminate() {
        assertNull(plan(listOf("A"), listOf("A")))
        assertNull(plan(listOf("A"), emptyList()))
        assertNull(plan(emptyList()))
    }

    @Test
    fun autoSingleSelectionUsesCanonicalOrderAndBoundsEachBatch() {
        val catalog = (0..60).map(Int::toString)
        var playlist = listOf("56")
        for (size in listOf(26, 51, 61)) {
            playlist.forEach(cycle::consumed)
            playlist = continueFrom(playlist, catalog)
            assertEquals(size, playlist.size)
        }
        assertEquals(catalog.drop(56) + catalog.take(56), playlist)
        playlist.forEach(cycle::consumed)
        assertNull(plan(playlist, catalog))
    }

    @Test
    fun mixedMovesAndAdditionsPreservePlayedRowsAcrossAllFiveSongOrders() {
        fun check(prefix: List<String>, remaining: List<String>) {
            if (remaining.isEmpty()) {
                val playlist = prefix + "Z"
                val catalog = listOf("A", "X", "B", "C", "Y", "D", "E", "Z")
                assertEquals("playlist=$playlist", listOf("Z") + catalog.dropLast(1),
                    continueFrom(playlist, catalog))
                return
            }
            for (next in remaining) check(prefix + next, remaining - next)
        }
        check(emptyList(), library)
    }

    @Test
    fun shuffledTailTraversesActualMedia3OrderWithHistoryAndNoDuplicateInsertions() {
        val playlist = listOf("A", "E", "B", "C")
        val initial = ShuffleOrder.DefaultShuffleOrder(intArrayOf(2, 0, 3, 1), 12L)
        val order = traverse(initial)
        cycle.consumed("B")
        cycle.consumed("C")
        val permutations = mutableSetOf<List<String>>()
        repeat(30) { seed ->
            val plan = requireNotNull(cycle.plan(library, playlist, order, 1, true, Random(seed)))
            val updated = playlist + plan.additions.map(library::get)
            val target = requireNotNull(plan.shuffledOrder)
            val applied = ShuffleOrder.DefaultShuffleOrder(target.toIntArray(), seed.toLong())
            val actual = traverse(applied)
            assertEquals(target, actual)
            assertEquals(listOf("B", "C", "E"), actual.take(3).map(updated::get))
            assertEquals(3, applied.getPreviousIndex(1))
            assertEquals(actual[3], applied.getNextIndex(1))
            assertEquals(5, actual.size)
            val tail = actual.drop(3).map(updated::get)
            assertEquals(setOf("A", "D"), tail.toSet())
            permutations.add(tail)
        }
        assertEquals(2, permutations.size)
    }

    @Test
    fun fullShuffledLibraryTraversesMultipleBatchesWithoutGrowthOrLosingPrevious() {
        val catalog = (0..60).map(Int::toString)
        var order = traverse(ShuffleOrder.DefaultShuffleOrder(catalog.size, 53L))
        val played = mutableListOf(order.last())
        val random = Random(42)
        for (expectedSize in listOf(25, 25, 10)) {
            val current = played.last()
            cycle.consumed(catalog[current])
            val plan = requireNotNull(cycle.plan(catalog, catalog, order, current, true, random))
            assertTrue(plan.additions.isEmpty())
            val applied = ShuffleOrder.DefaultShuffleOrder(
                requireNotNull(plan.shuffledOrder).toIntArray(), random.nextLong()
            )
            order = traverse(applied)
            assertEquals(catalog.size, order.size)
            val upcoming = order.drop(order.indexOf(current) + 1)
            assertEquals(expectedSize, upcoming.size)
            for (index in upcoming) {
                assertEquals(played.last(), applied.getPreviousIndex(index))
                assertTrue(index !in played)
                played.add(index)
                cycle.consumed(catalog[index])
            }
        }
        assertEquals(catalog.indices.toSet(), played.toSet())
        assertNull(cycle.plan(catalog, catalog, order, played.last(), true, random))
    }

    @Test
    fun badTraversalsAreRejected() {
        assertTrue(playbackOrder(3, 1) { -1 }.isEmpty())
        assertTrue(playbackOrder(3, 0) { (it + 1) % 3 }.isEmpty())
        assertTrue(playbackOrder(3, 0) { it + 1 }.isEmpty())
    }

    private fun traverse(order: ShuffleOrder) =
        playbackOrder(order.length, order.firstIndex, order::getNextIndex)

    private fun plan(playlist: List<String>, catalog: List<String> = library) =
        cycle.plan(catalog, playlist, playlist.indices.toList(), playlist.lastIndex, false)

    // Apply the same move indices as Player.moveMediaItems to a plain list.
    private fun continueFrom(playlist: List<String>, catalog: List<String> = library): List<String> {
        val edit = requireNotNull(plan(playlist, catalog))
        val result = (playlist + edit.additions.map(catalog::get)).toMutableList()
        edit.moveToEnd(result.size) { from, until, destination ->
            val range = result.subList(from, until)
            val moved = range.toList()
            range.clear()
            result.addAll(destination, moved)
        }
        return result
    }
}
