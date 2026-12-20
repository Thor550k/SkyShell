package com.sky.skyshell.playback

internal data class LibrarySelection<T>(val items: List<T>, val startIndex: Int)

/**
 * Resolve by requested occurrence, not by looking up the selected ID in the result.
 * A null start denotes an addition (all entries required). -1 is Media3's default start.
 */
internal fun <T : Any> resolveLibrarySelection(
    byId: Map<String, T>,
    requestedIds: List<String>,
    startIndex: Int?
): LibrarySelection<T> {
    require(startIndex == null || startIndex == -1 || startIndex in requestedIds.indices) {
        "Invalid starting position in the requested playlist."
    }
    val items = ArrayList<T>(requestedIds.size)
    var mapped = -1
    requestedIds.forEachIndexed { index, id ->
        val item = byId[id]
        if (item == null) {
            require(startIndex != null && index != startIndex && !(startIndex == -1 && index == 0)) {
                "This recording is unavailable. Rescan the music library."
            }
        } else {
            if (index == startIndex) mapped = items.size
            items.add(item)
        }
    }
    return LibrarySelection(items, mapped)
}
