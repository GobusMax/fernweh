package net.fernweh.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.fernweh.maps.Bounds
import net.fernweh.maps.FernwehMap
import net.fernweh.maps.MapServices
import net.fernweh.maps.rememberFernwehMapState
import net.fernweh.maps.visibleBounds

private const val MB = 1024 * 1024

/**
 * Step-1 developer screen: the map, the offline switch, an area download and the gateway's
 * counters. Diagnostics only (English, unstyled); the real map screen replaces it in M1 step 4.
 */
@Composable
fun DevMapScreen(maps: MapServices) {
    val state = rememberFernwehMapState(maps.baseMap, lat = 46.593, lon = 7.908, zoom = 12.5)
    val offline by maps.gateway.offline.collectAsState()
    val stats by maps.gateway.stats.collectAsState()
    val log by maps.gateway.log.collectAsState()
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        if (state != null) FernwehMap(state, Modifier.fillMaxSize())
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 3.dp,
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Offline")
                    Switch(offline, onCheckedChange = { maps.gateway.offline.value = it })
                    Button(onClick = {
                        scope.launch {
                            status = runCatching { download(maps, state?.visibleBounds()) { status = it } }
                                .getOrElse { "Download failed: $it" }
                        }
                    }) { Text("Download visible area") }
                }
                Text(
                    "Requests ${stats.requests}, refused ${stats.refused}, ${stats.bytes / 1024} KB, max parallel ${stats.maxInFlight}",
                    style = MaterialTheme.typography.bodySmall,
                )
                log.lastOrNull()?.let {
                    Text("Last: ${it.host}${it.path.take(60)} → ${it.outcome}", style = MaterialTheme.typography.bodySmall, maxLines = 4)
                }
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Downloads the visible area; returns the final status line. */
private suspend fun download(maps: MapServices, bounds: Bounds?, onStatus: (String) -> Unit): String {
    if (bounds == null) return "The map is not ready yet."
    val layers = maps.baseMap.layers()
    val estimate = maps.downloader.estimate(bounds, layers)
    if (!estimate.withinLimits) return "Too large for one download: ${estimate.openFreeMapTiles} base-map tiles. Zoom in."
    onStatus("Downloading ${estimate.tiles} tiles, about ${estimate.approxBytes / MB} MB")
    val done = maps.downloader.download(bounds, layers, maps.baseMap.offlineResources()) { p ->
        onStatus("${p.done}/${p.total} tiles, ${p.bytes / 1024} KB")
    }
    val stored = maps.store.summary().entries.joinToString { (k, v) -> "$k ${v.first} (${v.second / 1024} KB)" }
    return "Done: ${done.done - done.failed}/${done.total}, failed ${done.failed}. Stored: $stored"
}
