package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private const val ANIMATION_PREFERENCES =
    "skyshell_animation_preferences"

private const val SCREEN_ANIMATION_KEY =
    "screen_animation"

private const val TAB_ANIMATION_KEY =
    "tab_animation"

private const val SONG_ANIMATION_KEY =
    "song_animation"

private const val MOTION_SPEED_KEY =
    "motion_speed"

private const val REDUCE_MOTION_KEY =
    "reduce_motion"

enum class ScreenAnimationChoice(
    val storedName: String
) {
    SKY_SHELL_FLOW(
        storedName = "SKY_SHELL_FLOW"
    ),

    FADE(
        storedName = "FADE"
    ),

    SLIDE(
        storedName = "SLIDE"
    ),

    ZOOM(
        storedName = "ZOOM"
    ),

    NONE(
        storedName = "NONE"
    );

    companion object {
        fun fromStoredName(
            storedName: String?
        ): ScreenAnimationChoice {
            return entries
                .firstOrNull { choice ->
                    choice.storedName ==
                            storedName
                }
                ?: SKY_SHELL_FLOW
        }
    }
}

enum class TabAnimationChoice(
    val storedName: String
) {
    SKY_SHELL_FLOW(
        storedName = "SKY_SHELL_FLOW"
    ),

    CROSSFADE(
        storedName = "CROSSFADE"
    ),

    HORIZONTAL_SLIDE(
        storedName = "HORIZONTAL_SLIDE"
    ),

    DIRECTIONAL_DROP(
        storedName = "DIRECTIONAL_DROP"
    ),

    SOFT_ZOOM(
        storedName = "SOFT_ZOOM"
    ),

    NONE(
        storedName = "NONE"
    );

    companion object {
        fun fromStoredName(
            storedName: String?
        ): TabAnimationChoice {
            return entries
                .firstOrNull { choice ->
                    choice.storedName ==
                            storedName
                }
                ?: DIRECTIONAL_DROP
        }
    }
}

enum class SongAnimationChoice(
    val storedName: String
) {
    CROSSFADE(
        storedName = "CROSSFADE"
    ),

    SLIDE_UP(
        storedName = "SLIDE_UP"
    ),

    SOFT_ZOOM(
        storedName = "SOFT_ZOOM"
    ),

    NONE(
        storedName = "NONE"
    );

    companion object {
        fun fromStoredName(
            storedName: String?
        ): SongAnimationChoice {
            return entries
                .firstOrNull { choice ->
                    choice.storedName ==
                            storedName
                }
                ?: CROSSFADE
        }
    }
}

enum class MotionSpeedChoice(
    val storedName: String,
    val durationMillis: Int
) {
    RELAXED(
        storedName = "RELAXED",
        durationMillis = 420
    ),

    NORMAL(
        storedName = "NORMAL",
        durationMillis = 300
    ),

    SNAPPY(
        storedName = "SNAPPY",
        durationMillis = 180
    );

    companion object {
        fun fromStoredName(
            storedName: String?
        ): MotionSpeedChoice {
            return entries
                .firstOrNull { choice ->
                    choice.storedName ==
                            storedName
                }
                ?: NORMAL
        }
    }
}

data class SkyShellAnimationState(
    val screenAnimation:
    ScreenAnimationChoice,
    val tabAnimation:
    TabAnimationChoice,
    val songAnimation:
    SongAnimationChoice,
    val motionSpeed:
    MotionSpeedChoice,
    val reduceMotion: Boolean,
    val setScreenAnimation:
        (ScreenAnimationChoice) -> Unit,
    val setTabAnimation:
        (TabAnimationChoice) -> Unit,
    val setSongAnimation:
        (SongAnimationChoice) -> Unit,
    val setMotionSpeed:
        (MotionSpeedChoice) -> Unit,
    val setReduceMotion:
        (Boolean) -> Unit
) {
    val effectiveScreenAnimation:
            ScreenAnimationChoice
        get() {
            if (
                screenAnimation ==
                ScreenAnimationChoice.NONE
            ) {
                return ScreenAnimationChoice.NONE
            }

            return if (reduceMotion) {
                ScreenAnimationChoice.FADE
            } else {
                screenAnimation
            }
        }

    val effectiveTabAnimation:
            TabAnimationChoice
        get() {
            if (
                tabAnimation ==
                TabAnimationChoice.NONE
            ) {
                return TabAnimationChoice.NONE
            }

            return if (reduceMotion) {
                TabAnimationChoice.CROSSFADE
            } else {
                tabAnimation
            }
        }

    val effectiveSongAnimation:
            SongAnimationChoice
        get() {
            if (
                songAnimation ==
                SongAnimationChoice.NONE
            ) {
                return SongAnimationChoice.NONE
            }

            return if (reduceMotion) {
                SongAnimationChoice.CROSSFADE
            } else {
                songAnimation
            }
        }

    val durationMillis: Int
        get() =
            if (reduceMotion) {
                MotionSpeedChoice.SNAPPY
                    .durationMillis
            } else {
                motionSpeed.durationMillis
            }
}

val LocalSkyShellAnimation =
    compositionLocalOf {
        SkyShellAnimationState(
            screenAnimation =
                ScreenAnimationChoice
                    .SKY_SHELL_FLOW,
            tabAnimation =
                TabAnimationChoice
                    .DIRECTIONAL_DROP,
            songAnimation =
                SongAnimationChoice
                    .CROSSFADE,
            motionSpeed =
                MotionSpeedChoice.NORMAL,
            reduceMotion = false,
            setScreenAnimation = {},
            setTabAnimation = {},
            setSongAnimation = {},
            setMotionSpeed = {},
            setReduceMotion = {}
        )
    }

@Composable
fun rememberSkyShellAnimationState():
        SkyShellAnimationState {
    val context =
        LocalContext.current

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                ANIMATION_PREFERENCES,
                Context.MODE_PRIVATE
            )
        }

    val screenAnimationState =
        remember {
            mutableStateOf(
                ScreenAnimationChoice
                    .fromStoredName(
                        preferences.getString(
                            SCREEN_ANIMATION_KEY,
                            ScreenAnimationChoice
                                .SKY_SHELL_FLOW
                                .storedName
                        )
                    )
            )
        }

    val tabAnimationState =
        remember {
            mutableStateOf(
                TabAnimationChoice
                    .fromStoredName(
                        preferences.getString(
                            TAB_ANIMATION_KEY,
                            TabAnimationChoice
                                .DIRECTIONAL_DROP
                                .storedName
                        )
                    )
            )
        }

    val songAnimationState =
        remember {
            mutableStateOf(
                SongAnimationChoice
                    .fromStoredName(
                        preferences.getString(
                            SONG_ANIMATION_KEY,
                            SongAnimationChoice
                                .CROSSFADE
                                .storedName
                        )
                    )
            )
        }

    val motionSpeedState =
        remember {
            mutableStateOf(
                MotionSpeedChoice
                    .fromStoredName(
                        preferences.getString(
                            MOTION_SPEED_KEY,
                            MotionSpeedChoice
                                .NORMAL
                                .storedName
                        )
                    )
            )
        }

    val reduceMotionState =
        remember {
            mutableStateOf(
                preferences.getBoolean(
                    REDUCE_MOTION_KEY,
                    false
                )
            )
        }

    val screenAnimation =
        screenAnimationState.value

    val tabAnimation =
        tabAnimationState.value

    val songAnimation =
        songAnimationState.value

    val motionSpeed =
        motionSpeedState.value

    val reduceMotion =
        reduceMotionState.value

    return remember(
        screenAnimation,
        tabAnimation,
        songAnimation,
        motionSpeed,
        reduceMotion,
        preferences
    ) {
        SkyShellAnimationState(
            screenAnimation =
                screenAnimation,
            tabAnimation =
                tabAnimation,
            songAnimation =
                songAnimation,
            motionSpeed =
                motionSpeed,
            reduceMotion =
                reduceMotion,
            setScreenAnimation = {
                    newChoice ->
                if (
                    newChoice !=
                    screenAnimationState.value
                ) {
                    screenAnimationState.value =
                        newChoice

                    preferences
                        .edit()
                        .putString(
                            SCREEN_ANIMATION_KEY,
                            newChoice.storedName
                        )
                        .apply()
                }
            },
            setTabAnimation = {
                    newChoice ->
                if (
                    newChoice !=
                    tabAnimationState.value
                ) {
                    tabAnimationState.value =
                        newChoice

                    preferences
                        .edit()
                        .putString(
                            TAB_ANIMATION_KEY,
                            newChoice.storedName
                        )
                        .apply()
                }
            },
            setSongAnimation = {
                    newChoice ->
                if (
                    newChoice !=
                    songAnimationState.value
                ) {
                    songAnimationState.value =
                        newChoice

                    preferences
                        .edit()
                        .putString(
                            SONG_ANIMATION_KEY,
                            newChoice.storedName
                        )
                        .apply()
                }
            },
            setMotionSpeed = {
                    newChoice ->
                if (
                    newChoice !=
                    motionSpeedState.value
                ) {
                    motionSpeedState.value =
                        newChoice

                    preferences
                        .edit()
                        .putString(
                            MOTION_SPEED_KEY,
                            newChoice.storedName
                        )
                        .apply()
                }
            },
            setReduceMotion = {
                    newReduceMotion ->
                if (
                    newReduceMotion !=
                    reduceMotionState.value
                ) {
                    reduceMotionState.value =
                        newReduceMotion

                    preferences
                        .edit()
                        .putBoolean(
                            REDUCE_MOTION_KEY,
                            newReduceMotion
                        )
                        .apply()
                }
            }
        )
    }
}