package com.sky.skyshell

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import com.sky.skyshell.playback.PlaybackUiState
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.playback.SongUiModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.LocalSkyShellAnimation
import com.sky.skyshell.ui.theme.SongAnimationChoice
import com.sky.skyshell.ui.theme.skyShellGlass

private val ListenSecondaryText =
    Color(0xFFB8B8B8)

private val ListenBlackBackground =
    Color.Black

private val ListenSmokyBackground =
    Color(0xFF15181D)

private val ArtworkFallbackBackground =
    Color(0xFF171717)

private val ProgressTrack =
    Color(0xFF303030)

private val DisabledControlBackground =
    Color(0xFF242424)

private data class ListenArtworkDisplay(
    val songKey: String,
    val artwork: Bitmap?
)

private data class ListenTrackDisplay(
    val songKey: String,
    val title: String,
    val artist: String
)

private fun songChangeTransition(
    choice: SongAnimationChoice,
    durationMillis: Int
): ContentTransform {
    val enterDuration =
        durationMillis.coerceAtLeast(1)

    val exitDuration =
        (durationMillis * 0.72f)
            .toInt()
            .coerceAtLeast(1)

    return when (choice) {
        SongAnimationChoice.CROSSFADE -> {
            fadeIn(
                animationSpec =
                    tween(
                        durationMillis =
                            enterDuration
                    )
            ).togetherWith(
                fadeOut(
                    animationSpec =
                        tween(
                            durationMillis =
                                exitDuration
                        )
                )
            )
        }

        SongAnimationChoice.SLIDE_UP -> {
            (
                    slideInVertically(
                        animationSpec =
                            tween(
                                durationMillis =
                                    enterDuration
                            ),
                        initialOffsetY = {
                                fullHeight ->
                            fullHeight / 5
                        }
                    ) +
                            fadeIn(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            enterDuration
                                    )
                            )
                    ).togetherWith(
                    slideOutVertically(
                        animationSpec =
                            tween(
                                durationMillis =
                                    exitDuration
                            ),
                        targetOffsetY = {
                                fullHeight ->
                            -fullHeight / 5
                        }
                    ) +
                            fadeOut(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            exitDuration
                                    )
                            )
                )
        }

        SongAnimationChoice.SOFT_ZOOM -> {
            (
                    fadeIn(
                        animationSpec =
                            tween(
                                durationMillis =
                                    enterDuration
                            )
                    ) +
                            scaleIn(
                                initialScale = 0.94f,
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            enterDuration
                                    )
                            )
                    ).togetherWith(
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis =
                                    exitDuration
                            )
                    ) +
                            scaleOut(
                                targetScale = 0.96f,
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            exitDuration
                                    )
                            )
                )
        }

        SongAnimationChoice.NONE -> {
            EnterTransition.None
                .togetherWith(
                    ExitTransition.None
                )
        }
    }
}

@Composable
fun ListenScreen(
    modifier: Modifier = Modifier,
    playbackViewModel: PlaybackViewModel = viewModel()
) {
    val uiState by
    playbackViewModel.uiState
        .collectAsStateWithLifecycle()

    val accentState =
        LocalSkyShellAccent.current

    val backgroundColor =
        if (accentState.usesSmokyGlass) {
            ListenSmokyBackground
        } else {
            ListenBlackBackground
        }

    val configuration =
        LocalConfiguration.current

    val isLandscape =
        configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE

    var isUserSeeking by remember {
        mutableStateOf(false)
    }

    var seekPositionMs by remember {
        mutableLongStateOf(0L)
    }

    var selectedArtist by remember {
        mutableStateOf<String?>(null)
    }

    val artistSongs =
        remember(
            selectedArtist,
            uiState.library
        ) {
            val targetArtist =
                selectedArtist
                    ?.trim()
                    .orEmpty()

            if (targetArtist.isBlank()) {
                emptyList()
            } else {
                uiState.library
                    .filter { song ->
                        song.artist
                            .trim()
                            .equals(
                                targetArtist,
                                ignoreCase = true
                            )
                    }
                    .sortedWith(
                        compareBy(
                            String.CASE_INSENSITIVE_ORDER
                        ) { song ->
                            song.title
                        }
                    )
            }
        }

    BackHandler(
        enabled =
            selectedArtist != null
    ) {
        selectedArtist = null
    }

    val displayedPositionMs =
        if (isUserSeeking) {
            seekPositionMs
        } else {
            uiState.positionMs
        }

    val currentQueueSong =
        uiState.queue
            .getOrNull(
                uiState.currentIndex
            )

    val controlsEnabled =
        uiState.isConnected &&
                currentQueueSong != null

    val currentMediaId =
        currentQueueSong
            ?.mediaId

    val currentSongKey =
        currentMediaId
            ?.takeIf {
                it.isNotBlank()
            }
            ?: buildString {
                append(
                    uiState.currentIndex
                )
                append('|')
                append(
                    uiState.title
                )
                append('|')
                append(
                    uiState.artist
                )
                append('|')
                append(
                    uiState.album
                )
            }

    val updateSeekPosition: (Float) -> Unit = {
            progressFraction ->

        val safeDuration =
            uiState.durationMs
                .coerceAtLeast(0L)

        if (safeDuration > 0L) {
            isUserSeeking = true

            seekPositionMs =
                (
                        safeDuration *
                                progressFraction.coerceIn(
                                    0f,
                                    1f
                                )
                        )
                    .toLong()
                    .coerceIn(
                        0L,
                        safeDuration
                    )
        }
    }

    val finishSeeking: () -> Unit = {
        if (uiState.durationMs > 0L) {
            playbackViewModel.seekTo(
                seekPositionMs
            )
        }

        isUserSeeking = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(
                backgroundColor
            )
    ) {
        ListenBlurredBackground(
            artwork =
                uiState.albumArt,
            songKey =
                currentSongKey,
            backgroundColor =
                backgroundColor
        )

        if (isLandscape) {
            ListenLandscapeLayout(
                uiState = uiState,
                songKey =
                    currentSongKey,
                displayedPositionMs =
                    displayedPositionMs,
                controlsEnabled =
                    controlsEnabled,
                onSeekChange =
                    updateSeekPosition,
                onSeekFinished =
                    finishSeeking,
                onShuffle = {
                    playbackViewModel
                        .toggleShuffle()
                },
                onPrevious = {
                    playbackViewModel
                        .skipToPrevious()
                },
                onPlayPause = {
                    playbackViewModel
                        .playPause()
                },
                onNext = {
                    playbackViewModel
                        .skipToNext()
                },
                onRepeat = {
                    playbackViewModel
                        .cycleRepeatMode()
                },
                onArtistClick = { artist ->
                    artist
                        .trim()
                        .takeIf { name ->
                            name.isNotEmpty()
                        }
                        ?.let { name ->
                            selectedArtist =
                                name
                        }
                }
            )
        } else {
            ListenPortraitLayout(
                uiState = uiState,
                songKey =
                    currentSongKey,
                displayedPositionMs =
                    displayedPositionMs,
                controlsEnabled =
                    controlsEnabled,
                onSeekChange =
                    updateSeekPosition,
                onSeekFinished =
                    finishSeeking,
                onShuffle = {
                    playbackViewModel
                        .toggleShuffle()
                },
                onPrevious = {
                    playbackViewModel
                        .skipToPrevious()
                },
                onPlayPause = {
                    playbackViewModel
                        .playPause()
                },
                onNext = {
                    playbackViewModel
                        .skipToNext()
                },
                onRepeat = {
                    playbackViewModel
                        .cycleRepeatMode()
                },
                onArtistClick = { artist ->
                    artist
                        .trim()
                        .takeIf { name ->
                            name.isNotEmpty()
                        }
                        ?.let { name ->
                            selectedArtist =
                                name
                        }
                }
            )
        }

        selectedArtist?.let { artist ->
            ArtistSongsOverlay(
                artist = artist,
                songs = artistSongs,
                currentMediaId =
                    currentMediaId,
                onDismiss = {
                    selectedArtist = null
                },
                onSongClick = { mediaId ->
                    playbackViewModel
                        .playLibraryItem(
                            mediaId
                        )

                    selectedArtist = null
                }
            )
        }
    }
}

@Composable
private fun ArtistSongsOverlay(
    artist: String,
    songs: List<SongUiModel>,
    currentMediaId: String?,
    onDismiss: () -> Unit,
    onSongClick: (String) -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val panelBackground =
        if (accentState.usesSmokyGlass) {
            ListenSmokyBackground
        } else {
            Color(0xFF101010)
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Color.Black.copy(
                    alpha = 0.82f
                )
            )
            .padding(18.dp),
        contentAlignment =
            Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .skyShellGlass()
                .background(
                    panelBackground.copy(
                        alpha = 0.96f
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier =
                    Modifier.fillMaxWidth(),
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Column(
                    modifier =
                        Modifier.weight(1f)
                ) {
                    Text(
                        text = artist,
                        fontSize = 28.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor,
                        maxLines = 1,
                        overflow =
                            TextOverflow.Ellipsis
                    )

                    Spacer(
                        modifier =
                            Modifier.height(4.dp)
                    )

                    Text(
                        text =
                            if (songs.size == 1) {
                                "1 downloaded song"
                            } else {
                                "${songs.size} downloaded songs"
                            },
                        fontSize = 14.sp,
                        color =
                            ListenSecondaryText
                    )
                }

                IconButton(
                    onClick =
                        onDismiss
                ) {
                    Text(
                        text = "✕",
                        fontSize = 24.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            Color.White
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(16.dp)
            )

            if (songs.isEmpty()) {
                Box(
                    modifier =
                        Modifier.fillMaxSize(),
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text =
                            "No downloaded songs found for this artist.",
                        fontSize = 16.sp,
                        color =
                            ListenSecondaryText,
                        textAlign =
                            TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier =
                        Modifier.fillMaxSize(),
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = songs,
                        key = { song ->
                            song.mediaId
                        }
                    ) { song ->
                        val isCurrent =
                            song.mediaId ==
                                    currentMediaId

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .skyShellGlass()
                                .clickable {
                                    onSongClick(
                                        song.mediaId
                                    )
                                }
                                .padding(
                                    horizontal = 14.dp,
                                    vertical = 12.dp
                                ),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                text =
                                    if (isCurrent) {
                                        "▶"
                                    } else {
                                        "♪"
                                    },
                                fontSize = 18.sp,
                                color =
                                    if (isCurrent) {
                                        accentColor
                                    } else {
                                        ListenSecondaryText
                                    }
                            )

                            Spacer(
                                modifier =
                                    Modifier.width(12.dp)
                            )

                            Column(
                                modifier =
                                    Modifier.weight(1f)
                            ) {
                                Text(
                                    text =
                                        song.title,
                                    fontSize = 17.sp,
                                    fontWeight =
                                        if (isCurrent) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        },
                                    color =
                                        if (isCurrent) {
                                            accentColor
                                        } else {
                                            Color.White
                                        },
                                    maxLines = 1,
                                    overflow =
                                        TextOverflow.Ellipsis
                                )

                                if (song.album.isNotBlank()) {
                                    Spacer(
                                        modifier =
                                            Modifier.height(2.dp)
                                    )

                                    Text(
                                        text =
                                            song.album,
                                        fontSize = 13.sp,
                                        color =
                                            ListenSecondaryText,
                                        maxLines = 1,
                                        overflow =
                                            TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (song.durationMs > 0L) {
                                Spacer(
                                    modifier =
                                        Modifier.width(12.dp)
                                )

                                Text(
                                    text =
                                        formatPlaybackTime(
                                            song.durationMs
                                        ),
                                    fontSize = 13.sp,
                                    color =
                                        ListenSecondaryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListenBlurredBackground(
    artwork: Bitmap?,
    songKey: String,
    backgroundColor: Color
) {
    val animationState =
        LocalSkyShellAnimation.current

    val displayState =
        remember(
            songKey,
            artwork
        ) {
            ListenArtworkDisplay(
                songKey =
                    songKey,
                artwork =
                    artwork
            )
        }

    AnimatedContent(
        targetState =
            displayState,
        modifier =
            Modifier.fillMaxSize(),
        transitionSpec = {
            songChangeTransition(
                choice =
                    animationState
                        .effectiveSongAnimation,
                durationMillis =
                    animationState
                        .durationMillis
            )
        },
        label =
            "ListenBackgroundArtwork"
    ) { displayedState ->
        Box(
            modifier =
                Modifier.fillMaxSize()
        ) {
            val displayedArtwork =
                displayedState.artwork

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
                        null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.18f
                            scaleY = 1.18f
                            alpha = 0.42f
                        }
                        .blur(
                            radius = 54.dp
                        ),
                    contentScale =
                        ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        backgroundColor.copy(
                            alpha = 0.78f
                        )
                    )
            )
        }
    }
}

@Composable
private fun ListenPortraitLayout(
    uiState: PlaybackUiState,
    songKey: String,
    displayedPositionMs: Long,
    controlsEnabled: Boolean,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    onArtistClick: (String) -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val selectedSizeName =
        LocalSkyShellAlbumArt
            .current
            .selectedSizeName

    val artworkSize by
    animateDpAsState(
        targetValue =
            when (selectedSizeName) {
                "SMALL" ->
                    200.dp

                "LARGE" ->
                    280.dp

                else ->
                    240.dp
            },
        animationSpec =
            tween(
                durationMillis = 350
            ),
        label =
            "PortraitArtworkSize"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 28.dp
            ),
        horizontalAlignment =
            Alignment.CenterHorizontally,
        verticalArrangement =
            Arrangement.Center
    ) {
        Text(
            text = "SkyShell",
            fontSize = 38.sp,
            fontWeight =
                FontWeight.Bold,
            color = accentColor,
            textAlign =
                TextAlign.Center
        )

        Spacer(
            modifier =
                Modifier.height(22.dp)
        )

        AlbumArtwork(
            artwork =
                uiState.albumArt,
            size =
                artworkSize,
            songKey =
                songKey
        )

        Spacer(
            modifier =
                Modifier.height(18.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .skyShellGlass()
                .padding(
                    horizontal = 18.dp,
                    vertical = 16.dp
                ),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            TrackInformation(
                title =
                    uiState.title,
                artist =
                    uiState.artist,
                titleSize =
                    28.sp,
                artistSize =
                    17.sp,
                songKey =
                    songKey,
                onArtistClick =
                    if (controlsEnabled) {
                        onArtistClick
                    } else {
                        null
                    }
            )

            Spacer(
                modifier =
                    Modifier.height(18.dp)
            )

            SeekControls(
                displayedPositionMs =
                    displayedPositionMs,
                durationMs =
                    uiState.durationMs,
                enabled =
                    controlsEnabled &&
                            uiState.durationMs > 0L,
                onSeekChange =
                    onSeekChange,
                onSeekFinished =
                    onSeekFinished
            )

            Spacer(
                modifier =
                    Modifier.height(10.dp)
            )

            PlaybackControls(
                isPlaying =
                    uiState.isPlaying,
                isShuffleEnabled =
                    uiState.isShuffleEnabled,
                repeatMode =
                    uiState.repeatMode,
                enabled =
                    controlsEnabled,
                onShuffle =
                    onShuffle,
                onPrevious =
                    onPrevious,
                onPlayPause =
                    onPlayPause,
                onNext =
                    onNext,
                onRepeat =
                    onRepeat
            )

            PlaybackStatusMessage(
                uiState =
                    uiState
            )
        }
    }
}

@Composable
private fun ListenLandscapeLayout(
    uiState: PlaybackUiState,
    songKey: String,
    displayedPositionMs: Long,
    controlsEnabled: Boolean,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    onArtistClick: (String) -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val selectedSizeName =
        LocalSkyShellAlbumArt
            .current
            .selectedSizeName

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 20.dp,
                vertical = 12.dp
            )
    ) {
        val compactLandscape =
            maxWidth < 760.dp ||
                    maxHeight < 420.dp

        val paneGap =
            if (compactLandscape) {
                12.dp
            } else {
                24.dp
            }

        val leftWeight =
            if (compactLandscape) {
                0.86f
            } else {
                1f
            }

        val rightWeight =
            if (compactLandscape) {
                1.14f
            } else {
                1f
            }

        val usableWidth =
            (maxWidth - paneGap)
                .coerceAtLeast(0.dp)

        val estimatedLeftWidth =
            usableWidth *
                    (
                            leftWeight /
                                    (leftWeight + rightWeight)
                            )

        val requestedArtworkSize =
            when (selectedSizeName) {
                "SMALL" ->
                    if (compactLandscape) {
                        150.dp
                    } else {
                        190.dp
                    }

                "LARGE" ->
                    if (compactLandscape) {
                        205.dp
                    } else {
                        250.dp
                    }

                else ->
                    if (compactLandscape) {
                        180.dp
                    } else {
                        225.dp
                    }
            }

        val maximumArtworkSize =
            minOf(
                (estimatedLeftWidth - 12.dp)
                    .coerceAtLeast(130.dp),
                (
                        maxHeight -
                                if (compactLandscape) {
                                    62.dp
                                } else {
                                    72.dp
                                }
                        ).coerceAtLeast(130.dp)
            )

        val artworkSize by
        animateDpAsState(
            targetValue =
                minOf(
                    requestedArtworkSize,
                    maximumArtworkSize
                ),
            animationSpec =
                tween(
                    durationMillis = 350
                ),
            label =
                "LandscapeArtworkSize"
        )

        Row(
            modifier =
                Modifier.fillMaxSize(),
            horizontalArrangement =
                Arrangement.spacedBy(
                    paneGap
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Column(
                modifier =
                    Modifier.weight(
                        leftWeight
                    ),
                horizontalAlignment =
                    Alignment.CenterHorizontally,
                verticalArrangement =
                    Arrangement.Center
            ) {
                Text(
                    text = "SkyShell",
                    fontSize =
                        if (compactLandscape) {
                            26.sp
                        } else {
                            32.sp
                        },
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor,
                    textAlign =
                        TextAlign.Center
                )

                Spacer(
                    modifier =
                        Modifier.height(
                            if (compactLandscape) {
                                8.dp
                            } else {
                                12.dp
                            }
                        )
                )

                AlbumArtwork(
                    artwork =
                        uiState.albumArt,
                    size =
                        artworkSize,
                    songKey =
                        songKey
                )
            }

            Column(
                modifier = Modifier
                    .weight(
                        rightWeight
                    )
                    .fillMaxSize()
                    .skyShellGlass()
                    .padding(
                        horizontal =
                            if (compactLandscape) {
                                14.dp
                            } else {
                                18.dp
                            },
                        vertical =
                            if (compactLandscape) {
                                10.dp
                            } else {
                                16.dp
                            }
                    ),
                horizontalAlignment =
                    Alignment.CenterHorizontally,
                verticalArrangement =
                    Arrangement.Center
            ) {
                TrackInformation(
                    title =
                        uiState.title,
                    artist =
                        uiState.artist,
                    titleSize =
                        if (compactLandscape) {
                            26.sp
                        } else {
                            32.sp
                        },
                    artistSize =
                        if (compactLandscape) {
                            16.sp
                        } else {
                            19.sp
                        },
                    songKey =
                        songKey,
                    onArtistClick =
                        if (controlsEnabled) {
                            onArtistClick
                        } else {
                            null
                        }
                )

                Spacer(
                    modifier =
                        Modifier.height(
                            if (compactLandscape) {
                                14.dp
                            } else {
                                22.dp
                            }
                        )
                )

                SeekControls(
                    displayedPositionMs =
                        displayedPositionMs,
                    durationMs =
                        uiState.durationMs,
                    enabled =
                        controlsEnabled &&
                                uiState.durationMs > 0L,
                    onSeekChange =
                        onSeekChange,
                    onSeekFinished =
                        onSeekFinished
                )

                Spacer(
                    modifier =
                        Modifier.height(
                            if (compactLandscape) {
                                8.dp
                            } else {
                                14.dp
                            }
                        )
                )

                PlaybackControls(
                    isPlaying =
                        uiState.isPlaying,
                    isShuffleEnabled =
                        uiState.isShuffleEnabled,
                    repeatMode =
                        uiState.repeatMode,
                    enabled =
                        controlsEnabled,
                    onShuffle =
                        onShuffle,
                    onPrevious =
                        onPrevious,
                    onPlayPause =
                        onPlayPause,
                    onNext =
                        onNext,
                    onRepeat =
                        onRepeat,
                    landscape =
                        true,
                    compactLayout =
                        compactLandscape
                )

                PlaybackStatusMessage(
                    uiState =
                        uiState,
                    compact =
                        compactLandscape
                )
            }
        }
    }
}

@Composable
private fun AlbumArtwork(
    artwork: Bitmap?,
    size: Dp,
    songKey: String
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val albumArtState =
        LocalSkyShellAlbumArt.current

    val animationState =
        LocalSkyShellAnimation.current

    val artworkShape =
        albumArtState.artworkShape

    val borderEnabled =
        albumArtState.isBorderEnabled

    val borderWidth =
        if (borderEnabled) {
            3.dp
        } else {
            0.dp
        }

    val displayState =
        remember(
            songKey,
            artwork
        ) {
            ListenArtworkDisplay(
                songKey =
                    songKey,
                artwork =
                    artwork
            )
        }

    Box(
        modifier =
            Modifier.size(size),
        contentAlignment =
            Alignment.Center
    ) {
        AnimatedContent(
            targetState =
                displayState,
            transitionSpec = {
                songChangeTransition(
                    choice =
                        animationState
                            .effectiveSongAnimation,
                    durationMillis =
                        animationState
                            .durationMillis
                )
            },
            label =
                "ListenAlbumArt"
        ) { displayedState ->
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
                val displayedArtwork =
                    displayedState.artwork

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
                            "Album artwork",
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
                                ArtworkFallbackBackground
                            ),
                        contentAlignment =
                            Alignment.Center
                    ) {
                        Text(
                            text = "♪",
                            fontSize =
                                when {
                                    size <= 200.dp ->
                                        58.sp

                                    size >= 270.dp ->
                                        82.sp

                                    else ->
                                        72.sp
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

@Composable
private fun TrackInformation(
    title: String,
    artist: String,
    titleSize: TextUnit,
    artistSize: TextUnit,
    songKey: String,
    onArtistClick: ((String) -> Unit)?
) {
    val animationState =
        LocalSkyShellAnimation.current

    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val displayState =
        remember(
            songKey,
            title,
            artist
        ) {
            ListenTrackDisplay(
                songKey =
                    songKey,
                title =
                    title,
                artist =
                    artist
            )
        }

    AnimatedContent(
        targetState =
            displayState,
        transitionSpec = {
            songChangeTransition(
                choice =
                    animationState
                        .effectiveSongAnimation,
                durationMillis =
                    animationState
                        .durationMillis
            )
        },
        label =
            "ListenTrackInformation"
    ) { displayedTrack ->
        Column(
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            Text(
                text =
                    displayedTrack.title,
                fontSize =
                    titleSize,
                fontWeight =
                    FontWeight.Bold,
                color =
                    Color.White,
                textAlign =
                    TextAlign.Center,
                lineHeight =
                    titleSize * 1.2f,
                maxLines = 2,
                overflow =
                    TextOverflow.Ellipsis
            )

            Spacer(
                modifier =
                    Modifier.height(4.dp)
            )

            val artistClickable =
                onArtistClick != null &&
                        displayedTrack.artist
                            .isNotBlank()

            Text(
                text =
                    displayedTrack.artist,
                fontSize =
                    artistSize,
                color =
                    if (artistClickable) {
                        accentColor
                    } else {
                        ListenSecondaryText
                    },
                textAlign =
                    TextAlign.Center,
                maxLines = 1,
                overflow =
                    TextOverflow.Ellipsis,
                modifier = Modifier
                    .clickable(
                        enabled =
                            artistClickable
                    ) {
                        onArtistClick
                            ?.invoke(
                                displayedTrack.artist
                            )
                    }
                    .padding(
                        horizontal = 10.dp,
                        vertical = 4.dp
                    )
            )
        }
    }
}

@Composable
private fun SeekControls(
    displayedPositionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit
) {
    val safeDuration =
        durationMs.coerceAtLeast(0L)

    val safePosition =
        displayedPositionMs.coerceIn(
            0L,
            safeDuration
        )

    val progressFraction =
        if (safeDuration > 0L) {
            (
                    safePosition.toFloat() /
                            safeDuration.toFloat()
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
            progressFraction,
        animationSpec =
            tween(
                durationMillis = 120
            ),
        label =
            "ListenSeekProgress"
    )

    CustomSeekBar(
        progress =
            animatedProgress,
        enabled =
            enabled,
        onProgressChange =
            onSeekChange,
        onProgressChangeFinished =
            onSeekFinished
    )

    Spacer(
        modifier =
            Modifier.height(8.dp)
    )

    Row(
        modifier =
            Modifier.fillMaxWidth(),
        horizontalArrangement =
            Arrangement.SpaceBetween
    ) {
        Text(
            text =
                formatPlaybackTime(
                    safePosition
                ),
            fontSize = 13.sp,
            color =
                ListenSecondaryText
        )

        Text(
            text =
                formatPlaybackTime(
                    safeDuration
                ),
            fontSize = 13.sp,
            color =
                ListenSecondaryText
        )
    }
}

@Composable
private fun CustomSeekBar(
    progress: Float,
    enabled: Boolean,
    onProgressChange: (Float) -> Unit,
    onProgressChangeFinished: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val latestOnProgressChange by
    rememberUpdatedState(
        onProgressChange
    )

    val latestOnProgressChangeFinished by
    rememberUpdatedState(
        onProgressChangeFinished
    )

    var isInteracting by remember {
        mutableStateOf(false)
    }

    val activeColor =
        if (enabled) {
            accentColor
        } else {
            ListenSecondaryText
        }

    val safeProgress =
        progress.coerceIn(
            0f,
            1f
        )

    val trackHeight by
    animateDpAsState(
        targetValue =
            if (isInteracting) {
                7.dp
            } else {
                5.dp
            },
        animationSpec =
            tween(
                durationMillis = 150
            ),
        label =
            "SeekTrackHeight"
    )

    val thumbSize by
    animateDpAsState(
        targetValue =
            if (isInteracting) {
                22.dp
            } else {
                16.dp
            },
        animationSpec =
            tween(
                durationMillis = 150
            ),
        label =
            "SeekThumbSize"
    )

    val glowSize by
    animateDpAsState(
        targetValue =
            if (
                isInteracting &&
                enabled
            ) {
                36.dp
            } else {
                0.dp
            },
        animationSpec =
            tween(
                durationMillis = 180
            ),
        label =
            "SeekGlowSize"
    )

    val glowAlpha by
    animateFloatAsState(
        targetValue =
            if (
                isInteracting &&
                enabled
            ) {
                0.24f
            } else {
                0f
            },
        animationSpec =
            tween(
                durationMillis = 180
            ),
        label =
            "SeekGlowAlpha"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(
                        onPress = {
                                tapPosition ->

                            isInteracting = true

                            val fraction =
                                (
                                        tapPosition.x /
                                                size.width.toFloat()
                                        ).coerceIn(
                                        0f,
                                        1f
                                    )

                            latestOnProgressChange(
                                fraction
                            )

                            tryAwaitRelease()

                            latestOnProgressChangeFinished()

                            isInteracting = false
                        }
                    )
                }
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                                position ->

                            isInteracting = true

                            val fraction =
                                (
                                        position.x /
                                                size.width.toFloat()
                                        ).coerceIn(
                                        0f,
                                        1f
                                    )

                            latestOnProgressChange(
                                fraction
                            )
                        },
                        onHorizontalDrag = {
                                change,
                                _ ->

                            val fraction =
                                (
                                        change.position.x /
                                                size.width.toFloat()
                                        ).coerceIn(
                                        0f,
                                        1f
                                    )

                            latestOnProgressChange(
                                fraction
                            )

                            change.consume()
                        },
                        onDragEnd = {
                            latestOnProgressChangeFinished()

                            isInteracting = false
                        },
                        onDragCancel = {
                            latestOnProgressChangeFinished()

                            isInteracting = false
                        }
                    )
                }
            },
        contentAlignment =
            Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    trackHeight
                )
                .clip(
                    CircleShape
                )
                .background(
                    ProgressTrack
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth(
                    safeProgress
                )
                .height(
                    trackHeight
                )
                .clip(
                    CircleShape
                )
                .background(
                    activeColor
                )
        )

        val thumbOffset =
            (
                    maxWidth -
                            thumbSize
                    ) * safeProgress

        Box(
            modifier = Modifier
                .offset(
                    x =
                        thumbOffset
                )
                .size(
                    thumbSize
                ),
            contentAlignment =
                Alignment.Center
        ) {
            if (glowSize > 0.dp) {
                Box(
                    modifier = Modifier
                        .size(
                            glowSize
                        )
                        .clip(
                            CircleShape
                        )
                        .background(
                            activeColor.copy(
                                alpha =
                                    glowAlpha
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .size(
                        thumbSize
                    )
                    .clip(
                        CircleShape
                    )
                    .background(
                        activeColor
                    )
            )
        }
    }
}
@Composable
private fun PlaybackControls(
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    enabled: Boolean,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    landscape: Boolean = false,
    compactLayout: Boolean = false
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    BoxWithConstraints(
        modifier =
            Modifier.fillMaxWidth()
    ) {
        val useCompactLayout =
            compactLayout ||
                    maxWidth < 310.dp

        val edgeButtonSize =
            when {
                useCompactLayout ->
                    36.dp

                landscape ->
                    44.dp

                else ->
                    40.dp
            }

        val transportButtonSize =
            when {
                useCompactLayout ->
                    44.dp

                landscape ->
                    54.dp

                else ->
                    52.dp
            }

        val playContainerSize =
            if (useCompactLayout) {
                76.dp
            } else {
                92.dp
            }

        val playButtonSize =
            if (useCompactLayout) {
                58.dp
            } else {
                68.dp
            }

        val transportIconSize =
            when {
                useCompactLayout ->
                    27.sp

                landscape ->
                    32.sp

                else ->
                    30.sp
            }

        val edgeIconSize =
            when {
                useCompactLayout ->
                    23.sp

                landscape ->
                    27.sp

                else ->
                    25.sp
            }

        val playIconSize =
            if (useCompactLayout) {
                28.sp
            } else {
                32.sp
            }

        val controlColor =
            if (enabled) {
                Color.White
            } else {
                ListenSecondaryText
            }

        val shuffleColor =
            when {
                !enabled ->
                    ListenSecondaryText

                isShuffleEnabled ->
                    accentColor

                else ->
                    Color.White
            }

        val repeatEnabled =
            repeatMode !=
                    Player.REPEAT_MODE_OFF

        val repeatOne =
            repeatMode ==
                    Player.REPEAT_MODE_ONE

        val repeatColor =
            when {
                !enabled ->
                    ListenSecondaryText

                repeatEnabled ->
                    accentColor

                else ->
                    Color.White
            }

        val shuffleScale by
        animateFloatAsState(
            targetValue =
                if (isShuffleEnabled) {
                    1.1f
                } else {
                    1f
                },
            animationSpec =
                tween(
                    durationMillis = 180
                ),
            label =
                "ShuffleButtonScale"
        )

        val repeatScale by
        animateFloatAsState(
            targetValue =
                if (repeatEnabled) {
                    1.1f
                } else {
                    1f
                },
            animationSpec =
                tween(
                    durationMillis = 180
                ),
            label =
                "RepeatButtonScale"
        )

        val haloSize by
        animateDpAsState(
            targetValue =
                when {
                    !enabled ->
                        playContainerSize -
                                18.dp

                    isPlaying ->
                        playContainerSize

                    else ->
                        playContainerSize -
                                12.dp
                },
            animationSpec =
                tween(
                    durationMillis = 320
                ),
            label =
                "PlayButtonHalo"
        )

        val haloAlpha =
            when {
                !enabled ->
                    0f

                isPlaying ->
                    0.28f

                else ->
                    0.15f
            }

        Row(
            modifier =
                Modifier.fillMaxWidth(),
            horizontalArrangement =
                Arrangement.SpaceEvenly,
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            IconButton(
                onClick =
                    onShuffle,
                enabled =
                    enabled,
                modifier = Modifier
                    .size(
                        edgeButtonSize
                    )
                    .graphicsLayer {
                        scaleX =
                            shuffleScale

                        scaleY =
                            shuffleScale
                    }
            ) {
                Text(
                    text = "⇄",
                    fontSize =
                        edgeIconSize,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        shuffleColor
                )
            }

            IconButton(
                onClick =
                    onPrevious,
                enabled =
                    enabled,
                modifier =
                    Modifier.size(
                        transportButtonSize
                    )
            ) {
                Text(
                    text = "⏮",
                    fontSize =
                        transportIconSize,
                    color =
                        controlColor
                )
            }

            Box(
                modifier =
                    Modifier.size(
                        playContainerSize
                    ),
                contentAlignment =
                    Alignment.Center
            ) {
                if (enabled) {
                    Box(
                        modifier = Modifier
                            .size(
                                haloSize
                            )
                            .clip(
                                CircleShape
                            )
                            .background(
                                accentColor.copy(
                                    alpha =
                                        haloAlpha
                                )
                            )
                    )
                }

                IconButton(
                    onClick =
                        onPlayPause,
                    enabled =
                        enabled,
                    modifier = Modifier
                        .size(
                            playButtonSize
                        )
                        .clip(
                            CircleShape
                        )
                        .background(
                            if (enabled) {
                                accentColor
                            } else {
                                DisabledControlBackground
                            }
                        )
                ) {
                    AnimatedContent(
                        targetState =
                            isPlaying,
                        transitionSpec = {
                            fadeIn(
                                animationSpec =
                                    tween(
                                        durationMillis = 170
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
                            "ListenPlayPauseIcon"
                    ) { playing ->
                        Text(
                            text =
                                if (playing) {
                                    "Ⅱ"
                                } else {
                                    "▶"
                                },
                            fontSize =
                                playIconSize,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                if (enabled) {
                                    Color.Black
                                } else {
                                    ListenSecondaryText
                                }
                        )
                    }
                }
            }

            IconButton(
                onClick =
                    onNext,
                enabled =
                    enabled,
                modifier =
                    Modifier.size(
                        transportButtonSize
                    )
            ) {
                Text(
                    text = "⏭",
                    fontSize =
                        transportIconSize,
                    color =
                        controlColor
                )
            }

            IconButton(
                onClick =
                    onRepeat,
                enabled =
                    enabled,
                modifier = Modifier
                    .size(
                        edgeButtonSize
                    )
                    .graphicsLayer {
                        scaleX =
                            repeatScale

                        scaleY =
                            repeatScale
                    }
            ) {
                Box(
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text = "↻",
                        fontSize =
                            edgeIconSize,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            repeatColor
                    )

                    if (repeatOne) {
                        Text(
                            text = "1",
                            modifier =
                                Modifier.offset(
                                    x = 8.dp,
                                    y = (-7).dp
                                ),
                            fontSize =
                                if (useCompactLayout) {
                                    9.sp
                                } else {
                                    10.sp
                                },
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                repeatColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackStatusMessage(
    uiState: PlaybackUiState,
    compact: Boolean = false
) {
    val message =
        when {
            uiState.errorMessage != null ->
                uiState.errorMessage

            uiState.isLoadingLibrary ->
                "Loading music library…"

            !uiState.isConnected ->
                "Connecting to playback service…"

            uiState.librarySize == 0 ->
                "No songs found on this device."

            else ->
                null
        }

    if (message != null) {
        Spacer(
            modifier =
                Modifier.height(
                    if (compact) {
                        8.dp
                    } else {
                        16.dp
                    }
                )
        )

        Text(
            text =
                message,
            fontSize =
                if (compact) {
                    12.sp
                } else {
                    14.sp
                },
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    Color(0xFFFF9E9E)
                } else {
                    ListenSecondaryText
                },
            textAlign =
                TextAlign.Center
        )
    }
}

private fun formatPlaybackTime(
    timeMs: Long
): String {
    val safeTime =
        timeMs.coerceAtLeast(0L)

    val totalSeconds =
        safeTime / 1_000L

    val minutes =
        totalSeconds / 60L

    val seconds =
        totalSeconds % 60L

    return if (seconds < 10L) {
        "$minutes:0$seconds"
    } else {
        "$minutes:$seconds"
    }
}