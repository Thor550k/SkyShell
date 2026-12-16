package com.sky.skyshell

import com.sky.skyshell.ui.theme.skyBackdrop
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.LocalSkyShellFont
import com.sky.skyshell.ui.theme.skyShellGlass

private val FontScreenBackground =
    Color.Black

private val FontSecondaryText =
    Color(0xFFB8B8B8)

private val AppFontInterFamily =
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

private enum class FontChoice(
    val storedName: String,
    val displayName: String,
    val description: String,
    val fontFamily: FontFamily
) {
    SYSTEM(
        storedName = "SYSTEM",
        displayName = "System Default",
        description = "Uses the standard Android system font",
        fontFamily = FontFamily.Default
    ),

    SERIF(
        storedName = "SERIF",
        displayName = "Serif",
        description = "Classic lettering with decorative strokes",
        fontFamily = FontFamily.Serif
    ),

    MONOSPACE(
        storedName = "MONOSPACE",
        displayName = "Monospace",
        description = "Every character uses equal spacing",
        fontFamily = FontFamily.Monospace
    ),

    CURSIVE(
        storedName = "CURSIVE",
        displayName = "Cursive",
        description = "A softer handwritten style",
        fontFamily = FontFamily.Cursive
    ),

    INTER(
        storedName = "INTER",
        displayName = "Inter",
        description = "Clean modern lettering built for app interfaces",
        fontFamily = AppFontInterFamily
    )
}

@Composable
fun AppFontScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val fontState =
        LocalSkyShellFont.current

    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val fontScreenBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            FontScreenBackground
        }

    val selectedFont =
        FontChoice.entries
            .firstOrNull { choice ->
                choice.storedName ==
                        fontState.selectedFontName
            }

    Column(
        modifier = modifier
            .fillMaxSize()
            .skyBackdrop(fontScreenBackground)
            .padding(bottom = 88.dp)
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
                color = accentColor,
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
                    text = "App Font",
                    fontSize = 34.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color = accentColor
                )

                Text(
                    text =
                        "Choose the font used throughout SkyShell",
                    fontSize = 15.sp,
                    color =
                        FontSecondaryText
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
                    bottom = 102.dp
                ),
            verticalArrangement =
                Arrangement.spacedBy(10.dp)
        ) {
            fontState.vault?.let { vault ->
                item { FontManager(vault) }
            }
            items(
                items = FontChoice.entries,
                key = { choice ->
                    choice.storedName
                }
            ) { choice ->
                FontChoiceCard(
                    choice = choice,
                    selected =
                        choice == selectedFont,
                    selectedCardColor =
                        accentColor.copy(
                            alpha = 0.12f
                        ),
                    accentColor =
                        accentColor,
                    onClick = {
                        fontState.setFont(
                            choice.storedName
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun FontChoiceCard(
    choice: FontChoice,
    selected: Boolean,
    selectedCardColor: Color,
    accentColor: Color,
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
                    }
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
            Column(
                modifier = Modifier
                    .weight(1f)
            ) {
                Text(
                    text =
                        choice.displayName,
                    fontSize = 18.sp,
                    fontWeight =
                        FontWeight.Bold,
                    fontFamily =
                        choice.fontFamily,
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
                    fontFamily =
                        choice.fontFamily,
                    color =
                        FontSecondaryText
                )
            }

            RadioButton(
                selected = selected,
                onClick = onClick,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor =
                            accentColor,
                        unselectedColor =
                            FontSecondaryText
                    )
            )
        }
    }
}
