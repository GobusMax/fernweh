package net.fernweh.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import net.fernweh.maps.AreaKind
import net.fernweh.maps.AreaPlan
import net.fernweh.maps.FernwehMap
import net.fernweh.maps.boundsOf
import net.fernweh.maps.placeName
import net.fernweh.maps.rememberFernwehMapState
import net.fernweh.maps.zoomBy
import net.fernweh.ui.AppGraph
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.MapTarget
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.calculating
import net.fernweh.ui.resources.close
import net.fernweh.ui.resources.download
import net.fernweh.ui.resources.estimate_all_stored
import net.fernweh.ui.resources.estimate_all_stored_title
import net.fernweh.ui.resources.estimate_partly_stored
import net.fernweh.ui.resources.estimate_size
import net.fernweh.ui.resources.save_area
import net.fernweh.ui.resources.select_area_hint
import net.fernweh.ui.resources.select_area_title
import net.fernweh.ui.resources.too_large
import net.fernweh.ui.resources.too_large_hint
import net.fernweh.ui.resources.turn_off
import net.fernweh.ui.resources.work_offline_on
import net.fernweh.ui.resources.zoom_in
import net.fernweh.ui.resources.zoom_out
import org.jetbrains.compose.resources.stringResource

/**
 * Choosing an area to download: the user moves and zooms the map until the frame shows the area,
 * sees its size against the provider's limit, and downloads it. Zoom buttons are the non-drag way
 * to change the frame's size. Areas already downloaded are outlined.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectAreaScreen(graph: AppGraph, viewModel: SelectAreaViewModel, onDone: () -> Unit) {
    val ui by viewModel.state.collectAsState()
    val summary by graph.maps.offline.summary.collectAsState()
    val outlines = summary?.areas.orEmpty().filter { it.record.kind == AreaKind.REGION }.map { it.record.bounds }
    val map = rememberFernwehMapState(graph.maps.baseMap, graph.mapView.value, outlines)
    val density = LocalDensity.current
    var framePx by remember { mutableStateOf<Rect?>(null) }
    val frame = framePx?.let { r -> with(density) { DpRect(r.left.toDp(), r.top.toDp(), r.right.toDp(), r.bottom.toDp()) } }
    val scope = rememberCoroutineScope()

    if (map != null && frame != null) {
        LaunchedEffect(map, frame) {
            // Positions on the map need its viewport; at first the map may not have one yet.
            map.awaitViewport()
            snapshotFlow { map.isCameraMoving }.collectLatest { moving ->
                if (moving) {
                    viewModel.onMoving()
                } else {
                    delay(SETTLE_MS)
                    var bounds = map.boundsOf(frame)
                    while (bounds == null) {
                        delay(SETTLE_MS)
                        bounds = map.boundsOf(frame)
                    }
                    viewModel.onFrame(bounds)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (map != null) FernwehMap(map, Modifier.fillMaxSize())
        framePx?.let { FrameShade(it) }
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(Res.string.select_area_title), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(onClick = onDone) { Icon(AppIcons.Close, stringResource(Res.string.close)) } },
            )
            Box(
                // The column fills this box from its corner, so the frame's place in the column is its place on the map.
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).onGloballyPositioned {
                    framePx = it.boundsInParent()
                },
            ) {
                if (map != null) {
                    Column(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallFloatingActionButton(onClick = { scope.launch { map.zoomBy(1.0) } }) {
                            Icon(AppIcons.Add, stringResource(Res.string.zoom_in))
                        }
                        SmallFloatingActionButton(onClick = { scope.launch { map.zoomBy(-1.0) } }) {
                            Icon(AppIcons.Remove, stringResource(Res.string.zoom_out))
                        }
                    }
                }
            }
            EstimateCard(
                ui = ui,
                onWorkOnline = viewModel::workOnline,
                onDownload = {
                    // Claimed before anything suspends, so a double tap starts one download and leaves once.
                    val plan = viewModel.claimDownload()
                    if (plan != null) {
                        scope.launch {
                            val name = if (map != null && frame != null) map.placeName(frame) else null
                            viewModel.download(plan, name)
                            // The map behind this screen shows the area being downloaded.
                            graph.showOnMap.value = MapTarget(plan.bounds)
                            onDone()
                        }
                    }
                },
            )
        }
    }
}

/**
 * Dims the map outside the frame and outlines it, so the area to download stands out. Decorative:
 * the card below says in words what the frame means, so screen readers skip it.
 */
@Composable
private fun FrameShade(frame: Rect) {
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val shade = Color.Black.copy(alpha = SHADE_ALPHA)
        drawRect(shade, Offset.Zero, Size(size.width, frame.top))
        drawRect(shade, Offset(0f, frame.bottom), Size(size.width, size.height - frame.bottom))
        drawRect(shade, Offset(0f, frame.top), Size(frame.left, frame.height))
        drawRect(shade, Offset(frame.right, frame.top), Size(size.width - frame.right, frame.height))
        drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(width = 3.dp.toPx()))
    }
}

@Composable
private fun EstimateCard(ui: SelectAreaUiState, onWorkOnline: () -> Unit, onDownload: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val plan = ui.plan
            // Announced when the map comes to rest, so the size is heard without looking.
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(headline(plan), style = MaterialTheme.typography.titleMedium)
                Text(
                    detail(plan, ui.workOffline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (ui.workOffline) TextButton(onClick = onWorkOnline) { Text(stringResource(Res.string.turn_off)) }
                val label = if (ui.plan?.toFetch?.tiles == 0) Res.string.save_area else Res.string.download
                Button(onClick = onDownload, enabled = ui.canDownload) { Text(stringResource(label)) }
            }
        }
    }
}

@Composable
private fun headline(plan: AreaPlan?): String = when {
    plan == null -> stringResource(Res.string.calculating)
    plan.toFetch.tiles == 0 -> stringResource(Res.string.estimate_all_stored_title)
    !plan.toFetch.withinLimits -> stringResource(Res.string.too_large, Formats.megabytes(plan.toFetch.approxBytes))
    else -> stringResource(Res.string.estimate_size, Formats.megabytes(plan.toFetch.approxBytes))
}

@Composable
private fun detail(plan: AreaPlan?, workOffline: Boolean): String = when {
    workOffline -> stringResource(Res.string.work_offline_on)
    plan == null -> stringResource(Res.string.select_area_hint)
    !plan.toFetch.withinLimits -> stringResource(Res.string.too_large_hint)
    plan.toFetch.tiles == 0 -> stringResource(Res.string.estimate_all_stored)
    plan.alreadyStored > 0 -> stringResource(Res.string.estimate_partly_stored)
    else -> stringResource(Res.string.select_area_hint)
}

private const val SETTLE_MS = 250L
private const val SHADE_ALPHA = 0.35f
