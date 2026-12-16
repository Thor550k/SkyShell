package com.sky.skyshell.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.roundToInt

private val hexPattern = Regex("#?[0-9A-Fa-f]{6}")
internal fun normalizeHex(value: String): String? =
    value.trim().takeIf(hexPattern::matches)?.removePrefix("#")?.uppercase()

internal fun rgb(hex: String): Color = Color(hex.toLong(16) or 0xff000000L)

internal fun contrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x,y) + .05f) / (minOf(x,y) + .05f)
}

// Increase brightness at constant saturation first. Only lift the remaining
// channels after the strongest one reaches its ceiling. Quantize before testing.
private fun Color.readable(background: Color, ratio: Float): Color {
    if (contrast(this, background) >= ratio && luminance() > background.luminance()) return this
    val max = maxOf(red, green, blue)
    fun candidate(t: Float): Color {
        fun channel(c: Float): Int {
            val bright = if (max == 0f) 1f else c / max
            val value = if (t < 1f) c + (bright - c) * t else bright + (1f - bright) * (t - 1f)
            return (value * 255).roundToInt().coerceIn(0,255)
        }
        return Color(channel(red), channel(green), channel(blue))
    }
    var low = 0f
    var high = 2f
    repeat(12) {
        val mid = (low + high) / 2
        if (contrast(candidate(mid), background) >= ratio) high = mid else low = mid
    }
    return candidate(high)
}

internal class PersonalPalette(base: Color, smoky: Boolean) {
    private val backdrop = if (smoky) Color(0xff464c54) else Color(0xff333333)
    val text = base.readable(backdrop, 4.55f)
    val graphic = base.readable(backdrop, 3.05f)
    val surface = graphic
    val ink = if (contrast(surface, Color.Black) >= 4.5f) Color.Black else Color.White
}
