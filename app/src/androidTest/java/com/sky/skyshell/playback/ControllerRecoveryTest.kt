package com.sky.skyshell.playback

import android.content.ComponentName
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.allViews
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sky.skyshell.SkyShellApp
import com.sky.skyshell.ui.theme.SkyShellTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class ControllerRecoveryTest {
    private val app = ControllerQueueRegressionTest.PendingBindingApplication(
        InstrumentationRegistry.getInstrumentation().targetContext
    )
    private val name = ComponentName(app, SkyPlaybackService::class.java)
    private val store = ViewModelStore()
    private val model by lazy {
        ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[PlaybackViewModel::class.java]
    }
    private val connection get() = model.javaClass.getDeclaredField("playerConnection")
        .apply { isAccessible = true }.get(model) as SkyPlayerConnection

    private fun pointAt(token: SessionToken) {
        connection.javaClass.getDeclaredField("sessionToken").apply { isAccessible = true }.set(connection, token)
    }

    private suspend fun await(condition: () -> Boolean) {
        withTimeout(6000) { while (!condition()) delay(10) }
    }

    private suspend fun exhaust() {
        assertFalse(model.uiState.value.isConnected)
        val start = android.os.SystemClock.elapsedRealtime()
        for (index in 0..3) {
            await { app.bindings.size == index + 1 }
            assertFalse(model.uiState.value.canRetryConnection)
            app.bindings[index].onBindingDied(name)
        }
        await { model.uiState.value.canRetryConnection }
        assertTrue(android.os.SystemClock.elapsedRealtime() - start >= 6900L)
        assertEquals(4, app.unbound.size)
        assertEquals(4, app.bindings.size)
        assertNotNull(model.uiState.value.errorMessage)
    }

    private fun track(id: String) = MediaItem.Builder().setMediaId(id).setUri("asset:///$id.wav")
        .setMediaMetadata(MediaMetadata.Builder().setTitle(id).setIsPlayable(true).setIsBrowsable(false).build())
        .build()

    private suspend fun showPhone(foreground: Boolean) {
        val scenario = withContext(Dispatchers.IO) { ActivityScenario.launch(ComponentActivity::class.java) }
        try {
            scenario.onActivity { activity ->
                activity.setContent { SkyShellTheme { SkyShellApp(model) } }
            }
            // An initial ON_START is not a foreground return.
            lateinit var activity: ComponentActivity
            scenario.onActivity { activity = it }
            fun findRetry(node: SemanticsNode): SemanticsNode? {
                if (node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text == "Playback disconnected · Retry"
                    } == true) return node
                return node.children.firstNotNullOfOrNull(::findRetry)
            }
            val root = withTimeout(7000) {
                while (activity.window.decorView.allViews.none { it is ViewRootForTest }) delay(10)
                activity.window.decorView.allViews.filterIsInstance<ViewRootForTest>().single()
            }
            await { findRetry(root.semanticsOwner.unmergedRootSemanticsNode) != null }
            assertTrue(model.uiState.value.canRetryConnection)
            if (foreground) {
                withContext(Dispatchers.IO) {
                    scenario.moveToState(Lifecycle.State.CREATED)
                    scenario.moveToState(Lifecycle.State.RESUMED)
                }
            } else {
                val point = checkNotNull(findRetry(root.semanticsOwner.unmergedRootSemanticsNode)).boundsInRoot.center
                val time = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
                    try { root.view.dispatchTouchEvent(event) } finally { event.recycle() }
                }
            }
            await { !model.uiState.value.canRetryConnection }
            repeat(5) {
                model.retryPlaybackConnection()
                model.onAppForegrounded()
            }
            await { model.uiState.value.isConnected }
        } finally {
            withContext(Dispatchers.IO) { scenario.close() }
        }
    }

    @Test
    fun manualRecoveryAfterExhaustionAdoptsLiveDuplicateAndPosition() = withService { service, player ->
        val songs = listOf(track("a"), track("b"))
        service.scanner { songs }
        player.setMediaItems(listOf(songs[0], songs[1], songs[0]), 2, 1472L)
        service.withSession(player) { session ->
            try {
                exhaust()
                pointAt(session.token)
                showPhone(foreground = false)
                await { model.uiState.value.library.size == 2 }
                assertEquals(1, session.connectedControllers.size)
                assertFalse(model.uiState.value.canRetryConnection)
                assertEquals(2, model.uiState.value.currentIndex)
                assertEquals(1472L, model.uiState.value.positionMs)
                assertEquals(3, player.mediaItemCount)
                assertFalse(player.playWhenReady)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun onlyForegroundReturnStartsFreshCycleAndRepeatedRequestsCoalesce() = withService { service, player ->
        service.scanner { listOf(track("a")) }
        player.setMediaItem(track("a"), 753L)
        service.withSession(player) { session ->
            try {
                exhaust()
                model.onAppForegrounded()
                assertTrue(model.uiState.value.canRetryConnection)
                pointAt(session.token)
                showPhone(foreground = true)
                await { model.uiState.value.librarySize == 1 }
                assertEquals(1, session.connectedControllers.size)
                assertEquals(753L, player.currentPosition)
                assertFalse(player.playWhenReady)
            } finally {
                store.clear()
            }
        }
    }

    @Test
    fun clearingDuringBackoffCancelsRetryAndFurtherLifecycleCallbacks() = runBlocking(Dispatchers.Main) {
        assertFalse(model.uiState.value.isConnected)
        app.bindings.single().onBindingDied(name)
        await { model.uiState.value.errorMessage != null }
        store.clear()
        model.onAppBackgrounded()
        model.onAppForegrounded()
        model.retryPlaybackConnection()
        delay(1200)
        assertEquals(1, app.bindings.size)
        assertNull(connection.getController())
    }

    @Test
    fun aLateBindingFailureCannotReplaceConnectedBrowserOrDuplicateItsSubscription() =
        withService { service, player ->
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            var scans = 0
            service.scanner {
                scans++
                started.complete(Unit)
                finish.await()
                listOf(track("first"))
            }
            player.setMediaItem(track("active"), 427L)
            service.withSession(player) { session ->
                try {
                    val link = connection
                    val obsolete = app.bindings.single()
                    link.release()
                    pointAt(session.token)
                    link.connect()
                    withTimeout(5000) { started.await() }
                    val oldBrowser = link.getController() as MediaBrowser
                    val callbacks = link.javaClass.getDeclaredField("controllerListener")
                        .apply { isAccessible = true }.get(link) as MediaBrowser.Listener
                    // Inject only the disconnect. Reconnect and both subscriptions use Media3.
                    callbacks.onDisconnected(oldBrowser)
                    await { !model.uiState.value.isConnected }
                    finish.complete(Unit)
                    service.library().awaitResult()
                    assertTrue(model.uiState.value.library.isEmpty())
                    await { model.uiState.value.isConnected && model.uiState.value.librarySize == 1 }
                    val current = link.getController()
                    assertNotSame(oldBrowser, current)
                    obsolete.onBindingDied(name)
                    callbacks.onDisconnected(oldBrowser)
                    callbacks.onChildrenChanged(oldBrowser, SONGS_MEDIA_ID, 0, null)
                    assertSame(current, link.getController())
                    assertEquals(1, scans)
                    service.scanner { listOf(track("replacement"), track("extra")) }
                    service.library(refresh = true).awaitResult()
                    await { model.uiState.value.librarySize == 2 }
                    assertEquals("replacement", model.uiState.value.library.first().mediaId)
                    assertEquals(1, session.connectedControllers.size)
                    assertEquals("active", player.currentMediaItem?.mediaId)
                    assertEquals(427L, player.currentPosition)
                    assertFalse(player.playWhenReady)
                } finally {
                    finish.complete(Unit)
                    store.clear()
                }
            }
        }
}
