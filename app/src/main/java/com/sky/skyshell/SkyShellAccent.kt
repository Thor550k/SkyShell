package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

const val ACCENT_NOVA_PURPLE = "NOVA_PURPLE"
private const val LEGACY_PURPLE = "MEL_PURPLE"

const val ACCENT_ISABELLA_RED = "ISABELLA_RED"

const val GLASS_STYLE_BLACK =
    "BLACK_GLASS"

const val GLASS_STYLE_SMOKY =
    "SMOKY_GRAY_GLASS"

val SkyShellGlacierBlue =
    Color(0xFF2B8CBA)

val SkyShellForestGreen =
    Color(0xFF3FAE6A)

val SkyShellNovaPurple =
    Color(0xFFA970FF)

val SkyShellIsabellaRed = Color(0xFFA6192E)

// Small text on glass needs more luminance than large titles on the page.
// Keep the red channel saturated instead of mixing the swatch with white.
internal fun Color.onGlass(smoky: Boolean): Color = if (this == SkyShellIsabellaRed) {
    if (smoky) Color(0xFFFF8070) else Color(0xFFEF4045)
} else this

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
    val baseColor: Color,
    val selectedAccentName: String,
    val setAccent: (String) -> Unit,
    val selectedGlassStyleName: String =
        GLASS_STYLE_BLACK,
    val setGlassStyle: (String) -> Unit = {},
    val store: AppearanceStore? = null,
    val derived: Boolean = selectedAccentName.startsWith(CUSTOM)
) {
    private val personal = if (derived) PersonalPalette(baseColor, usesSmokyGlass) else null
    val surfaceColor = personal?.surface ?: baseColor
    val accentColor = personal?.text ?: baseColor.onGlass(usesSmokyGlass)
    private val isIsabella = !derived && baseColor == SkyShellIsabellaRed
    val graphicColor = personal?.graphic ?: if (isIsabella) Color(0xFFC32636) else baseColor
    val headingColor = personal?.graphic ?: when {
        !isIsabella -> baseColor
        usesSmokyGlass -> Color(0xFFEF4045)
        else -> Color(0xFFE84045)
    }
    val controlColor = if (isIsabella && usesSmokyGlass) Color(0xFFFF524D) else headingColor
    val controlLabelColor = personal?.text ?: if (isIsabella && usesSmokyGlass) Color(0xFFFF6B60) else headingColor
    // A white album cover can lift smoky glass to #3F444B behind the artist.
    // Shade just the playback panel so its label can stay saturated.
    val shadePlaybackGlass = derived || isIsabella && usesSmokyGlass
    // The normal translucent white track is too close in luminance to red on smoky glass.
    val miniTrackColor = if (isIsabella && usesSmokyGlass) Color(0xFF303030)
        else Color.White.copy(alpha = 0.12f)
    val onBaseColor = personal?.ink ?: if (isIsabella) Color.White else Color.Black
    val glassColors: SkyShellGlassColors =
        skyShellGlassColors(
            baseColor
        )

    val usesSmokyGlass: Boolean
        get() =
            selectedGlassStyleName ==
                    GLASS_STYLE_SMOKY
}

val LocalSkyShellAccent =
    compositionLocalOf {
        SkyShellAccentState(
            baseColor =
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
fun rememberSkyShellAccentState(source: android.content.SharedPreferences? = null): SkyShellAccentState {
    val context = LocalContext.current
    val preferences = source ?: remember(context) {
        context.getSharedPreferences(APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
    }
    val store = remember(preferences) {
        val looks = source ?: context.getSharedPreferences("skyshell_local_looks_v1", Context.MODE_PRIVATE)
        AppearanceStore(preferences, looks)
    }
    fun safe(id: String?) = if (id != null && id in store.colors) id else normalizeAccentName(id)
    var requested by remember(preferences) {
        mutableStateOf(safe(preferences.getString(ACCENT_CHOICE_KEY, ACCENT_ICE)))
    }
    val selectedAccentName = safe(requested)
    // Render the legacy choice immediately. Only migrate that exact value, and
    // recheck the preference after composition in case another choice was made.
    LaunchedEffect(preferences) {
        if (preferences.getString(ACCENT_CHOICE_KEY, null) == LEGACY_PURPLE) {
            preferences.edit().putString(ACCENT_CHOICE_KEY, ACCENT_NOVA_PURPLE).apply()
        }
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
        store.colors[selectedAccentName]?.let { rgb(it.hex) } ?: when (selectedAccentName) {
            ACCENT_GLACIER ->
                SkyShellGlacierBlue

            ACCENT_FOREST ->
                SkyShellForestGreen

            ACCENT_NOVA_PURPLE -> SkyShellNovaPurple
            ACCENT_ISABELLA_RED -> SkyShellIsabellaRed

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
            store = store,
            baseColor =
                accentColor,
            selectedAccentName =
                selectedAccentName,
            setAccent = { newAccentName ->
                val safeAccentName =
                    safe(newAccentName)

                if (
                    safeAccentName !=
                    selectedAccentName
                ) {
                    requested = safeAccentName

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

        LEGACY_PURPLE, ACCENT_NOVA_PURPLE -> ACCENT_NOVA_PURPLE
        ACCENT_ISABELLA_RED -> ACCENT_ISABELLA_RED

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
