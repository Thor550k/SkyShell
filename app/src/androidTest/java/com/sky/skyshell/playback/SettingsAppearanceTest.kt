package com.sky.skyshell.playback

import com.sky.skyshell.history.*
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.sky.skyshell.SkyShellApp
import com.sky.skyshell.SymbolTint
import com.sky.skyshell.ui.theme.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.File

// Exercise the normal phone shell including the navigation bar and overlaid MiniPlayer.
// Use the Compose semantics tree and dispatch real taps (Espresso is incompatible with API 37).
class SettingsAppearanceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var testAppearance: android.content.SharedPreferences? = null
    private var testVault: FontVault? = null
    private var previewCatalog = emptyList<androidx.media3.common.MediaItem>()
    private var history: ListeningHistory? = null
    private var documents: androidx.activity.result.ActivityResultRegistryOwner? = null
    private val prefs = context.getSharedPreferences("skyshell_appearance_preferences", Context.MODE_PRIVATE)
    private lateinit var activity: ComponentActivity
    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private lateinit var mountedFont: SkyShellFontState
    private lateinit var root: ViewRootForTest
    private lateinit var accent: SkyShellAccentState
    private lateinit var playback: MutableStateFlow<PlaybackUiState>
    private val density get() = context.resources.displayMetrics.density
    private val main = listOf("Appearance", "Playback", "Library", "Lyrics", "Notifications",
        "Android Auto", "Storage", "Listening History", "About SkyShell")
    private val nested = listOf("Accent Color", "Glass Style", "Theme", "App Font", "Album Art", "Animations", "Presets")

    private fun settings(
        dark: Boolean = true, scale: Float = 1f, width: Int = 600, font: String = "SYSTEM",
        initial: String? = "MEL_PURPLE", retainForRestart: Boolean = false,
        playbackPreview: Boolean = false, test: suspend () -> Unit
    ) {
        val old = prefs.getString("accent_choice", null)
        val fontPrefs = context.getSharedPreferences("skyshell_font_preferences", Context.MODE_PRIVATE)
        val oldFont = fontPrefs.getString("font_choice", null)
        if (initial != null) prefs.edit().putString("accent_choice", initial).apply()
        fontPrefs.edit().putString("font_choice", font).apply()
        var completed = false
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                this.scenario = scenario
                scenario.onActivity { activity = it }
                runBlocking(Dispatchers.Main) {
                    withTimeout(35_000) {
                        mount(dark, scale, width, font, playbackPreview)
                        test()
                    }
                }
            }
            completed = true
        } finally {
            if (!retainForRestart || !completed) prefs.edit().putString("accent_choice", old).apply()
            fontPrefs.edit().putString("font_choice", oldFont).apply()
        }
    }

    private suspend fun mount(dark: Boolean, scale: Float, width: Int, font: String, playbackPreview: Boolean) {
        val app = ControllerQueueRegressionTest.PendingBindingApplication(context)
        val model = ViewModelProvider(activity, ViewModelProvider.AndroidViewModelFactory(app))[PlaybackViewModel::class.java]
        if (previewCatalog.isNotEmpty()) {
            @Suppress("UNCHECKED_CAST")
            val catalog = model.javaClass.getDeclaredField("catalog").apply { isAccessible = true }
                .get(model) as MutableStateFlow<List<androidx.media3.common.MediaItem>>
            catalog.value = previewCatalog
        }
        // Show a real MiniPlayer over the list, with an isolated playback snapshot.
        @Suppress("UNCHECKED_CAST")
        val stateFlow = model.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
            .get(model) as MutableStateFlow<PlaybackUiState>
        stateFlow.value = PlaybackUiState(
            isConnected = true, currentIndex = 0, title = "Night Flight", artist = "SkyShell",
            queue = listOf(SongUiModel("1", "Night Flight", "SkyShell", "", 180000, true))
        )
        if (playbackPreview) {
            playback = stateFlow
            val songs = listOf(
                SongUiModel("1", "Night Flight", "Skyline", "After Dark", 180000, true),
                SongUiModel("2", "Second Light", "Skyline", "After Dark", 201000, false),
                SongUiModel("3", "Still Waters", "North Shore", "Tides", 225000, false)
            )
            stateFlow.value = stateFlow.value.copy(
                artist = songs.first().artist, library = songs, librarySize = songs.size, queue = songs,
                positionMs = 72000, durationMs = 180000, isShuffleEnabled = true
            )
        }
        activity.setContent {
            val state = rememberSkyShellAccentState(testAppearance).copy(selectedGlassStyleName =
                if (dark) GLASS_STYLE_BLACK else GLASS_STYLE_SMOKY)
            val type = rememberSkyShellFontState(testVault)
            SideEffect {
                accent = state
                mountedFont = type
            }
            CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides (documents ?: activity),
                LocalHistory provides history,
                LocalDensity provides Density(density, scale),
                LocalSkyShellAccent provides state,
                LocalSkyShellAlbumArt provides LocalSkyShellAlbumArt.current.copy(isBorderEnabled = playbackPreview),
                LocalSkyShellFont provides type,
                LocalSkyShellAnimation provides LocalSkyShellAnimation.current.copy(
                    screenAnimation = ScreenAnimationChoice.NONE, tabAnimation = TabAnimationChoice.NONE)
            ) {
                SkyShellTheme(darkTheme = dark) {
                    Box(Modifier.widthIn(max = width.dp).fillMaxSize()) { SkyShellApp(model) }
                }
            }
        }
        frames()
        root = activity.window.decorView.allViews.filterIsInstance<ViewRootForTest>().single()
        assertEquals(font, mountedFont.selectedFontName)
        tap(node("Settings"))
        waitFor("Customize SkyShell")
        delay(220)
        frames()
    }

    private fun nodes(): List<SemanticsNode> = buildList {
        fun visit(node: SemanticsNode) {
            add(node)
            node.children.forEach(::visit)
        }
        visit(root.semanticsOwner.unmergedRootSemanticsNode)
    }

    private fun SemanticsNode.label() = config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    private fun node(label: String) = nodes().firstOrNull { it.label() == label }
        ?: error("Missing $label among ${nodes().mapNotNull { it.label() }}")
    private suspend fun frames() = repeat(4) { awaitFrame() }
    private suspend fun waitFor(label: String) {
        if (kotlinx.coroutines.withTimeoutOrNull(6000) {
                while (nodes().none { it.label() == label }) awaitFrame()
                true
            } != true) error("Timed out awaiting $label among ${nodes().mapNotNull { it.label() }}")
        frames()
    }

    private fun SemanticsNode.clickable(): SemanticsNode =
        generateSequence(this) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }

    private suspend fun tap(node: SemanticsNode) {
        val point = node.boundsInRoot.center
        val start = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
            try { root.view.dispatchTouchEvent(event) } finally { event.recycle() }
            awaitFrame()
        }
        frames()
    }

    private suspend fun show(index: Int, label: String): SemanticsNode {
        val list = nodes().first { it.config.contains(SemanticsActions.ScrollToIndex) }
        assertTrue(list.config[SemanticsActions.ScrollToIndex].action!!.invoke(index))
        frames()
        return node(label).clickable()
    }

    private fun layout(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
        return results.single()
    }

    private suspend fun measure(labels: List<String>, uniform: Boolean = true): List<Int> {
        val heights = mutableListOf<Int>()
        val starts = mutableListOf<Int>()
        val icons = mutableListOf<Int>()
        val arrows = mutableListOf<Int>()
        for ((index, label) in labels.withIndex()) {
            val card = show(index, label)
            val texts = card.children.filter { it.label() != null }
            assertEquals("$label children ${texts.map { it.label() }}", 4, texts.size)
            val (icon, title, description, arrow) = texts
            assertEquals(label, title.label())
            assertEquals("›", arrow.label())
            assertEquals("Wrapped icon $label", 1, layout(icon).lineCount)
            assertEquals(1, layout(arrow).lineCount)
            assertEquals(accent.accentColor.toArgb(), layout(icon).layoutInput.style.color.toArgb())
            assertEquals(title.positionInRoot.x, description.positionInRoot.x, 1f)
            for (text in texts) {
                val r = layout(text)
                // Compose may report its entire available paragraph width even for a
                // short wrap-content glyph. Check rendered line extents and truncation.
                assertFalse("$label clipped vertically", r.didOverflowHeight)
                for (line in 0 until r.lineCount) {
                    assertFalse(r.isLineEllipsized(line))
                    assertTrue("Wide line in ${text.label()}",
                        r.getLineRight(line) - r.getLineLeft(line) <= text.size.width + 1f)
                }
                assertTrue(text.positionInRoot.x >= card.positionInRoot.x)
                assertTrue(text.positionInRoot.x + text.size.width <= card.positionInRoot.x + card.size.width + 1)
                assertTrue(text.positionInRoot.y + text.size.height <= card.positionInRoot.y + card.size.height + 1)
            }
            assertEquals(card.boundsInRoot.center.y, icon.boundsInRoot.center.y, 1f)
            assertEquals(card.boundsInRoot.center.y, arrow.boundsInRoot.center.y, 1f)
            heights.add(card.size.height)
            starts.add(title.positionInRoot.x.toInt())
            icons.add(icon.boundsInRoot.center.x.toInt())
            arrows.add(arrow.boundsInRoot.center.x.toInt())
            val playerTop = node("Night Flight").clickable().boundsInRoot.top
            assertTrue("MiniPlayer covers $label", card.positionInRoot.y + card.size.height <= playerTop)
            Log.i("SettingsMeasure", "$label ${card.size.width}x${card.size.height} density=$density " +
                "titleX=${starts.last()} iconX=${icons.last()} arrowX=${arrows.last()} lines=${layout(description).lineCount}")
        }
        if (uniform) assertEquals("Card heights $heights", 1, heights.distinct().size)
        for (xs in listOf(starts, icons, arrows)) assertTrue("Horizontal alignment $xs", xs.max() - xs.min() <= 1)
        return heights
    }

    @Test
    fun landingAndAppearanceShareNormalGeometry() = settings {
        capture("settings-nova")
        val heights = measure(main)
        capture("settings-bottom")
        tap(show(0, "Appearance"))
        waitFor("Customize how SkyShell looks")
        assertEquals(heights.first(), measure(nested).first())
    }

    @Test
    fun lightSchemeInterAndSmokyGlassMatchBothLists() =
        settings(dark = false, font = "INTER", initial = "ISABELLA_RED") {
            val heights = measure(main)
            tap(show(0, "Appearance"))
            waitFor("Customize how SkyShell looks")
            capture("appearance-isabella")
            assertEquals(heights.first(), measure(nested).first())
            capture("appearance-bottom")
            tap(show(0, "Accent Color"))
            waitFor("Current Accent")
            checkSelected("Isabella Red", 0xFFA6192E.toInt())
        }

    @Test
    fun narrowSerifAccessibilityLayoutGrowsAndKeepsFinalDestinationsReachable() =
        settings(scale = 1.5f, width = 360, font = "SERIF") {
            assertTrue(measure(main, uniform = false).max() > density * 105)
            tap(node("About SkyShell"))
            waitFor("The nerdy bits behind the music")
            tap(node("‹"))
            waitFor("Customize SkyShell")
            tap(show(0, "Appearance"))
            waitFor("Customize how SkyShell looks")
            assertTrue(measure(nested, uniform = false).max() > density * 105)
            tap(node("Animations"))
            waitFor("Customize transitions, fades, and motion")
        }

    private suspend fun openAccents() {
        tap(show(0, "Appearance"))
        waitFor("Customize how SkyShell looks")
        tap(show(0, "Accent Color"))
        waitFor("Current Accent")
        if (node("Isabella Red").boundsInRoot.bottom >= node("Night Flight").clickable().boundsInRoot.top) {
            val scroll = nodes().first { it.config.contains(SemanticsActions.ScrollBy) }
            scroll.config[SemanticsActions.ScrollBy].action!!.invoke(0f, 1000f)
            frames()
        }
    }

    private suspend fun checkSelected(label: String, base: Int) {
        val visibleLabels = nodes().mapNotNull { it.label() }
        assertFalse("Legacy name in accent picker", visibleLabels.any { it.contains("Mel", ignoreCase = true) })
        val suffix = if (label == "Nova Purple") " • Selected" else ""
        assertTrue("Missing Nova description", "Soft violet inspired by the cosmos.$suffix" in visibleLabels)
        assertEquals(base, accent.baseColor.toArgb())
        val card = node(label).clickable()
        assertTrue(card.children.any { it.label()?.endsWith("• Selected") == true })
        assertTrue(card.children.any { it.config.getOrNull(SemanticsProperties.Selected) == true })
        val swatch = card.children.first { it.label() == "●" }
        assertEquals(base, layout(swatch).layoutInput.style.color.toArgb())
        val highlight = layout(node(label)).layoutInput.style.color
        assertEquals(accent.accentColor.toArgb(), highlight.toArgb())
        assertEquals(highlight.toArgb(), layout(node("Accent Color")).layoutInput.style.color.toArgb())
        // Wait for the tap ripple to clear before sampling the selected card.
        delay(400)
        checkTextContrast(label)
        if (label == "Isabella Red") {
            assertTrue((accent.onBaseColor.luminance() + 0.05f) / (accent.baseColor.luminance() + 0.05f) >= 4.5f)
        }
    }

    private suspend fun checkTextContrast(label: String) {
        val text = node(label)
        val bounds = text.boundsInWindow
        val color = layout(text).layoutInput.style.color
        val image = windowBitmap()
        try {
            // Sample the actual glass beside the label, including its gradient and selection tint.
            val surface = Color(image.getPixel(bounds.left.toInt() - 4, bounds.center.y.toInt()))
            val ratio = (color.luminance() + 0.05f) / (surface.luminance() + 0.05f)
            val detail = "$label foreground=${color.toArgb().toUInt().toString(16)} " +
                "surface=${surface.toArgb().toUInt().toString(16)} contrast=$ratio"
            Log.i("SettingsMeasure", detail)
            assertTrue(detail, ratio >= 4.5f)
        } finally {
            image.recycle()
        }
    }

    private suspend fun recreatePicker(dark: Boolean) {
        withContext(Dispatchers.IO) {
            scenario.recreate()
            scenario.onActivity { activity = it }
        }
        activity.setContent {
            val state = rememberSkyShellAccentState()
            SideEffect { accent = state }
            CompositionLocalProvider(LocalSkyShellAccent provides state) {
                SkyShellTheme(darkTheme = dark) { com.sky.skyshell.AccentColorScreen(onBack = {}) }
            }
        }
        frames()
        root = activity.window.decorView.allViews.filterIsInstance<ViewRootForTest>().single()
        waitFor("Current Accent")
    }

    @Test
    fun legacyPurpleMigratesToNovaAndBothAccentsSurviveActivityRecreation() = settings {
        openAccents()
        checkSelected("Nova Purple", 0xFFA970FF.toInt())
        assertEquals("NOVA_PURPLE", prefs.getString("accent_choice", null))
        assertEquals("NOVA_PURPLE", accent.selectedAccentName)
        capture("nova-purple")
        tap(node("Isabella Red"))
        waitFor("Blood Red • Selected")
        checkSelected("Isabella Red", 0xFFA6192E.toInt())
        assertEquals("ISABELLA_RED", prefs.getString("accent_choice", null))
        capture("isabella-red")
        recreatePicker(dark = false)
        checkSelected("Isabella Red", 0xFFA6192E.toInt())
        tap(node("Nova Purple"))
        frames()
        assertEquals("NOVA_PURPLE", prefs.getString("accent_choice", null))
        recreatePicker(dark = true)
        checkSelected("Nova Purple", 0xFFA970FF.toInt())
        assertEquals("NOVA_PURPLE", accent.selectedAccentName)
    }

    @Test
    fun persistedRedLoadsFromStorageAndSelectsTheCorrectRadioButton() {
        // The optional pair of standalone runner invocations verifies a full process
        // restart. Ordinary suite runs are independent and restore preferences locally.
        val stage = InstrumentationRegistry.getArguments().getString("phase09Restart")
        val backup = File(context.cacheDir, "phase09-restart.txt")
        if (stage == "write") {
            check(backup.createNewFile())
            backup.writeText("${android.os.Process.myPid()}\n${prefs.getString("accent_choice", null).orEmpty()}")
            settings(retainForRestart = true) {
                openAccents()
                tap(node("Isabella Red"))
                waitFor("Blood Red • Selected")
                checkSelected("Isabella Red", 0xFFA6192E.toInt())
                assertEquals("ISABELLA_RED", prefs.getString("accent_choice", null))
            }
            check(prefs.edit().commit()) // Wait for the picker's asynchronous write.
            return
        }
        val prior = if (stage == "read") backup.readText().split('\n') else null
        try {
            if (prior != null) {
                assertNotEquals(prior.first().toInt(), android.os.Process.myPid())
                assertEquals("ISABELLA_RED", prefs.getString("accent_choice", null))
            }
            settings(initial = if (prior == null) "ISABELLA_RED" else null) {
                openAccents()
                checkSelected("Isabella Red", 0xFFA6192E.toInt())
            }
        } finally {
            if (prior != null) {
                check(prefs.edit().putString("accent_choice", prior.last().ifEmpty { null }).commit())
                check(backup.delete())
            }
        }
    }

    @Test
    fun everyLandingAndAppearanceCardNavigatesToItsOwnDestination() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            checkSettingsDestinations()
        }
    }

    private fun checkSettingsDestinations() = settings {
        val destinations = listOf("Customize how SkyShell looks", "Playback modes",
            "Scanning and local library tools", "Folder access and synchronized .lrc behavior",
            "Playback controls and Android notification access", "Vehicle integration status and testing notes",
            "Artwork cache and local app data", "Private listening data", "The nerdy bits behind the music")
        val appearancePages = listOf("Current Accent", "Choose how SkyShell’s glass surfaces look",
            "Planned for a future SkyShell build", "System Default", "Choose how artwork is displayed",
            "Customize transitions, fades, and motion", "Saved presets")
        suspend fun navigate(labels: List<String>, pages: List<String>, home: String) {
            for ((index, title) in labels.withIndex()) {
                tap(show(index, title))
                waitFor(pages[index])
                tap(node(if (title == "Presets") "‹ Appearance" else "‹"))
                waitFor(home)
            }
        }
        navigate(main, destinations, "Customize SkyShell")
        tap(show(0, "Appearance"))
        waitFor(destinations.first())
        navigate(nested, appearancePages, destinations.first())
    }

    @Test
    fun isabellaOnBlackGlass() = checkRedTabs(dark = true)

    @Test
    fun isabellaOnSmokyGlass() = checkRedTabs(dark = false)

    @Test
    fun otherAccentsKeepTheirOriginalColorsOnBothGlassStyles() {
        val colors = mapOf("ICE_BLUE" to SkyShellIceBlue, "GLACIER" to SkyShellGlacierBlue,
            "FOREST_GREEN" to SkyShellForestGreen, "NOVA_PURPLE" to SkyShellNovaPurple)
        for ((id, color) in colors) for (style in listOf(GLASS_STYLE_BLACK, GLASS_STYLE_SMOKY)) {
            val state = SkyShellAccentState(color, id, {}, style)
            for (value in listOf(state.accentColor, state.graphicColor, state.controlColor,
                state.headingColor, state.controlLabelColor)) assertEquals(id, color, value)
            assertFalse(state.shadePlaybackGlass)
            assertEquals(Color.Black, state.onBaseColor)
            assertEquals(Color.White.copy(alpha = 0.12f), state.miniTrackColor)
        }
    }

    private fun checkRedTabs(dark: Boolean) =
        settings(dark = dark, initial = "ISABELLA_RED", playbackPreview = true) {
            val style = if (dark) "black" else "smoky"
            assertEquals(0xFFA6192E.toInt(), accent.baseColor.toArgb())
            assertEquals(!dark, accent.usesSmokyGlass)
            for (tab in listOf("Listen", "Library", "Lyrics", "Queue", "Settings")) {
                // A Settings row can share its name with a navigation item.
                fun label() = nodes().last { it.label() == tab }
                tap(label())
                val title = when (tab) {
                    "Listen" -> "SkyShell"
                    "Lyrics" -> "SkyShell Lyrics"
                    else -> tab
                }
                delay(350)
                frames()
                val heading = nodes().first { it.label() == title }
                assertNotEquals(heading.id, label().id)
                assertEquals("$style $tab title", accent.headingColor.toArgb(),
                    layout(heading).layoutInput.style.color.toArgb())
                assertEquals("$style $tab label", accent.controlLabelColor.toArgb(),
                    layout(label()).layoutInput.style.color.toArgb())
                if (tab == "Listen") {
                    assertEquals(accent.controlLabelColor.toArgb(), layout(node("Skyline")).layoutInput.style.color.toArgb())
                    assertEquals(accent.controlColor.toArgb(), symbol("Shuffle on").config[SymbolTint].toArgb())
                }
                capture("red-$style-$tab")
                if (tab == "Listen") {
                    checkTextContrast("Skyline")
                    // A white cover gives the brightest possible blurred album background.
                    val snapshot = playback.value
                    val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                    cover.eraseColor(android.graphics.Color.WHITE)
                    playback.value = snapshot.copy(albumArt = cover)
                    delay(900)
                    checkTextContrast("Skyline")
                    playback.value = snapshot
                    delay(900)
                }
            }
            openAccents()
            checkSelected("Isabella Red", 0xFFA6192E.toInt())
            capture("red-$style-picker")
        }

    @Test fun insightsNavigationFitsEveryFontAndRestoresPeriod() = runBlocking {
        isolatedHistory { repository ->
            history = repository
            listOf("SYSTEM", "INTER", "SERIF", "CURSIVE", "MONOSPACE").forEachIndexed { i, font ->
                settings(dark = i % 2 == 0, width = if (i == 0) 420 else 320,
                    scale = if (i == 0) 1f else 1.6f, font = font, playbackPreview = true,
                    initial = if (i % 2 == 0) "ISABELLA_RED" else "NOVA_PURPLE") {
                    val tabs = listOf("Listen", "Library", "Lyrics", "Queue", "Insights", "Settings")
                    val labels = nodes().mapNotNull { it.label() }
                    assertEquals(tabs, labels.filter { it in tabs }.takeLast(6))
                    tabs.forEach { tab ->
                        val label = nodes().last { it.label() == tab }
                        assertFalse("$font $tab", layout(label).hasVisualOverflow)
                        val hit = label.clickable().boundsInRoot
                        assertTrue("$tab $hit", minOf(hit.width, hit.height) >= 47 * density)
                    }
                    tap(node("Insights"))
                    waitFor("Overview")
                    assertTrue(node("Overview").boundsInRoot.bottom < node("Night Flight").boundsInRoot.top)
                    val overview = layout(node("Overview"))
                    assertEquals(1, overview.lineCount)
                    assertFalse(overview.hasVisualOverflow)
                    // A single-line ellipsis also sets Compose's exceeded-max-lines flag.
                    // Check the actual line and its clipped on-screen bounds instead.
                    val artist = node("Skyline")
                    val line = layout(artist)
                    assertEquals(1, line.lineCount)
                    assertTrue("$font artist: ${line.getLineBottom(0)} in ${artist.boundsInRoot}",
                        line.getLineBottom(0) <= artist.boundsInRoot.height + 1)
                    assertTrue(line.getLineEnd(0, visibleEnd = true) > 0)
                    if (i == 2) capture("narrow")
                    tap(node("Month"))
                    tap(node("Settings"))
                    waitFor("Customize SkyShell")
                    tap(node("Insights"))
                    waitFor("Month")
                    assertTrue(node("Month").clickable().config[SemanticsProperties.Selected])
                }
            }
        }
    }

    private suspend fun scrollTo(index: Int) {
        val list = nodes().first { it.config.contains(SemanticsActions.ScrollToIndex) }
        assertTrue(list.config[SemanticsActions.ScrollToIndex].action!!.invoke(index))
        frames()
    }

    private suspend fun seed(repo: ListeningHistory, count: Int = 14) {
        val now = java.time.LocalDate.now().atTime(12, 0).atZone(java.time.ZoneId.systemDefault())
        repeat(count) { i ->
            val n = i % 4
            val track = Recording("$n", "file:///synthetic/$n",
                listOf("Northern Lights", "Second Light", "After the Rain", "Night Flight")[n],
                if (n < 2) "Skyline" else "North Shore", if (n < 2) "After Dark" else "Tides", "", 240000)
            repo.submit(repo.gate.value, ListenDelta(java.util.UUID.randomUUID().toString(), 1, track,
                now.minusDays((i % 7).toLong()).toInstant().toEpochMilli() - i * 300000L,
                if (i == 1) 5000 else 180000, if (i == 1) Outcome.SKIPPED else Outcome.COMPLETED))
        }
        repo.page()
    }

    @Test fun insightsCalendarSwitchAndTotals() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo)
            settings(initial = "ISABELLA_RED", playbackPreview = true) {
                tap(node("Insights"))
                waitFor("Month")
                repeat(2) { tap(node("Month")); tap(node("Year")) }
                tap(node("All Time"))
                waitFor("13 qualified plays")
                node("13 natural completions")
                node("39 min 5 sec")
                listOf("4 tracks","2 artists","2 albums").forEach { metric ->
                    assertTrue(metric, nodes().any {
                        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(metric) == true
                    })
                }
                scrollTo(3)
                waitFor("Listening activity")
                capture("phase11-overview")
                repo.clearHistory()
                waitFor("No listening recorded for this period. Try another date or play some music.")
            }
        }
    }

    @Test fun insightsRankingSortsAndOpensDetailsWithoutPlaying() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo)
            settings(initial = "NOVA_PURPLE", dark = false, playbackPreview = true) {
                val before = playback.value
                tap(node("Insights"))
                waitFor("Tracks")
                tap(node("All Time"))
                tap(node("Artists"))
                waitFor("Listening time")
                tap(node("Listening time"))
                waitFor("#1")
                show(4, "Skyline")
                capture("phase11-artists")
                tap(nodes().first { it.label() == "Skyline" })
                waitFor("Back to Artists")
                scrollTo(3)
                waitFor("7 qualified plays · 7 natural completions")
                scrollTo(5)
                waitFor("Associated tracks")
                node("Northern Lights")
                assertEquals(before, playback.value)
            }
        }
    }

    @Test fun insightsHistoryPagesAndSearchesBriefListens() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo, 55)
            settings(playbackPreview = true) {
                tap(node("Insights"))
                waitFor("History")
                tap(node("All Time"))
                tap(node("History"))
                waitFor("Track, artist or album")
                waitFor("Northern Lights")
                scrollTo(61) // 4 controls, 7 date headers, 50 rows, then footer
                waitFor("Older listens")
                tap(node("Older listens"))
                waitFor("Newer listens")
                tap(node("Newer listens"))
                waitFor("Northern Lights")
                val input = nodes().first { it.config.contains(SemanticsActions.SetText) }
                assertTrue(input.config[SemanticsActions.SetText].action!!.invoke(
                    androidx.compose.ui.text.AnnotatedString("Second Light")))
                delay(500)
                waitFor("Second Light")
                scrollTo(7)
                assertTrue(nodes().mapNotNull { it.label() }.toString(),
                    nodes().any { it.label()?.contains("Below threshold") == true })
                assertFalse(nodes().any { it.label() == "Northern Lights" })
                scrollTo(3)
                capture("phase11-history")
            }
        }
    }

    @Test fun insightsMonthlyAndYearlyRecapsCoverPreviousPeriods() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo)
            val zone = java.time.ZoneId.systemDefault()
            val today = java.time.LocalDate.now(zone)
            val last = Window(Period.Month, 1, today, zone)
            val prior = last.copy(back = 2)
            for (period in listOf(last, prior)) {
                repo.submit(repo.gate.value, ListenDelta(java.util.UUID.randomUUID().toString(), 1,
                    repo.page().first().track, period.range.from + 3600000, 45000, Outcome.COMPLETED))
            }
            settings(initial = "NOVA_PURPLE", dark = false, playbackPreview = true) {
                tap(node("Insights"))
                waitFor("Recaps")
                tap(node("Recaps"))
                waitFor(last.copy(back = 0).recapTitle)
                tap(node("Year"))
                waitFor(Window(Period.Year, 0, today, zone).recapTitle)
                tap(node("Month"))
                tap(node("Earlier"))
                waitFor(last.recapTitle)
                waitFor("1 qualified play")
                scrollTo(3)
                waitFor("Same recorded listening time")
                capture("phase11-recap")
                scrollTo(7)
                waitFor("Top tracks by time")
            }
        }
    }

    @Test fun insightsDocumentContractsTrackingDeletionAndRestore() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo)
            val file = File.createTempFile("phase11-", ".sshl", context.cacheDir)
            val intents = mutableListOf<String>()
            documents = object : androidx.activity.result.ActivityResultRegistryOwner {
                override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                    override fun <I, O> onLaunch(requestCode: Int,
                        contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I,
                        options: androidx.core.app.ActivityOptionsCompat?) {
                        intents.add(contract.createIntent(context, input).action!!)
                        dispatchResult(requestCode, android.app.Activity.RESULT_OK,
                            android.content.Intent().setData(android.net.Uri.fromFile(file)))
                    }
                }
            }
            try {
                settings(playbackPreview = true) {
                    val queue = playback.value.queue
                    tap(node("Insights"))
                    waitFor("All Time")
                    tap(node("All Time"))
                    waitFor("13 qualified plays")
                    tap(node("Manage history"))
                    waitFor("Disable tracking")
                    capture("phase11-privacy")
                tap(node("Disable tracking"))
                    waitFor("Enable tracking")
                    assertEquals(14, repo.page().size)
                    tap(node("Export history"))
                    waitFor("History exported.")
                    scrollTo(3)
                    tap(node("Clear listening history"))
                    waitFor("Permanently clear")
                    tap(node("Cancel"))
                    assertEquals(14, repo.page().size)
                    scrollTo(3)
                    tap(node("Clear listening history"))
                    waitFor("Permanently clear")
                    tap(node("Permanently clear"))
                    waitFor("Listening history cleared.")
                    assertTrue(repo.page().isEmpty())
                    tap(node("‹"))
                    waitFor("No listening recorded for this period. Try another date or play some music.")
                    tap(node("Manage history"))
                    waitFor("Restore history")
                    tap(node("Restore history"))
                    waitFor("Confirm restore")
                    assertTrue(repo.page().isEmpty())
                    tap(node("Confirm restore"))
                    waitFor("Restored 14 listens. Skipped 0 duplicates.")
                    assertEquals(listOf(android.content.Intent.ACTION_CREATE_DOCUMENT,
                        android.content.Intent.ACTION_OPEN_DOCUMENT), intents)
                    tap(node("Enable tracking"))
                    waitFor("Disable tracking")
                    tap(node("‹"))
                    waitFor("13 qualified plays")
                    assertTrue(repo.enabled())
                    assertEquals(queue, playback.value.queue)
                    assertTrue(file.length() > 0L)
                }
            } finally { file.delete() }
        }
    }

    @Test fun insightsLiveRefreshAndPreviewKeepTransportAndScroll() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo)
            val tracks = repo.page().map { it.track }.distinctBy { it.key }
            previewCatalog = tracks.map { track ->
                androidx.media3.common.MediaItem.Builder().setMediaId(track.mediaId).setUri(track.source)
                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album)
                        .setDurationMs(track.durationMs).setIsPlayable(true).build()).build().withRecordingKey()
            }
            val zone = java.time.ZoneId.systemDefault()
            val today = java.time.LocalDate.now(zone)
            val start = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
            repeat(7) { i ->
                repo.submit(repo.gate.value, ListenDelta(java.util.UUID.randomUUID().toString(), 1,
                    tracks[i % 4], start + i * 86400000L, 45000L * (i + 1), Outcome.COMPLETED))
            }
            repo.page()
            settings(playbackPreview = true, initial = "NOVA_PURPLE") {
                val before = playback.value
                tap(node("Insights"))
                waitFor("Month")
                tap(node("Month"))
                waitFor("Active listening")
                capture("phase11-dashboard")
                scrollTo(3)
                waitFor("Listening activity")
                val bar = nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription)
                    ?.firstOrNull()?.contains(", ${today.year}") == true ||
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                        ?.contains("${today.year}, ") == true }
                tap(bar)
                capture("phase11-activity")
                scrollTo(0)
                tap(node("All Time"))
                waitFor("20 qualified plays")
                val cached = repo.statistics(HistoryRange.ALL)
                assertSame(cached, repo.statistics(HistoryRange.ALL))
                seed(repo, 1)
                waitFor("21 qualified plays")
                assertNotSame(cached, repo.statistics(HistoryRange.ALL))
                scrollTo(6)
                tap(node("Top 100 All Time"))
                waitFor("4 available · Updates with your listening")
                node("Shuffle")
                node("Play")
                assertTrue(nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == "cover placeholder" })
                capture("phase11-playlist")
                tap(node("Back to overview"))
                waitFor("Top 100 All Time")
                tap(node("Settings"))
                waitFor("Customize SkyShell")
                tap(node("Insights"))
                waitFor("Top 100 All Time")
                assertTrue(node("Top 100 All Time").boundsInRoot.height > 0)
                assertEquals(before, playback.value)
            }
        }
    }

    @Test fun insightsSlowAndFailedStorageLeaveTabsUsable() {
        val release = java.util.concurrent.CountDownLatch(1)
        val repo = ListeningHistory {
            release.await(25, java.util.concurrent.TimeUnit.SECONDS)
            throw java.io.IOException("Isolated storage unavailable")
        }
        history = repo
        try {
            settings(playbackPreview = true, width = 360, font = "SERIF") {
                tap(node("Insights"))
                waitFor("Loading listening activity…")
                tap(node("Month"))
                tap(node("Year"))
                tap(node("Settings"))
                waitFor("Customize SkyShell")
                tap(node("Insights"))
                waitFor("Loading listening activity…")
                assertTrue(node("Year").clickable().config[SemanticsProperties.Selected])
                release.countDown()
                waitFor("Couldn’t load listening history.")
                tap(node("Retry"))
                waitFor("Couldn’t load listening history.")
                assertFalse(playback.value.isPlaying)
            }
        } finally {
            release.countDown()
            runBlocking { repo.close() }
        }
    }

    @Test fun insightsLongUnavailableTitleWrapsAtLargeScale() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            val title = "Last train beyond the northern lights · Live in Reykjavík (extended session)"
            repo.submit(repo.gate.value, ListenDelta(java.util.UUID.randomUUID().toString(), 1,
                Recording("old", "file:///synthetic/missing", title, "", "", "", 200000),
                System.currentTimeMillis() - 150000, 45000, Outcome.COMPLETED))
            repo.page()
            settings(playbackPreview = true, width = 320, scale = 1.5f, font = "MONOSPACE") {
                tap(node("Insights"))
                waitFor("Tracks")
                tap(node("Tracks"))
                scrollTo(2)
                waitFor("All Time")
                tap(node("All Time"))
                waitFor("Qualified plays")
                withTimeout(6000) {
                    while (nodes().any { it.label() == "Loading listening activity…" }) awaitFrame()
                }
                scrollTo(4)
                waitFor(title)
                val text = layout(node(title))
                assertTrue(text.lineCount > 1)
                assertFalse(text.hasVisualOverflow)
                node("Unavailable in library")
                assertFalse(playback.value.isPlaying)
            }
        }
    }

    private fun symbol(description: String) = nodes().first {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    @Test fun vesperVectorSizingAndTransportStates() = settings(initial = "ISABELLA_RED", playbackPreview = true) {
        val nav = nodes().filter { it.config.contains(SymbolTint) && it.size.width == (24 * density).toInt() }
        assertEquals(6, nav.filter { it.config.getOrNull(SemanticsProperties.ContentDescription) == null }.size)
        listOf("Play", "Next track", "Previous track").forEach { symbol(it).clickable() }
        capture("mini")
        tap(node("Listen"))
        waitFor("SkyShell")
        delay(500)
        listOf("Play", "Next track", "Previous track", "Shuffle on", "Repeat off").forEach {
            val target = symbol(it).clickable().boundsInRoot
            assertTrue("$it $target", minOf(target.width, target.height) >= 47 * density)
        }
        capture("listen")
        playback.value = playback.value.copy(isPlaying = true, isShuffleEnabled = false,
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL)
        delay(350)
        symbol("Pause")
        assertTrue(symbol("Repeat all").config[SemanticsProperties.Selected])
        assertFalse(symbol("Shuffle off").config[SemanticsProperties.Selected])
        playback.value = playback.value.copy(repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE)
        frames()
        assertTrue(symbol("Repeat one").config[SemanticsProperties.Selected])
    }

    @Test fun customTypefaceValidationPreviewAndFallback() {
        val localName = "phase12-font-" + java.util.UUID.randomUUID()
        val local = context.getSharedPreferences(localName, 0)
        val folder = File(context.cacheDir, "phase12-" + java.util.UUID.randomUUID())
        val vault = FontVault(local, folder)
        testVault = vault
        try {
            val id = runBlocking {
                val start = SystemClock.elapsedRealtimeNanos()
                suspend fun inter() = vault.import("../../Inter.ttf") {
                    context.resources.openRawResource(com.sky.skyshell.R.font.inter_variable)
                }
                val first = inter()
                Log.i("PersonalBench", "variableTtfMs=" + (SystemClock.elapsedRealtimeNanos() - start)/1e6)
                assertEquals("Inter", vault.names[first])
                assertEquals(first, inter())
                val otf = vault.import("Noto.otf") { File("/system/fonts/NotoSansAhom-Regular.otf").inputStream() }
                assertNotNull(vault.resolve(otf, true))
                assertEquals(2, vault.names.size)
                vault.rename(otf, "Ahom")
                assertEquals("Ahom", vault.names[otf])
                for (size in listOf(64, FONT_LIMIT + 1)) {
                    assertTrue(runCatching { vault.import("bad.ttf") { ByteArray(size).inputStream() } }.isFailure)
                }
                first
            }
            settings(playbackPreview = true) {
                tap(show(0, "Appearance"))
                waitFor("App Font")
                tap(show(3, "App Font"))
                waitFor("Import Custom Font")
                capture("fonts")
                tap(node("Inter"))
                waitFor("Apply font")
                val preview = node("Per aspera ad astra.\nAa Bb Cc 123 !? — 音楽 🎵")
                assertEquals(vault.resolve(id), layout(preview).layoutInput.style.fontFamily)
                tap(node("Apply font"))
                waitFor("Selected")
                assertEquals(id, mountedFont.selectedFontName)
                capture("font-preview")
            }
            runBlocking {
                val copy = FontVault(local, folder)
                copy.restore()
                assertEquals(id, copy.selected)
                assertNotNull(copy.active)
                File(folder, id).writeText("broken")
                copy.restore()
                assertEquals("SYSTEM", copy.selected)
                val other = vault.names.keys.single { it != id }
                copy.select(other, copy.resolve(other))
                copy.remove(other)
                assertEquals("SYSTEM", copy.selected)
                File(folder, id).delete()
                local.edit().putString("font_choice", id).commit()
                val missing = FontVault(local, folder)
                missing.restore()
                assertEquals("SYSTEM", missing.selected)
            }
        } finally {
            context.deleteSharedPreferences(localName)
            folder.listFiles()?.forEach { it.delete() }
            folder.delete()
        }
    }

    private suspend fun enter(index: Int, text: String) {
        val input = nodes().filter { it.config.contains(SemanticsActions.SetText) }[index]
        assertTrue(input.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString(text)))
        frames()
    }

    private suspend fun scrollPage(pixels: Float = 9999f) {
        nodes().first { it.config.contains(SemanticsActions.ScrollBy) }
            .config[SemanticsActions.ScrollBy].action!!.invoke(0f, pixels)
        delay(600)
        frames()
    }

    private fun customSettings(dark: Boolean = true, test: suspend (android.content.SharedPreferences) -> Unit) {
        val id = "phase12-ui-" + java.util.UUID.randomUUID()
        val local = context.getSharedPreferences(id, 0)
        testAppearance = local
        testVault = FontVault(local, File(context.cacheDir, id))
        try { settings(dark = dark, playbackPreview = true) { test(local) } }
        finally { context.deleteSharedPreferences(id) }
    }

    @Test fun customColorsPreviewCommitRenameAndRemoval() = customSettings { local ->
        openAccents()
        scrollPage()
        assertTrue(node("Custom colors").boundsInRoot.bottom < node("Night Flight").boundsInRoot.top)
        tap(node("Custom colors"))
        waitFor("Create accent")
        enter(0, "Twilight")
        enter(1, "#0a465e")
        node("#0A465E")
        assertEquals(ACCENT_ICE, accent.selectedAccentName)
        capture("custom")
        tap(node("Save and apply"))
        waitFor("Current Accent")
        val id = accent.selectedAccentName
        assertEquals(Color(0xff0a465e), accent.baseColor)
        assertEquals(id, local.getString("accent_choice", null))
        val store = accent.store!!
        store.saveColor(id, "Dusk", "021535")
        store.saveColor(null, "Snow", "ffffff")
        frames()
        assertEquals(Color(0xff021535), accent.baseColor)
        assertEquals("Dusk", AppearanceStore(local).colors[id]?.name)
        assertEquals(2, store.colors.size)
        store.removeColor(id)
        frames()
        assertEquals(ACCENT_ICE, accent.selectedAccentName)
        assertEquals(ACCENT_ICE, local.getString("accent_choice", null))
    }

    @Test fun artworkPaletteCachesAndDiscardsPreviousSelections() = customSettings { local ->
        fun cover(color: Int) = Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val gray = cover(android.graphics.Color.GRAY)
        val green = cover(0xff38f5ac.toInt())
        withContext(Dispatchers.Default) {
            val cache = CoverPalette()
            assertNull(cache.sample(null))
            assertNull(cache.sample(cover(0)))
            assertNull(cache.sample(cover(123).apply { recycle() }))
            assertEquals(Color(android.graphics.Color.GRAY), cache.sample(gray))
            val start = SystemClock.elapsedRealtimeNanos()
            assertEquals(Color(0xff38f5ac), cache.sample(green))
            val warm = SystemClock.elapsedRealtimeNanos()
            repeat(1000) { check(cache.sample(green) != null) }
            Log.i("PersonalBench", "artColdMs=" + (warm - start)/1e6 +
                " meanHitUs=" + (SystemClock.elapsedRealtimeNanos() - warm)/1e6)
        }
        val before = playback.value
        tap(node("Listen"))
        waitFor("SkyShell")
        val store = accent.store!!
        assertFalse(store.adaptive)
        store.useArtwork(true)
        playback.value = before.copy(isPlaying = true, albumArt = gray)
        awaitFrame()
        playback.value = before.copy(isPlaying = true, albumArt = green)
        delay(600)
        val greenTitle = layout(node("SkyShell")).layoutInput.style.color
        assertEquals(Color(0xff38f5ac), greenTitle)
        capture("adaptive")
        playback.value = playback.value.copy(albumArt = null)
        delay(100)
        assertEquals(greenTitle, layout(node("SkyShell")).layoutInput.style.color)
        delay(900)
        assertEquals(accent.headingColor, layout(node("SkyShell")).layoutInput.style.color)
        assertTrue(playback.value.isPlaying)
        assertEquals(before.queue, playback.value.queue)
        assertTrue(AppearanceStore(local).adaptive)
    }

    @Test fun glassBoundsResetGradientPreviewAndPersistence() = customSettings { local ->
        val store = accent.store!!
        assertFalse(store.gradient.enabled)
        assertEquals(0, store.transparency)
        assertEquals(Color.Black, Color.Black.glassAlpha(0))
        store.adjustGlass(100)
        assertEquals(30, store.transparency)
        store.adjustGlass(-1)
        assertEquals(0, store.transparency)
        tap(show(0,"Appearance"))
        waitFor("Glass Style")
        tap(show(1,"Glass Style"))
        waitFor("Black Glass")
        scrollTo(3)
        val slider = nodes().first { it.config.contains(SemanticsActions.SetProgress) }
        assertTrue(slider.config[SemanticsActions.SetProgress].action!!.invoke(18f))
        frames()
        assertEquals(18, AppearanceStore(local).transparency)
        capture("glass")
        tap(node("Reset transparency"))
        assertEquals(0, AppearanceStore(local).transparency)
        scrollTo(4)
        enter(0,"zzz")
        node("Enter two six-digit HEX colors.")
        assertFalse(store.gradient.enabled)
        enter(0,"d50a90")
        enter(1,"#0085ff")
        tap(node("Horizontal"))
        assertFalse(store.gradient.enabled)
        tap(node("Apply gradient"))
        assertEquals(Gradient("D50A90","0085FF",Direction.Horizontal,true), AppearanceStore(local).gradient)
        assertEquals(ACCENT_ICE, accent.selectedAccentName)
        tap(node("Disable gradient"))
        assertFalse(AppearanceStore(local).gradient.enabled)
        Direction.entries.forEach { d ->
            store.setBackdrop(store.gradient.copy(direction = d, enabled = true))
            assertEquals(d, AppearanceStore(local).gradient.direction)
        }
        tap(node("Listen"))
        waitFor("SkyShell")
        capture("gradient")
    }

    @Test fun presetRoundTripAndMissingAssetsAreAppearanceOnly() = customSettings { local ->
        val store = accent.store!!
        val before = playback.value
        local.edit().putString("unrelated", "untouched").apply()
        store.adjustGlass(17)
        store.setBackdrop(Gradient(enabled = true))
        val id = store.saveColor(null, "Sky", "83B0FF")
        accent.setAccent(id)
        frames()
        tap(show(0, "Appearance"))
        waitFor("Customize how SkyShell looks")
        tap(show(6, "Presets"))
        waitFor("Saved presets")
        enter(0, "Evening")
        tap(node("Save current appearance"))
        waitFor("Evening")
        val first = store.looks.keys.single()
        val saved = store.looks.getValue(first)
        assertEquals("83B0FF", saved.hex)
        assertEquals(17, saved.transparency)
        assertEquals(saved, AppearanceStore(local).looks[first])
        capture("presets")
        val second = store.saveLook(saved.copy(name = "Daylight"))
        store.saveLook(saved.copy(name = "Twilight"), first)
        assertEquals("Twilight", store.looks[first]?.name)
        store.deleteLook(second)
        assertTrue(id in store.colors)
        store.saveColor(id,"New","FF5500")
        store.adjustGlass(0)
        store.setBackdrop(Gradient())
        frames()
        val started = SystemClock.elapsedRealtimeNanos()
        tap(node("Apply"))
        waitFor("Saved a copy of the original color.")
        Log.i("PersonalBench", "presetTapToVisibleWithFramesMs=" + (SystemClock.elapsedRealtimeNanos()-started)/1e6)
        assertEquals("83B0FF", store.colors[accent.selectedAccentName]?.hex)
        assertEquals("FF5500", store.colors[id]?.hex)
        assertEquals(17, store.transparency)
        assertTrue(store.gradient.enabled)
        store.removeColor(id)
        store.saveLook(saved.copy(font = FONT_PREFIX + "0".repeat(64)), first)
        frames()
        tap(node("Apply"))
        waitFor("Accent unavailable. Using Ice. Font unavailable. Using System Default.")
        assertEquals(ACCENT_ICE, accent.selectedAccentName)
        assertEquals("SYSTEM", mountedFont.selectedFontName)
        scrollTo(2)
        tap(node("Reset appearance"))
        waitFor("Confirm reset")
        assertTrue(store.gradient.enabled)
        scrollTo(2)
        tap(node("Confirm reset"))
        frames()
        assertFalse(store.gradient.enabled)
        assertEquals(1, store.looks.size)
        assertEquals(before, playback.value)
        assertEquals("untouched", local.getString("unrelated", null))
    }

    @Test fun appearanceRestartAndLegacyUpgrade() = runBlocking {
        val stage = InstrumentationRegistry.getArguments().getString("appearanceRestart")
        val name = if (stage != null) "phase12-restart-proof" else "phase12-" + java.util.UUID.randomUUID()
        val prefs = context.getSharedPreferences(name, 0)
        val folder = File(context.cacheDir, name)
        val pid = android.os.Process.myPid()
        Log.i("PersonalBench","restart=$stage pid=$pid")
        var keep = false
        try {
            if (stage != "read") {
                check(prefs.all.isEmpty())
                prefs.edit().putString("accent_choice","ISABELLA_RED").putString("font_choice","SERIF")
                    .putString("glass_style_choice",GLASS_STYLE_SMOKY).putInt("pid",pid).commit()
                val source = AppearanceStore(prefs)
                val vault = FontVault(prefs,folder)
                assertEquals("SERIF", vault.selected)
                assertFalse(source.adaptive || source.gradient.enabled)
                assertEquals(0,source.transparency)
                assertEquals("ISABELLA_RED", prefs.getString("accent_choice", null))
                val font = vault.import("Test.ttf") {
                    context.resources.openRawResource(com.sky.skyshell.R.font.inter_variable)
                }
                vault.select(font, vault.resolve(font))
                val color = source.saveColor(null, "Orchid", "DF54CC")
                source.saveLook(Look("Travel", color, "DF54CC", true, GLASS_STYLE_SMOKY, font, 14, Gradient(enabled=true)))
                source.useArtwork(true)
                source.adjustGlass(14)
                source.setBackdrop(Gradient(enabled=true))
                check(prefs.edit().putString("accent_choice",color).commit())
                keep = stage == "write"
            }
            val restored = AppearanceStore(prefs)
            val vault = FontVault(prefs,folder)
            vault.restore()
            assertNotNull(vault.active)
            val look = restored.looks.values.single()
            if (stage == "read") assertNotEquals(pid,prefs.getInt("pid",pid))
            assertEquals("Travel",look.name)
            assertEquals(look.font,vault.selected)
            assertEquals(look.accent,prefs.getString("accent_choice",null))
            assertEquals(look.hex,restored.colors[look.accent]?.hex)
            assertTrue(restored.adaptive && restored.gradient.enabled)
            assertEquals(look.transparency, restored.transparency)
            assertEquals(look.glass,prefs.getString("glass_style_choice",null))
        } finally {
            if (!keep) {
                context.deleteSharedPreferences(name)
                folder.listFiles()?.forEach { it.delete() }
                folder.delete()
            }
        }
        Unit
    }

    @Test fun weeklyChartEmptySelectionAndCountExplanation() = runBlocking {
        isolatedHistory { repo ->
            history = repo
            seed(repo, 1)
            settings(initial = "GLACIER", playbackPreview = true) {
                tap(node("Insights"))
                waitFor("1 qualified play")
                val zone = java.time.ZoneId.systemDefault()
                val span = Window(com.sky.skyshell.history.Period.Week, 0, java.time.LocalDate.now(zone), zone)
                symbol(span.label) // The accessibility tree exposes the full dates.
                scrollTo(3)
                waitFor("Listening activity")
                val slots = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "empty slot" }
                assertEquals(6, slots.size)
                assertEquals(1, nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == "active slot" })
                assertTrue(slots.all { it.boundsInRoot.width > 23 * density })
                tap(slots.first())
                assertTrue(nodes().any { it.label()?.endsWith(" · 0 min") == true })
                capture("glacier")
                scrollTo(5)
                tap(node("How listening counts"))
                frames()
                assertTrue(nodes().any { it.label()?.contains("at least 80%") == true })
                tap(node("Hide explanation"))
                frames()
                assertFalse(nodes().any { it.label()?.contains("at least 80%") == true })
            }
        }
    }

    @Test fun renderedCustomAccentTextWithBrightGradientMeetsBothGlassTargets() {
        for (dark in listOf(true, false)) customSettings(dark) {
            val store = accent.store!!
            val color = store.saveColor(null, "Night", "07021D")
            store.setBackdrop(Gradient("FFFFFF","F0F0FF",Direction.Vertical,true))
            store.adjustGlass(30)
            accent.setAccent(color)
            tap(node("Listen"))
            waitFor("SkyShell")
            delay(450)
            checkTextContrast("Skyline")
            store.saveColor(color,"Paper","FFFFFF")
            delay(400)
            checkTextContrast("Skyline")
        }
    }

    private suspend fun windowBitmap(): Bitmap {
        frames()
        val window = activity.window
        val image = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        val done = CompletableDeferred<Int>()
        PixelCopy.request(window, image, { done.complete(it) }, Handler(Looper.getMainLooper()))
        assertEquals(PixelCopy.SUCCESS, done.await())
        return image
    }

    private suspend fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("evidence") != "yes") return
        delay(250)
        val image = windowBitmap()
        withContext(Dispatchers.IO) {
            File(context.cacheDir, "phase12-${name.removePrefix("phase11-")}.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        image.recycle()
    }
}
