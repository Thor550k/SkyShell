package com.sky.skyshell.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared SkyShell frosted-black-glass styling.
 *
 * Modifier.skyShellGlass() automatically follows the glass style selected
 * in Appearance settings.
 */
object SkyShellGlassDefaults {

    val Shape: Shape =
        RoundedCornerShape(
            12.dp
        )

    val BorderWidth: Dp =
        1.dp

    const val BorderAlpha: Float =
        0.18f
}

/**
 * Applies SkyShell's currently selected glass appearance.
 *
 * Existing usages do not need to change:
 *
 * Modifier
 *     .padding(...)
 *     .skyShellGlass()
 *     .padding(...)
 *
 * Black Glass uses the original accent-tinted styling.
 * Smoky Gray Glass delegates to Modifier.skyShellSmokyGlass().
 */
@Composable
fun Modifier.skyShellGlass(
    shape: Shape =
        SkyShellGlassDefaults.Shape
): Modifier {
    val accentState =
        LocalSkyShellAccent.current

    if (accentState.usesSmokyGlass) {
        return this.skyShellSmokyGlass(
            shape = shape
        )
    }

    val glassColors =
        accentState.glassColors

    val extra = accentState.store?.transparency ?: 0
    val backgroundBrush =
        remember(
            extra, glassColors.surface, glassColors.surfaceStrong
        ) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        glassColors.surface.glassAlpha(extra),
                        glassColors.surfaceStrong.glassAlpha(extra)
                    )
            )
        }

    return this
        .clip(
            shape
        )
        .background(
            brush =
                backgroundBrush
        )
        .border(
            width =
                SkyShellGlassDefaults.BorderWidth,
            color =
                accentState.baseColor.copy(
                    alpha =
                        SkyShellGlassDefaults
                            .BorderAlpha
                ),
            shape =
                shape
        )
}

/**
 * Shared container that automatically follows the selected glass style.
 *
 * Interactive elements can continue using Modifier.skyShellGlass() directly
 * so their click, drag, and gesture behavior remains in the owning file.
 */
@Composable
fun SkyShellGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape =
        SkyShellGlassDefaults.Shape,
    contentAlignment: Alignment =
        Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier =
            modifier.skyShellGlass(
                shape = shape
            ),
        contentAlignment =
            contentAlignment,
        content =
            content
    )
}
