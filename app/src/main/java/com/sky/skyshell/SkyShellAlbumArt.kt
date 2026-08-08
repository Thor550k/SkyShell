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
                RoundedCornerShape(18.dp),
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
                preferences.getString(
                    ALBUM_ART_SHAPE_KEY,
                    ALBUM_ART_ROUNDED
                ) ?: ALBUM_ART_ROUNDED
            )
        }

    val selectedSizeState =
        remember {
            mutableStateOf(
                preferences.getString(
                    ALBUM_ART_SIZE_KEY,
                    ALBUM_ART_MEDIUM
                ) ?: ALBUM_ART_MEDIUM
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
                RoundedCornerShape(
                    ZeroCornerSize
                )

            ALBUM_ART_CIRCLE ->
                CircleShape

            else ->
                RoundedCornerShape(
                    18.dp
                )
        }

    return SkyShellAlbumArtState(
        artworkShape =
            artworkShape,
        selectedShapeName =
            selectedShapeName,
        selectedSizeName =
            selectedSizeName,
        isBorderEnabled =
            isBorderEnabled,
        setShape = { newShapeName ->
            selectedShapeState.value =
                newShapeName

            preferences
                .edit()
                .putString(
                    ALBUM_ART_SHAPE_KEY,
                    newShapeName
                )
                .apply()
        },
        setSize = { newSizeName ->
            selectedSizeState.value =
                newSizeName

            preferences
                .edit()
                .putString(
                    ALBUM_ART_SIZE_KEY,
                    newSizeName
                )
                .apply()
        },
        setBorderEnabled = { enabled ->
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
    )
}