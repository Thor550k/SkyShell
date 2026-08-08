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

private val PlannedSettingsBackground =
    Color.Black

private val PlannedSettingsSecondaryText =
    Color(0xFFB8B8B8)

@Composable
fun PlannedSettingsScreen(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    plannedItems: List<String>,
    onBack: () -> Unit
) {
    val accentColor =
        LocalSkyShellAccent
            .current
            .accentColor

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                PlannedSettingsBackground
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
            key = "planned_header_$title"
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
                            title,
                        fontSize = 34.sp,
                        fontWeight =
                            FontWeight.Bold,
                        color =
                            accentColor
                    )

                    Text(
                        text =
                            description,
                        fontSize = 15.sp,
                        color =
                            PlannedSettingsSecondaryText
                    )
                }
            }

            Spacer(
                modifier =
                    Modifier.height(14.dp)
            )
        }

        item(
            key = "planned_status_$title"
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
                            "Planned for a future SkyShell build",
                        fontSize = 19.sp,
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
                            "This page is intentionally a placeholder. Nothing here changes playback or app behavior yet.",
                        fontSize = 15.sp,
                        color =
                            Color.White
                    )
                }
            }
        }

        if (plannedItems.isNotEmpty()) {
            item(
                key = "planned_heading_$title"
            ) {
                PlannedSectionHeading(
                    title =
                        "Planned controls"
                )
            }

            item(
                key = "planned_items_$title"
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
                        plannedItems.forEachIndexed {
                                index,
                                item ->
                            Text(
                                text =
                                    "• $item",
                                fontSize = 15.sp,
                                color =
                                    PlannedSettingsSecondaryText
                            )

                            if (
                                index !=
                                plannedItems.lastIndex
                            ) {
                                Spacer(
                                    modifier =
                                        Modifier.height(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun PlannedSectionHeading(
    title: String
) {
    Text(
        text =
            title,
        fontSize = 18.sp,
        fontWeight =
            FontWeight.Bold,
        color =
            Color.White,
        modifier =
            Modifier.padding(
                top = 12.dp,
                bottom = 2.dp
            )
    )
}