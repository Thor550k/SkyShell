package com.sky.skyshell

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings

fun getActiveMediaController(
    context: Context
): MediaController? {
    val mediaSessionManager =
        context.getSystemService(
            Context.MEDIA_SESSION_SERVICE
        ) as MediaSessionManager

    val listenerComponent =
        ComponentName(
            context,
            SkyNotificationListener::class.java
        )

    return try {
        mediaSessionManager
            .getActiveSessions(
                listenerComponent
            )
            .firstOrNull()
    } catch (_: SecurityException) {
        null
    }
}

fun readCurrentTrack(
    context: Context
): CurrentTrack? {
    val controller =
        getActiveMediaController(
            context
        )
            ?: return null

    val metadata =
        controller.metadata
            ?: return null

    val title =
        metadata.getString(
            MediaMetadata.METADATA_KEY_TITLE
        )
            ?: metadata.getString(
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE
            )
            ?: "Unknown title"

    val artist =
        metadata.getString(
            MediaMetadata.METADATA_KEY_ARTIST
        )
            ?: metadata.getString(
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST
            )
            ?: metadata.getString(
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE
            )
            ?: "Unknown artist"

    val albumArt =
        metadata.getBitmap(
            MediaMetadata.METADATA_KEY_ALBUM_ART
        )
            ?: metadata.getBitmap(
                MediaMetadata.METADATA_KEY_ART
            )
            ?: metadata.getBitmap(
                MediaMetadata.METADATA_KEY_DISPLAY_ICON
            )

    return CurrentTrack(
        title = title,
        artist = artist,
        albumArt = albumArt
    )
}

fun getCurrentPlaybackPosition(
    context: Context
): Long {
    val controller =
        getActiveMediaController(
            context
        )
            ?: return 0L

    val state =
        controller.playbackState
            ?: return 0L

    var estimatedPosition =
        state.position
            .coerceAtLeast(
                0L
            )

    val lastUpdateTime =
        state.lastPositionUpdateTime

    val playbackSpeed =
        state.playbackSpeed

    if (
        state.state ==
        PlaybackState.STATE_PLAYING &&
        lastUpdateTime > 0L &&
        playbackSpeed.isFinite()
    ) {
        val elapsedSinceUpdate =
            (
                    SystemClock.elapsedRealtime() -
                            lastUpdateTime
                    )
                .coerceAtLeast(
                    0L
                )

        estimatedPosition +=
            (
                    elapsedSinceUpdate *
                            playbackSpeed
                    )
                .toLong()
    }

    return estimatedPosition
        .coerceAtLeast(
            0L
        )
}

fun hasNotificationAccess(
    context: Context
): Boolean {
    val enabledListeners =
        Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        )
            ?: return false

    val expectedComponent =
        ComponentName(
            context,
            SkyNotificationListener::class.java
        )

    return enabledListeners
        .split(':')
        .any { flattenedComponent ->
            ComponentName
                .unflattenFromString(
                    flattenedComponent
                ) ==
                    expectedComponent
        }
}

fun createTrackKey(
    title: String,
    artist: String
): String {
    return "${normalizeName(title)}|" +
            normalizeName(artist)
}