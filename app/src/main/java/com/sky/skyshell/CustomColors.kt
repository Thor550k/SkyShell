package com.sky.skyshell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.*
import kotlin.math.roundToInt

@Composable
internal fun CustomColors(back: () -> Unit) {
    val accent = LocalSkyShellAccent.current
    val store = accent.store ?: return
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var input by rememberSaveable { mutableStateOf("") }
    val hex = normalizeHex(input)
    val scroll = rememberScrollState()
    BackHandler { back() }
    Column(Modifier.fillMaxSize().padding(bottom = 88.dp).verticalScroll(scroll).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Option("‹ Accent Color", click = back)
        Text(if (editing == null) "Create accent" else "Edit accent", color = accent.headingColor, fontSize = 24.sp)
        Field("Color name", name) { name = it }
        Field("HEX · #RRGGBB", input, 16) { input = it }
        if (hex != null) {
            val raw = rgb(hex)
            val palette = remember(raw, accent.usesSmokyGlass) { PersonalPalette(raw, accent.usesSmokyGlass) }
            PersonalCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(52.dp).background(raw, NexusShape))
                    Text("#$hex", color = palette.text)
                    Box(Modifier.size(48.dp).background(palette.surface, NexusShape), Alignment.Center) {
                        Vesper(Symbol.Play, palette.ink, describe = false)
                    }
                }
                listOf("Red", "Green", "Blue").forEachIndexed { i, channel ->
                    val at = 2 * i
                    val value = hex.substring(at, at + 2).toInt(16)
                    Slider(value.toFloat(), {
                        input = hex.replaceRange(at, at + 2, it.roundToInt().toString(16).padStart(2,'0')).uppercase()
                    }, Modifier.semantics { contentDescription = "$channel channel" }.heightIn(min = 48.dp),
                        valueRange = 0f..255f, steps = 254)
                }
            }
        } else Hint("Enter six hexadecimal digits to preview.")
        val room = editing != null || store.colors.size < 32
        if (!room) Hint("32 saved colors. Remove one before creating another.")
        FlowRow {
            Option("Save and apply", hex != null && name.isNotBlank() && room) {
                val key = store.saveColor(editing, name, input)
                accent.setAccent(key)
                back()
            }
            Option("Cancel", click = back)
        }
        store.colors.forEach { (id, swatch) ->
            key(id) {
                var confirm by remember { mutableStateOf(false) }
                val selected = accent.selectedAccentName == id
                PersonalCard {
                    Text("${swatch.name}  #${swatch.hex}", color = Color.White)
                    FlowRow {
                        Option(if (selected) "Selected" else "Use color", selected = selected) { accent.setAccent(id) }
                        Option("Edit") {
                            editing = id
                            name = swatch.name
                            input = swatch.hex
                        }
                        Option(if (confirm) "Confirm deletion" else "Delete") {
                            if (!confirm) confirm = true else {
                                if (selected) accent.setAccent(ACCENT_ICE)
                                store.removeColor(id)
                                if (editing == id) { editing = null; name = ""; input = "" }
                            }
                        }
                        if (confirm) Option("Keep") { confirm = false }
                    }
                }
            }
        }
    }
    LaunchedEffect(editing) { if (editing != null) scroll.scrollTo(0) }
}
