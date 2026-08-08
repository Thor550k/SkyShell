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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.skyShellGlass

private val LibrarySettingsBackground =
    Color.Black

private val LibrarySettingsSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun LibrarySettingsScreen(
    modifier: Modifier,
    librarySize: Int,
    isScanning: Boolean,
    errorMessage: String?,
    onRescan: () -> Unit,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val librarySettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            LibrarySettingsBackground
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                librarySettingsBackground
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
            key = "library_settings_header"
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
                        text = "Library",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Scanning and local library tools",
                        fontSize = 15.sp,
                        color =
                            LibrarySettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "library_status"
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
                            if (isScanning) {
                                "Scanning music library…"
                            } else {
                                "$librarySize songs found"
                            },
                        fontSize = 22.sp,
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
                            if (isScanning) {
                                "SkyShell is checking this device for local audio files. Your current song and queue stay intact."
                            } else {
                                "This count reflects the most recent local media scan."
                            },
                        fontSize = 15.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key = "library_rescan"
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skyShellGlass()
            ) {
                Column(
                    modifier =
                        Modifier.padding(20.dp)
                ) {
                    Text(
                        text =
                            "Rescan music library",
                        fontSize = 18.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            Color.White
                    )

                    Spacer(
                        modifier =
                            Modifier.height(7.dp)
                    )

                    Text(
                        text =
                            "Use this after adding, removing, or editing music files on your device.",
                        fontSize = 14.sp,
                        color =
                            LibrarySettingsSecondaryText
                    )

                    Spacer(
                        modifier =
                            Modifier.height(18.dp)
                    )

                    Button(
                        onClick =
                            onRescan,
                        enabled =
                            !isScanning,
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
                                        alpha = 0.35f
                                    ),
                                disabledContentColor =
                                    Color.Black.copy(
                                        alpha = 0.55f
                                    )
                            )
                    ) {
                        Text(
                            text =
                                if (isScanning) {
                                    "Scanning…"
                                } else {
                                    "Rescan Music Library"
                                },
                            fontSize = 15.sp,
                            fontWeight =
                                FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            item(
                key = "library_error"
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .skyShellGlass()
                        .background(
                            color =
                                Color(0xFFFF5E5E)
                                    .copy(
                                        alpha = 0.12f
                                    )
                        )
                ) {
                    Column(
                        modifier =
                            Modifier.padding(18.dp)
                    ) {
                        Text(
                            text =
                                "Library scan issue",
                            fontSize = 17.sp,
                            fontWeight =
                                FontWeight.Bold,
                            color =
                                Color(0xFFFF9E9E)
                        )

                        Spacer(
                            modifier =
                                Modifier.height(6.dp)
                        )

                        Text(
                            text =
                                errorMessage,
                            fontSize = 14.sp,
                            color =
                                Color.White
                        )
                    }
                }
            }
        }

        item(
            key = "library_planned"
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
                            "• Sorting and grouping preferences\n" +
                                    "• Folder inclusion and exclusion controls\n" +
                                    "• Duplicate and missing-file behavior",
                        fontSize = 14.sp,
                        color =
                            LibrarySettingsSecondaryText
                    )
                }
            }
        }
    }
}