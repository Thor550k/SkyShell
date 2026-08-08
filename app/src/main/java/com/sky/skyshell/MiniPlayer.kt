package com.sky.skyshell

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.skyShellGlass
import kotlinx.coroutines.delay

private val MiniPlayerArtworkBackground =
    Color(0xFF242424)

private val MiniPlayerSecondaryText =
    Color(0xFFB8B8B8)

private val MiniPlayerProgressBackground =
    Color.White.copy(
        alpha = 0.12f
    )

@Composable
fun MiniPlayer(
    playbackViewModel: PlaybackViewModel,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by
    playbackViewModel.uiState
        .collectAsStateWithLifecycle()

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val albumArtState =
        LocalSkyShellAlbumArt.current

    val selectedSizeName =
        albumArtState.selectedSizeName

    val hasPlayback =
        uiState.isConnected &&
                uiState.queue
                    .getOrNull(
                        uiState.currentIndex
                    ) != null

    var playButtonPulse by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(uiState.isPlaying) {
        if (hasPlayback) {
            playButtonPulse = true

            delay(160)

            playButtonPulse = false
        }
    }

    if (!hasPlayback) {
        return
    }

    val artworkSize by
    animateDpAsState(
        targetValue =
            when (
                selectedSizeName
            ) {
                "SMALL" ->
                    40.dp

                "LARGE" ->
                    56.dp

                else ->
                    48.dp
            },
        animationSpec =
            tween(
                durationMillis = 300
            ),
        label =
            "MiniPlayerArtworkSize"
    )

    val horizontalArtworkSpacing by
    animateDpAsState(
        targetValue =
            when (
                selectedSizeName
            ) {
                "SMALL" ->
                    10.dp

                "LARGE" ->
                    14.dp

                else ->
                    12.dp
            },
        animationSpec =
            tween(
                durationMillis = 300
            ),
        label =
            "MiniPlayerArtworkSpacing"
    )

    val rowTopPadding by
    animateDpAsState(
        targetValue =
            when (
                selectedSizeName
            ) {
                "SMALL" ->
                    8.dp

                "LARGE" ->
                    9.dp

                else ->
                    9.dp
            },
        animationSpec =
            tween(
                durationMillis = 300
            ),
        label =
            "MiniPlayerTopPadding"
    )

    val rowBottomPadding by
    animateDpAsState(
        targetValue =
            when (
                selectedSizeName
            ) {
                "SMALL" ->
                    7.dp

                "LARGE" ->
                    7.dp

                else ->
                    8.dp
            },
        animationSpec =
            tween(
                durationMillis = 300
            ),
        label =
            "MiniPlayerBottomPadding"
    )

    val progressTarget =
        if (uiState.durationMs > 0L) {
            (
                    uiState.positionMs.toFloat() /
                            uiState.durationMs.toFloat()
                    ).coerceIn(
                    0f,
                    1f
                )
        } else {
            0f
        }

    val animatedProgress by
    animateFloatAsState(
        targetValue =
            progressTarget,
        animationSpec =
            tween(
                durationMillis = 350
            ),
        label =
            "MiniPlayerProgress"
    )

    val playButtonScale by
    animateFloatAsState(
        targetValue =
            if (playButtonPulse) {
                1.1f
            } else {
                1f
            },
        animationSpec =
            tween(
                durationMillis = 160
            ),
        label =
            "MiniPlayerPlayPulse"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = 18.dp,
                vertical = 6.dp
            )
            .skyShellGlass()
            .clickable(
                interactionSource =
                    remember {
                        MutableInteractionSource()
                    },
                indication = null,
                onClick =
                    onOpenFullPlayer
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = rowTopPadding,
                    bottom =
                        rowBottomPadding
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            MiniPlayerArtwork(
                artwork =
                    uiState.albumArt,
                size =
                    artworkSize
            )

            Spacer(
                modifier =
                    Modifier.width(
                        horizontalArtworkSpacing
                    )
            )

            MiniPlayerTrackText(
                title =
                    uiState.title,
                artist =
                    uiState.artist,
                modifier =
                    Modifier.weight(1f)
            )

            IconButton(
                onClick = {
                    playbackViewModel
                        .skipToPrevious()
                }
            ) {
                Text(
                    text = "⏮",
                    fontSize = 22.sp,
                    color = Color.White
                )
            }

            IconButton(
                onClick = {
                    playbackViewModel
                        .playPause()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            scaleX =
                                playButtonScale

                            scaleY =
                                playButtonScale
                        }
                        .clip(
                            CircleShape
                        )
                        .background(
                            accentColor
                        ),
                    contentAlignment =
                        Alignment.Center
                ) {
                    AnimatedContent(
                        targetState =
                            uiState.isPlaying,
                        transitionSpec = {
                            fadeIn(
                                animationSpec =
                                    tween(
                                        durationMillis = 150
                                    )
                            ).togetherWith(
                                fadeOut(
                                    animationSpec =
                                        tween(
                                            durationMillis = 120
                                        )
                                )
                            )
                        },
                        label =
                            "MiniPlayerPlayIcon"
                    ) { isPlaying ->
                        Text(
                            text =
                                if (isPlaying) {
                                    "Ⅱ"
                                } else {
                                    "▶"
                                },
                            fontSize = 19.sp,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                Color.Black
                        )
                    }
                }
            }

            IconButton(
                onClick = {
                    playbackViewModel
                        .skipToNext()
                }
            ) {
                Text(
                    text = "⏭",
                    fontSize = 22.sp,
                    color = Color.White
                )
            }
        }

        MiniPlayerProgressBar(
            progress =
                animatedProgress,
            modifier = Modifier
                .align(
                    Alignment.TopStart
                )
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 1.dp
                )
        )
    }
}

@Composable
private fun MiniPlayerTrackText(
    title: String,
    artist: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier =
            modifier
    ) {
        AnimatedContent(
            targetState =
                title,
            transitionSpec = {
                fadeIn(
                    animationSpec =
                        tween(
                            durationMillis = 260
                        )
                ).togetherWith(
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = 180
                            )
                    )
                )
            },
            label =
                "MiniPlayerTitle"
        ) { displayedTitle ->
            Text(
                text =
                    displayedTitle,
                fontSize = 15.sp,
                fontWeight =
                    FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow =
                    TextOverflow.Ellipsis
            )
        }

        Spacer(
            modifier =
                Modifier.height(2.dp)
        )

        AnimatedContent(
            targetState =
                artist,
            transitionSpec = {
                fadeIn(
                    animationSpec =
                        tween(
                            durationMillis = 300
                        )
                ).togetherWith(
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = 180
                            )
                    )
                )
            },
            label =
                "MiniPlayerArtist"
        ) { displayedArtist ->
            Text(
                text =
                    displayedArtist,
                fontSize = 13.sp,
                color =
                    MiniPlayerSecondaryText,
                maxLines = 1,
                overflow =
                    TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val safeProgress =
        progress.coerceIn(
            0f,
            1f
        )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp),
        contentAlignment =
            Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    MiniPlayerProgressBackground
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth(
                    safeProgress
                )
                .height(2.dp)
                .background(
                    accentColor
                )
        )
    }
}

@Composable
private fun MiniPlayerArtwork(
    artwork: Bitmap?,
    size: Dp
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val albumArtState =
        LocalSkyShellAlbumArt.current

    val artworkShape =
        albumArtState.artworkShape

    val borderEnabled =
        albumArtState.isBorderEnabled

    val borderWidth =
        if (borderEnabled) {
            2.dp
        } else {
            0.dp
        }

    Box(
        modifier =
            Modifier.size(size),
        contentAlignment =
            Alignment.Center
    ) {
        AnimatedContent(
            targetState =
                artwork,
            transitionSpec = {
                fadeIn(
                    animationSpec =
                        tween(
                            durationMillis = 320
                        )
                ).togetherWith(
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = 200
                            )
                    )
                )
            },
            label =
                "MiniPlayerArtwork"
        ) { displayedArtwork ->
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(
                        artworkShape
                    )
                    .background(
                        if (borderEnabled) {
                            accentColor
                        } else {
                            Color.Transparent
                        }
                    )
                    .padding(
                        borderWidth
                    ),
                contentAlignment =
                    Alignment.Center
            ) {
                val displayedImage =
                    remember(
                        displayedArtwork
                    ) {
                        displayedArtwork
                            ?.asImageBitmap()
                    }

                if (displayedImage != null) {
                    Image(
                        bitmap =
                            displayedImage,
                        contentDescription =
                            "Current album artwork",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(
                                artworkShape
                            ),
                        contentScale =
                            ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(
                                artworkShape
                            )
                            .background(
                                MiniPlayerArtworkBackground
                            ),
                        contentAlignment =
                            Alignment.Center
                    ) {
                        Text(
                            text = "♪",
                            fontSize =
                                when {
                                    size <= 40.dp ->
                                        18.sp

                                    size >= 56.dp ->
                                        26.sp

                                    else ->
                                        22.sp
                                },
                            color =
                                accentColor
                        )
                    }
                }
            }
        }
    }
}