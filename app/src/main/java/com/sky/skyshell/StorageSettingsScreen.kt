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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private val StorageSettingsBackground =
    Color.Black

private val StorageSettingsSecondaryText =
    Color(0xFFB8B8B8)

private val StorageUsageTrack =
    Color(0xFF2A2A2A)

@Composable
fun StorageSettingsScreen(
    modifier: Modifier = Modifier,
    artworkItemCount: Int,
    artworkCurrentSizeKilobytes: Int,
    artworkMaxSizeKilobytes: Int,
    onRefreshStats: () -> Unit,
    onClearArtworkCache: () -> Unit,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val storageSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            StorageSettingsBackground
        }

    LaunchedEffect(Unit) {
        onRefreshStats()
    }

    val safeCurrentSize =
        artworkCurrentSizeKilobytes
            .coerceAtLeast(0)

    val safeMaxSize =
        artworkMaxSizeKilobytes
            .coerceAtLeast(0)

    val usageFraction =
        if (safeMaxSize > 0) {
            (
                    safeCurrentSize.toFloat() /
                            safeMaxSize.toFloat()
                    ).coerceIn(
                    0f,
                    1f
                )
        } else {
            0f
        }

    val cacheHasItems =
        artworkItemCount > 0 ||
                safeCurrentSize > 0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                storageSettingsBackground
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
            key = "storage_settings_header"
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
                        text = "Storage",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Artwork cache and local app data",
                        fontSize = 15.sp,
                        color =
                            StorageSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "storage_summary"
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
                            "Artwork memory cache",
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
                            "SkyShell keeps recently loaded artwork in memory so album covers appear quickly while you browse and change songs.",
                        fontSize = 14.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key = "artwork_cache_usage"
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
                        horizontalArrangement =
                            Arrangement.SpaceBetween,
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {
                        Column(
                            modifier =
                                Modifier.weight(1f)
                        ) {
                            Text(
                                text =
                                    "Current usage",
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
                                    formatCacheSize(
                                        safeCurrentSize
                                    ) +
                                            " of " +
                                            formatCacheSize(
                                                safeMaxSize
                                            ),
                                fontSize = 14.sp,
                                color =
                                    StorageSettingsSecondaryText
                            )
                        }

                        Text(
                            text =
                                "$artworkItemCount items",
                            fontSize = 14.sp,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                accentColor
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(14.dp)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(
                                RoundedCornerShape(
                                    50.dp
                                )
                            )
                            .background(
                                StorageUsageTrack
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    usageFraction
                                )
                                .height(8.dp)
                                .clip(
                                    RoundedCornerShape(
                                        50.dp
                                    )
                                )
                                .background(
                                    accentColor
                                )
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(9.dp)
                    )

                    Text(
                        text =
                            "${(usageFraction * 100f).toInt()}% of the in-memory cache limit",
                        fontSize = 13.sp,
                        color =
                            StorageSettingsSecondaryText
                    )
                }
            }
        }

        item(
            key = "cache_actions"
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
                            "Cache controls",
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
                            "Clearing the cache only removes temporary artwork from memory. It does not delete music files, album art, playlists, or your queue.",
                        fontSize = 14.sp,
                        color =
                            StorageSettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(16.dp)
                    )

                    Button(
                        onClick =
                            onRefreshStats,
                        modifier =
                            Modifier.fillMaxWidth(),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor =
                                    Color(0xFF2A2A2A),
                                contentColor =
                                    Color.White
                            )
                    ) {
                        Text(
                            text =
                                "Refresh Cache Info",
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }

                    Spacer(
                        modifier =
                            Modifier.height(10.dp)
                    )

                    Button(
                        onClick =
                            onClearArtworkCache,
                        enabled =
                            cacheHasItems,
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
                                if (cacheHasItems) {
                                    "Clear Artwork Cache"
                                } else {
                                    "Artwork Cache Is Empty"
                                },
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }
                }
            }
        }

        item(
            key = "storage_notes"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(16.dp)
                ) {
                    Text(
                        text =
                            "How this cache behaves",
                        fontSize = 16.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Spacer(
                        modifier =
                            Modifier.height(8.dp)
                    )

                    Text(
                        text =
                            "• It exists only while SkyShell is running.\n" +
                                    "• Android may reclaim app memory when needed.\n" +
                                    "• Cleared artwork reloads automatically the next time it is requested.\n" +
                                    "• The cache limit adapts to the device and stays between 8 MB and 32 MB.",
                        fontSize = 14.sp,
                        color =
                            StorageSettingsSecondaryText
                    )
                }
            }
        }

        item(
            key = "storage_planned"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(16.dp)
                ) {
                    Text(
                        text =
                            "Still planned",
                        fontSize = 16.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Spacer(
                        modifier =
                            Modifier.height(8.dp)
                    )

                    Text(
                        text =
                            "• Persistent disk-cache controls\n" +
                                    "• Total local music-size summary\n" +
                                    "• Rebuild-library maintenance tools",
                        fontSize = 14.sp,
                        color =
                            StorageSettingsSecondaryText
                    )
                }
            }
        }
    }
}

private fun formatCacheSize(
    sizeKilobytes: Int
): String {
    val safeSize =
        sizeKilobytes.coerceAtLeast(0)

    return if (safeSize >= 1024) {
        String.format(
            "%.1f MB",
            safeSize / 1024f
        )
    } else {
        "$safeSize KB"
    }
}