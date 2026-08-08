package com.sky.skyshell

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.LocalSkyShellAnimation
import com.sky.skyshell.ui.theme.LocalSkyShellFont
import com.sky.skyshell.ui.theme.SkyShellTheme
import com.sky.skyshell.ui.theme.TabAnimationChoice
import com.sky.skyshell.ui.theme.rememberSkyShellAccentState
import com.sky.skyshell.ui.theme.rememberSkyShellAlbumArtState
import com.sky.skyshell.ui.theme.rememberSkyShellAnimationState
import com.sky.skyshell.ui.theme.rememberSkyShellFontState
import com.sky.skyshell.ui.theme.skyShellGlass

private val SecondaryText =
    Color(0xFFB8B8B8)

private val SmokyGlassBackground =
    Color(0xFF15181D)

@Composable
private fun currentSkyShellBackgroundColor(): Color {
    val accentState =
        LocalSkyShellAccent.current

    return if (accentState.usesSmokyGlass) {
        SmokyGlassBackground
    } else {
        Color.Black
    }
}

private const val MAIN_APPEARANCE_PREFERENCES =
    "skyshell_appearance_preferences"

private const val MAIN_GLASS_STYLE_CHOICE_KEY =
    "glass_style_choice"

private const val MAIN_GLASS_STYLE_SMOKY =
    "SMOKY_GRAY_GLASS"

private fun Context.resolveSkyShellStartingTheme(): Int {
    val selectedGlassStyle =
        getSharedPreferences(
            MAIN_APPEARANCE_PREFERENCES,
            Context.MODE_PRIVATE
        ).getString(
            MAIN_GLASS_STYLE_CHOICE_KEY,
            null
        )

    return if (
        selectedGlassStyle ==
        MAIN_GLASS_STYLE_SMOKY
    ) {
        R.style.Theme_SkyShell_Starting_Smoky
    } else {
        R.style.Theme_SkyShell_Starting_Black
    }
}

private const val SCREEN_LISTEN = 0
private const val SCREEN_LIBRARY = 1
private const val SCREEN_LYRICS = 2
private const val SCREEN_QUEUE = 3
private const val SCREEN_SETTINGS = 4

class MainActivity : ComponentActivity() {

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        val preferredStartingTheme =
            resolveSkyShellStartingTheme()

        if (
            Build.VERSION.SDK_INT <
            Build.VERSION_CODES.S
        ) {
            setTheme(
                preferredStartingTheme
            )
        }

        installSplashScreen()

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            val accentState =
                rememberSkyShellAccentState()

            LaunchedEffect(
                accentState.selectedGlassStyleName
            ) {
                if (
                    Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.S
                ) {
                    val preferredSplashTheme =
                        if (
                            accentState.usesSmokyGlass
                        ) {
                            R.style.Theme_SkyShell_Starting_Smoky
                        } else {
                            R.style.Theme_SkyShell_Starting_Black
                        }

                    this@MainActivity
                        .splashScreen
                        .setSplashScreenTheme(
                            preferredSplashTheme
                        )
                }
            }

            val fontState =
                rememberSkyShellFontState()

            val albumArtState =
                rememberSkyShellAlbumArtState()

            val animationState =
                rememberSkyShellAnimationState()

            var bootAnimationVisible by rememberSaveable {
                mutableStateOf(true)
            }

            CompositionLocalProvider(
                LocalSkyShellAccent provides
                        accentState,
                LocalSkyShellFont provides
                        fontState,
                LocalSkyShellAlbumArt provides
                        albumArtState,
                LocalSkyShellAnimation provides
                        animationState
            ) {
                SkyShellTheme {
                    if (bootAnimationVisible) {
                        BootAnimationScreen(
                            onAnimationFinished = {
                                bootAnimationVisible =
                                    false
                            }
                        )
                    } else {
                        SkyShellPermissionGate()
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyShellPermissionGate() {
    val context =
        LocalContext.current

    val audioPermission =
        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                audioPermission
            ) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    var permissionDenied by remember {
        mutableStateOf(false)
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract =
                ActivityResultContracts
                    .RequestPermission()
        ) { granted ->
            permissionGranted =
                granted

            permissionDenied =
                !granted
        }

    if (permissionGranted) {
        SkyShellApp()
    } else {
        AudioPermissionScreen(
            permissionDenied =
                permissionDenied,
            onRequestPermission = {
                permissionLauncher.launch(
                    audioPermission
                )
            }
        )
    }
}

@Composable
private fun AudioPermissionScreen(
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val backgroundColor =
        currentSkyShellBackgroundColor()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                backgroundColor
            )
            .padding(
                horizontal = 24.dp,
                vertical = 28.dp
            ),
        contentAlignment =
            Alignment.Center
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth(),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            Text(
                text = "SkyShell",
                fontSize = 44.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    accentColor,
                textAlign =
                    TextAlign.Center
            )

            Spacer(
                modifier =
                    Modifier.height(6.dp)
            )

            Text(
                text =
                    "Your music. Your device.",
                fontSize = 15.sp,
                color =
                    SecondaryText,
                textAlign =
                    TextAlign.Center
            )

            Spacer(
                modifier =
                    Modifier.height(28.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(
                        max = 620.dp
                    )
                    .skyShellGlass()
                    .background(
                        accentColor.copy(
                            alpha = 0.08f
                        )
                    )
            ) {
                Column(
                    modifier =
                        Modifier.padding(24.dp),
                    horizontalAlignment =
                        Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "♫",
                        fontSize = 52.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Spacer(
                        modifier =
                            Modifier.height(12.dp)
                    )

                    Text(
                        text =
                            if (permissionDenied) {
                                "Music access wasn’t granted"
                            } else {
                                "Music access"
                            },
                        fontSize = 26.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            Color.White,
                        textAlign =
                            TextAlign.Center
                    )

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Text(
                        text =
                            if (permissionDenied) {
                                "SkyShell can’t build your local library or play device audio without this permission. You can try the request again below."
                            } else {
                                "SkyShell needs permission to read the audio files on this device so it can build your local library and play your music."
                            },
                        fontSize = 16.sp,
                        color =
                            Color.White,
                        textAlign =
                            TextAlign.Center
                    )

                    Spacer(
                        modifier =
                            Modifier.height(18.dp)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .skyShellGlass()
                            .background(
                                Color.White.copy(
                                    alpha = 0.03f
                                )
                            )
                    ) {
                        Column(
                            modifier =
                                Modifier.padding(16.dp)
                        ) {
                            Text(
                                text =
                                    "Private by design",
                                fontSize = 16.sp,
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
                                    "Your songs stay on your device. SkyShell only reads them for playback, artwork, and library organization.",
                                fontSize = 14.sp,
                                color =
                                    SecondaryText
                            )
                        }
                    }

                    Spacer(
                        modifier =
                            Modifier.height(24.dp)
                    )

                    Button(
                        onClick =
                            onRequestPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor =
                                    accentColor,
                                contentColor =
                                    Color.Black
                            )
                    ) {
                        Text(
                            text =
                                if (permissionDenied) {
                                    "Try Again"
                                } else {
                                    "Allow Music Access"
                                },
                            fontSize = 16.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Text(
                        text =
                            if (permissionDenied) {
                                "If Android no longer shows the prompt, enable Music and audio access from SkyShell’s Android app settings."
                            } else {
                                "You can change this later in Android Settings."
                            },
                        fontSize = 12.sp,
                        color =
                            SecondaryText,
                        textAlign =
                            TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun SkyShellApp(
    playbackViewModel:
    PlaybackViewModel = viewModel()
) {
    var selectedScreen by remember {
        mutableIntStateOf(
            SCREEN_LISTEN
        )
    }

    BackHandler(
        enabled =
            selectedScreen !=
                    SCREEN_LISTEN
    ) {
        selectedScreen =
            SCREEN_LISTEN
    }

    val configuration =
        LocalConfiguration.current

    val isLandscape =
        configuration.orientation ==
                Configuration
                    .ORIENTATION_LANDSCAPE

    if (isLandscape) {
        SkyShellLandscapeLayout(
            selectedScreen =
                selectedScreen,
            onScreenSelected = {
                selectedScreen = it
            },
            playbackViewModel =
                playbackViewModel
        )
    } else {
        SkyShellPortraitLayout(
            selectedScreen =
                selectedScreen,
            onScreenSelected = {
                selectedScreen = it
            },
            playbackViewModel =
                playbackViewModel
        )
    }
}
@Composable
private fun SkyShellPortraitLayout(
    selectedScreen: Int,
    onScreenSelected: (Int) -> Unit,
    playbackViewModel: PlaybackViewModel
) {
    val backgroundColor =
        currentSkyShellBackgroundColor()

    Scaffold(
        modifier =
            Modifier.fillMaxSize(),
        containerColor =
            backgroundColor,
        bottomBar = {
            SkyShellNavigationBar(
                selectedScreen =
                    selectedScreen,
                onScreenSelected =
                    onScreenSelected
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    backgroundColor
                )
                .padding(
                    innerPadding
                )
        ) {
            SkyShellScreenContent(
                selectedScreen =
                    selectedScreen,
                playbackViewModel =
                    playbackViewModel,
                modifier =
                    Modifier.fillMaxSize()
            )

            androidx.compose.animation.AnimatedVisibility(
                modifier = Modifier
                    .align(
                        Alignment.BottomCenter
                    )
                    .fillMaxWidth()
                    .height(
                        88.dp
                    )
                    .clipToBounds(),
                visible =
                    selectedScreen !=
                            SCREEN_LISTEN,
                enter =
                    fadeIn(
                        animationSpec =
                            tween(
                                durationMillis = 160
                            )
                    ),
                exit =
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = 120
                            )
                    )
            ) {
                MiniPlayer(
                    playbackViewModel =
                        playbackViewModel,
                    onOpenFullPlayer = {
                        onScreenSelected(
                            SCREEN_LISTEN
                        )
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SkyShellLandscapeLayout(
    selectedScreen: Int,
    onScreenSelected: (Int) -> Unit,
    playbackViewModel: PlaybackViewModel
) {
    val backgroundColor =
        currentSkyShellBackgroundColor()

    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(
                    backgroundColor
                )
    ) {
        SkyShellNavigationRail(
            selectedScreen =
                selectedScreen,
            onScreenSelected =
                onScreenSelected
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .background(
                    backgroundColor
                )
        ) {
            SkyShellScreenContent(
                selectedScreen =
                    selectedScreen,
                playbackViewModel =
                    playbackViewModel,
                modifier =
                    Modifier.fillMaxSize()
            )

            androidx.compose.animation.AnimatedVisibility(
                modifier = Modifier
                    .align(
                        Alignment.BottomCenter
                    )
                    .fillMaxWidth()
                    .height(
                        88.dp
                    )
                    .clipToBounds(),
                visible =
                    selectedScreen !=
                            SCREEN_LISTEN,
                enter =
                    fadeIn(
                        animationSpec =
                            tween(
                                durationMillis = 160
                            )
                    ),
                exit =
                    fadeOut(
                        animationSpec =
                            tween(
                                durationMillis = 120
                            )
                    )
            ) {
                MiniPlayer(
                    playbackViewModel =
                        playbackViewModel,
                    onOpenFullPlayer = {
                        onScreenSelected(
                            SCREEN_LISTEN
                        )
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SkyShellScreenContent(
    selectedScreen: Int,
    playbackViewModel: PlaybackViewModel,
    modifier: Modifier = Modifier
) {
    val animationState =
        LocalSkyShellAnimation.current

    val tabAnimation =
        animationState
            .effectiveTabAnimation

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
        tabAnimation,
        baseDuration
    ) {
        AnimatedContent(
            targetState =
                selectedScreen,
            modifier =
                modifier,
            transitionSpec = {
                val movingForward =
                    targetState >
                            initialState

                val contentTransform =
                    when (tabAnimation) {
                        TabAnimationChoice
                            .SKY_SHELL_FLOW -> {
                            val flowEnterDelay =
                                (baseDuration / 5)
                                    .coerceAtLeast(1)

                            val flowEnterDuration =
                                (baseDuration * 4 / 5)
                                    .coerceAtLeast(1)

                            val flowExitDuration =
                                (baseDuration * 2 / 5)
                                    .coerceAtLeast(1)

                            fadeIn(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            flowEnterDuration,
                                        delayMillis =
                                            flowEnterDelay
                                    )
                            ).togetherWith(
                                fadeOut(
                                    animationSpec =
                                        tween(
                                            durationMillis =
                                                flowExitDuration
                                        )
                                )
                            )
                        }

                        TabAnimationChoice
                            .CROSSFADE -> {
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

                        TabAnimationChoice
                            .HORIZONTAL_SLIDE -> {
                            val enterOffset:
                                        (Int) -> Int =
                                { fullWidth ->
                                    if (movingForward) {
                                        fullWidth / 2
                                    } else {
                                        -fullWidth / 2
                                    }
                                }

                            val exitOffset:
                                        (Int) -> Int =
                                { fullWidth ->
                                    if (movingForward) {
                                        -fullWidth / 2
                                    } else {
                                        fullWidth / 2
                                    }
                                }

                            slideInHorizontally(
                                animationSpec =
                                    tween(
                                        durationMillis =
                                            enterDuration
                                    ),
                                initialOffsetX =
                                    enterOffset
                            ).togetherWith(
                                slideOutHorizontally(
                                    animationSpec =
                                        tween(
                                            durationMillis =
                                                exitDuration
                                        ),
                                    targetOffsetX =
                                        exitOffset
                                )
                            )
                        }

                        TabAnimationChoice
                            .DIRECTIONAL_DROP -> {
                            if (movingForward) {
                                (
                                        slideInHorizontally(
                                            animationSpec =
                                                tween(
                                                    durationMillis =
                                                        enterDuration
                                                ),
                                            initialOffsetX = {
                                                    fullWidth ->
                                                fullWidth / 5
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
                                                -fullWidth / 5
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
                            } else {
                                (
                                        slideInHorizontally(
                                            animationSpec =
                                                tween(
                                                    durationMillis =
                                                        enterDuration
                                                ),
                                            initialOffsetX = {
                                                    fullWidth ->
                                                -fullWidth / 5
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
                                                fullWidth / 5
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
                        }

                        TabAnimationChoice
                            .SOFT_ZOOM -> {
                            (
                                    scaleIn(
                                        animationSpec =
                                            tween(
                                                durationMillis =
                                                    enterDuration
                                            ),
                                        initialScale =
                                            0.97f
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
                                            1.015f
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

                        TabAnimationChoice.NONE -> {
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
                "SkyShellScreenTransition"
        ) { targetScreen ->
            when (targetScreen) {
                SCREEN_LISTEN -> {
                    ListenScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        playbackViewModel =
                            playbackViewModel
                    )
                }

                SCREEN_LIBRARY -> {
                    LibraryScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        playbackViewModel =
                            playbackViewModel
                    )
                }

                SCREEN_LYRICS -> {
                    SkyLyricsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        playbackViewModel =
                            playbackViewModel
                    )
                }

                SCREEN_QUEUE -> {
                    QueueScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        playbackViewModel =
                            playbackViewModel
                    )
                }

                SCREEN_SETTINGS -> {
                    SettingsScreen(
                        modifier =
                            Modifier.fillMaxSize()
                    )
                }

                else -> {
                    ListenScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        playbackViewModel =
                            playbackViewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun SkyShellNavigationBar(
    selectedScreen: Int,
    onScreenSelected: (Int) -> Unit
) {
    NavigationBar(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 10.dp,
                end = 10.dp,
                bottom = 6.dp
            )
            .skyShellGlass(),
        containerColor =
            Color.Transparent,
        tonalElevation =
            0.dp
    ) {
        SkyShellNavigationBarItem(
            screen = SCREEN_LISTEN,
            selectedScreen =
                selectedScreen,
            icon = "▶",
            label = "Listen",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationBarItem(
            screen = SCREEN_LIBRARY,
            selectedScreen =
                selectedScreen,
            icon = "☰",
            label = "Library",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationBarItem(
            screen = SCREEN_LYRICS,
            selectedScreen =
                selectedScreen,
            icon = "♫",
            label = "Lyrics",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationBarItem(
            screen = SCREEN_QUEUE,
            selectedScreen =
                selectedScreen,
            icon = "≡",
            label = "Queue",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationBarItem(
            screen = SCREEN_SETTINGS,
            selectedScreen =
                selectedScreen,
            icon = "⚙",
            label = "Settings",
            onScreenSelected =
                onScreenSelected
        )
    }
}

@Composable
private fun RowScope.SkyShellNavigationBarItem(
    screen: Int,
    selectedScreen: Int,
    icon: String,
    label: String,
    onScreenSelected: (Int) -> Unit
) {
    val isSelected =
        screen == selectedScreen

    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    NavigationBarItem(
        selected =
            isSelected,
        onClick = {
            onScreenSelected(
                screen
            )
        },
        icon = {
            NavigationIcon(
                text = icon,
                selected =
                    isSelected
            )
        },
        label = {
            NavigationLabel(
                text = label,
                selected =
                    isSelected
            )
        },
        colors =
            NavigationBarItemDefaults.colors(
                indicatorColor =
                    accentColor.copy(
                        alpha = 0.16f
                    )
            )
    )
}

@Composable
private fun SkyShellNavigationRail(
    selectedScreen: Int,
    onScreenSelected: (Int) -> Unit
) {
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .padding(
                start = 6.dp,
                top = 10.dp,
                bottom = 10.dp
            )
            .skyShellGlass(),
        containerColor =
            Color.Transparent
    ) {
        SkyShellNavigationRailItem(
            screen = SCREEN_LISTEN,
            selectedScreen =
                selectedScreen,
            icon = "▶",
            label = "Listen",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationRailItem(
            screen = SCREEN_LIBRARY,
            selectedScreen =
                selectedScreen,
            icon = "☰",
            label = "Library",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationRailItem(
            screen = SCREEN_LYRICS,
            selectedScreen =
                selectedScreen,
            icon = "♫",
            label = "Lyrics",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationRailItem(
            screen = SCREEN_QUEUE,
            selectedScreen =
                selectedScreen,
            icon = "≡",
            label = "Queue",
            onScreenSelected =
                onScreenSelected
        )

        SkyShellNavigationRailItem(
            screen = SCREEN_SETTINGS,
            selectedScreen =
                selectedScreen,
            icon = "⚙",
            label = "Settings",
            onScreenSelected =
                onScreenSelected
        )
    }
}

@Composable
private fun SkyShellNavigationRailItem(
    screen: Int,
    selectedScreen: Int,
    icon: String,
    label: String,
    onScreenSelected: (Int) -> Unit
) {
    val isSelected =
        screen == selectedScreen

    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    NavigationRailItem(
        selected =
            isSelected,
        onClick = {
            onScreenSelected(
                screen
            )
        },
        icon = {
            NavigationIcon(
                text = icon,
                selected =
                    isSelected
            )
        },
        label = {
            NavigationLabel(
                text = label,
                selected =
                    isSelected
            )
        },
        colors =
            NavigationRailItemDefaults.colors(
                indicatorColor =
                    accentColor.copy(
                        alpha = 0.16f
                    )
            )
    )
}

@Composable
private fun NavigationIcon(
    text: String,
    selected: Boolean
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Text(
        text = text,
        color =
            if (selected) {
                accentColor
            } else {
                SecondaryText
            }
    )
}

@Composable
private fun NavigationLabel(
    text: String,
    selected: Boolean
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Text(
        text = text,
        fontSize = 11.sp,
        maxLines = 1,
        color =
            if (selected) {
                accentColor
            } else {
                SecondaryText
            }
    )
}
