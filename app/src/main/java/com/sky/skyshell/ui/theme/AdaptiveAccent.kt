package com.sky.skyshell.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.sky.skyshell.playback.PlaybackViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class CoverPalette {
    // generationId identifies pixel data and changes on mutation. Retain no cover bitmaps.
    private val colors = LruCache<Int, Color>(24)

    fun sample(art: Bitmap?): Color? {
        if (art == null || art.isRecycled) return null
        return try {
            val id = art.generationId
            colors.get(id) ?: analyze(art)?.also { colors.put(id, it) }
        } catch (_: RuntimeException) { null }
    }

    private fun analyze(art: Bitmap): Color? {
        val small = Bitmap.createScaledBitmap(art, 32, 32, true)
        val bitmap = if (small.config == Bitmap.Config.HARDWARE)
            small.copy(Bitmap.Config.ARGB_8888, false) ?: return null else small
        val pixels = IntArray(1024)
        bitmap.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        // Weight frequent 3-bit RGB buckets by chroma. Neutrals remain valid candidates.
        class Bin(var count: Int = 0, var r: Int = 0, var g: Int = 0, var b: Int = 0, var score: Int = 0)
        val bins = mutableMapOf<Int, Bin>()
        for (pixel in pixels) {
            if (pixel ushr 24 < 128) continue
            val r = pixel shr 16 and 255
            val g = pixel shr 8 and 255
            val b = pixel and 255
            val bin = bins.getOrPut(pixel and 0xe0e0e0) { Bin() }
            bin.count++
            bin.r += r
            bin.g += g
            bin.b += b
            bin.score += 48 + maxOf(r,g,b) - minOf(r,g,b)
        }
        val best = bins.values.maxByOrNull { it.score } ?: return null
        return Color(best.r / best.count, best.g / best.count, best.b / best.count)
    }
}

@Composable
internal fun adaptiveAccent(model: PlaybackViewModel): SkyShellAccentState {
    val fixed = LocalSkyShellAccent.current
    if (fixed.store?.adaptive != true) return fixed
    val palette = remember { CoverPalette() }
    val covers = remember(model) { model.uiState.map { it.albumArt }.distinctUntilChanged() }
    val art by covers.collectAsState(initial = model.uiState.value.albumArt)
    var extracted by remember(model) { mutableStateOf<Color?>(null) }
    val current = art
    LaunchedEffect(current) {
        if (current == null) delay(500)
        extracted = withContext(Dispatchers.Default) { palette.sample(current) }
    }
    val reduced = LocalSkyShellAnimation.current.reduceMotion
    val tone by animateColorAsState(extracted ?: fixed.baseColor,
        animationSpec = tween(if (reduced) 0 else 180), label = "Artwork accent")
    return remember(fixed, tone, extracted) {
        if (extracted == null && tone == fixed.baseColor) fixed
        else fixed.copy(baseColor = tone, derived = true)
    }
}
