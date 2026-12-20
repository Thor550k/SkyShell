package com.sky.skyshell.playback

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.allViews
import androidx.test.core.app.ActivityScenario
import com.sky.skyshell.QueueContent
import com.sky.skyshell.ui.theme.SkyShellTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Dispatch to the real Compose view. Espresso's idle check uses a removed InputManager API on API 37.
class QueueGestureTest {
    private val state = mutableStateOf(PlaybackUiState())
    private val moves = mutableListOf<Pair<Int, Int>>()
    private val selections = mutableListOf<Int>()
    private val removals = mutableListOf<Int>()
    private lateinit var root: ViewRootForTest
    private lateinit var activity: ComponentActivity
    private var pointer = Offset.Zero
    private var downTime = 0L

    private fun withQueue(shuffled: Boolean, test: suspend () -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity = it }
            runBlocking(Dispatchers.Main) {
                val loader = ArtworkLoader(activity.applicationContext)
                try {
                    state.value = PlaybackUiState(
                        currentIndex = 0, isConnected = true, isShuffleEnabled = shuffled,
                        queue = listOf("Playing now", "First copy", "Second copy").mapIndexed { index, title ->
                            SongUiModel(if (index == 0) "1" else "2", title, "Artist", "Album", 123_000L, index == 0)
                        }
                    )
                    activity.setContent {
                        SkyShellTheme {
                            QueueContent(
                                Modifier, state.value, loader,
                                onTrackClick = { selections.add(it) },
                                onMoveTrack = { from, destination -> moves.add(from to destination) },
                                onRemoveTrack = { removals.add(it) },
                                onClearUpNext = {}
                            )
                        }
                    }
                    withTimeout(10_000L) {
                        frames()
                        root = activity.window.decorView.allViews.filterIsInstance<ViewRootForTest>().single()
                        while (nodes("≡").size != 3) awaitFrame()
                        test()
                    }
                } finally {
                    loader.clear()
                }
            }
        }
    }

    private fun nodes(text: String): List<SemanticsNode> = buildList {
        fun visit(node: SemanticsNode) {
            if (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true) add(node)
            node.children.forEach(::visit)
        }
        visit(root.semanticsOwner.unmergedRootSemanticsNode)
    }

    private suspend fun frames() = repeat(4) { awaitFrame() }
    private fun top(title: String) = nodes(title).single().boundsInRoot.top

    private suspend fun touch(action: Int, dy: Float = 0f) {
        pointer += Offset(0f, dy)
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, pointer.x, pointer.y, 0)
        try {
            root.view.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
        frames()
    }

    private suspend fun dragSecondRow() {
        val step = top("Second copy") - top("First copy")
        pointer = nodes("≡").sortedBy { it.boundsInRoot.top }[1].boundsInRoot.center
        downTime = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_MOVE, step * 0.4f)
        touch(MotionEvent.ACTION_MOVE, step)
    }

    @Test
    fun shuffleDisallowsPreviewAndTurningItOffRestoresDrag() = withQueue(shuffled = true) {
        val resting = top("Second copy")
        dragSecondRow()
        assertEquals("Shuffled queue should not preview a move", resting, top("Second copy"), 1f)
        touch(MotionEvent.ACTION_UP)
        assertTrue(moves.isEmpty())
        state.value = state.value.copy(isShuffleEnabled = false)
        frames()
        dragSecondRow()
        assertTrue("Normal drag must preview the move", top("Second copy") < resting)
        touch(MotionEvent.ACTION_UP)
        assertEquals(listOf(1 to 2), moves)
        assertEquals(resting, top("Second copy"), 1f)
    }

    @Test
    fun shuffleDuringDragDiscardsPreviewEvenWhenRowOrderIsIdentical() = withQueue(shuffled = false) {
        val resting = top("Second copy")
        dragSecondRow()
        assertTrue("Normal drag must preview the move", top("Second copy") < resting)
        state.value = state.value.copy(isShuffleEnabled = true)
        frames()
        assertEquals("Shuffle must cancel active drag", resting, top("Second copy"), 1f)
        state.value = state.value.copy(isShuffleEnabled = false)
        frames()
        touch(MotionEvent.ACTION_UP)
        assertTrue(moves.isEmpty())
        assertEquals(resting, top("Second copy"), 1f)
    }

    @Test
    fun shuffledRowsStillSelectAndRemoveTheRightOccurrence() = withQueue(shuffled = true) {
        assertEquals(3, nodes("2:03").size)
        pointer = nodes("Second copy").single().boundsInRoot.center
        downTime = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP)
        assertEquals(2, nodes("×").size)
        pointer = nodes("×").maxBy { it.boundsInRoot.top }.boundsInRoot.center
        downTime = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP)
        assertEquals(listOf(2), selections)
        assertEquals(listOf(2), removals)
        assertTrue(moves.isEmpty())
    }

    @Test
    fun normalModeProtectsCurrentRowAndPreventsDraggingAcrossIt() = withQueue(shuffled = false) {
        state.value = state.value.copy(
            currentIndex = 1,
            queue = state.value.queue.mapIndexed { index, row -> row.copy(isCurrent = index == 1) }
        )
        frames()
        val resting = top("First copy")
        dragSecondRow()
        assertEquals(resting, top("First copy"), 1f)
        touch(MotionEvent.ACTION_UP)
        pointer = nodes("≡").minBy { it.boundsInRoot.top }.boundsInRoot.center
        downTime = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_MOVE, resting - top("Playing now"))
        touch(MotionEvent.ACTION_MOVE, resting - top("Playing now"))
        touch(MotionEvent.ACTION_UP)
        assertTrue(moves.isEmpty())
    }

    @Test
    fun shuffleDimsTheRenderedHandle() = withQueue(shuffled = false) {
        val normal = handleBrightness()
        state.value = state.value.copy(isShuffleEnabled = true)
        frames()
        val dimmed = handleBrightness()
        assertTrue("Expected visible, dimmer handle ($normal -> $dimmed)", dimmed in 1 until normal)
    }

    // Compare the same non-current glyph in the rendered window, independent of pixel density.
    private suspend fun handleBrightness(): Int {
        val bounds = nodes("≡").sortedBy { it.boundsInRoot.top }[1].boundsInWindow
        val rect = Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
        val bitmap = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
        val result = CompletableDeferred<Int>()
        PixelCopy.request(activity.window, rect, bitmap, { result.complete(it) }, Handler(Looper.getMainLooper()))
        assertEquals(PixelCopy.SUCCESS, result.await())
        val pixels = IntArray(rect.width() * rect.height())
        bitmap.getPixels(pixels, 0, rect.width(), 0, 0, rect.width(), rect.height())
        bitmap.recycle()
        return pixels.maxOf { android.graphics.Color.green(it) }
    }
}
