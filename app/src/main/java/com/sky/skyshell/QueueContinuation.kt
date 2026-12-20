package com.sky.skyshell.playback

import kotlin.random.Random

/**
 * One cycle belongs to the service, including when the phone UI is disconnected.
 * Window UIDs identify playlist occurrences. Media IDs limit automatic selections only.
 */
internal class QueueContinuation {
    private var occurrences: Map<Any, String> = emptyMap()
    private val history = mutableSetOf<String>()
    private val removed = mutableSetOf<String>()
    private var pausedSeekDeparture: String? = null
    private var suppressed = false
    private var generation = 0L
    private var requestedGeneration: Long? = null

    fun playlistChanged(next: Map<Any, String>, internalEdit: Boolean = false) {
        invalidate()
        if (!internalEdit) {
            // A fresh setMediaItems creates new windows even for the same library and start ID.
            if (next.keys.none { it in occurrences }) {
                history.clear()
                removed.clear()
                suppressed = false
            } else {
                for ((uid, id) in occurrences) {
                    if (uid !in next) removed.add(id)
                }
            }
        }
        pausedSeekDeparture = null
        occurrences = next
    }

    fun consumed(mediaId: String?) {
        if (!mediaId.isNullOrBlank()) history.add(mediaId)
    }

    fun seekFrom(mediaId: String?, playWhenReady: Boolean) {
        pausedSeekDeparture = if (playWhenReady) null else mediaId
        if (playWhenReady) consumed(mediaId)
    }

    fun interactionFinished(skipped: Boolean) {
        if (skipped) consumed(pausedSeekDeparture)
        pausedSeekDeparture = null
    }

    fun clearUpNext() {
        suppressed = true
        invalidate()
    }

    fun preferenceChanged(enabled: Boolean) {
        if (enabled) suppressed = false
        invalidate()
    }

    fun invalidate() {
        generation++
    }

    fun eligible(enabled: Boolean, repeating: Boolean, hasNext: Boolean): Boolean =
        enabled && !suppressed && !repeating && !hasNext

    // At most one scan per unchanged tail, including after a successful empty result.
    fun request(): Long? {
        if (suppressed || requestedGeneration == generation) return null
        requestedGeneration = generation
        return generation
    }

    fun isCurrent(request: Long) = generation == request && requestedGeneration == request

    fun failed(request: Long) {
        if (isCurrent(request)) invalidate()
    }

    fun plan(
        library: List<String>,
        playlist: List<String>,
        order: List<Int>,
        current: Int,
        shuffle: Boolean,
        random: Random = Random.Default
    ): ContinuationPlan? {
        if (suppressed || library.isEmpty() || current !in playlist.indices ||
            order.size != playlist.size || order.lastOrNull() != current
        ) return null

        val currentId = playlist[current]
        val start = library.indexOf(currentId) + 1
        val seen = mutableSetOf<String>()
        val eligible = library.indices.asSequence()
            .map { (start + it) % library.size }
            .filter { index ->
                val id = library[index]
                id.isNotBlank() && id != currentId && id !in history && id !in removed && seen.add(id)
            }
        val selected = if (shuffle) {
            eligible.toList().shuffled(random).take(BATCH_SIZE)
        } else {
            eligible.take(BATCH_SIZE).toList()
        }
        if (selected.isEmpty()) return null

        // Reuse unplayed entries before the selection. Never duplicate the full library
        // or delete an intentional duplicate. One occurrence per ID can be auto-selected.
        val existing = mutableMapOf<String, Int>()
        order.forEach { existing[playlist[it]] = it }
        val additions = mutableListOf<Int>()
        val tail = selected.map { libraryIndex ->
            existing[library[libraryIndex]] ?: (playlist.size + additions.size).also {
                additions.add(libraryIndex)
            }
        }
        val reused = tail.toSet()
        return ContinuationPlan(
            additions = additions,
            tail = tail,
            shuffledOrder = if (shuffle) order.filterNot { it in reused } + tail else null
        )
    }

    private companion object {
        const val BATCH_SIZE = 25
    }
}

/** Indices in additions refer to the library. Tail indices refer to the playlist after adding. */
internal data class ContinuationPlan(
    val additions: List<Int>,
    val tail: List<Int>,
    val shuffledOrder: List<Int>?
) {
    /** Move each selected range to the end, accounting for earlier moves in this batch. */
    fun moveToEnd(size: Int, move: (from: Int, until: Int, destination: Int) -> Unit) {
        var i = 0
        while (i < tail.size) {
            val original = tail[i]
            val from = original - (0 until i).count { tail[it] < original }
            var length = 1
            while (i + length < tail.size && tail[i + length] == original + length) length++
            val destination = size - length
            if (from != destination) move(from, from + length, destination)
            i += length
        }
    }
}

/** A single repeat-off traversal. Reject partial, cyclic or out-of-range orders. */
internal fun playbackOrder(count: Int, first: Int, next: (Int) -> Int): List<Int> {
    val indices = ArrayList<Int>(count)
    val seen = BooleanArray(count)
    var index = first
    while (index in 0 until count && !seen[index]) {
        seen[index] = true
        indices.add(index)
        index = next(index)
    }
    return if (index == -1 && indices.size == count) indices else emptyList()
}
