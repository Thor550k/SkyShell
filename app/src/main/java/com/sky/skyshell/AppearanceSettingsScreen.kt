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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.GLASS_STYLE_BLACK
import com.sky.skyshell.ui.theme.GLASS_STYLE_SMOKY
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAnimation
import com.sky.skyshell.ui.theme.ScreenAnimationChoice
import com.sky.skyshell.ui.theme.skyShellGlass
import com.sky.skyshell.ui.theme.skyShellSmokyGlass

private val AppearanceBackground =
    Color.Black

private val AppearanceSecondaryText =
    Color(0xFFB8B8B8)

private const val APPEARANCE_PAGE_MAIN =
    "main"

private const val APPEARANCE_PAGE_ACCENT =
    "accent"

private const val APPEARANCE_PAGE_GLASS =
    "glass"

private const val APPEARANCE_PAGE_THEME =
    "theme"

private const val APPEARANCE_PAGE_FONT =
    "font"

private const val APPEARANCE_PAGE_ALBUM_ART =
    "album_art"

private const val APPEARANCE_PAGE_ANIMATIONS =
    "animations"

private data class AppearanceOption(
    val id: String,
    val icon: String,
    val title: String,
    val description: String
)

private val appearanceOptions =
    listOf(
        AppearanceOption(
            id = APPEARANCE_PAGE_ACCENT,
            icon = "◉",
            title = "Accent Color",
            description =
                "Choose SkyShell’s main highlight color"
        ),
        AppearanceOption(
            id = APPEARANCE_PAGE_GLASS,
            icon = "▤",
            title = "Glass Style",
            description =
                "Choose black or smoky gray glass surfaces"
        ),
        AppearanceOption(
            id = APPEARANCE_PAGE_THEME,
            icon = "◐",
            title = "Theme",
            description =
                "Dark, light, and system appearance"
        ),
        AppearanceOption(
            id = APPEARANCE_PAGE_FONT,
            icon = "Aa",
            title = "App Font",
            description =
                "Choose the font used throughout SkyShell"
        ),
        AppearanceOption(
            id = APPEARANCE_PAGE_ALBUM_ART,
            icon = "▣",
            title = "Album Art",
            description =
                "Artwork shape, size, and background behavior"
        ),
        AppearanceOption(
            id = APPEARANCE_PAGE_ANIMATIONS,
            icon = "✦",
            title = "Animations",
            description =
                "Transitions, fades, and motion effects"
        )
    )

@Composable
fun AppearanceSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    var currentPage by rememberSaveable {
        mutableStateOf(
            APPEARANCE_PAGE_MAIN
        )
    }

    BackHandler(
        enabled =
            currentPage !=
                    APPEARANCE_PAGE_MAIN
    ) {
        currentPage =
            APPEARANCE_PAGE_MAIN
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
                            APPEARANCE_PAGE_MAIN &&
                            targetState !=
                            APPEARANCE_PAGE_MAIN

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
                "AppearancePageTransition"
        ) { targetPage ->
            when (targetPage) {
                APPEARANCE_PAGE_ACCENT -> {
                    AccentColorScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                APPEARANCE_PAGE_GLASS -> {
                    GlassStyleScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                APPEARANCE_PAGE_THEME -> {
                    PlannedThemeScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                APPEARANCE_PAGE_FONT -> {
                    AppFontScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                APPEARANCE_PAGE_ALBUM_ART -> {
                    AlbumArtScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                APPEARANCE_PAGE_ANIMATIONS -> {
                    AnimationSettingsScreen(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack = {
                            currentPage =
                                APPEARANCE_PAGE_MAIN
                        }
                    )
                }

                else -> {
                    AppearanceMainPage(
                        modifier =
                            Modifier.fillMaxSize(),
                        onBack =
                            onBack,
                        onOptionClick = {
                                option ->
                            when (option.id) {
                                APPEARANCE_PAGE_ACCENT -> {
                                    currentPage =
                                        APPEARANCE_PAGE_ACCENT
                                }

                                APPEARANCE_PAGE_GLASS -> {
                                    currentPage =
                                        APPEARANCE_PAGE_GLASS
                                }

                                APPEARANCE_PAGE_THEME -> {
                                    currentPage =
                                        APPEARANCE_PAGE_THEME
                                }

                                APPEARANCE_PAGE_FONT -> {
                                    currentPage =
                                        APPEARANCE_PAGE_FONT
                                }

                                APPEARANCE_PAGE_ALBUM_ART -> {
                                    currentPage =
                                        APPEARANCE_PAGE_ALBUM_ART
                                }

                                APPEARANCE_PAGE_ANIMATIONS -> {
                                    currentPage =
                                        APPEARANCE_PAGE_ANIMATIONS
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassStyleScreen(
    modifier: Modifier,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val selectedGlassStyleName =
        accentState.selectedGlassStyleName

    val appearanceBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AppearanceBackground
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                appearanceBackground
            ),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 190.dp
            ),
        verticalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        item(
            key = "glass_style_header"
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Text(
                    text = "‹",
                    fontSize = 38.sp,
                    color =
                        accentColor,
                    modifier = Modifier
                        .clickable(
                            onClick =
                                onBack
                        )
                        .padding(
                            end = 14.dp,
                            bottom = 4.dp
                        )
                )

                Column {
                    Text(
                        text = "Glass Style",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Choose how SkyShell’s glass surfaces look",
                        fontSize = 15.sp,
                        color =
                            AppearanceSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = GLASS_STYLE_BLACK
        ) {
            GlassStyleChoiceCard(
                title = "Black Glass",
                description =
                    "Deep frosted-black surfaces with accent-tinted borders",
                isSelected =
                    selectedGlassStyleName ==
                            GLASS_STYLE_BLACK,
                usesSmokyGlass = false,
                onClick = {
                    accentState.setGlassStyle(
                        GLASS_STYLE_BLACK
                    )
                }
            )
        }

        item(
            key = GLASS_STYLE_SMOKY
        ) {
            GlassStyleChoiceCard(
                title = "Smoky Gray Glass",
                description =
                    "Lighter neutral glass that makes bright accents stand out",
                isSelected =
                    selectedGlassStyleName ==
                            GLASS_STYLE_SMOKY,
                usesSmokyGlass = true,
                onClick = {
                    accentState.setGlassStyle(
                        GLASS_STYLE_SMOKY
                    )
                }
            )
        }

        item(
            key = "glass_style_note"
        ) {
            Text(
                text =
                    "Your choice is saved automatically.",
                fontSize = 14.sp,
                color =
                    AppearanceSecondaryText,
                modifier =
                    Modifier.padding(
                        top = 6.dp,
                        start = 2.dp,
                        end = 2.dp
                    )
            )
        }
    }
}

@Composable
private fun GlassStyleChoiceCard(
    title: String,
    description: String,
    isSelected: Boolean,
    usesSmokyGlass: Boolean,
    onClick: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    val glassModifier =
        if (usesSmokyGlass) {
            Modifier
                .fillMaxWidth()
                .skyShellSmokyGlass()
        } else {
            Modifier
                .fillMaxWidth()
                .skyShellGlass()
        }

    Box(
        modifier = glassModifier
            .clickable(
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 16.dp
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text =
                    if (isSelected) {
                        "●"
                    } else {
                        "○"
                    },
                fontSize = 22.sp,
                color =
                    if (isSelected) {
                        accentColor
                    } else {
                        AppearanceSecondaryText
                    }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp,
                        end = 12.dp
                    )
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        Color.White
                )

                Spacer(
                    modifier =
                        Modifier.height(4.dp)
                )

                Text(
                    text = description,
                    fontSize = 14.sp,
                    color =
                        AppearanceSecondaryText
                )
            }

            Text(
                text =
                    if (isSelected) {
                        "Selected"
                    } else {
                        "Choose"
                    },
                fontSize = 13.sp,
                fontWeight =
                    if (isSelected) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                color =
                    if (isSelected) {
                        accentColor
                    } else {
                        AppearanceSecondaryText
                    }
            )
        }
    }
}

@Composable
private fun PlannedThemeScreen(
    modifier: Modifier,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val appearanceBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AppearanceBackground
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                appearanceBackground
            ),
        contentPadding =
            PaddingValues(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 190.dp
            ),
        verticalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        item(
            key = "theme_header"
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Text(
                    text = "‹",
                    fontSize = 38.sp,
                    color =
                        accentColor,
                    modifier = Modifier
                        .clickable(
                            onClick =
                                onBack
                        )
                        .padding(
                            end = 14.dp,
                            bottom = 4.dp
                        )
                )

                Column {
                    Text(
                        text = "Theme",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Dark, light, and system appearance",
                        fontSize = 15.sp,
                        color =
                            AppearanceSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "theme_status"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
                    .background(
                        color =
                            accentColor.copy(
                                alpha = 0.12f
                            )
                    )
            ) {
                Column(
                    modifier =
                        Modifier.padding(20.dp)
                ) {
                    Text(
                        text =
                            "Planned for a future SkyShell build",
                        fontSize = 19.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Spacer(
                        modifier =
                            Modifier.height(8.dp)
                    )

                    Text(
                        text =
                            "SkyShell currently uses its existing dark appearance. This page is only a placeholder and does not change the app theme yet.",
                        fontSize = 15.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key = "theme_planned_heading"
        ) {
            Text(
                text =
                    "Planned choices",
                fontSize = 18.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    Color.White,
                modifier =
                    Modifier.padding(
                        top = 12.dp,
                        bottom = 2.dp
                    )
            )
        }

        item(
            key = "theme_planned_choices"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(16.dp)
                ) {
                    Text(
                        text =
                            "• Dark theme",
                        fontSize = 15.sp,
                        color =
                            AppearanceSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Text(
                        text =
                            "• Light theme",
                        fontSize = 15.sp,
                        color =
                            AppearanceSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Text(
                        text =
                            "• Follow Android system setting",
                        fontSize = 15.sp,
                        color =
                            AppearanceSecondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceMainPage(
    modifier: Modifier,
    onBack: () -> Unit,
    onOptionClick: (
        AppearanceOption
    ) -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val appearanceBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AppearanceBackground
        }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                appearanceBackground
            )
            .padding(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 0.dp
            )
    ) {
        Row(
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text = "‹",
                fontSize = 38.sp,
                color = accentColor,
                modifier = Modifier
                    .clickable(
                        onClick = onBack
                    )
                    .padding(
                        end = 14.dp,
                        bottom = 4.dp
                    )
            )

            Column {
                Text(
                    text = "Appearance",
                    fontSize = 34.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color = accentColor
                )

                Text(
                    text =
                        "Customize how SkyShell looks",
                    fontSize = 15.sp,
                    color =
                        AppearanceSecondaryText
                )
            }
        }

        Spacer(
            modifier =
                Modifier.height(20.dp)
        )

        LazyColumn(
            modifier =
                Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    bottom = 190.dp
                ),
            verticalArrangement =
                Arrangement.spacedBy(10.dp)
        ) {
            items(
                items =
                    appearanceOptions,
                key = { option ->
                    option.id
                }
            ) { option ->
                AppearanceOptionCard(
                    option = option,
                    onClick = {
                        onOptionClick(
                            option
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AppearanceOptionCard(
    option: AppearanceOption,
    onClick: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .clickable(
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 15.dp
                ),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            Text(
                text = option.icon,
                fontSize = 24.sp,
                fontWeight =
                    FontWeight.Bold,
                color = accentColor
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 15.dp
                    )
            ) {
                Text(
                    text = option.title,
                    fontSize = 17.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color = Color.White
                )

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        option.description,
                    fontSize = 14.sp,
                    color =
                        AppearanceSecondaryText
                )
            }

            Text(
                text = "›",
                fontSize = 28.sp,
                color =
                    AppearanceSecondaryText
            )
        }
    }
}