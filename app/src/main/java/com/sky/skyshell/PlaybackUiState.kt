package com.sky.skyshell.playback

import android.graphics.Bitmap
import androidx.media3.common.Player

enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM
}

data class PlaybackUiState(
    val isConnected: Boolean = false,
    val canRetryConnection: Boolean = false,
    val isLoadingLibrary: Boolean = false,
    val librarySize: Int = 0,
    val library: List<SongUiModel> = emptyList(),
    val queue: List<SongUiModel> = emptyList(),
    val currentIndex: Int = -1,
    val title: String = "No music selected",
    val artist: String =
        "Choose something from your SkyShell library",
    val album: String = "",
    val albumArt: Bitmap? = null,
    val isPlaying: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queueContinuationEnabled: Boolean = false,
    val gaplessPlaybackEnabled: Boolean = true,
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationMs: Long = 5_000L,
    val replayGainMode: ReplayGainMode =
        ReplayGainMode.OFF,
    val preventReplayGainClipping: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)
