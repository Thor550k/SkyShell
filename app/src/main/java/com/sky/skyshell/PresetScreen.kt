package com.sky.skyshell

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.*
import kotlinx.coroutines.launch

@Composable
internal fun PresetScreen(back: () -> Unit) {
    val accent = LocalSkyShellAccent.current
    val store = accent.store ?: return
    val font = LocalSkyShellFont.current
    val controls = LookControls(accent, font, LocalSkyShellAlbumArt.current, LocalSkyShellAnimation.current)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var reset by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun apply(look: Look) {
        busy = true
        scope.launch {
            try {
                status = controls.apply(look)
                android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(bottom = 88.dp),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Option("‹ Appearance", click = back)
            Text("Saved presets", fontSize = 26.sp, color = accent.headingColor)
            Field("Preset name", name) { name = it }
            Option("Save current appearance", !busy && name.isNotBlank() && store.looks.size < 24) {
                store.saveLook(controls.capture(name))
                name = ""
                status = "Preset saved."
            }
            if (store.looks.size == 24) Hint("24 presets saved. Delete one to make room.")
            if (status.isNotBlank()) Hint(status)
            if (busy) Hint("Checking assets…")
        }
        items(store.looks.entries.toList(), key = { it.key }) { (id, look) ->
            var rename by remember { mutableStateOf(false) }
            var deleting by remember { mutableStateOf(false) }
            var next by rememberSaveable(look.name) { mutableStateOf(look.name) }
            val swatch = if (look.hex.isBlank()) look.accent.replace('_', ' ')
                else "#${look.hex}" + if (look.accent in store.colors) "" else " (missing)"
            val type = if (look.font.startsWith(FONT_PREFIX)) font.vault?.names?.get(look.font) ?: "Missing font"
                else look.font
            PersonalCard {
                Text(look.name, fontSize = 20.sp, color = Color.White)
                Hint((if (look.adaptive) "Artwork · " else "") + "$swatch · $type")
                Hint("${look.glass.replace('_',' ')} · +${look.transparency}% transparency")
                if (look.gradient.enabled) Hint("${look.gradient.direction} · #${look.gradient.start} → #${look.gradient.end}")
                Hint("Artwork · ${look.shape} · ${look.size}" + if (look.border) " · Border" else "")
                if (rename) Field("New name", next) { next = it }
                FlowRow {
                    Option("Apply", !busy) { apply(look) }
                    Option(if (rename) "Save name" else "Rename", !busy && (!rename || next.isNotBlank())) {
                        if (rename) store.saveLook(look.copy(name = next.trim()), id)
                        rename = !rename
                    }
                    Option(if (deleting) "Confirm deletion" else "Delete", !busy) {
                        if (deleting) store.deleteLook(id) else deleting = true
                    }
                    if (deleting || rename) Option("Cancel") { deleting = false; rename = false }
                }
            }
        }
        item {
            if (reset) {
                Hint("Restore default appearance? Saved presets, imported fonts and custom colors will remain.")
                FlowRow {
                    Option("Confirm reset", !busy) { reset = false; apply(Look("Default")) }
                    Option("Cancel") { reset = false }
                }
            } else Option("Reset appearance", !busy) { reset = true }
        }
    }
}
