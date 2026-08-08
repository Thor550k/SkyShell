package com.sky.skyshell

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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAnimation
import com.sky.skyshell.ui.theme.MotionSpeedChoice
import com.sky.skyshell.ui.theme.ScreenAnimationChoice
import com.sky.skyshell.ui.theme.SongAnimationChoice
import com.sky.skyshell.ui.theme.TabAnimationChoice
import com.sky.skyshell.ui.theme.skyShellGlass

private val AnimationScreenBackground =
    Color.Black

private val AnimationSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun AnimationSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val animationState =
        LocalSkyShellAnimation.current

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val animationScreenBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AnimationScreenBackground
        }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                animationScreenBackground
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
                    text = "Animations",
                    fontSize = 34.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color = accentColor
                )

                Text(
                    text =
                        "Customize transitions, fades, and motion",
                    fontSize = 15.sp,
                    color =
                        AnimationSecondaryText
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
            item(
                key = "reduce_motion"
            ) {
                ReduceMotionCard(
                    enabled =
                        animationState
                            .reduceMotion,
                    accentColor =
                        accentColor,
                    onEnabledChange =
                        animationState
                            .setReduceMotion
                )
            }

            item(
                key = "screen_heading"
            ) {
                AnimationSectionHeading(
                    title =
                        "Screen navigation",
                    description =
                        "Used when opening screens inside settings and other sections"
                )
            }

            ScreenAnimationChoice.entries
                .forEach { choice ->
                    item(
                        key =
                            "screen_${choice.storedName}"
                    ) {
                        AnimationChoiceCard(
                            title =
                                choice.displayName(),
                            description =
                                choice.description(),
                            selected =
                                animationState
                                    .screenAnimation ==
                                        choice,
                            accentColor =
                                accentColor,
                            onClick = {
                                animationState
                                    .setScreenAnimation(
                                        choice
                                    )
                            }
                        )
                    }
                }

            item(
                key = "tab_heading"
            ) {
                AnimationSectionHeading(
                    title =
                        "Tab switching",
                    description =
                        "Used by Listen, Library, Lyrics, Queue, and Settings"
                )
            }

            TabAnimationChoice.entries
                .forEach { choice ->
                    item(
                        key =
                            "tab_${choice.storedName}"
                    ) {
                        AnimationChoiceCard(
                            title =
                                choice.displayName(),
                            description =
                                choice.description(),
                            selected =
                                animationState
                                    .tabAnimation ==
                                        choice,
                            accentColor =
                                accentColor,
                            onClick = {
                                animationState
                                    .setTabAnimation(
                                        choice
                                    )
                            }
                        )
                    }
                }

            item(
                key = "song_heading"
            ) {
                AnimationSectionHeading(
                    title =
                        "Song changes",
                    description =
                        "Used when the current track and artwork change"
                )
            }

            SongAnimationChoice.entries
                .forEach { choice ->
                    item(
                        key =
                            "song_${choice.storedName}"
                    ) {
                        AnimationChoiceCard(
                            title =
                                choice.displayName(),
                            description =
                                choice.description(),
                            selected =
                                animationState
                                    .songAnimation ==
                                        choice,
                            accentColor =
                                accentColor,
                            onClick = {
                                animationState
                                    .setSongAnimation(
                                        choice
                                    )
                            }
                        )
                    }
                }

            item(
                key = "speed_heading"
            ) {
                AnimationSectionHeading(
                    title =
                        "Motion speed",
                    description =
                        "Controls how quickly animations complete"
                )
            }

            MotionSpeedChoice.entries
                .forEach { choice ->
                    item(
                        key =
                            "speed_${choice.storedName}"
                    ) {
                        AnimationChoiceCard(
                            title =
                                choice.displayName(),
                            description =
                                choice.description(),
                            selected =
                                animationState
                                    .motionSpeed ==
                                        choice,
                            accentColor =
                                accentColor,
                            onClick = {
                                animationState
                                    .setMotionSpeed(
                                        choice
                                    )
                            }
                        )
                    }
                }
        }
    }
}

@Composable
private fun ReduceMotionCard(
    enabled: Boolean,
    accentColor: Color,
    onEnabledChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (enabled) {
                        accentColor.copy(
                            alpha = 0.12f
                        )
                    } else {
                        Color.Transparent
                    }
            )
            .clickable {
                onEnabledChange(
                    !enabled
                )
            }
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
            Column(
                modifier =
                    Modifier.weight(1f)
            ) {
                Text(
                    text =
                        "Reduce Motion",
                    fontSize = 18.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        if (enabled) {
                            accentColor
                        } else {
                            Color.White
                        }
                )

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        "Replaces movement-heavy effects with quick fades",
                    fontSize = 14.sp,
                    color =
                        AnimationSecondaryText
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange =
                    onEnabledChange,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor =
                            Color.Black,
                        checkedTrackColor =
                            accentColor,
                        uncheckedThumbColor =
                            AnimationSecondaryText,
                        uncheckedTrackColor =
                            Color.DarkGray
                    )
            )
        }
    }
}

@Composable
private fun AnimationSectionHeading(
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 10.dp,
                bottom = 2.dp
            )
    ) {
        Text(
            text = title,
            fontSize = 19.sp,
            fontWeight =
                FontWeight.Bold,
            color = Color.White
        )

        Spacer(
            modifier =
                Modifier.height(2.dp)
        )

        Text(
            text = description,
            fontSize = 13.sp,
            color =
                AnimationSecondaryText
        )
    }
}

@Composable
private fun AnimationChoiceCard(
    title: String,
    description: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (selected) {
                        accentColor.copy(
                            alpha = 0.12f
                        )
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
            Column(
                modifier =
                    Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        if (selected) {
                            accentColor
                        } else {
                            Color.White
                        }
                )

                Spacer(
                    modifier =
                        Modifier.height(3.dp)
                )

                Text(
                    text =
                        if (selected) {
                            "$description • Selected"
                        } else {
                            description
                        },
                    fontSize = 14.sp,
                    color =
                        AnimationSecondaryText
                )
            }

            RadioButton(
                selected = selected,
                onClick = onClick,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor =
                            accentColor,
                        unselectedColor =
                            AnimationSecondaryText
                    )
            )
        }
    }
}

private fun ScreenAnimationChoice.displayName():
        String {
    return when (this) {
        ScreenAnimationChoice
            .SKY_SHELL_FLOW ->
            "SkyShell Flow"

        ScreenAnimationChoice.FADE ->
            "Fade"

        ScreenAnimationChoice.SLIDE ->
            "Slide"

        ScreenAnimationChoice.ZOOM ->
            "Soft Zoom"

        ScreenAnimationChoice.NONE ->
            "None"
    }
}

private fun ScreenAnimationChoice.description():
        String {
    return when (this) {
        ScreenAnimationChoice
            .SKY_SHELL_FLOW ->
            "A soft fade with a subtle horizontal glide"

        ScreenAnimationChoice.FADE ->
            "A clean dissolve without directional movement"

        ScreenAnimationChoice.SLIDE ->
            "Slides the next screen into place"

        ScreenAnimationChoice.ZOOM ->
            "Gently scales and fades between screens"

        ScreenAnimationChoice.NONE ->
            "Changes screens instantly"
    }
}

private fun TabAnimationChoice.displayName():
        String {
    return when (this) {
        TabAnimationChoice
            .SKY_SHELL_FLOW ->
            "SkyShell Flow"

        TabAnimationChoice
            .CROSSFADE ->
            "Crossfade"

        TabAnimationChoice
            .HORIZONTAL_SLIDE ->
            "Horizontal Slide"

        TabAnimationChoice
            .DIRECTIONAL_DROP ->
            "Directional Drop"

        TabAnimationChoice
            .SOFT_ZOOM ->
            "Soft Zoom"

        TabAnimationChoice.NONE ->
            "None"
    }
}

private fun TabAnimationChoice.description():
        String {
    return when (this) {
        TabAnimationChoice
            .SKY_SHELL_FLOW ->
            "A gentle fade and glide designed for SkyShell"

        TabAnimationChoice
            .CROSSFADE ->
            "Dissolves cleanly between tabs"

        TabAnimationChoice
            .HORIZONTAL_SLIDE ->
            "Slides left or right based on tab direction"

        TabAnimationChoice
            .DIRECTIONAL_DROP ->
            "Keeps SkyShell’s current directional movement"

        TabAnimationChoice
            .SOFT_ZOOM ->
            "Uses a subtle scale and fade"

        TabAnimationChoice.NONE ->
            "Switches tabs instantly"
    }
}

private fun SongAnimationChoice.displayName():
        String {
    return when (this) {
        SongAnimationChoice
            .CROSSFADE ->
            "Crossfade"

        SongAnimationChoice
            .SLIDE_UP ->
            "Slide Up"

        SongAnimationChoice
            .SOFT_ZOOM ->
            "Soft Zoom"

        SongAnimationChoice.NONE ->
            "None"
    }
}

private fun SongAnimationChoice.description():
        String {
    return when (this) {
        SongAnimationChoice
            .CROSSFADE ->
            "Fades between track information and artwork"

        SongAnimationChoice
            .SLIDE_UP ->
            "Moves the next track upward into place"

        SongAnimationChoice
            .SOFT_ZOOM ->
            "Gently scales and fades the new track"

        SongAnimationChoice.NONE ->
            "Updates track information instantly"
    }
}

private fun MotionSpeedChoice.displayName():
        String {
    return when (this) {
        MotionSpeedChoice.RELAXED ->
            "Relaxed"

        MotionSpeedChoice.NORMAL ->
            "Normal"

        MotionSpeedChoice.SNAPPY ->
            "Snappy"
    }
}

private fun MotionSpeedChoice.description():
        String {
    return when (this) {
        MotionSpeedChoice.RELAXED ->
            "Slower, smoother movement"

        MotionSpeedChoice.NORMAL ->
            "Balanced animation timing"

        MotionSpeedChoice.SNAPPY ->
            "Fast and responsive movement"
    }
}