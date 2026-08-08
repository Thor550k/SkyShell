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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.sky.skyshell.playback.ReplayGainMode
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass
import kotlin.math.roundToInt

private val PlaybackSettingsBackground =
    Color.Black

private val PlaybackSettingsSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun PlaybackSettingsScreen(
    modifier: Modifier = Modifier,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    queueContinuationEnabled: Boolean,
    gaplessPlaybackEnabled: Boolean,
    crossfadeEnabled: Boolean,
    crossfadeDurationMs: Long,
    replayGainMode: ReplayGainMode,
    preventReplayGainClipping: Boolean,
    onShuffleEnabledChange: (Boolean) -> Unit,
    onRepeatModeChange: (Int) -> Unit,
    onQueueContinuationEnabledChange: (Boolean) -> Unit,
    onGaplessPlaybackEnabledChange: (Boolean) -> Unit,
    onCrossfadeEnabledChange: (Boolean) -> Unit,
    onCrossfadeDurationMsChange: (Long) -> Unit,
    onReplayGainModeChange: (ReplayGainMode) -> Unit,
    onPreventReplayGainClippingChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val playbackSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            PlaybackSettingsBackground
        }

    val storedCrossfadeSeconds =
        (
                crossfadeDurationMs
                    .coerceIn(
                        1_000L,
                        12_000L
                    ) / 1_000f
                )

    var crossfadeSliderSeconds by
    remember(
        crossfadeDurationMs
    ) {
        mutableFloatStateOf(
            storedCrossfadeSeconds
        )
    }

    val crossfadeSliderSecondsRounded =
        crossfadeSliderSeconds
            .roundToInt()
            .coerceIn(
                1,
                12
            )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                playbackSettingsBackground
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
            key = "playback_settings_header"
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
                        text = "Playback",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Audio behavior, queue, transitions, and normalization",
                        fontSize = 15.sp,
                        color =
                            PlaybackSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "playback_modes"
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
                            "Playback modes",
                        fontSize = 20.sp,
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
                            "These controls stay synchronized with playback and survive app restarts.",
                        fontSize = 14.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key = "shuffle_setting"
        ) {
            PlaybackSwitchCard(
                title = "Shuffle",
                description =
                    if (isShuffleEnabled) {
                        "Songs play in shuffled order."
                    } else {
                        "Songs follow the current queue order."
                    },
                checked =
                    isShuffleEnabled,
                onCheckedChange =
                    onShuffleEnabledChange,
                accentColor =
                    accentColor
            )
        }

        item(
            key = "repeat_setting"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(18.dp)
                ) {
                    Text(
                        text = "Repeat mode",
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
                        text =
                            repeatModeDescription(
                                repeatMode
                            ),
                        fontSize = 14.sp,
                        color =
                            PlaybackSettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(14.dp)
                    )

                    Row(
                        modifier =
                            Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "Off",
                            selected =
                                repeatMode ==
                                        Player.REPEAT_MODE_OFF,
                            accentColor =
                                accentColor,
                            onClick = {
                                onRepeatModeChange(
                                    Player.REPEAT_MODE_OFF
                                )
                            }
                        )

                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "All",
                            selected =
                                repeatMode ==
                                        Player.REPEAT_MODE_ALL,
                            accentColor =
                                accentColor,
                            onClick = {
                                onRepeatModeChange(
                                    Player.REPEAT_MODE_ALL
                                )
                            }
                        )

                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "One",
                            selected =
                                repeatMode ==
                                        Player.REPEAT_MODE_ONE,
                            accentColor =
                                accentColor,
                            onClick = {
                                onRepeatModeChange(
                                    Player.REPEAT_MODE_ONE
                                )
                            }
                        )
                    }
                }
            }
        }

        item(
            key = "queue_continuation_setting"
        ) {
            PlaybackSwitchCard(
                title =
                    "Queue continuation",
                description =
                    if (
                        queueContinuationEnabled
                    ) {
                        "When the queue ends, continue with the next songs from your library."
                    } else {
                        "Stop after the current queue ends unless repeat is enabled."
                    },
                checked =
                    queueContinuationEnabled,
                onCheckedChange =
                    onQueueContinuationEnabledChange,
                accentColor =
                    accentColor
            )
        }

        item(
            key = "transition_section"
        ) {
            SectionHeaderCard(
                title =
                    "Transitions",
                description =
                    "Control how SkyShell moves from one song to the next.",
                accentColor =
                    accentColor
            )
        }

        item(
            key = "gapless_setting"
        ) {
            PlaybackSwitchCard(
                title =
                    "Gapless playback",
                description =
                    if (gaplessPlaybackEnabled) {
                        if (crossfadeEnabled) {
                            "Enabled. Crossfade takes priority while crossfade is turned on."
                        } else {
                            "Keep compatible consecutive tracks seamless with no intentional pause."
                        }
                    } else {
                        "Allow a normal track boundary instead of preferring seamless transitions."
                    },
                checked =
                    gaplessPlaybackEnabled,
                onCheckedChange =
                    onGaplessPlaybackEnabledChange,
                accentColor =
                    accentColor
            )
        }

        item(
            key = "crossfade_setting"
        ) {
            PlaybackSwitchCard(
                title =
                    "Crossfade",
                description =
                    if (crossfadeEnabled) {
                        "Overlap the end of the current song with the beginning of the next."
                    } else {
                        "Play normal track transitions without an overlap."
                    },
                checked =
                    crossfadeEnabled,
                onCheckedChange =
                    onCrossfadeEnabledChange,
                accentColor =
                    accentColor
            )
        }

        item(
            key = "crossfade_duration_setting"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(18.dp)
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
                                text =
                                    "Crossfade duration",
                                fontSize = 17.sp,
                                fontWeight =
                                    FontWeight.Bold,
                                color =
                                    if (crossfadeEnabled) {
                                        Color.White
                                    } else {
                                        PlaybackSettingsSecondaryText
                                            .copy(
                                                alpha = 0.62f
                                            )
                                    }
                            )

                            Spacer(
                                modifier =
                                    Modifier.height(4.dp)
                            )

                            Text(
                                text =
                                    if (crossfadeEnabled) {
                                        "$crossfadeSliderSecondsRounded seconds of overlap."
                                    } else {
                                        "Turn crossfade on to adjust transition timing."
                                    },
                                fontSize = 14.sp,
                                color =
                                    PlaybackSettingsSecondaryText
                            )
                        }

                        Text(
                            text =
                                "${crossfadeSliderSecondsRounded}s",
                            fontSize = 17.sp,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                if (crossfadeEnabled) {
                                    accentColor
                                } else {
                                    PlaybackSettingsSecondaryText
                                        .copy(
                                            alpha = 0.62f
                                        )
                                }
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(8.dp)
                    )

                    Slider(
                        value =
                            crossfadeSliderSeconds,
                        onValueChange = {
                                seconds ->
                            crossfadeSliderSeconds =
                                seconds.coerceIn(
                                    1f,
                                    12f
                                )
                        },
                        onValueChangeFinished = {
                            onCrossfadeDurationMsChange(
                                crossfadeSliderSecondsRounded *
                                        1_000L
                            )
                        },
                        valueRange =
                            1f..12f,
                        steps = 10,
                        enabled =
                            crossfadeEnabled
                    )
                }
            }
        }

        item(
            key = "normalization_section"
        ) {
            SectionHeaderCard(
                title =
                    "Volume normalization",
                description =
                    "Use ReplayGain metadata to reduce loudness jumps without rescanning the whole library at startup.",
                accentColor =
                    accentColor
            )
        }

        item(
            key = "replay_gain_mode"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(18.dp)
                ) {
                    Text(
                        text =
                            "ReplayGain mode",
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
                        text =
                            replayGainDescription(
                                replayGainMode
                            ),
                        fontSize = 14.sp,
                        color =
                            PlaybackSettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(14.dp)
                    )

                    Row(
                        modifier =
                            Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "Off",
                            selected =
                                replayGainMode ==
                                        ReplayGainMode.OFF,
                            accentColor =
                                accentColor,
                            onClick = {
                                onReplayGainModeChange(
                                    ReplayGainMode.OFF
                                )
                            }
                        )

                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "Track",
                            selected =
                                replayGainMode ==
                                        ReplayGainMode.TRACK,
                            accentColor =
                                accentColor,
                            onClick = {
                                onReplayGainModeChange(
                                    ReplayGainMode.TRACK
                                )
                            }
                        )

                        PlaybackModeOption(
                            modifier =
                                Modifier.weight(1f),
                            label = "Album",
                            selected =
                                replayGainMode ==
                                        ReplayGainMode.ALBUM,
                            accentColor =
                                accentColor,
                            onClick = {
                                onReplayGainModeChange(
                                    ReplayGainMode.ALBUM
                                )
                            }
                        )
                    }
                }
            }
        }

        item(
            key = "replay_gain_clipping"
        ) {
            PlaybackSwitchCard(
                title =
                    "Prevent ReplayGain clipping",
                description =
                    if (
                        replayGainMode ==
                        ReplayGainMode.OFF
                    ) {
                        "Available when Track or Album ReplayGain is enabled."
                    } else if (
                        preventReplayGainClipping
                    ) {
                        "Limit positive gain when peak metadata predicts clipping."
                    } else {
                        "Apply ReplayGain without peak-based clipping protection."
                    },
                checked =
                    preventReplayGainClipping,
                onCheckedChange =
                    onPreventReplayGainClippingChange,
                accentColor =
                    accentColor,
                enabled =
                    replayGainMode !=
                            ReplayGainMode.OFF
            )
        }

        item(
            key = "reset_playback_modes"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(18.dp)
                ) {
                    Text(
                        text =
                            "Reset playback modes",
                        fontSize = 17.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            Color.White
                    )

                    Spacer(
                        modifier =
                            Modifier.height(5.dp)
                    )

                    Text(
                        text =
                            "Turn shuffle and repeat off without changing the current song, queue, or audio-processing preferences.",
                        fontSize = 14.sp,
                        color =
                            PlaybackSettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(16.dp)
                    )

                    Button(
                        onClick = {
                            onShuffleEnabledChange(
                                false
                            )

                            onRepeatModeChange(
                                Player.REPEAT_MODE_OFF
                            )
                        },
                        enabled =
                            isShuffleEnabled ||
                                    repeatMode !=
                                    Player.REPEAT_MODE_OFF,
                        modifier =
                            Modifier.fillMaxWidth(),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor =
                                    accentColor,
                                contentColor =
                                    Color.Black,
                                disabledContainerColor =
                                    accentColor.copy(
                                        alpha = 0.28f
                                    ),
                                disabledContentColor =
                                    Color.Black.copy(
                                        alpha = 0.48f
                                    )
                            )
                    ) {
                        Text(
                            text =
                                "Reset Shuffle and Repeat",
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderCard(
    title: String,
    description: String,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    accentColor.copy(
                        alpha = 0.08f
                    )
            )
    ) {
        Column(
            modifier =
                Modifier.padding(18.dp)
        ) {
            Text(
                text =
                    title,
                fontSize = 18.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    accentColor
            )

            Spacer(
                modifier =
                    Modifier.height(4.dp)
            )

            Text(
                text =
                    description,
                fontSize = 14.sp,
                color =
                    PlaybackSettingsSecondaryText
            )
        }
    }
}

@Composable
private fun PlaybackSwitchCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color,
    enabled: Boolean = true
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 18.dp,
                    vertical = 16.dp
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
                        title,
                    fontSize = 17.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        if (enabled) {
                            Color.White
                        } else {
                            PlaybackSettingsSecondaryText
                                .copy(
                                    alpha = 0.62f
                                )
                        }
                )

                Spacer(
                    modifier =
                        Modifier.height(4.dp)
                )

                Text(
                    text =
                        description,
                    fontSize = 14.sp,
                    color =
                        PlaybackSettingsSecondaryText
                )
            }

            Switch(
                checked =
                    checked,
                onCheckedChange =
                    onCheckedChange,
                enabled =
                    enabled,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor =
                            Color.Black,
                        checkedTrackColor =
                            accentColor,
                        uncheckedThumbColor =
                            PlaybackSettingsSecondaryText,
                        uncheckedTrackColor =
                            Color(0xFF2A2A2A),
                        uncheckedBorderColor =
                            Color(0xFF4A4A4A)
                    )
            )
        }
    }
}

@Composable
private fun PlaybackModeOption(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(
                RoundedCornerShape(
                    16.dp
                )
            )
            .background(
                if (selected) {
                    accentColor
                } else {
                    Color(0xFF242424)
                }
            )
            .clickable {
                if (!selected) {
                    onClick()
                }
            }
            .padding(
                horizontal = 10.dp,
                vertical = 12.dp
            ),
        contentAlignment =
            Alignment.Center
    ) {
        Text(
            text =
                label,
            fontSize = 14.sp,
            fontWeight =
                FontWeight.Bold,
            color =
                if (selected) {
                    Color.Black
                } else {
                    Color.White
                },
            textAlign =
                TextAlign.Center
        )
    }
}

private fun repeatModeDescription(
    repeatMode: Int
): String {
    return when (repeatMode) {
        Player.REPEAT_MODE_ALL ->
            "The queue starts again after the final song."

        Player.REPEAT_MODE_ONE ->
            "The current song repeats until you change modes."

        else ->
            "Playback stops after the final queued song."
    }
}

private fun replayGainDescription(
    mode: ReplayGainMode
): String {
    return when (mode) {
        ReplayGainMode.TRACK ->
            "Normalize each song independently using its track ReplayGain value."

        ReplayGainMode.ALBUM ->
            "Preserve relative loudness within an album using album ReplayGain when available."

        ReplayGainMode.OFF ->
            "Play songs at their original level without ReplayGain normalization."
    }
}