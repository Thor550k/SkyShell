package com.sky.skyshell.playback

import android.content.Context
import android.content.ContextWrapper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

// Shared by the isolated service and crossfade tests. All player operations use the main looper.
internal suspend fun SkyPlaybackService.withController(
    player: ExoPlayer,
    test: suspend (MediaController) -> Unit
) = withSession(player) { session ->
    val future = MediaController.Builder(this, session.token).buildAsync()
    try {
        test(future.awaitResult())
    } finally {
        MediaController.releaseFuture(future)
    }
}

internal suspend fun <T> ListenableFuture<T>.awaitResult(): T =
    withContext(Dispatchers.IO) { get(5, TimeUnit.SECONDS) }

internal suspend fun SkyPlaybackService.withSession(
    player: ExoPlayer,
    test: suspend (MediaLibrarySession) -> Unit
) {
    val callback = javaClass.declaredClasses.single { it.simpleName == "LibraryCallback" }
        .getDeclaredConstructor(SkyPlaybackService::class.java)
        .apply { isAccessible = true }.newInstance(this) as MediaLibrarySession.Callback
    val session = MediaLibrarySession.Builder(this, player, callback).setId("service-test").build()
    setField("mediaLibrarySession", session)
    try {
        test(session)
    } finally {
        setField("mediaLibrarySession", null)
        session.release()
    }
}

internal fun SkyPlaybackService.scanner(scan: suspend () -> List<MediaItem>) =
    setField("scanLibrary", scan)

@Suppress("UNCHECKED_CAST")
internal fun SkyPlaybackService.library(refresh: Boolean = false) =
    javaClass.getDeclaredMethod("getLibraryFuture", java.lang.Boolean.TYPE)
        .apply { isAccessible = true }.invoke(this, refresh) as ListenableFuture<LibrarySnapshot>

internal fun SkyPlaybackService.observe(player: ExoPlayer, library: List<MediaItem>): Player.Listener {
    setField("primaryGainProcessor", ReplayGainAudioProcessor())
    setField("cachedLibrary", LibrarySnapshot(library))
    val listener = field("playbackListener") as Player.Listener
    player.addListener(listener)
    return listener
}

internal fun withService(test: suspend (SkyPlaybackService, ExoPlayer) -> Unit) =
    runBlocking(Dispatchers.Main) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = SkyPlaybackService()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }.invoke(service, context)
        val player = ExoPlayer.Builder(context).build()
        try {
            service.setField("player", player)
            service.setField("cachedQueueContinuationEnabled", true)
            service.setField("cachedGaplessPlaybackEnabled", false)
            test(service, player)
        } finally {
            if (service.field("player") != null) {
                service.setField("player", null)
                player.release()
            }
        }
    }

internal fun SkyPlaybackService.setField(name: String, value: Any?) {
    javaClass.getDeclaredField(name).apply { isAccessible = true }.set(this, value)
}

internal fun SkyPlaybackService.field(name: String): Any? =
    javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this)
