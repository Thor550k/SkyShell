package com.sky.skyshell.playback

import androidx.compose.runtime.Immutable

@Immutable
data class SongUiModel(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val isCurrent: Boolean,
    val artworkUri: String? = null
)