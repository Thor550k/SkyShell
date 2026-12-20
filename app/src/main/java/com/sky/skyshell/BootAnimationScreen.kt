package com.sky.skyshell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass
import kotlinx.coroutines.delay

private const val BOOT_PHASE_INITIAL =
    0

private const val BOOT_PHASE_LOGO =
    1

private const val BOOT_PHASE_TEXT =
    2

private const val BOOT_PHASE_PULSE =
    3

private const val BOOT_PHASE_SETTLED =
    4

private const val BOOT_PHASE_EXITING =
    5

@Composable
fun BootAnimationScreen(
    onAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val backgroundColor =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            Color.Black
        }

    var animationPhase by remember {
        mutableIntStateOf(
            BOOT_PHASE_INITIAL
        )
    }

    val currentOnAnimationFinished by
    rememberUpdatedState(
        onAnimationFinished
    )

    val animationStarted =
        animationPhase >=
                BOOT_PHASE_LOGO

    val textVisible =
        animationPhase >=
                BOOT_PHASE_TEXT

    val pulseLogo =
        animationPhase ==
                BOOT_PHASE_PULSE

    val exiting =
        animationPhase >=
                BOOT_PHASE_EXITING

    val logoAlpha by
    animateFloatAsState(
        targetValue =
            if (animationStarted) {
                1f
            } else {
                0f
            },
        animationSpec =
            tween(
                durationMillis = 420
            ),
        label =
            "BootLogoAlpha"
    )

    val logoScale by
    animateFloatAsState(
        targetValue =
            when {
                pulseLogo ->
                    1.035f

                animationStarted ->
                    1f

                else ->
                    0.82f
            },
        animationSpec =
            tween(
                durationMillis =
                    if (pulseLogo) {
                        180
                    } else {
                        420
                    }
            ),
        label =
            "BootLogoScale"
    )

    val textAlpha by
    animateFloatAsState(
        targetValue =
            if (textVisible) {
                1f
            } else {
                0f
            },
        animationSpec =
            tween(
                durationMillis = 360
            ),
        label =
            "BootTextAlpha"
    )

    val screenAlpha by
    animateFloatAsState(
        targetValue =
            if (exiting) {
                0f
            } else {
                1f
            },
        animationSpec =
            tween(
                durationMillis = 380
            ),
        label =
            "BootScreenAlpha"
    )

    LaunchedEffect(Unit) {
        animationPhase =
            BOOT_PHASE_LOGO

        delay(320)

        animationPhase =
            BOOT_PHASE_TEXT

        delay(420)

        animationPhase =
            BOOT_PHASE_PULSE

        delay(180)

        animationPhase =
            BOOT_PHASE_SETTLED

        delay(430)

        animationPhase =
            BOOT_PHASE_EXITING

        delay(400)

        currentOnAnimationFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                backgroundColor
            )
            .graphicsLayer {
                alpha =
                    screenAlpha
            },
        contentAlignment =
            Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .skyShellGlass()
                .padding(
                    horizontal = 32.dp,
                    vertical = 26.dp
                ),
            horizontalAlignment =
                Alignment.CenterHorizontally,
            verticalArrangement =
                Arrangement.Center
        ) {
            Image(
                bitmap =
                    ImageBitmap.imageResource(
                        id =
                            R.drawable
                                .skyshell_logo_master
                    ),
                contentDescription =
                    "SkyShell logo",
                modifier = Modifier
                    .size(width = 216.dp, height = 142.dp)
                    .graphicsLayer {
                        alpha =
                            logoAlpha

                        scaleX =
                            logoScale

                        scaleY =
                            logoScale
                    },
                contentScale =
                    ContentScale.Fit,
                filterQuality =
                    FilterQuality.None
            )

            Spacer(
                modifier =
                    Modifier.height(18.dp)
            )

            Text(
                text = "SKYSHELL",
                fontSize = 28.sp,
                fontWeight =
                    FontWeight.Medium,
                letterSpacing = 6.sp,
                color = accentColor,
                textAlign =
                    TextAlign.Center,
                modifier =
                    Modifier.graphicsLayer {
                        alpha =
                            textAlpha
                    }
            )
        }
    }
}