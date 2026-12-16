package com.sky.skyshell.playback

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class ControllerQueueRegressionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun normalOrderMapsDuplicateOccurrencesToDifferentPlaylistIndices() {
        checkMapping(shuffle = false, expectedIndices = listOf(0, 1, 2, 3))
    }

    @Test
    fun shuffleUsesPlayerOrderExactlyOnceEvenWithRepeatAll() {
        checkMapping(shuffle = true, expectedIndices = listOf(3, 2, 0, 1))
    }

    @Test
    fun canceledConnectionCannotReportFailureForTheNextAttempt() = runBlocking(Dispatchers.Main) {
        val app = PendingBindingApplication(context)
        val failures = mutableListOf<Throwable>()
        val failed = CompletableDeferred<Unit>()
        val connection = SkyPlayerConnection(app, object : SkyPlayerConnection.Listener {
            override fun onConnected(controller: MediaBrowser) = error("Unexpected live service")
            override fun onPlayerChanged(controller: MediaController) = error("Unexpected player")
            override fun onConnectionFailed(error: Throwable) {
                failures.add(error)
                failed.complete(Unit)
            }
        })
        try {
            connection.connect()
            val obsolete = app.bindings.single()
            connection.release()
            connection.connect()
            val current = app.bindings.last()
            assertEquals(2, app.bindings.size)
            val name = ComponentName(app, SkyPlaybackService::class.java)
            obsolete.onBindingDied(name)
            yield() // Drain callbacks from cancellation while a new attempt is pending.
            assertTrue(failures.isEmpty())
            assertFalse(current in app.unbound)

            // Positive control: the same callback on the active binding must be observed.
            current.onBindingDied(name)
            withTimeout(5_000L) { failed.await() }
            assertEquals(1, failures.size)
        } finally {
            connection.release()
        }
    }

    private fun checkMapping(shuffle: Boolean, expectedIndices: List<Int>) =
        runBlocking(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            val store = ViewModelStore()
            try {
                val ids = listOf("7", "8", "7", "9")
                player.setMediaItems(ids.map {
                    MediaItem.Builder().setMediaId(it).setUri("asset:///test-$it.mp3").build()
                }, 2, 0L)
                player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(intArrayOf(3, 2, 0, 1), 42L))
                player.shuffleModeEnabled = shuffle
                player.repeatMode = Player.REPEAT_MODE_ALL

                // Keep the ViewModel's automatic service connection pending. Only the isolated
                // in-process session below supplies the controller used by the mapping code.
                val factory = ViewModelProvider.AndroidViewModelFactory(PendingBindingApplication(context))
                val model = ViewModelProvider(store, factory)[PlaybackViewModel::class.java]
                val session = MediaSession.Builder(context, player).setId("queue-mapping").build()
                try {
                    val future = MediaController.Builder(context, session.token).buildAsync()
                    try {
                        val ready = CompletableDeferred<Unit>()
                        future.addListener({ ready.complete(Unit) }, ContextCompat.getMainExecutor(context))
                        withTimeout(5_000L) { ready.await() }
                        val controller = future.get()
                        assertEquals(shuffle, controller.shuffleModeEnabled)
                        assertEquals(Player.REPEAT_MODE_ALL, controller.repeatMode)
                        assertEquals(2, controller.currentMediaItemIndex)
                        verifyRows(model, controller, ids, expectedIndices)
                    } finally {
                        MediaController.releaseFuture(future)
                    }
                } finally {
                    session.release()
                }
            } finally {
                store.clear()
                player.release()
            }
        }

    // Call both halves of the actual private mapping without issuing a play or remove command.
    private fun verifyRows(
        model: PlaybackViewModel,
        controller: MediaController,
        ids: List<String>,
        expectedIndices: List<Int>
    ) {
        fun mappingMethod(name: String) = model.javaClass.getDeclaredMethod(
            name, MediaController::class.java, Integer.TYPE
        ).apply { isAccessible = true }

        val rows = mappingMethod("buildQueue")
            .invoke(model, controller, controller.currentMediaItemIndex) as List<*>
        val songs = rows.map { it as SongUiModel }
        assertEquals(expectedIndices.map(ids::get), songs.map { it.mediaId })
        assertEquals(listOf(expectedIndices.indexOf(2)), songs.indices.filter { songs[it].isCurrent })
        val resolve = mappingMethod("resolveDisplayedIndex")
        assertEquals(expectedIndices, songs.indices.map { resolve.invoke(model, controller, it) })
        assertNull(resolve.invoke(model, controller, -1))
        assertNull(resolve.invoke(model, controller, songs.size))
    }

    /** Capture binding callbacks without starting SkyShell's service or touching the user's queue. */
    internal class PendingBindingApplication(context: Context) : Application() {
        val bindings = mutableListOf<ServiceConnection>()
        val unbound = mutableListOf<ServiceConnection>()

        init {
            attachBaseContext(context)
        }

        override fun getApplicationContext(): Context = this
        override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
            bindings.add(conn)
            return true
        }

        override fun unbindService(conn: ServiceConnection) {
            unbound.add(conn)
        }
    }
}
