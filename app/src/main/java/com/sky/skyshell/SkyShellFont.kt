package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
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
    val setFont: (String) -> Unit,
    val vault: FontVault? = null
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
fun rememberSkyShellFontState(source: FontVault? = LocalFontVault.current):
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

    val vault = source ?: remember(preferences) {
        FontVault(preferences, java.io.File(context.noBackupFilesDir, "typefaces-v1"))
    }
    LaunchedEffect(vault) { vault.restore() }
    val selectedFontName = if (vault.active != null) vault.selected else normalizeFontName(vault.selected)
    val fontFamily = vault.active ?: when (selectedFontName) {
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

    return remember(fontFamily, selectedFontName, vault) {
        SkyShellFontState(fontFamily, selectedFontName, { vault.select(it) }, vault)
    }
}

internal fun normalizeFontName(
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
