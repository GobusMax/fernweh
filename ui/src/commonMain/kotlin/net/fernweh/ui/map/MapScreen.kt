package net.fernweh.ui.map

import net.fernweh.ui.analysis.AnalysisDialogs
import net.fernweh.ui.analysis.AnalysisRun
import net.fernweh.ui.analysis.AnalysisSlot
import net.fernweh.ui.analysis.TrailAnalysisViewModel
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.ui.analysis.classedLines
import net.fernweh.ui.analysis.rememberAnalysisSlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import net.fernweh.core.geo.LatLon
import net.fernweh.data.MapTurning
import net.fernweh.data.TrailDetails
import net.fernweh.data.details
import net.fernweh.designsystem.MapSheet
import net.fernweh.designsystem.MapSheetState
import net.fernweh.designsystem.SHEET_HANDLE
import net.fernweh.designsystem.SheetHeight
import net.fernweh.designsystem.TrailColors
import net.fernweh.designsystem.rememberMapSheetState
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.Bounds
import net.fernweh.maps.FernwehMap
import net.fernweh.maps.MapTrail
import net.fernweh.maps.OfflineArea
import net.fernweh.maps.OfflineSummary
import net.fernweh.maps.TrailOverlay
import net.fernweh.maps.TrailStyle
import net.fernweh.maps.TurnGesture
import net.fernweh.maps.YouAreHere
import net.fernweh.maps.moveTo
import net.fernweh.maps.northUp
import net.fernweh.maps.placeNameIn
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
import net.fernweh.ui.record.RecordingViewModel
import net.fernweh.ui.record.RecordingUi
import net.fernweh.ui.record.RecordingAction
import net.fernweh.ui.record.RecordingPanel
import net.fernweh.ui.LabeledFab
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import net.fernweh.ui.resources.Res
import net.fernweh.ui.timingFor
import net.fernweh.ui.resources.*
import net.fernweh.ui.text
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.map.MapState

private val trailStyle = TrailStyle(
    line = TrailColors.line,
    lineCasing = TrailColors.lineCasing,
    selected = TrailColors.selected,
    selectedCasing = TrailColors.selectedCasing,
    cursor = TrailColors.cursor,
    you = TrailColors.you,
    recording = TrailColors.recording,
    recordingCasing = TrailColors.recordingCasing,
)

/**
 * The map tab (docs/plans/m1-step4-design.md): all trails on the map; selecting one opens the sheet
 * (Peek, Half, Full trail page); "Show whole trail" (with a trail) and follow-me at the right edge above the sheet;
 * the no-connection banner at the top; Back steps the sheet down, then clears the selection.
 */
@Composable
fun MapScreen(
    graph: AppGraph,
    viewModel: MapViewModel,
    recording: RecordingViewModel,
    analysis: TrailAnalysisViewModel?,
    onOfflineMaps: () -> Unit,
    onSources: () -> Unit,
    onImport: () -> Unit,
    initialTrailId: String?,
    initialSheet: String?,
    onSelectionChange: (String?, String?) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val sheet = rememberMapSheetState()
    val slot = analysis?.let { rememberAnalysisSlot(it, state.selected, graph.now, graph.ridgeLight) }
    val overlay = remember { TrailOverlay() }
    // The saved map view is read before the map is created, so the map opens where it was left.
    val ready by graph.mapViewReady.collectAsState()
    val map = if (ready) {
        rememberFernwehMapState(graph.maps.baseMap, graph.mapView.value, overlay = overlay, trailStyle = trailStyle)
    } else {
        null
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val location = remember { LocationControl() }
    val you = rememberYouAreHere(active = location.locating)
    // Measured per trail: the next trail starts from the defaults, not the last trail's sizes.
    val trailId = state.selected?.details?.summary?.id
    var peek by remember(trailId) { mutableStateOf(PEEK_DEFAULT) }
    var half by remember(trailId) { mutableStateOf<Dp?>(null) }
    val summary by graph.maps.offline.summary.collectAsState()
    val turning by graph.settings.mapTurning.collectAsState(MapTurning.DEFAULT)
    SideEffect { location.headingAllowed = turning.on }
    // While a recording exists, its panel takes the sheet's place at the bottom.
    val recordingUi by recording.state.collectAsState()
    val recordingShown = recordingUi != RecordingUi.Idle
    var panelHeight by remember { mutableStateOf(0.dp) }
    val covered = if (recordingShown) panelHeight else sheet.visibleHeight
    val starter = remember { RecordStart() }
    val density = LocalDensity.current

    SyncOverlay(overlay, state, if (location.locating) you.fix else null, recordingUi.track(), viewModel, slot) {
        sheetForTapOnTrail(sheet.current)?.let { scope.launch { sheet.show(it) } }
    }
    // Back from another tab, the sheet returns at the height it had (and the camera where it was).
    val restored = remember { SheetRestore.of(initialTrailId, initialSheet) }
    ScreenEffects(state, viewModel, sheet, map, snackbar, restored, onSelectionChange, onOfflineMaps)
    if (map != null) MapEffects(graph, map, location, you, turning)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The map's floating buttons stay between the sheet and the status bar (none at Full).
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val controlsBottom = floatingBottom(maxHeight, statusBar, covered, CONTROLS_HEIGHT, CONTROLS_ABOVE)
        val recordBottom = floatingBottom(maxHeight, statusBar, covered, RECORD_HEIGHT, RECORD_ABOVE)
        if (map != null) {
            FernwehMap(
                map,
                Modifier.fillMaxSize(),
                insets = PaddingValues(top = statusBar, bottom = covered),
                turning = turning.gesture(),
                onPanStart = { location.panned() },
                onCredit = onSources,
            )
        }
        Notices(state.problem, summary, viewModel::workOnline, onOfflineMaps, Modifier.align(Alignment.TopCenter))
        if (state.trails?.isEmpty() == true && state.selectedId == null) {
            EmptyMap(onImport, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = CONTROLS_ABOVE))
        }
        Controls(
            bottom = controlsBottom,
            follow = location.follow,
            onShowWhole = state.selected?.let { showWhole(scope, sheet, map, it) },
            onFollow = { location.tap(you.permission) { scope.launch { offerLocationSettings(snackbar, you) } } },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp),
        )
        if (recordingShown) {
            RecordingPanel(
                recordingUi,
                onAction = recording::onAction,
                onResume = {
                    starter.begin(you, onRefused = { scope.launch { offerLocationSettings(snackbar, you) } }) {
                        recording.onAction(RecordingAction.Resume(precise = true))
                        location.followForRecording()
                    }
                },
                onOpenLocationSettings = graph.recorder::openLocationSettings,
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { panelHeight = with(density) { it.height.toDp() } },
            )
        } else {
            RecordButton(recordBottom, Modifier.align(Alignment.BottomStart).padding(start = 16.dp)) {
                starter.begin(you, onRefused = { scope.launch { offerLocationSettings(snackbar, you) } }) {
                    recording.onAction(RecordingAction.Start(precise = true))
                    location.followForRecording()
                }
            }
            TrailSheetArea(state, viewModel, sheet, peek, half, slot, onPeek = { peek = it }, onHalf = { half = it })
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = covered + 8.dp))
    }
    Dialogs(state, viewModel, location, you, analysis)
    // A finished recording opens as the selected trail, then takes the name of the place it went through.
    RecordStartFlow(starter, recording, you, location, snackbar) { trailId ->
        viewModel.onAction(MapAction.Select(trailId))
        map?.let { scope.launch { nameRecording(graph, it, trailId) } }
    }
}

/** The recorded track, while there is one, for the map. */
private fun RecordingUi.track() = when (this) {
    is RecordingUi.Active -> track
    is RecordingUi.Interrupted -> track
    RecordingUi.Idle -> emptyList()
}

/** At [bottom] above the screen's bottom; not drawn when null (no room on the map). */
@Composable
private fun RecordButton(bottom: Dp?, modifier: Modifier, onClick: () -> Unit) {
    if (bottom == null) return
    LabeledFab(stringResource(Res.string.record), AppIcons.Record, onClick = onClick, modifier = modifier.padding(bottom = bottom))
}

/** At the top: why the map can't load, and a download in progress. */
@Composable
private fun Notices(
    problem: ConnectionProblem?,
    summary: OfflineSummary?,
    onWorkOnline: () -> Unit,
    onOfflineMaps: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        problem?.let { Banner(it, onWorkOnline = onWorkOnline) }
        summary?.areas?.firstOrNull { it.status is AreaStatus.Downloading }?.let { DownloadChip(it, onOfflineMaps) }
    }
}

/** Shows [view]'s whole trail, with the sheet lowered to half if it covered the map. */
private fun showWhole(scope: CoroutineScope, sheet: MapSheetState, map: MapState?, view: TrailView): () -> Unit = {
    scope.launch {
        if (sheet.current == SheetHeight.FULL) sheet.show(SheetHeight.HALF)
        boundsOf(view.details)?.let { map?.show(it) }
    }
}

/** The selected trail's sheet (or "Which trail?"), when no recording takes its place. */
@Composable
@Suppress("LongParameterList")
private fun TrailSheetArea(
    state: MapUiState,
    viewModel: MapViewModel,
    sheet: MapSheetState,
    peek: Dp,
    half: Dp?,
    analysis: AnalysisSlot?,
    onPeek: (Dp) -> Unit,
    onHalf: (Dp?) -> Unit,
) {
    MapSheet(
        sheet,
        peekHeight = peek,
        handleLabel = stringResource(Res.string.sheet_handle),
        expandLabel = stringResource(Res.string.sheet_expand),
        collapseLabel = stringResource(Res.string.sheet_collapse),
        halfHeight = half?.let { it + SHEET_HANDLE }.takeIf { state.showsTrail },
        // A trail keeps its handle when dragged down; the "Which trail?" list closes when dragged away.
        keepHandle = state.showsTrail,
        onHidden = { if (state.closesOnHide) viewModel.onAction(MapAction.Deselect) },
    ) {
        SheetBody(
            state,
            sheet.current,
            viewModel,
            analysis,
            onPeek = { onPeek(it + SHEET_HANDLE) },
            onHalf = { onHalf(it) },
            onClose = { viewModel.onAction(MapAction.Deselect) },
        )
    }
}

/** The offer to make a trail offline, and the reason for asking for the location. */
@Composable
private fun Dialogs(
    state: MapUiState,
    viewModel: MapViewModel,
    location: LocationControl,
    you: YouAreHere,
    analysis: TrailAnalysisViewModel?,
) {
    analysis?.let { AnalysisDialogs(it) }
    state.offlineOffer?.let {
        OfflineOfferDialog(it, onConfirm = { viewModel.onAction(MapAction.ConfirmOffline) }) {
            viewModel.onAction(MapAction.DismissOffline)
        }
    }
    if (location.asking) {
        LocationRationale(
            onContinue = {
                location.agreed()
                you.requestPermission()
            },
            onDismiss = { location.asking = false },
        )
    }
}

/**
 * Names an unnamed offline area after what the map shows there, once its labels have drawn (a few
 * tries while tiles load): the largest place inside, else "Near" the closest one around it. A name
 * the user gives later still wins.
 */
private suspend fun nameArea(graph: AppGraph, map: MapState, bounds: Bounds, id: Long) {
    repeat(NAMING_TRIES) {
        delay(NAMING_WAIT_MS)
        val name = map.placeNameIn(bounds) ?: map.placeNameIn(bounds, around = NEAR_MARGIN)?.let { getString(Res.string.area_near, it) }
        if (name != null) {
            graph.maps.offline.rename(id, name, onlyIfUnnamed = true)
            return
        }
    }
}

/**
 * A finished recording is named after its start time; once the map shows it, the largest place
 * labelled along it replaces that name, unless the user renamed it meanwhile.
 */
private suspend fun nameRecording(graph: AppGraph, map: MapState, trailId: String) {
    val details = graph.library.details(trailId) ?: return
    val bounds = boundsOf(details) ?: return
    repeat(NAMING_TRIES) {
        delay(NAMING_WAIT_MS)
        map.placeNameIn(bounds)?.let {
            graph.library.rename(trailId, it, onlyIfNamed = details.summary.name)
            return
        }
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
    restored: SheetRestore?,
    onSelectionChange: (String?, String?) -> Unit,
    onOfflineMaps: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.selectedId, sheet.current) {
        onSelectionChange(state.selectedId, sheet.current.takeIf { it != SheetHeight.HIDDEN }?.name)
    }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m ->
            val action = m.actionLabel()
            // Messages with an action wait for the user; others stay 10 s. All can be closed.
            val shown = snackbar.showSnackbar(
                m.text(),
                actionLabel = action,
                withDismissAction = true,
                duration = timingFor(action),
            )
            if (shown == SnackbarResult.ActionPerformed) {
                if (m == TrailMessage.WorkOfflineOn) viewModel.workOnline() else onOfflineMaps()
            }
        }
    }
    SelectionEffect(state, sheet, map, restored)
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = sheet.current != SheetHeight.HIDDEN || state.selectedId != null || state.whatsHere != null,
        onBackCompleted = {
            val down = sheet.stepDown()
            if (down == null || down == SheetHeight.HIDDEN) viewModel.onAction(MapAction.Deselect) else scope.launch { sheet.show(down) }
        },
    )
}

/**
 * A new selection (or "What's here") lifts the sheet and fits the trail into the map above it;
 * the trail the map comes back to from another tab returns at its height, the camera as it was.
 */
@Composable
private fun SelectionEffect(state: MapUiState, sheet: MapSheetState, map: MapState?, restored: SheetRestore?) {
    var restore by remember { mutableStateOf(restored) }
    val selected = state.selected?.details
    LaunchedEffect(selected?.summary?.id, state.whatsHere != null) {
        when {
            state.whatsHere != null -> {
                restore = null
                sheet.show(SheetHeight.HALF)
            }
            selected != null -> {
                val back = restore?.forTrail(selected.summary.id)
                restore = null
                if (back != null) {
                    sheet.show(back)
                } else {
                    if (sheet.current <= SheetHeight.PEEK) sheet.show(SheetHeight.HALF)
                    boundsOf(selected)?.let { map?.show(it) }
                }
            }
            !state.loadingSelection -> {
                // The remembered trail is gone: the next one chosen opens as new.
                if (state.selectedId == null) restore = null
                sheet.show(SheetHeight.HIDDEN)
            }
        }
    }
}

/** The camera: remembered between starts, "Show on map" requests, follow-me, and north up when turning is off. */
@Composable
private fun MapEffects(graph: AppGraph, map: MapState, location: LocationControl, you: YouAreHere, turning: MapTurning) {
    LaunchedEffect(map, turning.on) { if (!turning.on) map.northUp() }
    LaunchedEffect(map) { snapshotFlow { map.isCameraMoving }.filter { !it }.collect { graph.saveMapView(map.view()) } }
    LaunchedEffect(map) {
        graph.showOnMap.filterNotNull().collect { target ->
            graph.showOnMap.value = null
            map.show(target.bounds)
            graph.saveMapView(map.view())
            target.nameAreaId?.let { id -> nameArea(graph, map, target.bounds, id) }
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
    // The system's permission dialog pauses the app; once it is back, its answer is known.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(location.awaitingAnswer) {
        if (!location.awaitingAnswer) return@LaunchedEffect
        lifecycle.awaitDialogAnswer()
        location.answered(you.permission)
    }
    LaunchedEffect(you.permission) { if (you.permission == YouAreHere.Permission.DENIED) location.stop() }
}

@Composable
@Suppress("LongParameterList")
private fun SheetBody(
    state: MapUiState,
    height: SheetHeight,
    viewModel: MapViewModel,
    analysis: AnalysisSlot?,
    onPeek: (Dp) -> Unit,
    onHalf: (Dp) -> Unit,
    onClose: () -> Unit,
) {
    val whatsHere = state.whatsHere
    val view = state.selected
    when {
        whatsHere != null -> WhatsHereContent(whatsHere) { viewModel.onAction(MapAction.Select(it)) }
        view != null -> TrailSheetContent(
            view = view,
            height = height,
            cursorM = state.cursorM,
            defaultPace = state.pace,
            onAction = viewModel::onAction,
            onClose = onClose,
            onHeaderHeight = onPeek,
            onHalfHeight = onHalf,
            analysis = analysis,
        )
        state.loadingSelection -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
    }
}

/**
 * Copies what the map should draw into the overlay, after composition (no state writes while
 * composing); a tap on the selected trail moves the cursor there and calls [onSelectedTapped].
 */
@Composable
private fun SyncOverlay(
    overlay: TrailOverlay,
    state: MapUiState,
    you: YouAreHere.Fix?,
    recording: List<List<LatLon>>,
    viewModel: MapViewModel,
    analysis: AnalysisSlot?,
    onSelectedTapped: () -> Unit,
) {
    val library = remember(state.trails) { state.trails.orEmpty().map { MapTrail(it.id, it.lines) } }
    val details = state.selected?.details
    val selected = remember(details) { details?.let { MapTrail(it.summary.id, it.lines) } }
    val cursor = state.cursorM?.let { m -> details?.profile?.takeIf { it.points.isNotEmpty() }?.at(m)?.let { LatLon(it.lat, it.lon) } }
    val result = (analysis?.ui?.run as? AnalysisRun.Done)?.result?.takeIf { analysis.ui.trailId == details?.summary?.id }
    val palette = LocalDataPalette.current
    val classed = remember(result, details, palette) {
        if (result == null || details == null) emptyList() else classedLines(details.profile.points, result, palette)
    }
    SideEffect {
        overlay.library = library
        overlay.selected = selected
        overlay.cursor = cursor
        overlay.you = you
        overlay.recording = recording
        overlay.analysis = classed
        overlay.onTrailsTapped = { viewModel.onAction(MapAction.TapTrails(it)) }
        overlay.onSelectedTapped = {
            viewModel.onAction(MapAction.TapSelected(it.lat, it.lon))
            onSelectedTapped()
        }
    }
}

/** Show whole trail (with a trail) and the location button, at [bottom]; not drawn when null (no room on the map). */
@Composable
private fun Controls(bottom: Dp?, follow: Follow, onShowWhole: (() -> Unit)?, onFollow: () -> Unit, modifier: Modifier) {
    if (bottom == null) return
    val followState = stringResource(
        when (follow) {
            Follow.OFF -> Res.string.location_state_off
            Follow.NORTH_UP -> Res.string.location_state_follow
            Follow.HEADING -> Res.string.location_state_heading
        },
    )
    Column(modifier.padding(bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        onShowWhole?.let {
            FilledTonalIconButton(onClick = it, modifier = Modifier.size(CONTROL)) {
                Icon(AppIcons.FitTrail, stringResource(Res.string.show_whole_trail))
            }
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

/** Show whole trail and the location button, stacked. */
private val CONTROLS_HEIGHT = CONTROL * 2 + 12.dp

/** The Record button's height (it grows with the font, so with some to spare) and its margin above the sheet. */
private val RECORD_HEIGHT = 72.dp
private val RECORD_ABOVE = 16.dp

private fun MapTurning.gesture(): TurnGesture = TurnGesture(enabled = on, startDegrees = startDegrees)

private const val NAMING_TRIES = 4
private const val NAMING_WAIT_MS = 1_000L

/** How far around an area to look for a place to call it "Near": the whole screen. */
private val NEAR_MARGIN = 400.dp
private val PEEK_DEFAULT = 176.dp

/** Room for MapLibre's attribution between the sheet and the controls. */
private val CONTROLS_ABOVE = 72.dp
