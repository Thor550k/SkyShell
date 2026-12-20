package com.sky.skyshell.history

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import java.io.EOFException
import java.io.IOException

private data class Restore(val uri: Uri, val report: ImportReport)

@Composable
internal fun HistorySettings(back: () -> Unit) {
    val repo = historyRepository()
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val gate by repo.gate.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf<Restore?>(null) }
    var status by remember { mutableStateOf("") }
    val pending = restore

    fun cancel() { clear = false; restore = null; status = "" }
    fun leave() { if (clear || pending != null) cancel() else back() }
    BackHandler { leave() }

    fun perform(task: suspend () -> String) {
        if (busy) return
        busy = true
        status = ""
        scope.launch {
            try {
                status = task()
            } catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) {
                status = if (e.message?.startsWith("Conflicting") == true)
                    "Backup conflicts with saved listens. Nothing was replaced."
                else "Invalid, damaged or incompatible history backup."
            } catch (_: EOFException) {
                status = "Incomplete history backup."
            } catch (_: IOException) {
                status = "Couldn’t read or write the document. Check access and free space."
            } catch (_: Exception) {
                status = "History operation failed. Check storage and access, then retry."
            } finally { busy = false }
        }
    }

    suspend fun read(uri: Uri, checkOnly: Boolean): ImportReport =
        withContext(Dispatchers.IO + NonCancellable) {
            // Keep the stream alive until the ordered database task finishes, even on rotation.
            (resolver.openInputStream(uri) ?: throw IOException()).use {
                if (checkOnly) repo.validate(it) else repo.merge(it)
            }
        }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) perform {
            withContext(Dispatchers.IO + NonCancellable) {
                (resolver.openOutputStream(uri, "wt") ?: throw IOException()).use { repo.exportTo(it) }
            }
            "History exported."
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform {
            val report = read(uri, true)
            restore = Restore(uri, report)
            ""
        }
    }
    LaunchedEffect(repo) { if (gate.generation == 0L) perform { repo.enabled(); "" } }

    LazyColumn(Modifier.fillMaxSize().padding(bottom = 88.dp),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::leave, modifier = Modifier.semantics { contentDescription = "Back" }) {
                    Text("‹", fontSize = 30.sp, color = Color.White)
                }
                Heading("Listening History")
            }
            Note("Private listening data")
            if (busy) Note("Working…")
            if (status.isNotBlank()) Text(status, color = Color.White)
        }
        when {
            clear -> item {
                Panel {
                    Heading("Clear all listening history?")
                    Note("Permanently removes recorded listens. Music files and playlists stay intact. New listening can accumulate if tracking is on.")
                    Action("Cancel", !busy) { cancel() }
                    Action("Permanently clear", !busy) {
                        clear = false
                        perform { repo.clearHistory(); "Listening history cleared." }
                    }
                }
            }
            pending != null -> item {
                Panel {
                    Heading("Merge this backup?")
                    Note("${pending.report.added} new listens · ${pending.report.duplicates} duplicates skipped")
                    Note("Existing listens are kept. Only restore files you trust.")
                    Action("Cancel", !busy) { cancel() }
                    Action("Confirm restore", !busy) {
                        restore = null
                        perform {
                            val report = read(pending.uri, false)
                            "Restored ${report.added} listens. Skipped ${report.duplicates} duplicates."
                        }
                    }
                }
            }
            else -> {
                item {
                    Panel {
                        Heading("Local tracking")
                        Note("SkyShell keeps listening history on this device and sends no statistics externally. Turning tracking off keeps saved records available in Insights.")
                        if (gate.generation == 0L) {
                            Action("Retry loading", !busy) { perform { repo.enabled(); "" } }
                        } else {
                            Action(if (gate.enabled) "Disable tracking" else "Enable tracking", !busy) {
                                val enabled = !gate.enabled
                                perform { repo.setEnabled(enabled); if (enabled) "Tracking enabled." else "Tracking disabled." }
                            }
                        }
                    }
                }
                item {
                    Panel {
                        Heading("Backup and restore")
                        Note("An unencrypted SSHL v1 file includes times, track details and local identifiers. Choose a private destination. Music files aren’t included.")
                        Action("Export history", !busy) {
                            try { export.launch("SkyShell-history.sshl") }
                            catch (_: Exception) { status = "Document creation unavailable." }
                        }
                        Action("Restore history", !busy) {
                            try { open.launch(arrayOf("*/*")) }
                            catch (_: Exception) { status = "Document picker unavailable." }
                        }
                    }
                }
                item { Action("Clear listening history", !busy) { cancel(); clear = true } }
            }
        }
    }
}
