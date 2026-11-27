package net.fernweh.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.FernwehMap
import net.fernweh.maps.OfflineArea
import net.fernweh.maps.rememberFernwehMapState
import net.fernweh.maps.show
import net.fernweh.maps.view
import net.fernweh.ui.AppGraph
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.LabeledFab
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.area_unnamed
import net.fernweh.ui.resources.download_area
import net.fernweh.ui.resources.download_status
import org.jetbrains.compose.resources.stringResource

/**
 * The map tab. For now the map, "Download area" and the state of downloads; the full map screen
 * (trails, bottom sheet, location) comes in M1 step 4.
 */
@Composable
fun MapScreen(graph: AppGraph, onSelectArea: () -> Unit, onOfflineMaps: () -> Unit) {
    val offline = graph.maps.offline
    val state = rememberFernwehMapState(graph.maps.baseMap, graph.mapView.value)
    val summary by offline.summary.collectAsState()
    if (state != null) {
        LaunchedEffect(state) {
            snapshotFlow { state.isCameraMoving }.filter { !it }.collect { graph.mapView.value = state.view() }
        }
        LaunchedEffect(state) {
            graph.showOnMap.filterNotNull().collect { bounds ->
                graph.showOnMap.value = null
                state.show(bounds)
                graph.mapView.value = state.view()
            }
        }
        // A jump (no camera movement) is saved too, so other maps open where this one was left.
        DisposableEffect(state) { onDispose { graph.mapView.value = state.view() } }
    }
    Box(Modifier.fillMaxSize()) {
        if (state != null) FernwehMap(state, Modifier.fillMaxSize())
        summary?.areas?.firstOrNull { it.status is AreaStatus.Downloading }?.let { area ->
            val place = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(12.dp)
            DownloadChip(area, onOfflineMaps, place)
        }
        // Above the map's attribution, which must stay readable.
        LabeledFab(
            label = stringResource(Res.string.download_area),
            icon = AppIcons.Download,
            onClick = onSelectArea,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 64.dp),
        )
    }
}

/** Which area is downloading and how far it is; opens the offline maps. */
@Composable
private fun DownloadChip(area: OfflineArea, onClick: () -> Unit, modifier: Modifier) {
    val progress = (area.status as AreaStatus.Downloading).progress
    val fraction = if (progress.total == 0) 0f else progress.done.toFloat() / progress.total
    Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large, tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // No live region: it changes with every tile. The snackbar announces the end.
            val name = area.record.name ?: stringResource(Res.string.area_unnamed)
            Text(
                stringResource(Res.string.download_status, name, Formats.percent(fraction.toDouble())),
                style = MaterialTheme.typography.labelLarge,
            )
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.width(200.dp))
        }
    }
}
