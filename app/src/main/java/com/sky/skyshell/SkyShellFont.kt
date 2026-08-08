package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.sky.skyshell.R

private const val FONT_PREFERENCES =
    "skyshell_font_preferences"

private const val FONT_CHOICE_KEY =
    "font_choice"

private const val FONT_SYSTEM =
    "SYSTEM"

private const val FONT_SERIF =
    "SERIF"

private const val FONT_MONOSPACE =
    "MONOSPACE"

private const val FONT_CURSIVE =
    "CURSIVE"

private const val FONT_INTER =
    "INTER"

private val InterFontFamily =
    FontFamily(
        Font(
            resId =
                R.font.inter_variable,
            weight =
                FontWeight.Normal
        ),
        Font(
            resId =
                R.font.inter_variable,
            weight =
                FontWeight.Medium
        ),
        Font(
            resId =
                R.font.inter_variable,
            weight =
                FontWeight.SemiBold
        ),
        Font(
            resId =
                R.font.inter_variable,
            weight =
                FontWeight.Bold
        )
    )

data class SkyShellFontState(
    val fontFamily: FontFamily,
    val selectedFontName: String,
    val setFont: (String) -> Unit
)

val LocalSkyShellFont =
    compositionLocalOf {
        SkyShellFontState(
            fontFamily =
                FontFamily.Default,
            selectedFontName =
                FONT_SYSTEM,
            setFont = {}
        )
    }

@Composable
fun rememberSkyShellFontState():
        SkyShellFontState {
    val context =
        LocalContext.current

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                FONT_PREFERENCES,
                Context.MODE_PRIVATE
            )
        }

    val selectedFontState =
        remember {
            mutableStateOf(
                normalizeFontName(
                    preferences.getString(
                        FONT_CHOICE_KEY,
                        FONT_SYSTEM
                    )
                )
            )
        }

    val selectedFontName =
        selectedFontState.value

    val fontFamily =
        when (selectedFontName) {
            FONT_SERIF ->
                FontFamily.Serif

            FONT_MONOSPACE ->
                FontFamily.Monospace

            FONT_CURSIVE ->
                FontFamily.Cursive

            FONT_INTER ->
                InterFontFamily

            else ->
                FontFamily.Default
        }

    return remember(
        fontFamily,
        selectedFontName,
        preferences
    ) {
        SkyShellFontState(
            fontFamily =
                fontFamily,
            selectedFontName =
                selectedFontName,
            setFont = { newFontName ->
                val safeFontName =
                    normalizeFontName(
                        newFontName
                    )

                if (
                    safeFontName !=
                    selectedFontState.value
                ) {
                    selectedFontState.value =
                        safeFontName

                    preferences
                        .edit()
                        .putString(
                            FONT_CHOICE_KEY,
                            safeFontName
                        )
                        .apply()
                }
            }
        )
    }
}

private fun normalizeFontName(
    fontName: String?
): String {
    return when (fontName) {
        FONT_SYSTEM ->
            FONT_SYSTEM

        FONT_SERIF ->
            FONT_SERIF

        FONT_MONOSPACE ->
            FONT_MONOSPACE

        FONT_CURSIVE ->
            FONT_CURSIVE

        FONT_INTER ->
            FONT_INTER

        else ->
            FONT_SYSTEM
    }
}