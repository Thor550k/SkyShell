package com.sky.skyshell

import com.sky.skyshell.ui.theme.skyBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.ACCENT_FOREST
import com.sky.skyshell.ui.theme.ACCENT_GLACIER
import com.sky.skyshell.ui.theme.ACCENT_ICE
import com.sky.skyshell.ui.theme.ACCENT_NOVA_PURPLE
import com.sky.skyshell.ui.theme.ACCENT_ISABELLA_RED
import com.sky.skyshell.ui.theme.LocalSkyShellAccent
import com.sky.skyshell.ui.theme.SkyShellForestGreen
import com.sky.skyshell.ui.theme.SkyShellGlacierBlue
import com.sky.skyshell.ui.theme.SkyShellIceBlue
import com.sky.skyshell.ui.theme.SkyShellNovaPurple
import com.sky.skyshell.ui.theme.SkyShellIsabellaRed
import com.sky.skyshell.ui.theme.onGlass
import com.sky.skyshell.ui.theme.skyShellGlass

private val AccentBackground =
    Color.Black

private val AccentSecondaryText =
    Color(0xFFB8B8B8)

private enum class AccentChoice(
    val storedName: String,
    val displayName: String,
    val description: String,
    val previewColor: Color
) {
    ICE(
        storedName =
            ACCENT_ICE,
        displayName =
            "Ice",
        description =
            "Bright, clean, and lightly frozen",
        previewColor =
            SkyShellIceBlue
    ),

    GLACIER(
        storedName =
            ACCENT_GLACIER,
        displayName =
            "Glacier",
        description =
            "Deep blue inspired by glacial ice",
        previewColor =
            SkyShellGlacierBlue
    ),

    FOREST(
        storedName =
            ACCENT_FOREST,
        displayName =
            "Forest Green",
        description =
            "Rich green with a calm woodland feel",
        previewColor =
            SkyShellForestGreen
    ),

    NOVA_PURPLE(
        storedName =
            ACCENT_NOVA_PURPLE,
        displayName =
            "Nova Purple",
        description =
            "Soft violet inspired by the cosmos.",
        previewColor =
            SkyShellNovaPurple
    ),
    ISABELLA_RED(
        storedName = ACCENT_ISABELLA_RED,
        displayName = "Isabella Red",
        description = "Blood Red",
        previewColor = SkyShellIsabellaRed
    )
}

@Composable
fun AccentColorScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val custom = rememberSaveable { mutableStateOf(false) }
    if (custom.value) {
        CustomColors { custom.value = false }
        return
    }
    val accentState =
        LocalSkyShellAccent.current

    val accentColor =
        accentState.accentColor

    val accentBackground =
        if (accentState.usesSmokyGlass) {
            Color(0xFF15181D)
        } else {
            AccentBackground
        }

    val selectedChoice =
        AccentChoice.entries
            .firstOrNull { choice ->
                choice.storedName ==
                        accentState.selectedAccentName
            }


    Column(
        modifier = modifier
            .fillMaxSize()
            .skyBackdrop(accentBackground)
            .padding(bottom = 88.dp)
            .verticalScroll(
                rememberScrollState()
            )
            .padding(
                start = 20.dp,
                top = 18.dp,
                end = 20.dp,
                bottom = 24.dp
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
                        "Accent Color",
                    fontSize = 34.sp,
                    fontWeight =
                        FontWeight.Bold,
                    color =
                        accentColor
                )

                Text(
                    text =
                        "Choose SkyShell’s highlight color",
                    fontSize = 15.sp,
                    color =
                        AccentSecondaryText
                )
            }
        }

        Spacer(
            modifier =
                Modifier.height(24.dp)
        )

        Text(
            text =
                "Current Accent",
            fontSize = 16.sp,
            fontWeight =
                FontWeight.Bold,
            color =
                Color.White
        )

        Spacer(
            modifier =
                Modifier.height(12.dp)
        )

        Column(
            verticalArrangement =
                Arrangement.spacedBy(10.dp)
        ) {
            AccentChoice.entries
                .forEach { choice ->
                    AccentChoiceCard(
                        choice =
                            choice,
                        selected =
                            choice ==
                                    selectedChoice,
                        selectedCardColor =
                            choice.previewColor.copy(
                                alpha = 0.12f
                            ),
                        onClick = {
                            accentState
                                .setAccent(
                                    choice.storedName
                                )
                        }
                    )
                }
        }

        Option("Custom colors") { custom.value = true }
        accentState.store?.let { store ->
            Option(if (store.adaptive) "Artwork accent · On" else "Artwork accent · Off", selected = store.adaptive) {
                store.useArtwork(!store.adaptive)
            }
            Hint("Use the current cover when available. Your fixed color remains the fallback.")
        }
        accentState.store?.colors?.get(accentState.selectedAccentName)?.let { Hint("${it.name} · #${it.hex}") }
        Spacer(
            modifier =
                Modifier.height(132.dp)
        )
    }
}

@Composable
private fun AccentChoiceCard(
    choice: AccentChoice,
    selected: Boolean,
    selectedCardColor: Color,
    onClick: () -> Unit
) {
    val highlight = choice.previewColor.onGlass(LocalSkyShellAccent.current.usesSmokyGlass)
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
                onClick =
                    onClick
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
            Text(
                text = "●",
                fontSize = 28.sp,
                color =
                    choice.previewColor
            )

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
                            highlight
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
                        AccentSecondaryText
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
                            highlight,
                        unselectedColor =
                            AccentSecondaryText
                    )
            )
        }
    }
}
