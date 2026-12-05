package net.fernweh.ui.analysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import net.fernweh.core.track.ProfilePoint
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TrailSnapshot
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.ui.map.TrailView

/** What the trail sheet needs to show an analysis, and what its controls do. */
@Suppress("LongParameterList") // a plain holder of the section's state and callbacks
class AnalysisSlot(
    val ui: TrailAnalysisUi,
    /** The plugin's name, for messages that blame it ("Ridge Light stopped unexpectedly"). */
    val pluginName: String,
    val startLabel: String,
    val now: () -> Long,
    val onStart: () -> Unit,
    val onRetry: () -> Unit,
    val onTurnOn: () -> Unit,
    val onPlan: (Map<String, String>) -> Unit,
    val onUseConnector: (String, Map<String, String>) -> Unit,
    /** Ridge Light, when this slot is its analysis: it draws its own section and profile (first-party). */
    val ridgeLight: RidgeLightPlugin? = null,
)

/** The analysis for the trail the sheet shows: follows the selection, and wires the section's controls. */
@Composable
fun rememberAnalysisSlot(
    vm: TrailAnalysisViewModel,
    selected: TrailView?,
    now: () -> Long,
    ridgeLight: RidgeLightPlugin? = null,
): AnalysisSlot? {
    val snapshot = remember(selected?.details, selected?.estimate?.pace) { selected?.let(::snapshotOf) }
    // The language too: chosen in Settings, it restarts the screens but not the view model.
    LaunchedEffect(snapshot, Locale.current.language) { vm.show(snapshot) }
    val ui by vm.state.collectAsState()
    val current = ui ?: return null
    val language = Locale.current.language
    val descriptor = vm.descriptor
    val contribution = descriptor.contributions.filterIsInstance<Contribution.TrailAnalysis>().firstOrNull()
    return AnalysisSlot(
        ui = current,
        pluginName = descriptor.name.inLanguage(language),
        startLabel = (contribution?.start ?: contribution?.title ?: descriptor.name).inLanguage(language),
        now = now,
        onStart = vm::start,
        onRetry = vm::retry,
        onTurnOn = vm::turnOn,
        onPlan = vm::setPlan,
        onUseConnector = vm::useConnector,
        ridgeLight = ridgeLight?.takeIf { current.pluginId == RidgeLightPlugin.ID },
    )
}

/** A profile point as plugins get it. */
internal fun ProfilePoint.toSnapshotPoint() = SnapshotPoint(distanceM, lat, lon, ele, part)

/** The trail as a plugin sees it: its profile's points and the pace its time estimate uses. */
fun snapshotOf(view: TrailView): TrailSnapshot = TrailSnapshot(
    id = view.details.summary.id,
    name = view.details.summary.name,
    points = view.details.profile.points.map { it.toSnapshotPoint() },
    paceFactor = view.estimate.pace.factor,
)
