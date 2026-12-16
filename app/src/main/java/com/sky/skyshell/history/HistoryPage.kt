package com.sky.skyshell.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.sky.skyshell.playback.PlaybackViewModel
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

private const val PAGE_SIZE = 50

internal class HistoryPage(val search: String, val change: (String) -> Unit) {
    val cursors = mutableStateListOf<HistoryPageKey>()
    var events by mutableStateOf<List<ListenEvent>?>(null)
    var more by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var retry by mutableIntStateOf(0)
}

@Composable
internal fun historyPage(repo: ListeningHistory, window: Window, reset: Long, visible: Boolean): HistoryPage {
    var text by rememberSaveable(reset) { mutableStateOf("") }
    val page = remember(window, reset, text) { HistoryPage(text) { text = it } }
    // Forget obsolete results immediately. Only the cursor stack, not older pages, accumulates.
    val cursor = page.cursors.lastOrNull()
    LaunchedEffect(page, cursor, page.retry, visible) {
        if (!visible) return@LaunchedEffect
        page.failed = false
        page.events = null
        if (text.isNotBlank()) delay(250)
        var initial = true
        repo.revision.collect {
            try {
                val rows = repo.page(window.range, page.search, cursor, PAGE_SIZE + 1)
                page.events = rows.take(PAGE_SIZE)
                page.more = rows.size > PAGE_SIZE
                page.failed = false
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { page.failed = true }
            if (!initial) delay(15000)
            initial = false
        }
    }
    return page
}

internal fun LazyListScope.timeline(page: HistoryPage, window: Window, model: PlaybackViewModel,
                                    library: Catalog, toTop: () -> Unit, open: (Focus) -> Unit) {
    item {
        OutlinedTextField(page.search, { page.change(it.take(1024)) }, Modifier.fillMaxWidth(),
            label = { Text("Track, artist or album") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White,
                unfocusedTextColor = Color.White, focusedLabelColor = Color.White, unfocusedLabelColor = muted))
        Note("Newest first · Full listens overlapping this period")
        if (page.cursors.isNotEmpty()) Action("Newer listens") {
            page.cursors.removeAt(page.cursors.lastIndex)
            toTop()
        }
    }
    if (page.failed) item {
        Note("Couldn’t read history.")
        Action("Retry") { page.retry++ }
    }
    val events = page.events
    if (events == null) {
        if (!page.failed) item { Note("Searching history…") }
        return
    }
    if (events.isEmpty()) item { Note("No listens match this search and period.") }
    var previous: java.time.LocalDate? = null
    val formatter = DateTimeFormatter.ofPattern("HH:mm").withZone(window.zone)
    for (event in events) {
        val day = event.first.day(window.zone)
        if (previous != day) item { Heading(day.pretty()) }
        previous = day
        item(key = event.id) {
            val track = event.track
            val focus = Focus(Section.Tracks, event.key, track.title.ifBlank { "Unknown title" },
                "${track.artist.ifBlank { "Unknown artist" }} · ${track.album.ifBlank { "Unknown album" }}")
            val info = buildString {
                append(formatter.format(Instant.ofEpochMilli(event.first)))
                append(" · ${duration(event.activeMs)}")
                append(if (event.qualifiedAt == null) " · Below threshold" else " · Qualified play")
                if (event.outcome == Outcome.COMPLETED) append(" · Completed")
            }
            ListeningRow(model, library, Ranking(focus, ListeningTotals(), event.key), null, info) { open(focus) }
        }
    }
    if (page.more) item {
        Action("Older listens") {
            val last = events.last()
            page.cursors += HistoryPageKey(last.first, last.id)
            toTop()
        }
    }
}
