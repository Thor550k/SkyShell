package com.sky.skyshell

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellAlbumArt
import com.sky.skyshell.ui.theme.skyShellGlass

private val AlbumArtScreenBackground =
    Color.Black

private val AlbumArtPreviewBackground =
    Color(0xFF242424)

private val AlbumArtSecondaryText =
    Color(0xFFB8B8B8)

private enum class AlbumArtShapeChoice(
    val storedName: String,
    val displayName: String,
    val description: String,
    val previewShape: Shape
) {
    ROUNDED(
        storedName = "ROUNDED",
        displayName = "Rounded",
        description =
            "Soft rounded corners",
        previewShape =
            RoundedCornerShape(18.dp)
    ),

    SQUARE(
        storedName = "SQUARE",
        displayName = "Square",
        description =
            "Sharp corners with no rounding",
        previewShape =
            RoundedCornerShape(
                ZeroCornerSize
            )
    ),

    CIRCLE(
        storedName = "CIRCLE",
        displayName = "Circle",
        description =
            "Crops artwork into a circular shape",
        previewShape =
            CircleShape
    )
}

private enum class AlbumArtSizeChoice(
    val storedName: String,
    val displayName: String,
    val description: String
) {
    SMALL(
        storedName = "SMALL",
        displayName = "Small",
        description =
            "Keeps artwork compact and leaves more room for controls"
    ),

    MEDIUM(
        storedName = "MEDIUM",
        displayName = "Medium",
        description =
            "Balanced artwork size for everyday use"
    ),

    LARGE(
        storedName = "LARGE",
        displayName = "Large",
        description =
            "Makes album artwork the main visual focus"
    )
}

@Composable
fun AlbumArtScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val albumArtState =
        LocalSkyShellAlbumArt.current

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val albumArtScreenBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AlbumArtScreenBackground
        }

    val selectedShape =
        AlbumArtShapeChoice.entries
            .firstOrNull { choice ->
                choice.storedName ==
                        albumArtState.selectedShapeName
            }
            ?: AlbumArtShapeChoice.ROUNDED

    val selectedSize =
        AlbumArtSizeChoice.entries
            .firstOrNull { choice ->
                choice.storedName ==
                        albumArtState.selectedSizeName
            }
            ?: AlbumArtSizeChoice.MEDIUM

    val targetPreviewSize =
        when (selectedSize) {
            AlbumArtSizeChoice.SMALL ->
                72.dp

            AlbumArtSizeChoice.MEDIUM ->
                104.dp

            AlbumArtSizeChoice.LARGE ->
                136.dp
        }

    val animatedPreviewSize by
    animateDpAsState(
        targetValue =
            targetPreviewSize,
        animationSpec =
            tween(
                durationMillis = 420
            ),
        label =
            "AlbumArtPreviewSize"
    )

    val targetCornerRadius =
        when (selectedShape) {
            AlbumArtShapeChoice.SQUARE ->
                0.dp

            AlbumArtShapeChoice.ROUNDED ->
                18.dp

            AlbumArtShapeChoice.CIRCLE ->
                targetPreviewSize / 2
        }

    val animatedCornerRadius by
    animateDpAsState(
        targetValue =
            targetCornerRadius,
        animationSpec =
            tween(
                durationMillis = 420
            ),
        label =
            "AlbumArtPreviewCorners"
    )

    val animatedPreviewShape =
        RoundedCornerShape(
            animatedCornerRadius
        )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                albumArtScreenBackground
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
                color =
                    accentColor,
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
                    text = "Album Art",
                    fontSize = 34.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor
                )

                Text(
                    text =
                        "Choose how artwork is displayed",
                    fontSize = 15.sp,
                    color =
                        AlbumArtSecondaryText
                )
            }
        }

        Spacer(
            modifier =
                Modifier.height(22.dp)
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
                key = "live_preview"
            ) {
                AlbumArtLivePreview(
                    previewSize =
                        animatedPreviewSize,
                    artworkShape =
                        animatedPreviewShape,
                    accentColor =
                        accentColor,
                    borderEnabled =
                        albumArtState.isBorderEnabled,
                    selectedShape =
                        selectedShape.displayName,
                    selectedSize =
                        selectedSize.displayName
                )
            }

            item(
                key = "border_title"
            ) {
                Spacer(
                    modifier =
                        Modifier.height(8.dp)
                )

                AlbumArtSectionTitle(
                    text =
                        "Artwork Border"
                )
            }

            item(
                key = "border_toggle"
            ) {
                AlbumArtBorderCard(
                    enabled =
                        albumArtState.isBorderEnabled,
                    selectedCardColor =
                        accentColor.copy(
                            alpha = 0.12f
                        ),
                    accentColor =
                        accentColor,
                    artworkShape =
                        albumArtState.artworkShape,
                    onEnabledChange = { enabled ->
                        albumArtState.setBorderEnabled(
                            enabled
                        )
                    }
                )
            }

            item(
                key = "shape_title"
            ) {
                Spacer(
                    modifier =
                        Modifier.height(8.dp)
                )

                AlbumArtSectionTitle(
                    text =
                        "Artwork Shape"
                )
            }

            items(
                items =
                    AlbumArtShapeChoice.entries,
                key = { choice ->
                    "shape_${choice.storedName}"
                }
            ) { choice ->
                AlbumArtShapeCard(
                    choice =
                        choice,
                    selected =
                        choice == selectedShape,
                    selectedCardColor =
                        accentColor.copy(
                            alpha = 0.12f
                        ),
                    accentColor =
                        accentColor,
                    borderEnabled =
                        albumArtState.isBorderEnabled,
                    onClick = {
                        albumArtState.setShape(
                            choice.storedName
                        )
                    }
                )
            }

            item(
                key = "size_title"
            ) {
                Spacer(
                    modifier =
                        Modifier.height(8.dp)
                )

                AlbumArtSectionTitle(
                    text =
                        "Artwork Size"
                )
            }

            items(
                items =
                    AlbumArtSizeChoice.entries,
                key = { choice ->
                    "size_${choice.storedName}"
                }
            ) { choice ->
                AlbumArtSizeCard(
                    choice =
                        choice,
                    selected =
                        choice == selectedSize,
                    selectedCardColor =
                        accentColor.copy(
                            alpha = 0.12f
                        ),
                    accentColor =
                        accentColor,
                    artworkShape =
                        albumArtState.artworkShape,
                    borderEnabled =
                        albumArtState.isBorderEnabled,
                    onClick = {
                        albumArtState.setSize(
                            choice.storedName
                        )
                    }
                )
            }

            item(
                key = "bottom_space"
            ) {
                Spacer(
                    modifier =
                        Modifier.height(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AlbumArtLivePreview(
    previewSize: Dp,
    artworkShape: Shape,
    accentColor: Color,
    borderEnabled: Boolean,
    selectedShape: String,
    selectedSize: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 16.dp
                ),
            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {
            Text(
                text = "Live Preview",
                fontSize = 16.sp,
                fontWeight =
                    FontWeight.Bold,
                color =
                    Color.White
            )

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )

            Box(
                modifier =
                    Modifier.size(144.dp),
                contentAlignment =
                    Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(
                            previewSize
                        )
                        .background(
                            color =
                                AlbumArtPreviewBackground,
                            shape =
                                artworkShape
                        )
                        .albumArtBorder(
                            enabled =
                                borderEnabled,
                            color =
                                LocalSkyShellAccent.current.graphicColor,
                            shape =
                                artworkShape,
                            width =
                                3.dp
                        ),
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text = "♪",
                        fontSize =
                            when {
                                previewSize <= 80.dp ->
                                    28.sp

                                previewSize >= 128.dp ->
                                    52.sp

                                else ->
                                    40.sp
                            },
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(10.dp)
            )

            Text(
                text =
                    "$selectedShape • $selectedSize • " +
                            if (borderEnabled) {
                                "Border On"
                            } else {
                                "Border Off"
                            },
                fontSize = 14.sp,
                color =
                    AlbumArtSecondaryText
            )
        }
    }
}

@Composable
private fun AlbumArtSectionTitle(
    text: String
) {
    Text(
        text =
            text,
        fontSize = 16.sp,
        fontWeight =
            FontWeight.Bold,
        color =
            Color.White,
        modifier =
            Modifier.padding(
                bottom = 2.dp
            )
    )
}

@Composable
private fun AlbumArtBorderCard(
    enabled: Boolean,
    selectedCardColor: Color,
    accentColor: Color,
    artworkShape: Shape,
    onEnabledChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (enabled) {
                        selectedCardColor
                    } else {
                        Color.Transparent
                    },
                shape =
                    RoundedCornerShape(12.dp)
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
            Box(
                modifier =
                    Modifier.size(56.dp),
                contentAlignment =
                    Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color =
                                AlbumArtPreviewBackground,
                            shape =
                                artworkShape
                        )
                        .albumArtBorder(
                            enabled =
                                enabled,
                            color =
                                LocalSkyShellAccent.current.graphicColor,
                            shape =
                                artworkShape,
                            width =
                                2.dp
                        ),
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text = "♪",
                        fontSize = 21.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp
                    )
            ) {
                Text(
                    text =
                        "Theme Border",
                    fontSize = 17.sp,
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
                        if (enabled) {
                            "Uses the current theme color • Enabled"
                        } else {
                            "Adds a theme-colored outline around artwork"
                        },
                    fontSize = 14.sp,
                    color =
                        AlbumArtSecondaryText
                )
            }

            Switch(
                checked =
                    enabled,
                onCheckedChange =
                    onEnabledChange,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor =
                            Color.Black,
                        checkedTrackColor =
                            accentColor,
                        uncheckedThumbColor =
                            AlbumArtSecondaryText,
                        uncheckedTrackColor =
                            AlbumArtPreviewBackground
                    )
            )
        }
    }
}

@Composable
private fun AlbumArtShapeCard(
    choice: AlbumArtShapeChoice,
    selected: Boolean,
    selectedCardColor: Color,
    accentColor: Color,
    borderEnabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (selected) {
                        selectedCardColor
                    } else {
                        Color.Transparent
                    },
                shape =
                    RoundedCornerShape(12.dp)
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
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .background(
                        color =
                            AlbumArtPreviewBackground,
                        shape =
                            choice.previewShape
                    )
                    .albumArtBorder(
                        enabled =
                            borderEnabled,
                        color =
                            LocalSkyShellAccent.current.graphicColor,
                        shape =
                            choice.previewShape,
                        width =
                            2.dp
                    ),
                contentAlignment =
                    Alignment.Center
            ) {
                Text(
                    text = "♪",
                    fontSize = 22.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp
                    )
            ) {
                Text(
                    text =
                        choice.displayName,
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
                            "${choice.description} • Selected"
                        } else {
                            choice.description
                        },
                    fontSize = 14.sp,
                    color =
                        AlbumArtSecondaryText
                )
            }

            RadioButton(
                selected =
                    selected,
                onClick =
                    onClick,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor =
                            accentColor,
                        unselectedColor =
                            AlbumArtSecondaryText
                    )
            )
        }
    }
}

@Composable
private fun AlbumArtSizeCard(
    choice: AlbumArtSizeChoice,
    selected: Boolean,
    selectedCardColor: Color,
    accentColor: Color,
    artworkShape: Shape,
    borderEnabled: Boolean,
    onClick: () -> Unit
) {
    val previewSize =
        when (choice) {
            AlbumArtSizeChoice.SMALL ->
                34.dp

            AlbumArtSizeChoice.MEDIUM ->
                44.dp

            AlbumArtSizeChoice.LARGE ->
                54.dp
        }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skyShellGlass()
            .background(
                color =
                    if (selected) {
                        selectedCardColor
                    } else {
                        Color.Transparent
                    },
                shape =
                    RoundedCornerShape(12.dp)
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
            Box(
                modifier =
                    Modifier.size(56.dp),
                contentAlignment =
                    Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(
                            previewSize
                        )
                        .background(
                            color =
                                AlbumArtPreviewBackground,
                            shape =
                                artworkShape
                        )
                        .albumArtBorder(
                            enabled =
                                borderEnabled,
                            color =
                                LocalSkyShellAccent.current.graphicColor,
                            shape =
                                artworkShape,
                            width =
                                2.dp
                        ),
                    contentAlignment =
                        Alignment.Center
                ) {
                    Text(
                        text = "♪",
                        fontSize =
                            when (choice) {
                                AlbumArtSizeChoice.SMALL ->
                                    16.sp

                                AlbumArtSizeChoice.MEDIUM ->
                                    20.sp

                                AlbumArtSizeChoice.LARGE ->
                                    24.sp
                            },
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 14.dp
                    )
            ) {
                Text(
                    text =
                        choice.displayName,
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
                            "${choice.description} • Selected"
                        } else {
                            choice.description
                        },
                    fontSize = 14.sp,
                    color =
                        AlbumArtSecondaryText
                )
            }

            RadioButton(
                selected =
                    selected,
                onClick =
                    onClick,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor =
                            accentColor,
                        unselectedColor =
                            AlbumArtSecondaryText
                    )
            )
        }
    }
}

private fun Modifier.albumArtBorder(
    enabled: Boolean,
    color: Color,
    shape: Shape,
    width: Dp
): Modifier {
    return if (enabled) {
        border(
            width =
                width,
            color =
                color,
            shape =
                shape
        )
    } else {
        this
    }
}
