package com.sky.skyshell.playback

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.SessionError
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class SkyPlayerConnection(
    context: Context,
    private val listener: Listener
) {

    companion object {
        private const val TAG = "SkyPlayerConnection"
        private const val MAX_RETRIES = 3
        private const val RETRY_DELAY_MS = 1000L
    }

    interface Listener {
        fun onConnected(controller: MediaBrowser)
        fun onPlayerChanged(controller: MediaController)
        fun onConnectionFailed(error: Throwable)
        fun onLibraryChanged(browser: MediaBrowser) {}
        fun onSessionError(message: String) {}
    }

    private val appContext = context.applicationContext

    private val mainHandler = Handler(Looper.getMainLooper())

    private val mainExecutor =
        ContextCompat.getMainExecutor(appContext)

    private val sessionToken = SessionToken(
        appContext,
        ComponentName(
            appContext,
            SkyPlaybackService::class.java
        )
    )

    private var controllerFuture:
            ListenableFuture<MediaBrowser>? = null

    private var controller: MediaController? = null

    private var connectionRequested = false

    private var retryCount = 0

    internal val exhausted: Boolean
        get() = !connectionRequested && retryCount == MAX_RETRIES

    private val retryRunnable = Runnable {
        if (connectionRequested && controllerFuture == null) {
            connectInternal()
        }
    }

    private val playerListener = object : Player.Listener {

        override fun onEvents(
            player: Player,
            events: Player.Events
        ) {
            val activeController = controller ?: return

            if (player === activeController && activeController.isConnected) {
                listener.onPlayerChanged(activeController)
            }
        }
    }

    private val controllerListener =
        object : MediaBrowser.Listener {

            override fun onChildrenChanged(
                browser: MediaBrowser, parentId: String, itemCount: Int, params: LibraryParams?
            ) {
                if (controller === browser && browser.isConnected && parentId == SONGS_MEDIA_ID) {
                    listener.onLibraryChanged(browser)
                }
            }

            override fun onError(controller: MediaController, sessionError: SessionError) {
                if (this@SkyPlayerConnection.controller === controller && controller.isConnected) {
                    listener.onSessionError(sessionError.message)
                }
            }

            override fun onDisconnected(
                controller: MediaController
            ) {
                if (this@SkyPlayerConnection.controller !== controller) {
                    return
                }

                handleConnectionFailure(
                    IllegalStateException(
                        "Disconnected from playback service."
                    )
                )
            }
        }

    fun connect() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { connect() }
            return
        }

        if (connectionRequested) {
            return
        }

        connectionRequested = true
        retryCount = 0

        connectInternal()
    }

    private fun connectInternal() {
        if (!connectionRequested || controllerFuture != null) {
            return
        }

        val future = try {
            MediaBrowser.Builder(
                appContext,
                sessionToken
            )
                .setListener(controllerListener)
                .buildAsync()
        } catch (error: Exception) {
            handleConnectionFailure(error)
            return
        }

        controllerFuture = future

        future.addListener(
            {
                if (
                    !connectionRequested ||
                    controllerFuture !== future
                ) {
                    return@addListener
                }

                val connectedController = try {
                    future.get()
                } catch (error: Exception) {
                    handleConnectionFailure(
                        error.cause ?: error
                    )
                    return@addListener
                }

                if (!connectedController.isConnected) {
                    handleConnectionFailure(
                        IllegalStateException(
                            "Playback controller is unavailable."
                        )
                    )
                    return@addListener
                }

                controller = connectedController
                retryCount = 0

                connectedController.addListener(playerListener)

                Log.d(TAG, "Playback controller connected.")

                listener.onConnected(connectedController)
            },
            mainExecutor
        )
    }

    private fun handleConnectionFailure(error: Throwable) {
        Log.w(TAG, "Playback connection failed.", error)

        clearConnection()

        if (!connectionRequested) {
            return
        }

        mainHandler.removeCallbacks(retryRunnable)

        if (retryCount < MAX_RETRIES) {
            retryCount++

            val delayMs =
                RETRY_DELAY_MS * (1L shl (retryCount - 1))

            Log.d(
                TAG,
                "Reconnect attempt $retryCount in ${delayMs}ms."
            )

            mainHandler.postDelayed(
                retryRunnable,
                delayMs
            )
        } else {
            connectionRequested = false

            Log.e(TAG, "Maximum connection retries reached.")
        }

        listener.onConnectionFailed(error)
    }

    fun getController(): MediaController? {
        return controller
    }

    private fun clearConnection() {
        val previousController = controller
        val previousFuture = controllerFuture

        controller = null
        controllerFuture = null

        previousController?.removeListener(playerListener)

        if (previousFuture != null) {
            MediaController.releaseFuture(previousFuture)
        } else {
            previousController?.release()
        }
    }

    fun release() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { release() }
            return
        }

        connectionRequested = false
        retryCount = 0

        mainHandler.removeCallbacks(retryRunnable)

        clearConnection()

        Log.d(TAG, "Playback controller released.")
    }
}
