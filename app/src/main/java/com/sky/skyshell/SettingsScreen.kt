package com.sky.skyshell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.sky.skyshell.ui.theme.skyBackdrop
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAnimation
import com.sky.skyshell.ui.theme.ScreenAnimationChoice
import com.sky.skyshell.ui.theme.skyShellGlass

private val SettingsBackground =
    Color.Black

private val SettingsSecondaryText =
    Color(0xFFB8B8B8)

private const val SETTINGS_PAGE_MAIN =
    "main"

private const val SETTINGS_PAGE_APPEARANCE =
    "appearance"

private const val SETTINGS_PAGE_PLAYBACK =
    "playback"

private const val SETTINGS_PAGE_LIBRARY =
    "library"

private const val SETTINGS_PAGE_STORAGE =
    "storage"

private const val SETTINGS_PAGE_HISTORY = "listening_history"

private const val SETTINGS_PAGE_ABOUT =
    "about"

private data class SettingsCategory(
    val id: String,
    val icon: String,
    val title: String,
    val description: String
)

private val settingsCategories =
    listOf(
        SettingsCategory(
            id = SETTINGS_PAGE_APPEARANCE,
            icon = "✦",
            title = "Appearance",
            description =
                "Theme, colors, artwork, and animations"
        ),
        SettingsCategory(
            id = SETTINGS_PAGE_PLAYBACK,
            icon = "▶",
            title = "Playback",
            description =
                "Audio behavior, queue, transitions, and normalization"
        ),
        SettingsCategory(
            id = SETTINGS_PAGE_LIBRARY,
            icon = "☰",
            title = "Library",
            description =
                "Scanning, sorting, folders, and filtering"
        ),
        SettingsCategory(
            id = "lyrics",
            icon = "♫",
            title = "Lyrics",
            description =
                "Lyrics folder, matching, and display"
        ),
        SettingsCategory(
            id = "notifications",
            icon = "●",
            title = "Notifications",
            description =
                "Media controls and notification behavior"
        ),
        SettingsCategory(
            id = "android_auto",
            icon = "▣",
            title = "Android Auto",
            description =
                "Vehicle display and browsing options"
        ),
        SettingsCategory(
            id = SETTINGS_PAGE_STORAGE,
            icon = "▤",
            title = "Storage",
            description =
                "Cache, artwork, and local app data"
        ),
        SettingsCategory(
            id = SETTINGS_PAGE_HISTORY,
            icon = "◷",
            title = "Listening History",
            description = "Tracking, backups and privacy"
        ),
        SettingsCategory(
            id = SETTINGS_PAGE_ABOUT,
            icon = "i",
            title = "About SkyShell",
            description =
                "Version, credits, and project information"
        )
    )

private val plannedSettingsItems:
        Map<String, List<String>> =
    emptyMap()

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    playbackViewModel:
    PlaybackViewModel = viewModel()
) {
    var currentPage by rememberSaveable {
        mutableStateOf(
            SETTINGS_PAGE_MAIN
        )
    }

    BackHandler(
        enabled =
            currentPage !=
                    SETTINGS_PAGE_MAIN
    ) {
        currentPage =
            SETTINGS_PAGE_MAIN
    }

    val animationState =
        LocalSkyShellAnimation.current

    val screenAnimation =
        animationState
            .effectiveScreenAnimation

    val baseDuration =
        animationState.durationMillis

    val enterDuration =
        (baseDuration * 14 / 15)
            .coerceAtLeast(1)

    val exitDuration =
        (baseDuration * 4 / 5)
            .coerceAtLeast(1)

    val enterFadeDuration =
        (baseDuration * 13 / 15)
            .coerceAtLeast(1)

    val exitFadeDuration =
        (baseDuration * 2 / 3)
            .coerceAtLeast(1)

    key(
        screenAnimation,
        baseDuration
    ) {
        AnimatedContent(
            targetState =
                currentPage,
            modifier =
                modifier.fillMaxSize(),
            transitionSpec = {
                val movingForward =
                    initialState ==
                            SETTINGS_PAGE_MAIN &&
                            targetState !=
                            SETTINGS_PAGE_MAIN

                val enterDirection =
                    if (movingForward) {
                        1
                    } else {
                        -1
                    }

                val exitDirection =
                    -enterDirection

                val contentTransform =
                    when (screenAnimation) {
                        ScreenAnimationChoice
                            .SKY_SHELL_FLOW -> {
                            (
                                    slideInHorizontally(
                                        animationSpec =
                                            tween(
                                                durationMillis =
                                                    enterDuration
                                            ),
                                        initialOffsetX = {
                                                fullWidth ->
                                            enterDirection *
                                                    (fullWidth / 8)
                                        }
                                    ) +
                                            fadeIn(
                                                animationSpec =
                                                    tween(
                                                        durationMillis =
                                                            enterFadeDuration
                                                    )
                                            )
                                    ).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec =
                                            tween(
                                                durationMillis =
                                                    exitDuration
                                            ),
                                        targetOffsetX = {
                                                fullWidth ->
                                            exitDirection *
                                                    (fullWidth / 12)
                                        }
                                    ) +
                                            fadeOut(
                                                animationSpec =
                                                    tween(
                                                        durationMillis =
                                                            exitFadeDuration
                                                    )
                                            )
                                )
                        }

                        ScreenAnimationChoice.FADE -> {
                            fadeIn(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            enterFadeDuration
                                    )
                            ).togetherWith(
                                fadeOut(
                                    animationSpec =
                                        tween(
                                            durationMillis =
                                                exitFadeDuration
                                        )
                                )
                            )
                        }

                        ScreenAnimationChoice.SLIDE -> {
                            slideInHorizontally(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            enterDuration
                                    ),
                                initialOffsetX = {
                                        fullWidth ->
                                    enterDirection *
                                            fullWidth
                                }
                            ).togetherWith(
                                slideOutHorizontally(
                                    animationSpec =
                                        tween(
                                            durationMillis =
                                                exitDuration
                                        ),
                                    targetOffsetX = {
                                            fullWidth ->
                                        exitDirection *
                                                fullWidth
                                    }
                                )
                            )
                        }

                        ScreenAnimationChoice.ZOOM -> {
                            (
                                    scaleIn(
                                        animationSpec =
                                            tween(
                                                durationMillis =
                                                    enterDuration
                                            ),
                                        initialScale =
                                            0.96f
                                    ) +
                                            fadeIn(
                                                animationSpec =
                                                    tween(
                                                        durationMillis =
                                                            enterFadeDuration
                                                    )
                                            )
                                    ).togetherWith(
                                    scaleOut(
                                        animationSpec =
                                            tween(
                                                durationMillis =
                                                    exitDuration
                                            ),
                                        targetScale =
                                            1.02f
                                    ) +
                                            fadeOut(
                                                animationSpec =
                                                    tween(
                                                        durationMillis =
                                                            exitFadeDuration
                                                    )
                                            )
                                )
                        }

                        ScreenAnimationChoice.NONE -> {
                            EnterTransition.None
                                .togetherWith(
                                    ExitTransition.None
                                )
                        }
                    }

                contentTransform.using(
                    SizeTransform(
                        clip = true
                    )
                )
            },
            label =
                "SettingsPageTransition"
        ) { targetPage ->
            when (targetPage) {
                SETTINGS_PAGE_APPEARANCE -> {
                    AppearanceSettingsScreen(
                        miniPlayerVisible = hasMiniPlayer(playbackViewModel),
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                SETTINGS_PAGE_PLAYBACK -> {
                    val playbackUiState by
                    playbackViewModel.uiState
                        .collectAsStateWithLifecycle()

                    PlaybackSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        isShuffleEnabled =
                            playbackUiState.isShuffleEnabled,
                        repeatMode =
                            playbackUiState.repeatMode,
                        queueContinuationEnabled =
                            playbackUiState
                                .queueContinuationEnabled,
                        gaplessPlaybackEnabled =
                            playbackUiState
                                .gaplessPlaybackEnabled,
                        crossfadeEnabled =
                            playbackUiState
                                .crossfadeEnabled,
                        crossfadeDurationMs =
                            playbackUiState
                                .crossfadeDurationMs,
                        replayGainMode =
                            playbackUiState
                                .replayGainMode,
                        preventReplayGainClipping =
                            playbackUiState
                                .preventReplayGainClipping,
                        onShuffleEnabledChange = {
                                enabled ->
                            playbackViewModel
                                .setShuffleEnabled(
                                    enabled
                                )
                        },
                        onRepeatModeChange = {
                                repeatMode ->
                            playbackViewModel
                                .setRepeatMode(
                                    repeatMode
                                )
                        },
                        onQueueContinuationEnabledChange = {
                                enabled ->
                            playbackViewModel
                                .setQueueContinuationEnabled(
                                    enabled
                                )
                        },
                        onGaplessPlaybackEnabledChange = {
                                enabled ->
                            playbackViewModel
                                .setGaplessPlaybackEnabled(
                                    enabled
                                )
                        },
                        onCrossfadeEnabledChange = {
                                enabled ->
                            playbackViewModel
                                .setCrossfadeEnabled(
                                    enabled
                                )
                        },
                        onCrossfadeDurationMsChange = {
                                durationMs ->
                            playbackViewModel
                                .setCrossfadeDurationMs(
                                    durationMs
                                )
                        },
                        onReplayGainModeChange = {
                                mode ->
                            playbackViewModel
                                .setReplayGainMode(
                                    mode
                                )
                        },
                        onPreventReplayGainClippingChange = {
                                enabled ->
                            playbackViewModel
                                .setPreventReplayGainClipping(
                                    enabled
                                )
                        },
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                SETTINGS_PAGE_LIBRARY -> {
                    val playbackUiState by
                    playbackViewModel.uiState
                        .collectAsStateWithLifecycle()

                    LibrarySettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        librarySize =
                            playbackUiState.librarySize,
                        isScanning =
                            playbackUiState.isLoadingLibrary,
                        errorMessage =
                            playbackUiState.errorMessage,
                        onRescan = {
                            playbackViewModel
                                .refreshLibrary()
                        },
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                "lyrics" -> {
                    LyricsSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                "notifications" -> {
                    NotificationsSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                "android_auto" -> {
                    AndroidAutoSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                SETTINGS_PAGE_STORAGE -> {
                    val artworkCacheStats by
                    playbackViewModel.artworkCacheStats
                        .collectAsStateWithLifecycle()

                    StorageSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        artworkItemCount =
                            artworkCacheStats.itemCount,
                        artworkCurrentSizeKilobytes =
                            artworkCacheStats
                                .currentSizeKilobytes,
                        artworkMaxSizeKilobytes =
                            artworkCacheStats
                                .maxSizeKilobytes,
                        onRefreshStats = {
                            playbackViewModel
                                .refreshArtworkCacheStats()
                        },
                        onClearArtworkCache = {
                            playbackViewModel
                                .clearArtworkCache()
                        },
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                SETTINGS_PAGE_HISTORY -> com.sky.skyshell.history.HistorySettings {
                    currentPage = SETTINGS_PAGE_MAIN
                }

                SETTINGS_PAGE_ABOUT -> {
                    AboutSkyShellSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                SETTINGS_PAGE_MAIN
                        }
                    )
                }

                else -> {
                    val plannedCategory =
                        settingsCategories
                            .firstOrNull {
                                    category ->
                                category.id ==
                                        targetPage
                            }

                    if (plannedCategory != null) {
                        PlannedSettingsScreen(
                            modifier =
                                Modifier.fillMaxSize(),
                            title =
                                plannedCategory.title,
                            description =
                                plannedCategory.description,
                            plannedItems =
                                plannedSettingsItems[
                                    plannedCategory.id
                                ].orEmpty(),
                            onBack = {
                                currentPage =
                                    SETTINGS_PAGE_MAIN
                            }
                        )
                    } else {
                        SettingsMainPage(
                            miniPlayerVisible = hasMiniPlayer(playbackViewModel),
                            modifier =
                                Modifier.fillMaxSize(),
                            onCategoryClick = {
                                    category ->
                                currentPage =
                                    category.id
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun hasMiniPlayer(model: PlaybackViewModel): Boolean {
    val state by model.uiState.collectAsStateWithLifecycle()
    return state.isConnected && state.currentIndex in state.queue.indices
}

@Composable
private fun SettingsMainPage(
    modifier: Modifier,
    miniPlayerVisible: Boolean,
    onCategoryClick: (
        SettingsCategory
    ) -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.headingColor

    val settingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            SettingsBackground
        }

    Column(
        modifier = modifier
            .fillMaxSize()
            .skyBackdrop(settingsBackground)
            .padding(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 0.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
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

                Text(
                    text =
                        "Customize SkyShell",
                    fontSize = 15.sp,
                    color =
                        SettingsSecondaryText
                )
            }

            Image(
                bitmap = ImageBitmap.imageResource(id = R.drawable.skyshell_logo_master),
                contentDescription = "SkyShell logo",
                modifier = Modifier
                    .width(54.dp)
                    .height(36.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None
            )
        }

        Spacer(
            modifier =
                Modifier.height(18.dp)
        )

        LazyColumn(
            modifier = Modifier.settingsNavigationViewport(miniPlayerVisible),
            contentPadding = PaddingValues(bottom = 14.dp),
            verticalArrangement =
                Arrangement.spacedBy(10.dp)
        ) {
            items(
                items =
                    settingsCategories,
                key = { category ->
                    category.id
                }
            ) { category ->
                SettingsNavigationCard(
                    icon = category.icon,
                    title = category.title,
                    description = category.description,
                    onClick = {
                        onCategoryClick(
                            category
                        )
                    }
                )
            }
        }
    }
}

// End the viewport above the overlay so scrolling text never draws through its glass.
internal fun Modifier.settingsNavigationViewport(miniPlayerVisible: Boolean) =
    fillMaxSize().padding(bottom = if (miniPlayerVisible) 88.dp else 0.dp)

@Composable
internal fun SettingsNavigationCard(
    icon: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
            // The taller original row had three 24sp lines and a 3dp gap.
            // Use a floor only. Long text and accessibility sizes can grow.
            .heightIn(min = 75.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = icon,
            // The two-letter App Font glyph needs both characters on one line.
            modifier = Modifier.width(36.dp * density.fontScale.coerceAtLeast(1f)),
            textAlign = TextAlign.Center,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = LocalSkyShellAccent.current.accentColor
        )
        Column(Modifier.weight(1f).padding(start = 15.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(3.dp))
            Text(description, fontSize = 14.sp, color = SettingsSecondaryText)
        }
        Text(
            text = "›",
            modifier = Modifier.width(with(density) { 18.sp.toDp() }),
            textAlign = TextAlign.Center,
            fontSize = 28.sp,
            color = SettingsSecondaryText
        )
    }
}
