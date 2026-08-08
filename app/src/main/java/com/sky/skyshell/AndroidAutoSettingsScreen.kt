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

private val AndroidAutoSettingsBackground =
    Color.Black

private val AndroidAutoSettingsSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun AndroidAutoSettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val androidAutoSettingsBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AndroidAutoSettingsBackground
        }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                androidAutoSettingsBackground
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
            key =
                "android_auto_header"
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
                        text =
                            "Android Auto",
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            "Vehicle integration status and testing notes",
                        fontSize = 15.sp,
                        color =
                            AndroidAutoSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key =
                "android_auto_status"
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
                            "Configured as a media app",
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
                            "SkyShell declares Android Auto media support through automotive_app_desc.xml.",
                        fontSize = 14.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        item(
            key =
                "android_auto_configuration"
        ) {
            AndroidAutoInfoCard(
                title =
                    "Current configuration",
                lines =
                    listOf(
                        "Integration type: Media",
                        "Library source: SkyShell MediaLibraryService",
                        "Playback source: SkyShell playback session",
                        "Artwork delivery: Lazy artwork provider",
                        "Browse, search, and playback: Verified"
                    ),
                accentColor =
                    accentColor
            )
        }

        item(
            key =
                "android_auto_protected"
        ) {
            AndroidAutoInfoCard(
                title =
                    "Protected components",
                lines =
                    listOf(
                        "SkyPlaybackService.kt",
                        "SkyArtworkProvider.kt",
                        "MediaStore album-art URI construction",
                        "AndroidManifest service and provider declarations",
                        "Android Auto browse and search behavior"
                    ),
                accentColor =
                    accentColor,
                footer =
                    "This settings page is read-only and does not modify any of these components."
            )
        }

        item(
            key =
                "android_auto_test_checklist"
        ) {
            AndroidAutoInfoCard(
                title =
                    "Before a vehicle test",
                lines =
                    listOf(
                        "Open SkyShell once on the phone",
                        "Confirm local music permission is granted",
                        "Confirm SkyShell appears in Customize Launcher",
                        "Connect the phone to Android Auto",
                        "Test browse, search, playback, and artwork"
                    ),
                accentColor =
                    accentColor
            )
        }

        item(
            key =
                "android_auto_troubleshooting"
        ) {
            AndroidAutoInfoCard(
                title =
                    "Safe troubleshooting order",
                lines =
                    listOf(
                        "Disconnect and reconnect Android Auto",
                        "Confirm Unknown sources remains enabled in Android Auto developer settings",
                        "Confirm SkyShell remains enabled in Customize Launcher",
                        "Open SkyShell on the phone and retry",
                        "Reboot the phone or vehicle display before changing code"
                    ),
                accentColor =
                    accentColor,
                footer =
                    "Code changes come last. The demon does not get fed casually."
            )
        }

        item(
            key =
                "android_auto_planned"
        ) {
            AndroidAutoInfoCard(
                title =
                    "Still planned",
                lines =
                    listOf(
                        "Optional browse-layout preferences",
                        "Vehicle-safe metadata display choices",
                        "Additional diagnostics that do not alter playback"
                    ),
                accentColor =
                    accentColor
            )
        }
    }
}

@Composable
private fun AndroidAutoInfoCard(
    title: String,
    lines: List<String>,
    accentColor: Color,
    footer: String? = null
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
                    title,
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
                    lines.joinToString(
                        separator = "\n"
                    ) { line ->
                        "• $line"
                    },
                fontSize = 14.sp,
                color =
                    AndroidAutoSettingsSecondaryText
            )

            if (footer != null) {
                Spacer(
                    modifier =
                        Modifier.height(10.dp)
                )

                Text(
                    text =
                        footer,
                    fontSize = 13.sp,
                    fontWeight =
                        FontWeight.Medium,
                    color =
                        Color.White
                )
            }
        }
    }
}