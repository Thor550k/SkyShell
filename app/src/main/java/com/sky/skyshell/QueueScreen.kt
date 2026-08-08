package com.sky.skyshell

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sky.skyshell.playback.ArtworkLoader
import com.sky.skyshell.playback.PlaybackUiState
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.playback.SongUiModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.skyShellGlass

private val QueueBackground =
    Color.Black

private val QueueArtworkBackground =
    Color(0xFF242424)

private val QueueSecondaryText =
    Color(0xFFB8B8B8)

private val QueueErrorText =
    Color(0xFFFF9E9E)

private data class QueueEntry(
    val key: String,
    val song: SongUiModel
)

private fun buildQueueEntries(
    queue: List<SongUiModel>
): List<QueueEntry> {
    val occurrenceCounts =
        HashMap<String, Int>()

    return queue.map { song ->
        val mediaId =
            song.mediaId

        val occurrence =
            occurrenceCounts[mediaId]
                ?: 0

        occurrenceCounts[mediaId] =
            occurrence + 1

        QueueEntry(
            key =
                "${mediaId.length}:$mediaId:$occurrence",
            song =
                song
        )
    }
}

@Composable
fun QueueScreen(
    modifier: Modifier = Modifier,
    playbackViewModel: PlaybackViewModel = viewModel()
) {
    val uiState by
    playbackViewModel.uiState
        .collectAsStateWithLifecycle()

    val context =
        LocalContext.current

    val artworkLoader =
        remember(context) {
            ArtworkLoader(
                context.applicationContext
            )
        }

    DisposableEffect(
        artworkLoader
    ) {
        onDispose {
            artworkLoader.clear()
        }
    }

    QueueContent(
        modifier = modifier,
        uiState = uiState,
        artworkLoader =
            artworkLoader,
        onTrackClick = { index ->
            playbackViewModel.playQueueItem(
                index
            )
        },
        onMoveTrack = {
                fromIndex,
                toIndex ->

            playbackViewModel.moveQueueItem(
                fromIndex =
                    fromIndex,
                toIndex =
                    toIndex
            )
        },
        onRemoveTrack = { index ->
            playbackViewModel.removeQueueItem(
                index
            )
        },
        onClearUpNext = {
            playbackViewModel.clearAfterCurrent()
        }
    )
}

@Composable
private fun QueueContent(
    modifier: Modifier,
    uiState: PlaybackUiState,
    artworkLoader: ArtworkLoader,
    onTrackClick: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onClearUpNext: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val queueBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            QueueBackground
        }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                queueBackground
            )
            .padding(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 0.dp
            )
    ) {
        Text(
            text = "Queue",
            fontSize = 36.sp,
            fontWeight =
                FontWeight.Bold,
            color =
                accentColor
        )

        Spacer(
            modifier =
                Modifier.height(6.dp)
        )

        QueueSummaryRow(
            uiState =
                uiState,
            onClearUpNext =
                onClearUpNext
        )

        Spacer(
            modifier =
                Modifier.height(14.dp)
        )

        if (uiState.queue.isNotEmpty()) {
            QueueList(
                queue =
                    uiState.queue,
                activeIndex =
                    uiState.currentIndex,
                artworkLoader =
                    artworkLoader,
                onTrackClick =
                    onTrackClick,
                onMoveTrack =
                    onMoveTrack,
                onRemoveTrack =
                    onRemoveTrack
            )
        } else {
            EmptyQueueState(
                uiState =
                    uiState
            )
        }
    }
}

@Composable
private fun QueueSummaryRow(
    uiState: PlaybackUiState,
    onClearUpNext: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val canClearUpNext =
        uiState.currentIndex >= 0 &&
                uiState.currentIndex <
                uiState.queue.lastIndex

    Row(
        modifier =
            Modifier.fillMaxWidth(),
        verticalAlignment =
            Alignment.CenterVertically
    ) {
        QueueSummary(
            uiState =
                uiState,
            modifier =
                Modifier.weight(1f)
        )

        if (canClearUpNext) {
            TextButton(
                onClick =
                    onClearUpNext
            ) {
                Text(
                    text =
                        "Clear Up Next",
                    fontSize = 13.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor
                )
            }
        }
    }
}

@Composable
private fun QueueSummary(
    uiState: PlaybackUiState,
    modifier: Modifier = Modifier
) {
    val summary =
        when {
            uiState.errorMessage != null ->
                uiState.errorMessage

            uiState.isLoadingLibrary ->
                "Loading music library…"

            !uiState.isConnected ->
                "Connecting to playback service…"

            uiState.queue.isEmpty() ->
                "The queue is currently empty."

            uiState.queue.size == 1 ->
                "1 track"

            uiState.isShuffleEnabled ->
                "${uiState.queue.size} tracks • Shuffle is on"

            else ->
                "${uiState.queue.size} tracks"
        }

    Text(
        text =
            summary
                ?: "The queue is currently empty.",
        fontSize = 15.sp,
        color =
            if (
                uiState.errorMessage != null
            ) {
                QueueErrorText
            } else {
                QueueSecondaryText
            },
        maxLines = 2,
        overflow =
            TextOverflow.Ellipsis,
        modifier =
            modifier
    )
}

@Composable
private fun QueueList(
    queue: List<SongUiModel>,
    activeIndex: Int,
    artworkLoader: ArtworkLoader,
    onTrackClick: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit
) {
    val listState =
        rememberLazyListState()

    val queueEntries =
        remember(
            queue
        ) {
            buildQueueEntries(
                queue
            )
        }

    val activeEntryKey =
        queueEntries.getOrNull(
            activeIndex
        )?.key

    var displayedQueue by
    remember {
        mutableStateOf(
            queueEntries
        )
    }

    var draggedEntryKey by
    remember {
        mutableStateOf<String?>(
            null
        )
    }

    var dragStartIndex by
    remember {
        mutableIntStateOf(
            -1
        )
    }

    var draggedOffsetY by
    remember {
        mutableFloatStateOf(
            0f
        )
    }

    val latestDisplayedQueue by
    rememberUpdatedState(
        displayedQueue
    )

    val latestQueueEntries by
    rememberUpdatedState(
        queueEntries
    )

    LaunchedEffect(
        queueEntries
    ) {
        if (draggedEntryKey == null) {
            displayedQueue =
                queueEntries
        }
    }

    LazyColumn(
        state =
            listState,
        modifier =
            Modifier.fillMaxSize(),
        verticalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items =
                displayedQueue,
            key = {
                    _,
                    entry ->

                entry.key
            }
        ) { index, entry ->
            val song =
                entry.song

            val isDragging =
                draggedEntryKey ==
                        entry.key

            QueueTrackCard(
                song =
                    song,
                trackNumber =
                    index + 1,
                isActive =
                    entry.key ==
                            activeEntryKey,
                artworkLoader =
                    artworkLoader,
                isDragging =
                    isDragging,
                modifier = Modifier
                    .zIndex(
                        if (isDragging) {
                            1f
                        } else {
                            0f
                        }
                    )
                    .graphicsLayer {
                        translationY =
                            if (isDragging) {
                                draggedOffsetY
                            } else {
                                0f
                            }

                        shadowElevation =
                            if (isDragging) {
                                18f
                            } else {
                                0f
                            }

                        scaleX =
                            if (isDragging) {
                                1.02f
                            } else {
                                1f
                            }

                        scaleY =
                            if (isDragging) {
                                1.02f
                            } else {
                                1f
                            }
                    },
                dragEnabled =
                    entry.key !=
                            activeEntryKey,
                dragHandleModifier =
                    if (
                        entry.key ==
                        activeEntryKey
                    ) {
                        Modifier
                    } else {
                        Modifier.pointerInput(
                            entry.key,
                            activeEntryKey
                        ) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    draggedEntryKey =
                                        entry.key

                                    dragStartIndex =
                                        latestDisplayedQueue
                                            .indexOfFirst {
                                                it.key ==
                                                        entry.key
                                            }

                                    draggedOffsetY =
                                        0f
                                },
                                onVerticalDrag = {
                                        change,
                                        dragAmount ->

                                    change.consume()

                                    draggedOffsetY +=
                                        dragAmount

                                    val workingQueue =
                                        latestDisplayedQueue

                                    val currentIndex =
                                        workingQueue
                                            .indexOfFirst {
                                                it.key ==
                                                        entry.key
                                            }

                                    if (currentIndex < 0) {
                                        return@detectVerticalDragGestures
                                    }

                                    val visibleItems =
                                        listState
                                            .layoutInfo
                                            .visibleItemsInfo

                                    val currentItemInfo =
                                        visibleItems
                                            .firstOrNull {
                                                it.key ==
                                                        entry.key
                                            }
                                            ?: return@detectVerticalDragGestures

                                    val activeDisplayedIndex =
                                        workingQueue
                                            .indexOfFirst {
                                                it.key ==
                                                        activeEntryKey
                                            }

                                    val movingDown =
                                        dragAmount > 0f

                                    val targetIndex =
                                        if (movingDown) {
                                            currentIndex + 1
                                        } else {
                                            currentIndex - 1
                                        }

                                    if (
                                        targetIndex !in
                                        workingQueue.indices ||
                                        targetIndex ==
                                        activeDisplayedIndex ||
                                        currentIndex ==
                                        activeDisplayedIndex
                                    ) {
                                        return@detectVerticalDragGestures
                                    }

                                    val targetEntryKey =
                                        workingQueue[
                                            targetIndex
                                        ].key

                                    val targetItemInfo =
                                        visibleItems
                                            .firstOrNull {
                                                it.key ==
                                                        targetEntryKey
                                            }
                                            ?: return@detectVerticalDragGestures

                                    val draggedCenter =
                                        currentItemInfo.offset +
                                                draggedOffsetY +
                                                currentItemInfo.size /
                                                2f

                                    val targetCenter =
                                        targetItemInfo.offset +
                                                targetItemInfo.size /
                                                2f

                                    val crossedTargetCenter =
                                        if (movingDown) {
                                            draggedCenter >=
                                                    targetCenter
                                        } else {
                                            draggedCenter <=
                                                    targetCenter
                                        }

                                    if (!crossedTargetCenter) {
                                        return@detectVerticalDragGestures
                                    }

                                    val reorderedQueue =
                                        workingQueue
                                            .toMutableList()

                                    val movedEntry =
                                        reorderedQueue
                                            .removeAt(
                                                currentIndex
                                            )

                                    reorderedQueue.add(
                                        targetIndex,
                                        movedEntry
                                    )

                                    draggedOffsetY +=
                                        (
                                                currentItemInfo.offset -
                                                        targetItemInfo.offset
                                                )

                                    displayedQueue =
                                        reorderedQueue
                                },
                                onDragEnd = {
                                    val finalIndex =
                                        latestDisplayedQueue
                                            .indexOfFirst {
                                                it.key ==
                                                        entry.key
                                            }

                                    if (
                                        dragStartIndex >= 0 &&
                                        finalIndex >= 0 &&
                                        dragStartIndex !=
                                        finalIndex
                                    ) {
                                        onMoveTrack(
                                            dragStartIndex,
                                            finalIndex
                                        )
                                    }

                                    draggedEntryKey =
                                        null

                                    dragStartIndex =
                                        -1

                                    draggedOffsetY =
                                        0f
                                },
                                onDragCancel = {
                                    displayedQueue =
                                        latestQueueEntries

                                    draggedEntryKey =
                                        null

                                    dragStartIndex =
                                        -1

                                    draggedOffsetY =
                                        0f
                                }
                            )
                        }
                    },
                onClick = {
                    val realIndex =
                        latestQueueEntries
                            .indexOfFirst {
                                it.key ==
                                        entry.key
                            }

                    if (realIndex >= 0) {
                        onTrackClick(
                            realIndex
                        )
                    }
                },
                onRemove = {
                    val realIndex =
                        latestQueueEntries
                            .indexOfFirst {
                                it.key ==
                                        entry.key
                            }

                    if (realIndex >= 0) {
                        onRemoveTrack(
                            realIndex
                        )
                    }
                }
            )
        }

        item(
            key =
                "queue_bottom_space"
        ) {
            Spacer(
                modifier =
                    Modifier.height(18.dp)
            )
        }
    }
}

@Composable
private fun QueueTrackCard(
    song: SongUiModel,
    trackNumber: Int,
    isActive: Boolean,
    artworkLoader: ArtworkLoader,
    isDragging: Boolean,
    dragEnabled: Boolean,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val albumArtState =
        LocalSkyShellAlbumArt.current

    val artworkSize =
        when (
            albumArtState.selectedSizeName
        ) {
            "SMALL" ->
                46.dp

            "LARGE" ->
                62.dp

            else ->
                54.dp
        }

    val activeCardColor =
        accentColor.copy(
            alpha = 0.12f
        )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (isActive) {
                        activeCardColor
                    } else {
                        Color.Transparent
                    }
            )
            .clickable(
                enabled =
                    !isDragging,
                onClick =
                    onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 12.dp,
                    vertical = 10.dp
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            QueueArtwork(
                song =
                    song,
                size =
                    artworkSize,
                trackNumber =
                    trackNumber,
                isActive =
                    isActive,
                artworkLoader =
                    artworkLoader
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 12.dp
                    )
            ) {
                Text(
                    text =
                        song.title,
                    fontSize = 17.sp,
                    fontWeight =
                        if (isActive) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Medium
                        },
                    color =
                        if (isActive) {
                            accentColor
                        } else {
                            Color.White
                        },
                    maxLines = 1,
                    overflow =
                        TextOverflow.Ellipsis
                )

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        buildSubtitle(
                            song
                        ),
                    fontSize = 14.sp,
                    color =
                        QueueSecondaryText,
                    maxLines = 1,
                    overflow =
                        TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment =
                    Alignment.End
            ) {
                if (song.durationMs > 0L) {
                    Text(
                        text =
                            formatQueueDuration(
                                song.durationMs
                            ),
                        fontSize = 12.sp,
                        color =
                            QueueSecondaryText
                    )
                }

                if (isActive) {
                    Text(
                        text =
                            "Playing",
                        fontSize = 11.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor,
                        modifier =
                            Modifier.padding(
                                top = 3.dp
                            )
                    )
                } else {
                    IconButton(
                        onClick =
                            onRemove,
                        modifier =
                            Modifier.size(34.dp)
                    ) {
                        Text(
                            text = "×",
                            fontSize = 24.sp,
                            fontWeight =
                                FontWeight.Medium,
                            color =
                                QueueSecondaryText
                        )
                    }
                }
            }

            Box(
                modifier =
                    dragHandleModifier
                        .padding(
                            start = 6.dp
                        )
                        .size(
                            width = 52.dp,
                            height = 56.dp
                        ),
                contentAlignment =
                    Alignment.Center
            ) {
                Text(
                    text = "≡",
                    fontSize = 28.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        when {
                            isDragging ->
                                accentColor

                            !dragEnabled ->
                                QueueSecondaryText.copy(
                                    alpha = 0.32f
                                )

                            else ->
                                QueueSecondaryText
                        }
                )
            }
        }
    }
}

@Composable
private fun QueueArtwork(
    song: SongUiModel,
    size: Dp,
    trackNumber: Int,
    isActive: Boolean,
    artworkLoader: ArtworkLoader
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

    val artworkUri =
        remember(
            song.artworkUri
        ) {
            song.artworkUri
                ?.takeIf {
                    it.isNotBlank()
                }
                ?.let(
                    Uri::parse
                )
        }

    var artwork by
    remember(
        artworkUri
    ) {
        mutableStateOf<ImageBitmap?>(
            null
        )
    }

    LaunchedEffect(
        artworkUri,
        artworkLoader
    ) {
        artwork =
            artworkUri
                ?.let { uri ->
                    artworkLoader
                        .load(
                            uri
                        )
                        ?.asImageBitmap()
                }
    }

    Box(
        modifier = Modifier
            .size(
                size
            )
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
        val loadedArtwork =
            artwork

        if (loadedArtwork != null) {
            Image(
                bitmap =
                    loadedArtwork,
                contentDescription =
                    "Artwork for ${song.title}",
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
                        QueueArtworkBackground
                    ),
                contentAlignment =
                    Alignment.Center
            ) {
                Text(
                    text = "♪",
                    fontSize =
                        when {
                            size <= 46.dp ->
                                18.sp

                            size >= 62.dp ->
                                26.sp

                            else ->
                                22.sp
                        },
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor
                )
            }
        }

        Box(
            modifier = Modifier
                .align(
                    Alignment.BottomEnd
                )
                .size(
                    if (isActive) {
                        21.dp
                    } else {
                        19.dp
                    }
                )
                .clip(
                    CircleShape
                )
                .background(
                    if (isActive) {
                        accentColor
                    } else {
                        Color.Black.copy(
                            alpha = 0.78f
                        )
                    }
                ),
            contentAlignment =
                Alignment.Center
        ) {
            Text(
                text =
                    if (isActive) {
                        "▶"
                    } else {
                        trackNumber.toString()
                    },
                fontSize =
                    if (isActive) {
                        9.sp
                    } else {
                        when {
                            trackNumber >= 100 ->
                                7.sp

                            trackNumber >= 10 ->
                                8.sp

                            else ->
                                9.sp
                        }
                    },
                fontWeight =
                    FontWeight.Bold,
                color =
                    if (isActive) {
                        Color.Black
                    } else {
                        Color.White
                    },
                textAlign =
                    TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyQueueState(
    uiState: PlaybackUiState
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val icon =
        when {
            uiState.errorMessage != null ->
                "!"

            uiState.isLoadingLibrary ->
                "…"

            !uiState.isConnected ->
                "↻"

            else ->
                "♪"
        }

    val message =
        when {
            uiState.errorMessage != null ->
                "SkyShell could not load the playback queue."

            uiState.isLoadingLibrary ->
                "Scanning your music library…"

            !uiState.isConnected ->
                "Connecting to SkyShell playback…"

            else ->
                "Nothing is queued right now."
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 20.dp
            ),
        horizontalAlignment =
            Alignment.CenterHorizontally,
        verticalArrangement =
            Arrangement.Center
    ) {
        Text(
            text =
                icon,
            fontSize = 54.sp,
            fontWeight =
                FontWeight.Bold,
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    QueueErrorText
                } else {
                    accentColor
                }
        )

        Spacer(
            modifier =
                Modifier.height(12.dp)
        )

        Text(
            text =
                message,
            fontSize = 17.sp,
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    QueueErrorText
                } else {
                    QueueSecondaryText
                }
        )
    }
}

private fun buildSubtitle(
    song: SongUiModel
): String {
    return when {
        song.album.isNotBlank() ->
            "${song.artist} • ${song.album}"

        song.artist.isNotBlank() ->
            song.artist

        else ->
            "Unknown artist"
    }
}

private fun formatQueueDuration(
    durationMs: Long
): String {
    val safeDuration =
        durationMs.coerceAtLeast(0L)

    val totalSeconds =
        safeDuration / 1_000L

    val minutes =
        totalSeconds / 60L

    val seconds =
        totalSeconds % 60L

    return "%d:%02d".format(
        minutes,
        seconds
    )
}