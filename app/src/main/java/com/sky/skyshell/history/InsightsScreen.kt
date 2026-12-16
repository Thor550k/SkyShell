package com.sky.skyshell.history

import com.sky.skyshell.NexusShape
import com.sky.skyshell.Vesper
import com.sky.skyshell.Symbol
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.*
import java.time.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.*

internal val LocalInsightState = staticCompositionLocalOf<SaveableStateHolder> { error("Missing shell") }
internal val LocalHistory = staticCompositionLocalOf<ListeningHistory?> { null }

@Composable
internal fun historyRepository() = LocalHistory.current ?: ListeningHistory.get(LocalContext.current)

internal val muted = Color(0xFFC2C6D0)

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().skyShellGlass().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
internal fun Heading(text: String) = Text(text, color = LocalSkyShellAccent.current.headingColor,
    fontSize = 21.sp, fontWeight = FontWeight.Bold)

@Composable
internal fun Note(text: String) = Text(text, color = muted, fontSize = 14.sp)

@Composable
internal fun Choice(label: String, selected: Boolean, modifier: Modifier = Modifier, action: () -> Unit) {
    val accent = LocalSkyShellAccent.current
    Box(modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .background(if (selected) accent.graphicColor.copy(alpha = .24f) else Color.White.copy(.06f),
            RoundedCornerShape(12.dp))
        .semantics { this.selected = selected }
        .clickable(role = Role.Tab, onClick = action).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Color.White else muted,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp),
            maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
internal fun Choices(content: @Composable RowScope.() -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
internal fun Action(text: String, enabled: Boolean = true, action: () -> Unit) {
    TextButton(onClick = action, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(text, color = if (enabled) LocalSkyShellAccent.current.accentColor else Color.Gray)
    }
}

@Composable
private fun ActivityChart(series: ActivitySeries) {
    var selected by rememberSaveable(series.first.toEpochDay(), series.monthly, series.count) {
        mutableLongStateOf(series.peak.toEpochDay())
    }
    val day = LocalDate.ofEpochDay(selected).takeIf { it >= series.first && it <= series.date(series.count - 1) } ?: series.peak
    val peak = series.time(series.peak)
    val accent = LocalSkyShellAccent.current
    Panel {
        Heading("Listening activity")
        Note("Peak · ${series.label(series.peak)} · ${duration(peak)}")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val weekly = series.count == 7 && !series.monthly
            val cell = if (weekly) maxOf(48.dp, maxWidth / 7) else 52.dp
            LazyRow(Modifier.fillMaxWidth()) {
                items(series.count) { i ->
                    val date = series.date(i)
                    val time = series.time(date)
                    val chosen = date == day
                    Column(Modifier.widthIn(min = cell)
                        .clickable { selected = date.toEpochDay() }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${series.label(date)}, ${duration(time)}"
                            this.selected = chosen
                        }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(86.dp).width(24.dp)
                            .testTag(if (time == 0L) "empty slot" else "active slot")
                            .background(Color.White.copy(.08f), NexusShape)
                            .then(if (chosen) Modifier.border(1.dp, Color.White, NexusShape) else Modifier),
                            contentAlignment = Alignment.BottomCenter) {
                            if (time > 0L) {
                                val height = maxOf(4.dp, 86.dp * (time.toFloat() / peak))
                                Box(Modifier.fillMaxWidth().height(height)
                                    .background(if (chosen) Color.White else accent.graphicColor, NexusShape))
                            }
                        }
                        val label = if (weekly) date.dayOfWeek.getDisplayName(
                            java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                            else series.label(date, true)
                        Text(label, Modifier.padding(horizontal = 2.dp), color = if (chosen) Color.White else muted,
                            fontSize = 12.sp)
                    }
                }
            }
        }
        Text("${series.label(day)} · ${duration(series.time(day))}",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White)
    }
}

@Composable
private fun Summary(stats: ListeningStats) {
    Panel {
        Note("Active listening")
        Text(duration(stats.total.activeMs), color = Color.White, fontSize = 32.sp,
            lineHeight = 39.sp, fontWeight = FontWeight.Bold)
        Heading(stats.total.plays.countText("qualified play"))
        Note(stats.total.completions.countText("natural completion"))
        HorizontalDivider(color = Color.White.copy(.14f))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 3) {
            listOf(stats.recordings.size to "track", stats.artists.size to "artist",
                stats.albums.size to "album").forEach { (number, unit) ->
                Column(Modifier.weight(1f).background(Color.White.copy(.06f), RoundedCornerShape(10.dp))
                    .semantics(mergeDescendants = true) { contentDescription = number.countText(unit) }
                    .padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(number.toString(), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (number == 1) unit else unit + "s", color = muted, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun WindowDates(window: Window, modifier: Modifier = Modifier) {
    Text(window.compact, modifier.clearAndSetSemantics { contentDescription = window.label },
        color = Color.White, textAlign = TextAlign.Center)
}

@Composable
private fun CountExplanation() {
    var open by rememberSaveable { mutableStateOf(false) }
    Action(if (open) "Hide explanation" else "How listening counts") { open = !open }
    if (open) Panel {
        Heading("How listening counts")
        Note("Active time includes every recorded second of playback, even brief listens. Pauses and skipped distance add no time.")
        Note("A play qualifies at 30 seconds. For shorter recordings, a natural finish with at least 80% heard also qualifies.")
        Note("Natural completions count recordings that reach their end normally. A play can qualify before it finishes.")
    }
}

@Composable
private fun CollectionButtons(play: (Boolean) -> Unit) {
    val accent = LocalSkyShellAccent.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { play(false) }, shape = NexusShape, modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent.surfaceColor, contentColor = accent.onBaseColor)) {
            Vesper(Symbol.Play, accent.onBaseColor, 18.dp, describe = false)
            Spacer(Modifier.width(6.dp))
            Text("Play")
        }
        OutlinedButton(onClick = { play(true) }, shape = NexusShape, modifier = Modifier.heightIn(min = 48.dp),
            border = BorderStroke(1.dp, accent.controlColor)) {
            Vesper(Symbol.Shuffle, accent.accentColor, 19.dp, describe = false)
            Spacer(Modifier.width(6.dp))
            Text("Shuffle", color = accent.accentColor)
        }
    }
}

internal data class Report(
    val stats: ListeningStats, val series: ActivitySeries, val rows: List<Ranking>,
    val previous: ListeningTotals?, val highlights: Map<Section, List<Ranking>>
)

@Composable
internal fun InsightsScreen(model: PlaybackViewModel) {
    var manage by rememberSaveable { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    if (manage) HistorySettings { manage = false }
    else holder.SaveableStateProvider("dashboard") { InsightsContent(model) { manage = true } }
}

@Composable
private fun InsightsContent(model: PlaybackViewModel, manage: () -> Unit) {
    val repo = historyRepository()
    val reset by repo.reset.collectAsState()
    val gate by repo.gate.collectAsState()
    val library = catalog(model)
    var section by rememberSaveable { mutableStateOf(Section.Overview) }
    var order by rememberSaveable { mutableStateOf(RankBy.PLAYS) }
    var focus by rememberSaveable { mutableStateOf<Focus?>(null) }
    var playlist by rememberSaveable { mutableStateOf<CollectionKind?>(null) }
    val collection = playlist
    BackHandler(collection != null) { playlist = null }
    var lastReset by rememberSaveable { mutableLongStateOf(reset) }
    LaunchedEffect(reset) {
        if (lastReset != reset) {
            focus = null
            lastReset = reset
        }
    }
    val detail = focus.takeIf { lastReset == reset }
    BackHandler(detail != null) { focus = null }
    val states = rememberSaveableStateHolder()
    var period by rememberSaveable { mutableStateOf(Period.Week) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val clock by produceState(ZoneId.systemDefault() to LocalDate.now()) {
        while (true) {
            val zone = ZoneId.systemDefault()
            value = zone to LocalDate.now(zone)
            delay(30000)
        }
    }
    var recapPeriod by rememberSaveable { mutableStateOf(Period.Month) }
    var recapBack by rememberSaveable { mutableIntStateOf(0) }
    val recap = section == Section.Recaps
    val range = if (recap) recapPeriod else period
    val distance = if (recap) recapBack else back
    val window = remember(range, distance, clock, collection) {
        Window(collection?.period ?: range, if (collection == null) distance else 0, clock.second, clock.first)
    }
    var retry by remember { mutableIntStateOf(0) }
    val query = Triple(section, detail, order)
    val catalogKey = if (collection == null) null else library
    var report by remember(window, reset, query, collection, catalogKey) { mutableStateOf<Report?>(null) }
    var failed by remember(window, reset, query, collection, catalogKey) { mutableStateOf(false) }
    val history = if (section == Section.History) historyPage(repo, window, reset, detail == null) else null
    val page = history.takeIf { detail == null }
    LaunchedEffect(window, reset, query, retry, collection, catalogKey) {
        if (page != null) return@LaunchedEffect
        failed = false
        var initial = true
        repo.revision.collect {
            try {
                val stats = repo.statistics(window.range, window.zone, detail)
                val highlights = recap && detail == null && stats.total.activeMs > 0
                val previous = if (highlights) repo.statistics(
                    window.copy(back = distance + 1).range, window.zone).total else null
                report = withContext(Dispatchers.Default) {
                    val rows = if (collection != null) collection.preview(stats, library.keys, System.currentTimeMillis())
                        else if (detail == null) stats.rankings(query.first, query.third)
                        else stats.rankings(Section.Tracks, RankBy.DURATION)
                    val top = if (highlights) listOf(Section.Tracks, Section.Artists, Section.Albums)
                        .associateWith { part -> stats.rankings(part, RankBy.DURATION).take(3) }
                        else emptyMap()
                    Report(stats, window.activity(stats), rows, previous, top)
                }
                failed = false
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            // Conflate writes during playback. A new period or restore bypasses this delay.
            if (!initial) delay(15000)
            initial = false
        }
    }
    val result = report
    states.SaveableStateProvider(when {
        detail != null -> "Detail"
        collection != null -> "Playlist"
        else -> section.name
    }) {
        val list = rememberLazyListState()
        // The loading list is shorter. Retain the last loaded position across tab changes.
        val anchor = rememberSaveable(window, reset, detail, collection) { intArrayOf(0, 0) }
        val ready = result != null || page?.events != null
        LaunchedEffect(ready) {
            if (ready && anchor[0] > 0) list.scrollToItem(anchor[0], anchor[1])
        }
        DisposableEffect(list, ready) {
            onDispose {
                if (ready) {
                    anchor[0] = list.firstVisibleItemIndex
                    anchor[1] = list.firstVisibleItemScrollOffset
                }
            }
        }
        val scope = rememberCoroutineScope()
        LazyColumn(Modifier.fillMaxSize().padding(bottom = 88.dp), state = list,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Insights", color = LocalSkyShellAccent.current.headingColor,
                        fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Action("Manage history", action = manage)
                }
                if (gate.generation > 0 && !gate.enabled) Note("Tracking is off · Saved listens remain available")
            }
            if (collection != null) {
                item {
                    Action("Back to overview") { playlist = null }
                    Heading(collection.title)
                    WindowDates(window)
                    if (collection == CollectionKind.Rediscover) {
                        Note("At least ${CollectionKind.MIN_PLAYS} qualified plays and no listening in ${CollectionKind.INACTIVE_DAYS} days.")
                    }
                }
                when {
                    failed -> item { Action("Couldn’t load playlist · Retry") { retry++ } }
                    result == null -> item { Note("Building playlist…") }
                    result.rows.isEmpty() -> item {
                        Note("No matching recordings in the current library yet.")
                    }
                    else -> {
                        item {
                            var message by remember { mutableStateOf("") }
                            fun play(shuffle: Boolean) {
                                message = "Checking availability…"
                                model.playCollection(result.rows.map { it.focus.key }, shuffle) { started ->
                                    message = if (started) "Playback requested" else
                                        "Couldn’t start this selection. Check the library and try again."
                                }
                            }
                            Note("${result.rows.size} available · Updates with your listening")
                            CollectionButtons(::play)
                            if (message.isNotEmpty()) Note(message)
                        }
                        itemsIndexed(result.rows) { i, row ->
                            ListeningRow(model, library, row, i + 1, row.totals.line())
                        }
                    }
                }
                return@LazyColumn
            }
            item {
                if (detail != null) {
                    Action("Back to ${section.name}") { focus = null }
                    Heading(detail.title)
                    if (detail.subtitle.isNotEmpty()) Note(detail.subtitle)
                    if (detail.section == Section.Tracks && detail.key !in library) Note("Unavailable in library")
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 3,
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Section.entries.forEach { page ->
                            Choice(page.name, section == page, Modifier.weight(1f)) { section = page }
                        }
                    }
                }
            }
            item {
                Choices {
                    val options = if (recap) listOf(Period.Month, Period.Year) else Period.entries
                    options.forEach { option ->
                        Choice(option.label, range == option) {
                            if (recap) { recapPeriod = option; recapBack = 0 }
                            else { period = option; back = 0 }
                        }
                    }
                }
                val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
                if (large) WindowDates(window, Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (range != Period.All) Action("Earlier") { if (recap) recapBack++ else back++ }
                    if (!large) WindowDates(window, Modifier.weight(1f))
                    if (range != Period.All) Action("Later", distance > 0) { if (recap) recapBack-- else back-- }
                }
            }
            if (recap && detail == null) item {
                Heading(window.recapTitle)
                Note("Based only on recorded listening. Tracking may cover part of this period.")
            }
            if (page != null) {
                timeline(page, window, model, library, { scope.launch { list.scrollToItem(3) } }) { focus = it }
                return@LazyColumn
            }
            val ranking = section in listOf(Section.Tracks, Section.Artists, Section.Albums)
            if (detail == null && ranking) item {
                Choices {
                    Choice("Qualified plays", order == RankBy.PLAYS) { order = RankBy.PLAYS }
                    Choice("Listening time", order == RankBy.DURATION) { order = RankBy.DURATION }
                }
            }
            if (failed) item {
                Panel {
                    Note("Couldn’t load listening history.")
                    Action("Retry") { retry++ }
                }
            }
            if (result == null) {
                if (!failed) item { Note("Loading listening activity…") }
            } else if (result.stats.total.activeMs == 0L) {
                item { Panel {
                    Heading("Listening activity")
                    Note("No listening recorded for this period. Try another date or play some music.")
                } }
            } else {
                if (detail != null) {
                    item {
                        Panel {
                            val totals = result.stats.total
                            Heading(duration(totals.activeMs))
                            Note("${totals.plays.countText("qualified play")} · ${totals.completions.countText("natural completion")}")
                            Note("First · ${totals.first!!.day(window.zone).pretty()}")
                            Note("Latest · ${(totals.last!! - 1).day(window.zone).pretty()}")
                        }
                    }
                    item { ActivityChart(result.series) }
                    if (detail.section != Section.Tracks) item { Heading("Associated tracks") }
                }
                if (ranking || detail != null) {
                    if (result.rows.isEmpty()) item { Note("No qualified plays. Switch to listening time for brief listens.") }
                    if (detail?.section != Section.Tracks) itemsIndexed(result.rows) { index, row ->
                        ListeningRow(model, library, row, index + 1, row.totals.line()) { focus = row.focus }
                    }
                } else {
                    item { Summary(result.stats) }
                    if (recap) item {
                        Panel {
                            val past = result.previous
                            Heading("Previous ${range.name.lowercase()}")
                            WindowDates(window.copy(back = distance + 1))
                            if (past == null || past.activeMs == 0L) Note("No previous activity to compare.")
                            else {
                                Note(past.line())
                                val delta = result.stats.total.activeMs - past.activeMs
                                if (distance == 0) Note("Current period still in progress.")
                                else Note(when {
                                    delta == 0L -> "Same recorded listening time"
                                    delta > 0L -> "${duration(delta)} more listening this period"
                                    else -> "${duration(-delta)} less listening this period"
                                })
                            }
                        }
                    }
                    item { ActivityChart(result.series) }
                    result.highlights.forEach { (part, rows) ->
                        item { Heading("Top ${part.name.lowercase()} by time") }
                        itemsIndexed(rows) { index, row ->
                            ListeningRow(model, library, row, index + 1, row.totals.line()) { focus = row.focus }
                        }
                    }
                    item { CountExplanation() }
                }
            }
            if (section == Section.Overview && detail == null) item {
                Panel {
                    Heading("Made from your listens")
                    Note("Preview a dynamic playlist")
                    CollectionKind.entries.forEach { kind ->
                        Action(kind.title) { playlist = kind }
                    }
                }
            }
        }
    }
}
