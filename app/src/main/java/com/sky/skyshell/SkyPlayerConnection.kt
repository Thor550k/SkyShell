package com.sky.skyshell.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class SkyPlayerConnection(
    context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onConnected(controller: MediaController)
        fun onPlayerChanged(controller: MediaController)
        fun onConnectionFailed(error: Throwable)
    }

    private val appContext =
        context.applicationContext

    private var controllerFuture:
            ListenableFuture<MediaController>? = null

    private var controller:
            MediaController? = null

    private val playerListener =
        object : Player.Listener {

            override fun onEvents(
                player: Player,
                events: Player.Events
            ) {
                controller?.let {
                    listener.onPlayerChanged(it)
                }
            }
        }

    fun connect() {
        if (controllerFuture != null) {
            return
        }

        val sessionToken =
            SessionToken(
                appContext,
                ComponentName(
                    appContext,
                    SkyPlaybackService::class.java
                )
            )

        val future =
            MediaController.Builder(
                appContext,
                sessionToken
            ).buildAsync()

        controllerFuture = future

        future.addListener(
            {
                try {
                    val connectedController =
                        future.get()

                    controller =
                        connectedController

                    connectedController.addListener(
                        playerListener
                    )

                    listener.onConnected(
                        connectedController
                    )

                    listener.onPlayerChanged(
                        connectedController
                    )
                } catch (error: Throwable) {
                    controllerFuture = null
                    listener.onConnectionFailed(error)
                }
            },
            ContextCompat.getMainExecutor(
                appContext
            )
        )
    }

    fun getController(): MediaController? {
        return controller
    }

    fun release() {
        controller?.removeListener(
            playerListener
        )

        controller = null

        controllerFuture?.let {
            MediaController.releaseFuture(it)
        }

        controllerFuture = null
    }
}