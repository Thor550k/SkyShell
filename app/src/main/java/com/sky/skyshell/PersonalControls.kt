package com.sky.skyshell

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sky.skyshell.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun Option(text: String, enabled: Boolean = true, selected: Boolean? = null, click: () -> Unit) {
    TextButton(onClick = click, enabled = enabled, modifier = Modifier.sizeIn(minHeight = 48.dp, minWidth = 48.dp)
        .semantics { if (selected != null) this.selected = selected }) {
        Text(text, color = if (enabled) LocalSkyShellAccent.current.accentColor else Color.Gray)
    }
}

@Composable
internal fun Field(label: String, value: String, limit: Int = 40, update: (String) -> Unit) {
    OutlinedTextField(value, { update(it.take(limit)) }, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedLabelColor = Color.White, unfocusedLabelColor = Color.LightGray,
            focusedBorderColor = LocalSkyShellAccent.current.accentColor, cursorColor = Color.White))
}

@Composable
internal fun PersonalCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().skyShellGlass().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
internal fun Hint(message: String) = Text(message, color = Color.LightGray, fontSize = 14.sp)

@Composable
internal fun FontManager(vault: FontVault) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val title = withContext(Dispatchers.IO) {
                    resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported font"
                }
                val original = vault.names
                val id = vault.import(title) { requireNotNull(resolver.openInputStream(uri)) }
                preview = id
                message = if (id in original) "Already imported." else "Ready to preview."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Couldn’t import. Choose a valid TTF or OTF up to 12 MiB, with space for another font." }
            finally { busy = false }
        }
    }
    PersonalCard {
        Option("Import Custom Font", !busy) {
            try { picker.launch(arrayOf("*/*")) }
            catch (_: Exception) { message = "Document picker unavailable." }
        }
        Hint("TTF or OTF · 12 MiB each · Up to 20 fonts. Only import fonts you’re licensed to use.")
        if (busy) Hint("Checking font…") else if (message.isNotBlank()) Hint(message)
        val id = preview
        if (id != null && id in vault.names) key(id) {
            var name by remember { mutableStateOf(vault.names.getValue(id)) }
            var loaded by remember { mutableStateOf(false) }
            var face by remember { mutableStateOf<FontFamily?>(null) }
            var deleting by remember { mutableStateOf(false) }
            LaunchedEffect(id) {
                face = vault.resolve(id, verify = true)
                if (face == null && vault.selected == id) vault.select("SYSTEM")
                loaded = true
            }
            if (face != null) Text("Per aspera ad astra.\nAa Bb Cc 123 !? — 音楽 🎵", fontFamily = face,
                fontSize = 21.sp, lineHeight = 29.sp, color = Color.White)
            else Hint(if (loaded) "Unavailable font. Remove or reimport it." else "Preparing preview…")
            Field("Display name", name) { name = it }
            FlowRow {
                Option(if (vault.selected == id) "Selected" else "Apply font", face != null, vault.selected == id) {
                    vault.select(id, face)
                }
                Option("Rename", name.isNotBlank()) { vault.rename(id, name); message = "Renamed." }
                Option(if (deleting) "Confirm removal" else "Remove", !busy) {
                    if (!deleting) deleting = true else scope.launch {
                        busy = true
                        try { vault.remove(id); preview = null; message = "Font removed." }
                        catch (_: Exception) { message = "Couldn’t remove font." }
                        finally { busy = false }
                    }
                }
                Option("Close") { preview = null }
            }
        }
        vault.names.forEach { (id, name) ->
            Option(if (vault.selected == id) "$name · Selected" else name, !busy, id == vault.selected) {
                preview = id
                message = ""
            }
        }
    }
}

@Composable
internal fun GlassOptions(store: AppearanceStore) {
    PersonalCard {
        Text("Glass transparency", color = Color.White, fontSize = 18.sp)
        Hint("+${store.transparency}% transparency · 0 keeps the original glass")
        Slider(store.transparency.toFloat(), { store.adjustGlass(it.toInt(), false) },
            Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Extra glass transparency" },
            valueRange = 0f..30f, steps = 29, onValueChangeFinished = { store.adjustGlass(store.transparency) })
        Option("Reset transparency") { store.adjustGlass(0) }
    }
}

@Composable
internal fun BackgroundOptions(store: AppearanceStore) {
    val saved = store.gradient
    var start by rememberSaveable(saved) { mutableStateOf(saved.start) }
    var end by rememberSaveable(saved) { mutableStateOf(saved.end) }
    var direction by rememberSaveable(saved) { mutableStateOf(saved.direction) }
    val draft = remember(start,end,direction) {
        val a = normalizeHex(start)
        val b = normalizeHex(end)
        if (a != null && b != null) Gradient(a,b,direction,true) else null
    }
    PersonalCard {
        Text("Background gradient", color = Color.White, fontSize = 18.sp)
        Hint("Colors are shaded to keep text readable. A gradient replaces the blurred Listen backdrop.")
        Field("Start HEX", start, 10) { start = it }
        Field("End HEX", end, 10) { end = it }
        FlowRow {
            Direction.entries.forEach { value ->
                Option(if (direction == value) "✓ ${value.name}" else value.name,
                    selected = direction == value) { direction = value }
            }
        }
        if (draft == null) Hint("Enter two six-digit HEX colors.")
        else Box(Modifier.fillMaxWidth().height(84.dp).background(remember(draft) { draft.brush() })
            .padding(14.dp)) { Text("Preview", color = Color.White) }
        FlowRow {
            Option("Apply gradient", draft != null) { draft?.let(store::setBackdrop) }
            Option("Disable gradient", saved.enabled) { store.setBackdrop(saved.copy(enabled = false)) }
        }
    }
}
