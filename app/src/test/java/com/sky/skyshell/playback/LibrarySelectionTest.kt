package com.sky.skyshell.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySelectionTest {
    private val catalog = mapOf("a" to "new A", "b" to "new B")

    @Test
    fun filtersMissingNeighborsAndMapsTheExactOccurrence() {
        val requested = listOf("gone", "b", "gone", "a", "b", "gone", "a")
        val result = resolveLibrarySelection(catalog, requested, 4)
        assertEquals(listOf("new B", "new A", "new B", "new A"), result.items)
        assertEquals(2, result.startIndex)
    }

    @Test
    fun implicitStartAndAdditionsKeepDuplicatesAndFreshValues() {
        val ids = listOf("b", "b", "a")
        val expected = LibrarySelection(listOf("new B", "new B", "new A"), -1)
        assertEquals(expected, resolveLibrarySelection(catalog, ids, null))
        assertEquals(expected, resolveLibrarySelection(catalog, ids + "missing", -1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingExplicitStartCannotFallThroughToTheNextSong() {
        resolveLibrarySelection(catalog, listOf("a", "missing", "b"), 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingImplicitFirstSongCannotStartAnotherRecording() {
        resolveLibrarySelection(catalog, listOf("missing", "b"), -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidStartCannotBeClampedIntoTheRemainingList() {
        resolveLibrarySelection(catalog, listOf("a", "b"), 2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun additionsAreAtomicWhenOneItemIsUnavailable() {
        resolveLibrarySelection(catalog, listOf("a", "missing"), null)
    }
}
