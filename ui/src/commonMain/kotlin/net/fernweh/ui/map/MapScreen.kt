package net.fernweh.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.maplibre.compose.map.MapState
import net.fernweh.core.geo.LatLon
import net.fernweh.data.TrailDetails
import net.fernweh.designsystem.MapSheet
import net.fernweh.designsystem.MapSheetState
import net.fernweh.designsystem.SheetHeight
import net.fernweh.designsystem.TrailColors
import net.fernweh.designsystem.rememberMapSheetState
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.Bounds
import net.fernweh.maps.FernwehMap
import net.fernweh.maps.MapTrail
import net.fernweh.maps.OfflineArea
import net.fernweh.maps.TrailOverlay
import net.fernweh.maps.TrailStyle
import net.fernweh.maps.YouAreHere
import net.fernweh.maps.moveTo
import net.fernweh.maps.rememberFernwehMapState
import net.fernweh.maps.rememberYouAreHere
import net.fernweh.maps.show
import net.fernweh.maps.view
import net.fernweh.net.ConnectionProblem
import net.fernweh.ui.AppGraph
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.OfflineOfferDialog
import net.fernweh.ui.TrailMessage
import net.fernweh.ui.actionLabel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.*
import net.fernweh.ui.text
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Follow-me: off, following with north up, following in the user's direction. */
private enum class Follow { OFF, NORTH_UP, HEADING }

private val trailStyle = TrailStyle(
    line = TrailColors.line,
    lineCasing = TrailColors.lineCasing,
    selected = TrailColors.selected,
    selectedCasing = TrailColors.selectedCasing,
    cursor = TrailColors.cursor,
    you = TrailColors.you,
)

/**
 * The map tab (docs/plans/m1-step4-design.md): all trails on the map; selecting one opens the sheet
 * (Peek, Half, Full trail page); follow-me and "Download area" at the right edge above the sheet;
 * the no-connection banner at the top; Back steps the sheet down, then clears the selection.
 */
@Composable
fun MapScreen(
    graph: AppGraph,
    viewModel: MapViewModel,
    onSelectArea: () -> Unit,
    onOfflineMaps: () -> Unit,
    onImport: () -> Unit,
    onSelectionChange: (String?) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val sheet = rememberMapSheetState()
    val overlay = remember { TrailOverlay() }
    val map = rememberFernwehMapState(graph.maps.baseMap, graph.mapView.value, overlay = overlay, trailStyle = trailStyle)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val location = remember { LocationControl() }
    val you = rememberYouAreHere(active = location.locating)
    var peek by remember { mutableStateOf(PEEK_DEFAULT) }
    val summary by graph.maps.offline.summary.collectAsState()

    SyncOverlay(overlay, state, if (location.locating) you.fix else null, viewModel)
    ScreenEffects(state, viewModel, sheet, map, snackbar, onSelectionChange, onOfflineMaps)
    if (map != null) MapEffects(graph, map, location, you)

    Box(Modifier.fillMaxSize()) {
        if (map != null) {
            FernwehMap(
                map,
                Modifier.fillMaxSize(),
                insets = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = sheet.visibleHeight),
                overlay = overlay,
                trailStyle = trailStyle,
                onPanStart = { location.follow = Follow.OFF },
            )
        }
        Column(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.problem?.let { Banner(it, onWorkOnline = viewModel::workOnline) }
            summary?.areas?.firstOrNull { it.status is AreaStatus.Downloading }?.let { DownloadChip(it, onOfflineMaps) }
        }
        if (state.trails?.isEmpty() == true && state.selectedId == null) {
            EmptyMap(onImport, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = CONTROLS_ABOVE))
        }
        Controls(
            follow = location.follow,
            onSelectArea = onSelectArea,
            onFollow = { location.tap(you) { scope.launch { offerLocationSettings(snackbar, you) } } },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = sheet.visibleHeight + CONTROLS_ABOVE),
        )
        MapSheet(
            sheet,
            peekHeight = peek,
            handleLabel = stringResource(Res.string.sheet_handle),
            expandLabel = stringResource(Res.string.sheet_expand),
            collapseLabel = stringResource(Res.string.sheet_collapse),
        ) {
            SheetBody(
                state,
                sheet.current,
                viewModel,
                onHeight = { scope.launch { sheet.show(it) } },
                onPeek = { peek = it },
            ) { view, from, to ->
                viewModel.onAction(MapAction.Cursor(from))
                scope.launch {
                    sheet.show(SheetHeight.PEEK)
                    rangeBounds(view.details, from, to)?.let { map?.show(it) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = sheet.visibleHeight + 8.dp))
    }
    state.offlineOffer?.let {
        OfflineOfferDialog(it, onConfirm = { viewModel.onAction(MapAction.ConfirmOffline) }) {
            viewModel.onAction(MapAction.DismissOffline)
        }
    }
    if (location.asking) LocationRationale(onContinue = { location.start(you) }, onDismiss = { location.asking = false })
}

/**
 * Follow-me and the location dot: asks for permission only when the button is tapped, with the
 * reason first; a refusal points to the app's settings. Tracking runs only while [locating].
 */
@Stable
private class LocationControl {
    var follow by mutableStateOf(Follow.OFF)
    var locating by mutableStateOf(false)
    var asking by mutableStateOf(false)

    /** The system was asked; if it then still says no, follow-me stops instead of waiting forever. */
    var requested by mutableStateOf(false)

    fun tap(you: YouAreHere, onDenied: () -> Unit) {
        when (you.permission) {
            YouAreHere.Permission.GRANTED -> {
                locating = true
                follow = Follow.entries[(follow.ordinal + 1) % Follow.entries.size]
            }
            YouAreHere.Permission.UNKNOWN -> asking = true
            YouAreHere.Permission.DENIED -> onDenied()
        }
    }

    /** The user agreed to the reason: ask the system and follow once allowed. */
    fun start(you: YouAreHere) {
        asking = false
        locating = true
        follow = Follow.NORTH_UP
        requested = true
        you.requestPermission()
    }

    fun stop() {
        follow = Follow.OFF
        locating = false
        requested = false
    }
}

private suspend fun offerLocationSettings(snackbar: SnackbarHostState, you: YouAreHere) {
    val result = snackbar.showSnackbar(getString(Res.string.location_denied), getString(Res.string.open_settings))
    if (result == SnackbarResult.ActionPerformed) you.openSettings()
}

/** Selection, messages, Back and the route: everything that follows the view model's state. */
@Suppress("LongParameterList")
@Composable
private fun ScreenEffects(
    state: MapUiState,
    viewModel: MapViewModel,
    sheet: MapSheetState,
    map: MapState?,
    snackbar: SnackbarHostState,
    onSelectionChange: (String?) -> Unit,
    onOfflineMaps: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.selectedId) { onSelectionChange(state.selectedId) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m ->
            if (snackbar.showSnackbar(m.text(), actionLabel = m.actionLabel()) == SnackbarResult.ActionPerformed) {
                if (m == TrailMessage.WorkOfflineOn) viewModel.workOnline() else onOfflineMaps()
            }
        }
    }
    // A new selection (or "What's here") lifts the sheet and fits the trail into the map above it.
    val selected = state.selected?.details
    LaunchedEffect(selected?.summary?.id, state.whatsHere != null) {
        when {
            state.whatsHere != null -> sheet.show(SheetHeight.HALF)
            selected != null -> {
                if (sheet.current == SheetHeight.HIDDEN || sheet.current == SheetHeight.PEEK) sheet.show(SheetHeight.HALF)
                boundsOf(selected)?.let { map?.show(it) }
            }
            !state.loadingSelection -> sheet.show(SheetHeight.HIDDEN)
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = sheet.current != SheetHeight.HIDDEN || state.selectedId != null || state.whatsHere != null,
        onBackCompleted = {
            val down = sheet.stepDown()
            if (down == null || down == SheetHeight.HIDDEN) viewModel.onAction(MapAction.Deselect) else scope.launch { sheet.show(down) }
        },
    )
}

/** The camera: remembered between starts, "Show on map" requests, and follow-me. */
@Composable
private fun MapEffects(graph: AppGraph, map: MapState, location: LocationControl, you: YouAreHere) {
    LaunchedEffect(map) { snapshotFlow { map.isCameraMoving }.filter { !it }.collect { graph.saveMapView(map.view()) } }
    LaunchedEffect(map) {
        graph.showOnMap.filterNotNull().collect { bounds ->
            graph.showOnMap.value = null
            map.show(bounds)
            graph.saveMapView(map.view())
        }
    }
    DisposableEffect(map) { onDispose { graph.saveMapView(map.view()) } }
    LaunchedEffect(map, location.follow) {
        val follow = location.follow
        if (follow == Follow.OFF) return@LaunchedEffect
        snapshotFlow { you.fix }.filterNotNull().collect { fix ->
            map.moveTo(fix.lat, fix.lon, if (follow == Follow.HEADING) fix.bearing ?: 0.0 else 0.0)
        }
    }
    LaunchedEffect(you.permission) {
        val refused = you.permission == YouAreHere.Permission.DENIED ||
            location.requested && you.permission != YouAreHere.Permission.GRANTED
        if (refused) location.stop()
    }
}

@Composable
private fun SheetBody(
    state: MapUiState,
    height: SheetHeight,
    viewModel: MapViewModel,
    onHeight: (SheetHeight) -> Unit,
    onPeek: (androidx.compose.ui.unit.Dp) -> Unit,
    onShowRange: (TrailView, Double, Double) -> Unit,
) {
    val whatsHere = state.whatsHere
    val view = state.selected
    when {
        whatsHere != null -> WhatsHereContent(whatsHere) { viewModel.onAction(MapAction.Select(it)) }
        view != null -> TrailSheetContent(
            view = view,
            height = height,
            cursorM = state.cursorM,
            onAction = viewModel::onAction,
            onHeight = onHeight,
            onShowRange = { from, to -> onShowRange(view, from, to) },
            onHeaderHeight = { onPeek(it + HANDLE_AND_PADDING) },
        )
        state.loadingSelection -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
    }
}

/** Copies what the map should draw into the overlay, after composition (no state writes while composing). */
@Composable
private fun SyncOverlay(overlay: TrailOverlay, state: MapUiState, you: YouAreHere.Fix?, viewModel: MapViewModel) {
    val library = remember(state.trails) { state.trails.orEmpty().map { MapTrail(it.id, it.lines) } }
    val details = state.selected?.details
    val selected = remember(details) { details?.let { MapTrail(it.summary.id, it.lines) } }
    val cursor = state.cursorM?.let { m -> details?.profile?.takeIf { it.points.isNotEmpty() }?.at(m)?.let { LatLon(it.lat, it.lon) } }
    SideEffect {
        overlay.library = library
        overlay.selected = selected
        overlay.cursor = cursor
        overlay.you = you
        overlay.onTrailsTapped = { viewModel.onAction(MapAction.TapTrails(it)) }
        overlay.onSelectedTapped = { viewModel.onAction(MapAction.TapSelected(it.lat, it.lon)) }
    }
}

@Composable
private fun Controls(follow: Follow, onSelectArea: () -> Unit, onFollow: () -> Unit, modifier: Modifier) {
    val followState = stringResource(
        when (follow) {
            Follow.OFF -> Res.string.location_state_off
            Follow.NORTH_UP -> Res.string.location_state_follow
            Follow.HEADING -> Res.string.location_state_heading
        },
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalIconButton(onClick = onSelectArea, modifier = Modifier.size(CONTROL)) {
            Icon(AppIcons.Download, stringResource(Res.string.download_area))
        }
        FilledTonalIconButton(onClick = onFollow, modifier = Modifier.size(CONTROL).semantics { stateDescription = followState }) {
            Icon(
                when (follow) {
                    Follow.OFF -> AppIcons.LocationOff
                    Follow.NORTH_UP -> AppIcons.LocationOn
                    Follow.HEADING -> AppIcons.Heading
                },
                stringResource(Res.string.location_label),
            )
        }
    }
}

/** Why the map cannot load, and that downloaded maps still work (goal 9). */
@Composable
private fun Banner(problem: ConnectionProblem, onWorkOnline: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 2.dp,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when (problem) {
                        ConnectionProblem.WORK_OFFLINE -> Res.string.problem_work_offline
                        ConnectionProblem.NO_NETWORK -> Res.string.problem_no_network
                        ConnectionProblem.UNREACHABLE -> Res.string.problem_unreachable
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (problem == ConnectionProblem.WORK_OFFLINE) {
                TextButton(onClick = onWorkOnline) {
                    Text(stringResource(Res.string.turn_off), color = MaterialTheme.colorScheme.inversePrimary)
                }
            }
        }
    }
}

@Composable
private fun EmptyMap(onImport: () -> Unit, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.empty_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.map_empty_text), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onImport) { Text(stringResource(Res.string.import_gpx)) }
        }
    }
}

@Composable
private fun LocationRationale(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.location_rationale_title)) },
        text = { Text(stringResource(Res.string.location_rationale_text)) },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(Res.string.continue_label)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.not_now)) } },
    )
}

/** Which area is downloading and how far it is; opens the offline maps. */
@Composable
private fun DownloadChip(area: OfflineArea, onClick: () -> Unit) {
    val progress = (area.status as AreaStatus.Downloading).progress
    val fraction = if (progress.total == 0) 0f else progress.done.toFloat() / progress.total
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // No live region: it changes with every tile. The app's snackbar announces the end.
            val name = area.record.name ?: stringResource(Res.string.area_unnamed)
            Text(
                stringResource(Res.string.download_status, name, Formats.percent(fraction.toDouble())),
                style = MaterialTheme.typography.labelLarge,
            )
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.width(200.dp))
        }
    }
}

/** The trail's extent (its lines, or its waypoints), never a single point. */
private fun boundsOf(details: TrailDetails): Bounds? =
    boundsAround(details.lines.flatten() + details.waypoints.map { LatLon(it.point.lat, it.point.lon) })

private fun rangeBounds(details: TrailDetails, fromM: Double, toM: Double): Bounds? =
    boundsAround(details.profile.points.filter { it.distanceM in fromM..toM }.map { LatLon(it.lat, it.lon) })

private fun boundsAround(points: List<LatLon>): Bounds? {
    if (points.isEmpty()) return null
    val pad = MIN_SPAN_DEGREES / 2
    return Bounds(
        points.minOf { it.lon } - pad,
        points.minOf { it.lat } - pad,
        points.maxOf { it.lon } + pad,
        points.maxOf { it.lat } + pad,
    )
}

private const val MIN_SPAN_DEGREES = 0.004
private val CONTROL = 48.dp
private val PEEK_DEFAULT = 176.dp
private val HANDLE_AND_PADDING = 56.dp

/** Room for MapLibre's attribution between the sheet and the controls. */
private val CONTROLS_ABOVE = 72.dp
