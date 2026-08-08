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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass
import kotlinx.coroutines.delay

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

    var animationStarted by remember {
        mutableStateOf(false)
    }

    var textVisible by remember {
        mutableStateOf(false)
    }

    var pulseLogo by remember {
        mutableStateOf(false)
    }

    var exiting by remember {
        mutableStateOf(false)
    }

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
        animationStarted = true

        delay(320)

        textVisible = true

        delay(420)

        pulseLogo = true

        delay(180)

        pulseLogo = false

        delay(430)

        exiting = true

        delay(400)

        onAnimationFinished()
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
                painter =
                    painterResource(
                        id =
                            R.drawable
                                .skyshell_logo_master
                    ),
                contentDescription =
                    "SkyShell logo",
                modifier = Modifier
                    .size(230.dp)
                    .graphicsLayer {
                        alpha =
                            logoAlpha

                        scaleX =
                            logoScale

                        scaleY =
                            logoScale
                    },
                contentScale =
                    ContentScale.Fit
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