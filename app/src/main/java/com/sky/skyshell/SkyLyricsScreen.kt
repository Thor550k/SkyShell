package com.sky.skyshell

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.animateScrollBy
import com.sky.skyshell.ui.theme.skyBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sky.skyshell.playback.PlaybackUiState
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.skyShellGlass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val LyricsSecondaryText =
    Color(0xFFB8B8B8)

private val LyricsBackground =
    Color.Black

private val LyricsCardBackground =
    Color(0xFF171717)

private val LyricsErrorText =
    Color(0xFFFF9E9E)

@Composable
fun SkyLyricsScreen(
    modifier: Modifier = Modifier,
    playbackViewModel: PlaybackViewModel = viewModel()
) {
    val context =
        LocalContext.current

    val accentState =
        LocalSkyShellAccent.current

    val lyricsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            LyricsBackground
        }

    val uiState by
    playbackViewModel.uiState
        .collectAsStateWithLifecycle()

    val configuration =
        LocalConfiguration.current

    val isLandscape =
        configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                "skyshell_preferences",
                Context.MODE_PRIVATE
            )
        }

    var visible by remember {
        mutableStateOf(false)
    }

    var lyricLines by remember {
        mutableStateOf(
            emptyList<LyricLine>()
        )
    }

    var lyricMessage by remember {
        mutableStateOf(
            "Choose a lyrics folder to begin."
        )
    }

    var lyricsFolderUri by remember {
        mutableStateOf(
            preferences
                .getString(
                    "lyrics_folder_uri",
                    null
                )
                ?.let(Uri::parse)
        )
    }

    val folderPicker =
        rememberLauncherForActivityResult(
            contract =
                ActivityResultContracts
                    .OpenDocumentTree()
        ) { selectedUri: Uri? ->
            if (selectedUri != null) {
                persistFolderPermission(
                    context = context,
                    selectedUri = selectedUri
                )

                preferences
                    .edit()
                    .putString(
                        "lyrics_folder_uri",
                        selectedUri.toString()
                    )
                    .apply()

                lyricsFolderUri =
                    selectedUri

                lyricLines =
                    emptyList()

                lyricMessage =
                    "Lyrics folder selected."
            }
        }

    LaunchedEffect(Unit) {
        visible = true
    }

    LaunchedEffect(
        lyricsFolderUri,
        uiState.currentIndex,
        uiState.title,
        uiState.artist
    ) {
        val folderUri =
            lyricsFolderUri

        val currentQueueSong =
            uiState.queue
                .getOrNull(
                    uiState.currentIndex
                )

        when {
            folderUri == null -> {
                lyricLines =
                    emptyList()

                lyricMessage =
                    "Choose the folder containing your .lrc files."
            }

            currentQueueSong == null -> {
                lyricLines =
                    emptyList()

                lyricMessage =
                    when {
                        uiState.isLoadingLibrary ->
                            "Loading music library…"

                        !uiState.isConnected ->
                            "Connecting to playback service…"

                        uiState.errorMessage != null ->
                            uiState.errorMessage
                                ?: "Playback unavailable."

                        else ->
                            "Choose a song to view its lyrics."
                    }
            }

            else -> {
                lyricLines =
                    emptyList()

                lyricMessage =
                    "Searching for lyrics…"

                val songTitle =
                    uiState.title

                val artistName =
                    uiState.artist

                try {
                    val lyricsResult =
                        withContext(
                            Dispatchers.IO
                        ) {
                            loadLyricsForSong(
                                context = context,
                                folderUri = folderUri,
                                songTitle =
                                    songTitle,
                                artistName =
                                    artistName
                            )
                        }

                    lyricLines =
                        lyricsResult.lines

                    lyricMessage =
                        lyricsResult.message
                } catch (
                    cancellation:
                    CancellationException
                ) {
                    throw cancellation
                } catch (_: Exception) {
                    lyricLines =
                        emptyList()

                    lyricMessage =
                        "SkyShell could not read the lyrics file."
                }
            }
        }
    }

    val lyricLinesAreTimeSorted =
        remember(
            lyricLines
        ) {
            areLyricLinesTimeSorted(
                lyricLines
            )
        }

    val currentLyricIndex =
        remember(
            lyricLines,
            lyricLinesAreTimeSorted,
            uiState.positionMs
        ) {
            findCurrentLyricIndex(
                lyricLines = lyricLines,
                positionMs =
                    uiState.positionMs,
                linesAreTimeSorted =
                    lyricLinesAreTimeSorted
            )
        }

    val displayedLyricIndex =
        currentLyricIndex

    val openFolderPicker: () -> Unit = {
        folderPicker.launch(
            lyricsFolderUri
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .skyBackdrop(lyricsBackground)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(
                animationSpec = tween(
                    durationMillis = 700
                )
            )
        ) {
            if (isLandscape) {
                SkyLyricsLandscapeLayout(
                    uiState = uiState,
                    lyricLines =
                        lyricLines,
                    lyricMessage =
                        lyricMessage,
                    currentLyricIndex =
                        displayedLyricIndex,
                    lyricsFolderSelected =
                        lyricsFolderUri != null,
                    onLyricSeek = { positionMs ->
                        playbackViewModel.seekTo(
                            positionMs
                        )
                    },
                    onChooseLyricsFolder =
                        openFolderPicker
                )
            } else {
                SkyLyricsPortraitLayout(
                    uiState = uiState,
                    lyricLines =
                        lyricLines,
                    lyricMessage =
                        lyricMessage,
                    currentLyricIndex =
                        displayedLyricIndex,
                    lyricsFolderSelected =
                        lyricsFolderUri != null,
                    onLyricSeek = { positionMs ->
                        playbackViewModel.seekTo(
                            positionMs
                        )
                    },
                    onChooseLyricsFolder =
                        openFolderPicker
                )
            }
        }
    }
}

@Composable
private fun SkyLyricsPortraitLayout(
    uiState: PlaybackUiState,
    lyricLines: List<LyricLine>,
    lyricMessage: String,
    currentLyricIndex: Int,
    lyricsFolderSelected: Boolean,
    onLyricSeek: (Long) -> Unit,
    onChooseLyricsFolder: () -> Unit
) {
    val selectedSizeName =
        LocalSkyShellAlbumArt
            .current
            .selectedSizeName

    val artworkSize =
        when (selectedSizeName) {
            "SMALL" ->
                92.dp

            "LARGE" ->
                140.dp

            else ->
                116.dp
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                top = 22.dp,
                end = 24.dp,
                bottom = 82.dp
            )
            .offset(
                y = (-6).dp
            ),
        horizontalAlignment =
            Alignment.CenterHorizontally
    ) {
        BrandHeader(
            logoSize = 58.dp,
            titleSize = 30.sp
        )

        Spacer(
            modifier =
                Modifier.height(8.dp)
        )

        AlbumArtCard(
            albumArt =
                uiState.albumArt,
            size = artworkSize
        )

        Spacer(
            modifier =
                Modifier.height(10.dp)
        )

        TrackInfo(
            songTitle =
                uiState.title,
            artistName =
                uiState.artist,
            titleSize = 22.sp,
            artistSize = 15.sp
        )

        Spacer(
            modifier =
                Modifier.height(10.dp)
        )

        LyricViewport(
            lyricLines =
                lyricLines,
            lyricMessage =
                lyricMessage,
            currentLyricIndex =
                currentLyricIndex,
            onLyricSeek =
                onLyricSeek,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Spacer(
            modifier =
                Modifier.height(6.dp)
        )

        LyricsFolderButton(
            lyricsFolderSelected =
                lyricsFolderSelected,
            onChooseLyricsFolder =
                onChooseLyricsFolder
        )
    }
}

@Composable
private fun SkyLyricsLandscapeLayout(
    uiState: PlaybackUiState,
    lyricLines: List<LyricLine>,
    lyricMessage: String,
    currentLyricIndex: Int,
    lyricsFolderSelected: Boolean,
    onLyricSeek: (Long) -> Unit,
    onChooseLyricsFolder: () -> Unit
) {
    val selectedSizeName =
        LocalSkyShellAlbumArt
            .current
            .selectedSizeName

    val artworkSize =
        when (selectedSizeName) {
            "SMALL" ->
                108.dp

            "LARGE" ->
                164.dp

            else ->
                136.dp
        }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 22.dp,
                top = 14.dp,
                end = 22.dp,
                bottom = 0.dp
            ),
        verticalAlignment =
            Alignment.CenterVertically
    ) {
        Column(
            modifier =
                Modifier.width(220.dp),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            BrandHeader(
                logoSize = 48.dp,
                titleSize = 26.sp
            )

            Spacer(
                modifier =
                    Modifier.height(6.dp)
            )

            AlbumArtCard(
                albumArt =
                    uiState.albumArt,
                size = artworkSize
            )

            Spacer(
                modifier =
                    Modifier.height(8.dp)
            )

            TrackInfo(
                songTitle =
                    uiState.title,
                artistName =
                    uiState.artist,
                titleSize = 19.sp,
                artistSize = 13.sp
            )

            Spacer(
                modifier =
                    Modifier.height(8.dp)
            )

            LyricsFolderButton(
                lyricsFolderSelected =
                    lyricsFolderSelected,
                onChooseLyricsFolder =
                    onChooseLyricsFolder,
                compact = true
            )
        }

        Spacer(
            modifier =
                Modifier.width(24.dp)
        )

        LyricViewport(
            lyricLines =
                lyricLines,
            lyricMessage =
                lyricMessage,
            currentLyricIndex =
                currentLyricIndex,
            onLyricSeek =
                onLyricSeek,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            landscape = true
        )
    }
}

@Composable
private fun BrandHeader(
    logoSize: Dp,
    titleSize: TextUnit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .headingColor

    Image(
        bitmap = ImageBitmap.imageResource(
            id = R.drawable.skyshell_logo_master
        ),
        contentDescription =
            "SkyShell logo",
        modifier =
            Modifier.size(logoSize),
        contentScale =
            ContentScale.Fit,
        filterQuality =
            FilterQuality.None
    )

    Text(
        text = "SkyShell Lyrics",
        fontSize = titleSize,
        fontWeight =
            FontWeight.Bold,
        color = accentColor,
        textAlign =
            TextAlign.Center
    )
}

@Composable
private fun AlbumArtCard(
    albumArt: Bitmap?,
    size: Dp
) {
    val accent = LocalSkyShellAccent.current

    val albumArtState =
        LocalSkyShellAlbumArt.current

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

    AnimatedContent(
        targetState =
            albumArt,
        transitionSpec = {
            fadeIn(
                animationSpec =
                    tween(
                        durationMillis = 350
                    )
            ).togetherWith(
                fadeOut(
                    animationSpec =
                        tween(
                            durationMillis = 220
                        )
                )
            )
        },
        label =
            "LyricsAlbumArtTransition"
    ) { artwork ->
        Box(
            modifier = Modifier
                .size(size)
                .clip(
                    artworkShape
                )
                .background(
                    if (borderEnabled) {
                            accent.graphicColor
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
            val imageBitmap =
                remember(
                    artwork
                ) {
                    artwork
                        ?.asImageBitmap()
                }

            if (imageBitmap != null) {
                Image(
                    bitmap =
                        imageBitmap,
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
                            LyricsCardBackground
                        ),
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text = "♪",
                        fontSize =
                            when {
                                size <= 100.dp ->
                                    32.sp

                                size >= 150.dp ->
                                    50.sp

                                else ->
                                    42.sp
                            },
                        color =
                                    accent.controlColor
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackInfo(
    songTitle: String,
    artistName: String,
    titleSize: TextUnit,
    artistSize: TextUnit
) {
    Text(
        text = songTitle,
        fontSize = titleSize,
        fontWeight =
            FontWeight.Bold,
        color = Color.White,
        textAlign =
            TextAlign.Center,
        lineHeight =
            titleSize * 1.2f
    )

    if (artistName.isNotBlank()) {
        Spacer(
            modifier =
                Modifier.height(2.dp)
        )

        Text(
            text = artistName,
            fontSize = artistSize,
            color =
                LyricsSecondaryText,
            textAlign =
                TextAlign.Center
        )
    }
}

@Composable
private fun LyricViewport(
    lyricLines: List<LyricLine>,
    lyricMessage: String,
    currentLyricIndex: Int,
    onLyricSeek: (Long) -> Unit,
    modifier: Modifier,
    landscape: Boolean = false
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val listState =
        rememberLazyListState()

    var followCurrentLyric by
    remember(lyricLines) {
        mutableStateOf(true)
    }

    var isAutoScrolling by remember {
        mutableStateOf(false)
    }

    /*
     * A finger-driven scroll temporarily disables automatic lyric following.
     * When the user stops scrolling, SkyShell gives them a few seconds to
     * browse before returning to the live lyric automatically.
     *
     * Programmatic lyric-follow animations are explicitly ignored here so
     * SkyShell never mistakes its own scroll for user input.
     */
    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                isAutoScrolling,
                followCurrentLyric
            )
        }.collectLatest {
                state ->

            val scrolling =
                state.first

            val autoScrolling =
                state.second

            val following =
                state.third

            when {
                scrolling &&
                        !autoScrolling -> {
                    followCurrentLyric =
                        false
                }

                !scrolling &&
                        !autoScrolling &&
                        !following -> {
                    delay(3_500L)

                    if (
                        !listState.isScrollInProgress &&
                        !isAutoScrolling
                    ) {
                        followCurrentLyric =
                            true
                    }
                }
            }
        }
    }

    /*
     * Keep the active lyric near the center of the viewport while live-follow
     * is enabled. The first scroll guarantees the item is composed/visible;
     * the second small scroll centers the real rendered row instead of relying
     * on a guessed lyric height.
     */
    LaunchedEffect(
        currentLyricIndex,
        followCurrentLyric,
        lyricLines
    ) {
        if (
            followCurrentLyric &&
            currentLyricIndex in lyricLines.indices
        ) {
            isAutoScrolling =
                true

            try {
                listState.animateScrollToItem(
                    currentLyricIndex
                )

                val layoutInfo =
                    listState.layoutInfo

                val currentItem =
                    layoutInfo
                        .visibleItemsInfo
                        .firstOrNull { item ->
                            item.index ==
                                    currentLyricIndex
                        }

                if (currentItem != null) {
                    val viewportCenter =
                        (
                                layoutInfo.viewportStartOffset +
                                        layoutInfo.viewportEndOffset
                                ) / 2f

                    val itemCenter =
                        currentItem.offset +
                                currentItem.size / 2f

                    val centerDelta =
                        itemCenter -
                                viewportCenter

                    if (abs(centerDelta) > 1f) {
                        listState.animateScrollBy(
                            value =
                                centerDelta,
                            animationSpec =
                                tween(
                                    durationMillis = 220
                                )
                        )
                    }
                }
            } finally {
                isAutoScrolling =
                    false
            }
        }
    }

    Box(
        modifier =
            modifier
                .skyShellGlass()
                .clipToBounds(),
        contentAlignment =
            Alignment.Center
    ) {
        if (lyricLines.isNotEmpty()) {
            LazyColumn(
                state =
                    listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal =
                            if (landscape) {
                                18.dp
                            } else {
                                14.dp
                            }
                    ),
                contentPadding =
                    PaddingValues(
                        vertical =
                            if (landscape) {
                                72.dp
                            } else {
                                110.dp
                            }
                    ),
                verticalArrangement =
                    Arrangement.spacedBy(
                        if (landscape) {
                            8.dp
                        } else {
                            6.dp
                        }
                    ),
                horizontalAlignment =
                    Alignment.CenterHorizontally
            ) {
                itemsIndexed(
                    items =
                        lyricLines,
                    key = {
                            index,
                            line ->
                        "${line.timeMs}-$index"
                    }
                ) {
                        index,
                        line ->

                    val isCurrent =
                        index ==
                                currentLyricIndex

                    val distanceFromCurrent =
                        if (
                            currentLyricIndex >= 0
                        ) {
                            abs(
                                index -
                                        currentLyricIndex
                            )
                        } else {
                            Int.MAX_VALUE
                        }

                    val lyricColor =
                        when {
                            isCurrent ->
                                accentColor

                            distanceFromCurrent <= 2 ->
                                Color.White.copy(
                                    alpha = 0.78f
                                )

                            else ->
                                LyricsSecondaryText.copy(
                                    alpha = 0.58f
                                )
                        }

                    Text(
                        text =
                            line.text
                                .ifBlank {
                                    "♪"
                                },
                        fontSize =
                            when {
                                isCurrent &&
                                        landscape ->
                                    28.sp

                                isCurrent ->
                                    24.sp

                                landscape ->
                                    20.sp

                                else ->
                                    18.sp
                            },
                        fontWeight =
                            if (isCurrent) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Medium
                            },
                        color =
                            lyricColor,
                        textAlign =
                            TextAlign.Center,
                        lineHeight =
                            when {
                                isCurrent &&
                                        landscape ->
                                    35.sp

                                isCurrent ->
                                    30.sp

                                landscape ->
                                    27.sp

                                else ->
                                    25.sp
                            },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                /*
                                 * Seeking to a lyric is an intentional return
                                 * to playback, so resume live-follow instantly.
                                 */
                                followCurrentLyric =
                                    true

                                onLyricSeek(
                                    line.timeMs
                                )
                            }
                            .padding(
                                horizontal = 6.dp,
                                vertical =
                                    if (isCurrent) {
                                        10.dp
                                    } else {
                                        7.dp
                                    }
                            )
                    )
                }
            }

            AnimatedVisibility(
                visible =
                    !followCurrentLyric &&
                            currentLyricIndex in
                            lyricLines.indices,
                modifier = Modifier
                    .align(
                        Alignment.BottomEnd
                    )
                    .padding(
                        end = 10.dp,
                        bottom = 10.dp
                    )
            ) {
                Button(
                    onClick = {
                        followCurrentLyric =
                            true
                    },
                    modifier =
                        Modifier.skyShellGlass(),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor =
                                Color.Transparent,
                            contentColor =
                                accentColor
                        )
                ) {
                    Text(
                        text = "● Live",
                        fontSize =
                            if (landscape) {
                                12.sp
                            } else {
                                13.sp
                            },
                        fontWeight =
                            FontWeight.Bold
                    )
                }
            }
        } else {
            Text(
                text =
                    lyricMessage,
                fontSize =
                    if (landscape) {
                        20.sp
                    } else {
                        16.sp
                    },
                color =
                    if (
                        lyricMessage.contains(
                            "could not",
                            ignoreCase = true
                        )
                    ) {
                        LyricsErrorText
                    } else {
                        Color(0xFFD8D8D8)
                    },
                textAlign =
                    TextAlign.Center,
                lineHeight =
                    if (landscape) {
                        27.sp
                    } else {
                        22.sp
                    },
                modifier =
                    Modifier.padding(
                        horizontal = 16.dp,
                        vertical = 12.dp
                    )
            )
        }
    }
}

@Composable
private fun LyricsFolderButton(
    lyricsFolderSelected: Boolean,
    onChooseLyricsFolder: () -> Unit,
    compact: Boolean = false
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Button(
        onClick =
            onChooseLyricsFolder,
        modifier =
            Modifier.skyShellGlass(),
        colors =
            ButtonDefaults.buttonColors(
                containerColor =
                    Color.Transparent,
                contentColor =
                    accentColor
            )
    ) {
        Text(
            text =
                if (lyricsFolderSelected) {
                    "Change Lyrics Folder"
                } else {
                    "Choose Lyrics Folder"
                },
            fontSize =
                if (compact) {
                    12.sp
                } else {
                    14.sp
                },
            fontWeight =
                FontWeight.Medium
        )
    }
}

private fun areLyricLinesTimeSorted(
    lyricLines: List<LyricLine>
): Boolean {
    for (index in 1 until lyricLines.size) {
        if (
            lyricLines[index].timeMs <
            lyricLines[index - 1].timeMs
        ) {
            return false
        }
    }

    return true
}

private fun findCurrentLyricIndex(
    lyricLines: List<LyricLine>,
    positionMs: Long,
    linesAreTimeSorted: Boolean
): Int {
    if (lyricLines.isEmpty()) {
        return -1
    }

    if (!linesAreTimeSorted) {
        return lyricLines.indexOfLast { line ->
            line.timeMs <=
                    positionMs
        }
    }

    var low =
        0

    var high =
        lyricLines.lastIndex

    var result =
        -1

    while (low <= high) {
        val middle =
            low +
                    (high - low) / 2

        if (
            lyricLines[middle].timeMs <=
            positionMs
        ) {
            result =
                middle

            low =
                middle + 1
        } else {
            high =
                middle - 1
        }
    }

    return result
}

private fun persistFolderPermission(
    context: Context,
    selectedUri: Uri
) {
    try {
        context.contentResolver
            .takePersistableUriPermission(
                selectedUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
    } catch (_: SecurityException) {
        // Permission may already be persisted.
    }
}
