package com.sky.skyshell.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*

internal enum class Direction { Horizontal, Vertical, Diagonal }

internal data class Gradient(val start: String = "24368F", val end: String = "80236D",
                             val direction: Direction = Direction.Diagonal, val enabled: Boolean = false) {
    init { require(normalizeHex(start) == start && normalizeHex(end) == end) }

    // Dark backdrop, preserving the supplied hue. Cap luminance even for two white endpoints.
    fun brush(): Brush {
        fun stop(hex: String): Color {
            val raw = rgb(hex)
            var scale = .42f
            var color: Color
            do {
                color = Color(raw.red * scale, raw.green * scale, raw.blue * scale)
                scale *= .9f
            } while (color.luminance() > .011f)
            return color
        }
        val colors = listOf(stop(start), stop(end))
        return when (direction) {
            Direction.Horizontal -> Brush.horizontalGradient(colors)
            Direction.Vertical -> Brush.verticalGradient(colors)
            Direction.Diagonal -> Brush.linearGradient(colors)
        }
    }
}

@Composable
internal fun Modifier.skyBackdrop(original: Color): Modifier {
    val gradient = LocalSkyShellAccent.current.store?.gradient
    return if (gradient?.enabled == true) background(remember(gradient) { gradient.brush() })
        else background(original)
}

internal fun Color.glassAlpha(extra: Int): Color =
    if (extra == 0) this else copy(alpha = alpha * (1f - extra.coerceIn(0,30) / 100f))
