package com.sky.skyshell.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared SkyShell smoky-gray-glass styling.
 *
 * This exists separately from the original frosted-black-glass style,
 * allowing lighter themes and accents to use a brighter neutral surface.
 */
private object SkyShellSmokyGlassDefaults {

    val Shape: Shape =
        RoundedCornerShape(
            12.dp
        )

    val BorderWidth: Dp =
        1.dp

    const val BorderAlpha: Float =
        0.16f

    val SurfaceTop: Color =
        Color(
            0x805F6670
        )

    val SurfaceMiddle: Color =
        Color(
            0x704A5059
        )

    val SurfaceBottom: Color =
        Color(
            0x80363B43
        )

    val BackgroundBrush: Brush =
        Brush.verticalGradient(
            colors =
                listOf(
                    SurfaceTop,
                    SurfaceMiddle,
                    SurfaceBottom
                )
        )

    val BorderColor: Color =
        Color.White.copy(
            alpha =
                BorderAlpha
        )
}

/**
 * Applies SkyShell's smoky-gray-glass appearance.
 *
 * This does not replace or modify Modifier.skyShellGlass().
 */
@Composable
fun Modifier.skyShellSmokyGlass(
    shape: Shape =
        SkyShellSmokyGlassDefaults.Shape
): Modifier {
    val extra = LocalSkyShellAccent.current.store?.transparency ?: 0
    val brush = androidx.compose.runtime.remember(extra) {
        with(SkyShellSmokyGlassDefaults) {
            if (extra == 0) BackgroundBrush else Brush.verticalGradient(listOf(
                SurfaceTop.glassAlpha(extra), SurfaceMiddle.glassAlpha(extra), SurfaceBottom.glassAlpha(extra)))
        }
    }
    return this
        .clip(
            shape
        )
        .background(
            brush = brush
        )
        .border(
            width =
                SkyShellSmokyGlassDefaults.BorderWidth,
            color =
                SkyShellSmokyGlassDefaults.BorderColor,
            shape =
                shape
        )
}

/**
 * Optional shared container for smoky-gray-glass surfaces.
 */
@Composable
fun SkyShellSmokyGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape =
        SkyShellSmokyGlassDefaults.Shape,
    contentAlignment: Alignment =
        Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier =
            modifier.skyShellSmokyGlass(
                shape = shape
            ),
        contentAlignment =
            contentAlignment,
        content =
            content
    )
}
