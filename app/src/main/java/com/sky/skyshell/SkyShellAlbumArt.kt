package com.sky.skyshell.ui.theme

import android.content.Context
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val ALBUM_ART_PREFERENCES =
    "skyshell_album_art_preferences"

private const val ALBUM_ART_SHAPE_KEY =
    "album_art_shape"

private const val ALBUM_ART_SIZE_KEY =
    "album_art_size"

private const val ALBUM_ART_BORDER_ENABLED_KEY =
    "album_art_border_enabled"

private const val ALBUM_ART_ROUNDED =
    "ROUNDED"

private const val ALBUM_ART_SQUARE =
    "SQUARE"

private const val ALBUM_ART_CIRCLE =
    "CIRCLE"

private const val ALBUM_ART_SMALL =
    "SMALL"

private const val ALBUM_ART_MEDIUM =
    "MEDIUM"

private const val ALBUM_ART_LARGE =
    "LARGE"

private val RoundedAlbumArtShape =
    RoundedCornerShape(
        18.dp
    )

private val SquareAlbumArtShape =
    RoundedCornerShape(
        ZeroCornerSize
    )

data class SkyShellAlbumArtState(
    val artworkShape: Shape,
    val selectedShapeName: String,
    val selectedSizeName: String,
    val isBorderEnabled: Boolean,
    val setShape: (String) -> Unit,
    val setSize: (String) -> Unit,
    val setBorderEnabled: (Boolean) -> Unit
)

val LocalSkyShellAlbumArt =
    compositionLocalOf {
        SkyShellAlbumArtState(
            artworkShape =
                RoundedAlbumArtShape,
            selectedShapeName =
                ALBUM_ART_ROUNDED,
            selectedSizeName =
                ALBUM_ART_MEDIUM,
            isBorderEnabled =
                false,
            setShape = {},
            setSize = {},
            setBorderEnabled = {}
        )
    }

@Composable
fun rememberSkyShellAlbumArtState():
        SkyShellAlbumArtState {
    val context =
        LocalContext.current

    val preferences =
        remember(context) {
            context.getSharedPreferences(
                ALBUM_ART_PREFERENCES,
                Context.MODE_PRIVATE
            )
        }

    val selectedShapeState =
        remember {
            mutableStateOf(
                normalizeAlbumArtShapeName(
                    preferences.getString(
                        ALBUM_ART_SHAPE_KEY,
                        ALBUM_ART_ROUNDED
                    )
                )
            )
        }

    val selectedSizeState =
        remember {
            mutableStateOf(
                normalizeAlbumArtSizeName(
                    preferences.getString(
                        ALBUM_ART_SIZE_KEY,
                        ALBUM_ART_MEDIUM
                    )
                )
            )
        }

    val borderEnabledState =
        remember {
            mutableStateOf(
                preferences.getBoolean(
                    ALBUM_ART_BORDER_ENABLED_KEY,
                    false
                )
            )
        }

    val selectedShapeName =
        selectedShapeState.value

    val selectedSizeName =
        selectedSizeState.value

    val isBorderEnabled =
        borderEnabledState.value

    val artworkShape =
        when (selectedShapeName) {
            ALBUM_ART_SQUARE ->
                SquareAlbumArtShape

            ALBUM_ART_CIRCLE ->
                CircleShape

            else ->
                RoundedAlbumArtShape
        }

    return remember(
        artworkShape,
        selectedShapeName,
        selectedSizeName,
        isBorderEnabled,
        preferences
    ) {
        SkyShellAlbumArtState(
            artworkShape =
                artworkShape,
            selectedShapeName =
                selectedShapeName,
            selectedSizeName =
                selectedSizeName,
            isBorderEnabled =
                isBorderEnabled,
            setShape = { newShapeName ->
                val safeShapeName =
                    normalizeAlbumArtShapeName(
                        newShapeName
                    )

                if (
                    safeShapeName !=
                    selectedShapeState.value
                ) {
                    selectedShapeState.value =
                        safeShapeName

                    preferences
                        .edit()
                        .putString(
                            ALBUM_ART_SHAPE_KEY,
                            safeShapeName
                        )
                        .apply()
                }
            },
            setSize = { newSizeName ->
                val safeSizeName =
                    normalizeAlbumArtSizeName(
                        newSizeName
                    )

                if (
                    safeSizeName !=
                    selectedSizeState.value
                ) {
                    selectedSizeState.value =
                        safeSizeName

                    preferences
                        .edit()
                        .putString(
                            ALBUM_ART_SIZE_KEY,
                            safeSizeName
                        )
                        .apply()
                }
            },
            setBorderEnabled = { enabled ->
                if (
                    enabled !=
                    borderEnabledState.value
                ) {
                    borderEnabledState.value =
                        enabled

                    preferences
                        .edit()
                        .putBoolean(
                            ALBUM_ART_BORDER_ENABLED_KEY,
                            enabled
                        )
                        .apply()
                }
            }
        )
    }
}

private fun normalizeAlbumArtShapeName(
    shapeName: String?
): String {
    return when (shapeName) {
        ALBUM_ART_ROUNDED ->
            ALBUM_ART_ROUNDED

        ALBUM_ART_SQUARE ->
            ALBUM_ART_SQUARE

        ALBUM_ART_CIRCLE ->
            ALBUM_ART_CIRCLE

        else ->
            ALBUM_ART_ROUNDED
    }
}

private fun normalizeAlbumArtSizeName(
    sizeName: String?
): String {
    return when (sizeName) {
        ALBUM_ART_SMALL ->
            ALBUM_ART_SMALL

        ALBUM_ART_MEDIUM ->
            ALBUM_ART_MEDIUM

        ALBUM_ART_LARGE ->
            ALBUM_ART_LARGE

        else ->
            ALBUM_ART_MEDIUM
    }
}