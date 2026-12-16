package com.sky.skyshell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val NexusShape = CutCornerShape(percent = 26)
internal val SymbolTint = SemanticsPropertyKey<Color>("Vesper tint")

// Original 24-unit paths, parsed once. Separate crossing segments keep shuffle legible.
internal enum class Symbol(val label: String, path: String, val solid: Boolean = false) {
    Listen("Listen", "M6 4L20 12L6 20Z"),
    Library("Library", "M3 5H7V20H3Z M11 4V20 M15 5L19 4L22 19L18 20Z"),
    Lyrics("Lyrics", "M3 7L6 4H21V15L18 18H10L5 21V18H3Z M7 9H17 M7 13H14"),
    Queue("Queue", "M3 5H20 M3 11H13 M3 17H10 M15 11L22 16L15 21Z"),
    Insights("Insights", "M3 13H7V20H3Z M10 9H14V20H10Z M17 4H21V20H17Z"),
    Settings("Settings", "M10 2H14L15 5L17 6L20 5L22 9L19.5 11V13L22 15L20 19L17 18L15 19L14 22H10L9 19L7 18L4 19L2 15L4.5 13V11L2 9L4 5L7 6L9 5Z M9 11L11 9H13L15 11V13L13 15H11L9 13Z"),
    Play("Play", "M6 4Q6 2 8 3L21 11Q22.5 12 21 13L8 21Q6 22 6 20Z", true),
    Pause("Pause", "M5 5L6 4H10V19L9 20H5Z M14 5L15 4H19V19L18 20H14Z", true),
    Previous("Previous track", "M4 4H7V20H4Z M20 5Q20 3 18 4L8 11Q6.5 12 8 13L18 20Q20 21 20 19Z", true),
    Next("Next track", "M17 4H20V20H17Z M4 5Q4 3 6 4L16 11Q17.5 12 16 13L6 20Q4 21 4 19Z", true),
    Shuffle("Shuffle off", "M3 6H7L10 9 M14 15L17 18H22 M19 15L22 18L19 21 M3 18H7L17 6H22 M19 3L22 6L19 9"),
    Shuffled("Shuffle on", Shuffle.source + " M4 22H7"),
    RepeatOff("Repeat off", "M3 12V9L6 6H17 M14 3L17 6L14 9 M21 12V15L18 18H7 M10 15L7 18L10 21 M3 3L21 21"),
    RepeatAll("Repeat all", "M3 13V9L6 6H17 M14 3L17 6L14 9 M21 11V15L18 18H7 M10 15L7 18L10 21"),
    RepeatOne("Repeat one", "M3 13V8L6 5H17 M14 2L17 5L14 8 M21 11V16L18 19H7 M10 16L7 19L10 22 M10 11L12 10V15");

    private val source = path
    val geometry = PathParser().parsePathString(path).toPath()
}

@Composable
internal fun Vesper(symbol: Symbol, tint: Color, size: Dp = 24.dp, describe: Boolean = true) {
    Canvas(Modifier.size(size).semantics {
        if (describe) {
            contentDescription = symbol.label
            when (symbol) {
                Symbol.Shuffled, Symbol.RepeatAll, Symbol.RepeatOne -> selected = true
                Symbol.Shuffle, Symbol.RepeatOff -> selected = false
                else -> Unit
            }
        }
        this[SymbolTint] = tint
    }) {
        scale(this.size.width / 24f, this.size.height / 24f, androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(symbol.geometry, tint, style = if (symbol.solid) Fill else
                Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
