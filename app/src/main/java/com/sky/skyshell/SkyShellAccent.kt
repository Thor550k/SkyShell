package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private const val APPEARANCE_PREFERENCES =
    "skyshell_appearance_preferences"

private const val ACCENT_CHOICE_KEY =
    "accent_choice"

private const val GLASS_STYLE_CHOICE_KEY =
    "glass_style_choice"

const val ACCENT_ICE =
    "ICE_BLUE"

const val ACCENT_GLACIER =
    "GLACIER"

const val ACCENT_FOREST =
    "FOREST_GREEN"

const val ACCENT_MEL_PURPLE =
    "MEL_PURPLE"

const val GLASS_STYLE_BLACK =
    "BLACK_GLASS"

const val GLASS_STYLE_SMOKY =
    "SMOKY_GRAY_GLASS"

val SkyShellGlacierBlue =
    Color(0xFF2B8CBA)

val SkyShellForestGreen =
    Color(0xFF3FAE6A)

val SkyShellMelPurple =
    Color(0xFFA970FF)

/*
 * Shared frosted-black-glass colors.
 *
 * These values are intentionally kept separate from the accent choice so the
 * app keeps its dark identity while borders and highlights follow whichever
 * accent SkyShell is currently using.
 */
data class SkyShellGlassColors(
    val surface: Color,
    val surfaceStrong: Color,
    val surfaceSoft: Color,
    val border: Color,
    val borderStrong: Color,
    val accentGlow: Color,
    val topHighlight: Color,
    val shadow: Color
)

fun skyShellGlassColors(
    accentColor: Color
): SkyShellGlassColors {
    return SkyShellGlassColors(
        surface =
            Color.Black.copy(
                alpha = 0.76f
            ),
        surfaceStrong =
            Color.Black.copy(
                alpha = 0.88f
            ),
        surfaceSoft =
            Color.Black.copy(
                alpha = 0.58f
            ),
        border =
            accentColor.copy(
                alpha = 0.34f
            ),
        borderStrong =
            accentColor.copy(
                alpha = 0.62f
            ),
        accentGlow =
            accentColor.copy(
                alpha = 0.16f
            ),
        topHighlight =
            Color.White.copy(
                alpha = 0.08f
            ),
        shadow =
            Color.Black.copy(
                alpha = 0.46f
            )
    )
}

data class SkyShellAccentState(
    val accentColor: Color,
    val selectedAccentName: String,
    val setAccent: (String) -> Unit,
    val selectedGlassStyleName: String =
        GLASS_STYLE_BLACK,
    val setGlassStyle: (String) -> Unit = {}
) {
    val glassColors: SkyShellGlassColors =
        skyShellGlassColors(
            accentColor
        )

    val usesSmokyGlass: Boolean
        get() =
            selectedGlassStyleName ==
                    GLASS_STYLE_SMOKY
}

val LocalSkyShellAccent =
    compositionLocalOf {
        SkyShellAccentState(
            accentColor =
                SkyShellIceBlue,
            selectedAccentName =
                ACCENT_ICE,
            setAccent = {},
            selectedGlassStyleName =
                GLASS_STYLE_BLACK,
            setGlassStyle = {}
        )
    }

@Composable
fun rememberSkyShellAccentState():
        SkyShellAccentState {
    val context =
        LocalContext.current

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                APPEARANCE_PREFERENCES,
                Context.MODE_PRIVATE
            )
        }

    var selectedAccentName by remember {
        mutableStateOf(
            normalizeAccentName(
                preferences.getString(
                    ACCENT_CHOICE_KEY,
                    ACCENT_ICE
                )
            )
        )
    }

    var selectedGlassStyleName by remember {
        mutableStateOf(
            normalizeGlassStyleName(
                preferences.getString(
                    GLASS_STYLE_CHOICE_KEY,
                    GLASS_STYLE_BLACK
                )
            )
        )
    }

    val accentColor =
        when (selectedAccentName) {
            ACCENT_GLACIER ->
                SkyShellGlacierBlue

            ACCENT_FOREST ->
                SkyShellForestGreen

            ACCENT_MEL_PURPLE ->
                SkyShellMelPurple

            else ->
                SkyShellIceBlue
        }

    return remember(
        accentColor,
        selectedAccentName,
        selectedGlassStyleName,
        preferences
    ) {
        SkyShellAccentState(
            accentColor =
                accentColor,
            selectedAccentName =
                selectedAccentName,
            setAccent = { newAccentName ->
                val safeAccentName =
                    normalizeAccentName(
                        newAccentName
                    )

                if (
                    safeAccentName !=
                    selectedAccentName
                ) {
                    selectedAccentName =
                        safeAccentName

                    preferences
                        .edit()
                        .putString(
                            ACCENT_CHOICE_KEY,
                            safeAccentName
                        )
                        .apply()
                }
            },
            selectedGlassStyleName =
                selectedGlassStyleName,
            setGlassStyle = { newGlassStyleName ->
                val safeGlassStyleName =
                    normalizeGlassStyleName(
                        newGlassStyleName
                    )

                if (
                    safeGlassStyleName !=
                    selectedGlassStyleName
                ) {
                    selectedGlassStyleName =
                        safeGlassStyleName

                    preferences
                        .edit()
                        .putString(
                            GLASS_STYLE_CHOICE_KEY,
                            safeGlassStyleName
                        )
                        .apply()
                }
            }
        )
    }
}

private fun normalizeAccentName(
    accentName: String?
): String {
    return when (accentName) {
        ACCENT_ICE ->
            ACCENT_ICE

        ACCENT_GLACIER ->
            ACCENT_GLACIER

        ACCENT_FOREST ->
            ACCENT_FOREST

        ACCENT_MEL_PURPLE ->
            ACCENT_MEL_PURPLE

        else ->
            ACCENT_ICE
    }
}

private fun normalizeGlassStyleName(
    glassStyleName: String?
): String {
    return when (glassStyleName) {
        GLASS_STYLE_BLACK ->
            GLASS_STYLE_BLACK

        GLASS_STYLE_SMOKY ->
            GLASS_STYLE_SMOKY

        else ->
            GLASS_STYLE_BLACK
    }
}