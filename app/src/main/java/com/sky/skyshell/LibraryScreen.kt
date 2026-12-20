package com.sky.skyshell

import com.sky.skyshell.ui.theme.skyBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sky.skyshell.playback.PlaybackUiState
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.playback.SongUiModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private val LibrarySecondaryText =
    Color(0xFFB8B8B8)

private val LibraryErrorText =
    Color(0xFFFF9E9E)

private val LibraryMenuBackground =
    Color(0xFF202020)

private enum class LibrarySortOption(
    val displayName: String
) {
    TITLE_ASCENDING("Title A–Z"),
    TITLE_DESCENDING("Title Z–A"),
    ARTIST("Artist"),
    ALBUM("Album")
}

private data class IndexedLibrarySong(
    val libraryIndex: Int,
    val song: SongUiModel
)

@Composable
fun LibraryScreen(
    modifier: Modifier = Modifier,
    playbackViewModel: PlaybackViewModel = viewModel()
) {
    val uiState by
    playbackViewModel.uiState
        .collectAsStateWithLifecycle()

    LibraryContent(
        modifier = modifier,
        uiState = uiState,
        onSongClick = { mediaId ->
            playbackViewModel.playLibraryItem(
                mediaId
            )
        },
        onAddToQueue = { mediaId ->
            playbackViewModel.addLibraryItemToQueue(
                mediaId
            )
        }
    )
}

@Composable
private fun LibraryContent(
    modifier: Modifier,
    uiState: PlaybackUiState,
    onSongClick: (String) -> Unit,
    onAddToQueue: (String) -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.headingColor

    val libraryBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            Color.Black
        }

    var searchQuery by rememberSaveable {
        mutableStateOf("")
    }

    var selectedSortName by rememberSaveable {
        mutableStateOf(
            LibrarySortOption
                .TITLE_ASCENDING
                .name
        )
    }

    val selectedSort =
        runCatching {
            LibrarySortOption.valueOf(
                selectedSortName
            )
        }.getOrDefault(
            LibrarySortOption.TITLE_ASCENDING
        )

    val focusManager =
        LocalFocusManager.current

    val displayedSongs =
        remember(
            searchQuery,
            selectedSort,
            uiState.library
        ) {
            filterAndSortLibrarySongs(
                songs = uiState.library,
                searchQuery = searchQuery,
                sortOption = selectedSort
            )
        }

    val queuedMediaIds =
        remember(
            uiState.queue
        ) {
            uiState.queue
                .mapTo(
                    mutableSetOf()
                ) { song ->
                    song.mediaId
                }
        }

    Column(
        modifier = modifier
            .fillMaxSize()
            .skyBackdrop(libraryBackground)
            .padding(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 0.dp
            )
    ) {
        Text(
            text = "Library",
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )

        Spacer(
            modifier = Modifier.height(6.dp)
        )

        Text(
            text = librarySummary(
                uiState = uiState,
                searchQuery = searchQuery,
                resultCount =
                    displayedSongs.size,
                sortOption =
                    selectedSort
            ),
            fontSize = 15.sp,
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    LibraryErrorText
                } else {
                    LibrarySecondaryText
                },
            maxLines = 2,
            overflow =
                TextOverflow.Ellipsis
        )

        Spacer(
            modifier = Modifier.height(16.dp)
        )

        Row(
            modifier =
                Modifier.fillMaxWidth(),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            LibrarySearchBar(
                searchQuery = searchQuery,
                onSearchQueryChange = {
                    searchQuery = it
                },
                onClearSearch = {
                    searchQuery = ""
                    focusManager.clearFocus()
                },
                focusManager =
                    focusManager,
                modifier =
                    Modifier.weight(1f)
            )

            Spacer(
                modifier =
                    Modifier.width(10.dp)
            )

            LibrarySortMenu(
                selectedSort =
                    selectedSort,
                onSortSelected = {
                    selectedSortName =
                        it.name
                }
            )
        }

        Spacer(
            modifier = Modifier.height(16.dp)
        )

        when {
            uiState.library.isEmpty() -> {
                EmptyLibraryState(
                    uiState = uiState
                )
            }

            displayedSongs.isEmpty() -> {
                NoSearchResultsState(
                    searchQuery =
                        searchQuery
                )
            }

            else -> {
                SongList(
                    songs =
                        displayedSongs,
                    queuedMediaIds =
                        queuedMediaIds,
                    onSongClick =
                        onSongClick,
                    onAddToQueue =
                        onAddToQueue
                )
            }
        }
    }
}

@Composable
private fun LibrarySearchBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    focusManager: FocusManager,
    modifier: Modifier = Modifier
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    OutlinedTextField(
        value = searchQuery,
        onValueChange =
            onSearchQueryChange,
        modifier = modifier
            .skyShellGlass(),
        singleLine = true,
        placeholder = {
            Text(
                text =
                    "Search songs, artists, or albums",
                color =
                    LibrarySecondaryText,
                maxLines = 1,
                overflow =
                    TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Text(
                text = "⌕",
                fontSize = 24.sp,
                color = accentColor
            )
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick =
                        onClearSearch
                ) {
                    Text(
                        text = "×",
                        fontSize = 26.sp,
                        color =
                            LibrarySecondaryText
                    )
                }
            }
        },
        keyboardOptions =
            KeyboardOptions(
                imeAction =
                    ImeAction.Search
            ),
        keyboardActions =
            KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                }
            ),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor =
                    Color.White,
                unfocusedTextColor =
                    Color.White,
                cursorColor =
                    accentColor,
                focusedBorderColor =
                    accentColor.copy(
                        alpha = 0.55f
                    ),
                unfocusedBorderColor =
                    Color.Transparent,
                focusedContainerColor =
                    Color.Transparent,
                unfocusedContainerColor =
                    Color.Transparent
            )
    )
}

@Composable
private fun LibrarySortMenu(
    selectedSort: LibrarySortOption,
    onSortSelected: (
        LibrarySortOption
    ) -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val libraryMenuBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            LibraryMenuBackground
        }

    var menuExpanded by remember {
        mutableStateOf(false)
    }

    Box {
        Box(
            modifier = Modifier
                .height(56.dp)
                .skyShellGlass()
                .clickable {
                    menuExpanded = true
                }
        ) {
            Row(
                modifier = Modifier
                    .height(56.dp)
                    .padding(
                        horizontal = 16.dp
                    ),
                verticalAlignment =
                    Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.Center
            ) {
                Text(
                    text = "↕",
                    fontSize = 22.sp,
                    color = accentColor
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = {
                menuExpanded = false
            },
            containerColor =
                libraryMenuBackground
        ) {
            LibrarySortOption
                .entries
                .forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text =
                                    option.displayName,
                                color =
                                    if (
                                        option ==
                                        selectedSort
                                    ) {
                                        accentColor
                                    } else {
                                        Color.White
                                    },
                                fontWeight =
                                    if (
                                        option ==
                                        selectedSort
                                    ) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    }
                            )
                        },
                        leadingIcon = {
                            Text(
                                text =
                                    if (
                                        option ==
                                        selectedSort
                                    ) {
                                        "✓"
                                    } else {
                                        " "
                                    },
                                color = accentColor
                            )
                        },
                        onClick = {
                            onSortSelected(
                                option
                            )

                            menuExpanded = false
                        }
                    )
                }
        }
    }
}

@Composable
private fun SongList(
    songs: List<IndexedLibrarySong>,
    queuedMediaIds: Set<String>,
    onSongClick: (String) -> Unit,
    onAddToQueue: (String) -> Unit
) {
    LazyColumn(
        modifier =
            Modifier.fillMaxSize(),
        verticalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        items(
            items = songs,
            key = { indexedSong ->
                indexedSong.song.mediaId
                    .takeIf {
                        it.isNotBlank()
                    }
                    ?: indexedSong.libraryIndex
            }
        ) { indexedSong ->
            val song =
                indexedSong.song

            val libraryIndex =
                indexedSong.libraryIndex

            LibrarySongCard(
                song = song,
                trackNumber =
                    libraryIndex + 1,
                isCurrent =
                    song.isCurrent,
                isQueued =
                    song.mediaId in
                            queuedMediaIds,
                onClick = {
                    onSongClick(
                        song.mediaId
                    )
                },
                onAddToQueue = {
                    onAddToQueue(
                        song.mediaId
                    )
                }
            )
        }
    }
}
@Composable
private fun LibrarySongCard(
    song: SongUiModel,
    trackNumber: Int,
    isCurrent: Boolean,
    isQueued: Boolean,
    onClick: () -> Unit,
    onAddToQueue: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val activeCardColor =
        LocalSkyShellAccent.current.baseColor.copy(
            alpha = 0.12f
        )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (isCurrent) {
                        activeCardColor
                    } else {
                        Color.Transparent
                    }
            )
            .clickable(
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 14.dp
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text =
                    if (isCurrent) {
                        "▶"
                    } else {
                        trackNumber.toString()
                    },
                fontSize =
                    if (isCurrent) {
                        22.sp
                    } else {
                        15.sp
                    },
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
                        LibrarySecondaryText
                    }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp
                    )
            ) {
                Text(
                    text = song.title,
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

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        buildLibrarySubtitle(
                            song
                        ),
                    fontSize = 14.sp,
                    color =
                        LibrarySecondaryText,
                    maxLines = 1,
                    overflow =
                        TextOverflow.Ellipsis
                )
            }

            if (song.durationMs > 0L) {
                Spacer(
                    modifier =
                        Modifier.width(12.dp)
                )

                Text(
                    text =
                        formatLibraryDuration(
                            song.durationMs
                        ),
                    fontSize = 13.sp,
                    color =
                        LibrarySecondaryText
                )
            }

            Spacer(
                modifier =
                    Modifier.width(8.dp)
            )

            IconButton(
                onClick =
                    onAddToQueue,
                enabled =
                    !isQueued
            ) {
                Text(
                    text =
                        if (isQueued) {
                            "✓"
                        } else {
                            "+"
                        },
                    fontSize =
                        if (isQueued) {
                            20.sp
                        } else {
                            26.sp
                        },
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        if (isQueued) {
                            accentColor.copy(
                                alpha = 0.72f
                            )
                        } else {
                            accentColor
                        }
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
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
                "SkyShell could not load your music library."

            uiState.isLoadingLibrary ->
                "Scanning your music library…"

            !uiState.isConnected ->
                "Connecting to SkyShell playback…"

            else ->
                "No songs were found on this device."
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
            text = icon,
            fontSize = 54.sp,
            fontWeight =
                FontWeight.Bold,
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    LibraryErrorText
                } else {
                    accentColor
                }
        )

        Spacer(
            modifier =
                Modifier.height(12.dp)
        )

        Text(
            text = message,
            fontSize = 17.sp,
            color =
                if (
                    uiState.errorMessage != null
                ) {
                    LibraryErrorText
                } else {
                    LibrarySecondaryText
                }
        )
    }
}

@Composable
private fun NoSearchResultsState(
    searchQuery: String
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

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
            text = "⌕",
            fontSize = 54.sp,
            fontWeight =
                FontWeight.Bold,
            color = accentColor
        )

        Spacer(
            modifier =
                Modifier.height(12.dp)
        )

        Text(
            text = "No matching songs",
            fontSize = 20.sp,
            fontWeight =
                FontWeight.Bold,
            color = Color.White
        )

        Spacer(
            modifier =
                Modifier.height(6.dp)
        )

        Text(
            text =
                "Nothing matched “$searchQuery”.",
            fontSize = 15.sp,
            color =
                LibrarySecondaryText,
            maxLines = 2,
            overflow =
                TextOverflow.Ellipsis
        )
    }
}

private fun filterAndSortLibrarySongs(
    songs: List<SongUiModel>,
    searchQuery: String,
    sortOption: LibrarySortOption
): List<IndexedLibrarySong> {
    val normalizedQuery =
        searchQuery
            .trim()
            .lowercase()

    val filteredSongs =
        songs.mapIndexedNotNull {
                libraryIndex,
                song ->

            val matches =
                normalizedQuery.isBlank() ||
                        song.title.contains(
                            normalizedQuery,
                            ignoreCase = true
                        ) ||
                        song.artist.contains(
                            normalizedQuery,
                            ignoreCase = true
                        ) ||
                        song.album.contains(
                            normalizedQuery,
                            ignoreCase = true
                        )

            if (matches) {
                IndexedLibrarySong(
                    libraryIndex =
                        libraryIndex,
                    song = song
                )
            } else {
                null
            }
        }

    return when (sortOption) {
        LibrarySortOption
            .TITLE_ASCENDING -> {
            filteredSongs.sortedWith(
                compareBy(
                    String.CASE_INSENSITIVE_ORDER
                ) {
                    it.song.title
                }
            )
        }

        LibrarySortOption
            .TITLE_DESCENDING -> {
            filteredSongs.sortedWith(
                compareByDescending<
                        IndexedLibrarySong
                        > {
                    it.song.title
                        .lowercase()
                }
            )
        }

        LibrarySortOption.ARTIST -> {
            filteredSongs.sortedWith(
                compareBy<
                        IndexedLibrarySong
                        > {
                    it.song.artist
                        .lowercase()
                }.thenBy {
                    it.song.title
                        .lowercase()
                }
            )
        }

        LibrarySortOption.ALBUM -> {
            filteredSongs.sortedWith(
                compareBy<
                        IndexedLibrarySong
                        > {
                    it.song.album
                        .ifBlank {
                            "\uFFFF"
                        }
                        .lowercase()
                }.thenBy {
                    it.song.title
                        .lowercase()
                }
            )
        }
    }
}

private fun librarySummary(
    uiState: PlaybackUiState,
    searchQuery: String,
    resultCount: Int,
    sortOption: LibrarySortOption
): String {
    return when {
        uiState.errorMessage != null ->
            uiState.errorMessage

        uiState.isLoadingLibrary ->
            "Loading music library…"

        !uiState.isConnected ->
            "Connecting to playback service…"

        searchQuery.isNotBlank() ->
            when (resultCount) {
                0 ->
                    "No matching songs"

                1 ->
                    "Showing 1 of ${uiState.librarySize} songs"

                else ->
                    "Showing $resultCount of ${uiState.librarySize} songs"
            }

        uiState.librarySize == 1 ->
            "1 song • ${sortOption.displayName}"

        uiState.librarySize > 1 ->
            "${uiState.librarySize} songs • ${sortOption.displayName}"

        else ->
            "No songs found"
    } ?: "No songs found"
}

private fun buildLibrarySubtitle(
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

private fun formatLibraryDuration(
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
