package com.sky.skyshell.library

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.sky.skyshell.model.Song

const val EXTRA_REPLAY_GAIN_TRACK_DB =
    "com.sky.skyshell.extra.REPLAY_GAIN_TRACK_DB"

const val EXTRA_REPLAY_GAIN_ALBUM_DB =
    "com.sky.skyshell.extra.REPLAY_GAIN_ALBUM_DB"

const val EXTRA_REPLAY_GAIN_TRACK_PEAK =
    "com.sky.skyshell.extra.REPLAY_GAIN_TRACK_PEAK"

const val EXTRA_REPLAY_GAIN_ALBUM_PEAK =
    "com.sky.skyshell.extra.REPLAY_GAIN_ALBUM_PEAK"

fun Song.toMediaItem(): MediaItem {
    val safeTitle =
        title
            .trim()
            .ifBlank {
                "Unknown title"
            }

    val safeArtist =
        artist
            .trim()
            .ifBlank {
                "Unknown artist"
            }

    val safeAlbum =
        album
            .trim()
            .ifBlank {
                "Unknown album"
            }

    val replayGainExtras =
        buildReplayGainExtras()

    val metadata =
        MediaMetadata.Builder()
            .setTitle(
                safeTitle
            )
            .setDisplayTitle(
                safeTitle
            )
            .setArtist(
                safeArtist
            )
            .setAlbumArtist(
                safeArtist
            )
            .setAlbumTitle(
                safeAlbum
            )
            .setArtworkUri(
                albumArtUri
            )
            .setIsBrowsable(
                false
            )
            .setIsPlayable(
                true
            )
            .setMediaType(
                MediaMetadata.MEDIA_TYPE_MUSIC
            )
            .apply {
                if (replayGainExtras != null) {
                    setExtras(
                        replayGainExtras
                    )
                }
            }
            .build()

    return MediaItem.Builder()
        .setMediaId(
            id.toString()
        )
        .setUri(
            contentUri
        )
        .setMediaMetadata(
            metadata
        )
        .build()
}

private fun Song.buildReplayGainExtras():
        Bundle? {
    if (
        replayGainTrackDb == null &&
        replayGainAlbumDb == null &&
        replayGainTrackPeak == null &&
        replayGainAlbumPeak == null
    ) {
        return null
    }

    return Bundle().apply {
        replayGainTrackDb
            ?.let { gainDb ->
                putFloat(
                    EXTRA_REPLAY_GAIN_TRACK_DB,
                    gainDb
                )
            }

        replayGainAlbumDb
            ?.let { gainDb ->
                putFloat(
                    EXTRA_REPLAY_GAIN_ALBUM_DB,
                    gainDb
                )
            }

        replayGainTrackPeak
            ?.let { peak ->
                putFloat(
                    EXTRA_REPLAY_GAIN_TRACK_PEAK,
                    peak
                )
            }

        replayGainAlbumPeak
            ?.let { peak ->
                putFloat(
                    EXTRA_REPLAY_GAIN_ALBUM_PEAK,
                    peak
                )
            }
    }
}