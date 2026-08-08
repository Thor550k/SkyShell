package com.sky.skyshell

import android.graphics.Bitmap

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsResult(
    val lines: List<LyricLine> = emptyList(),
    val message: String = ""
)

data class CurrentTrack(
    val title: String,
    val artist: String,
    val albumArt: Bitmap?
)