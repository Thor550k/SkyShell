package com.sky.skyshell.history

import android.graphics.Bitmap
import com.sky.skyshell.Vesper
import com.sky.skyshell.Symbol
import com.sky.skyshell.NexusShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.sky.skyshell.playback.PlaybackViewModel
import com.sky.skyshell.ui.theme.*
import kotlinx.coroutines.*

internal typealias Catalog = Map<String, MediaItem>

@Composable
internal fun catalog(model: PlaybackViewModel): Catalog {
    val items by model.insightCatalog.collectAsState()
    val index by produceState<Catalog>(emptyMap(), items) {
        val source = items
        value = withContext(Dispatchers.Default) {
            buildMap {
                for (item in source) {
                    val key = item.mediaMetadata.extras?.getString(EXTRA_RECORDING) ?: continue
                    if (item.mediaMetadata.isPlayable != false) put(key, item)
                }
            }
        }
    }
    return index
}

@Composable
internal fun ListeningRow(model: PlaybackViewModel, library: Catalog, row: Ranking,
                          position: Int?, info: String, select: (() -> Unit)? = null) {
    val focus = row.focus
    val item = library[row.artworkKey]
    val uri = item?.mediaMetadata?.artworkUri
    val cover by key(uri) {
        produceState<Bitmap?>(null, uri) {
            if (uri != null) try { value = model.insightArtwork(uri) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { value = null }
        }
    }
    Row(Modifier.fillMaxWidth().skyShellGlass()
        .then(if (select == null) Modifier else Modifier.clickable(onClick = select))
        .padding(14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (position != null) Heading("#$position")
            if (focus.section != Section.Artists) {
                val image = cover
                Box(Modifier.size(42.dp).clip(NexusShape).background(Color.White.copy(.08f))
                    .testTag(if (image == null) "cover placeholder" else "local cover"), Alignment.Center) {
                    if (image == null) Vesper(Symbol.Library, muted, 21.dp, describe = false)
                    else Image(image.asImageBitmap(), null, Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(focus.title, color = Color.White, fontWeight = FontWeight.Bold)
            if (focus.subtitle.isNotBlank()) Note(focus.subtitle)
            Text(info, color = LocalSkyShellAccent.current.accentColor)
            if (focus.section == Section.Tracks && item == null) Note("Unavailable in library")
        }
    }
}

internal fun ListeningTotals.line() = "${duration(activeMs)} · ${plays.countText("qualified play")}"
