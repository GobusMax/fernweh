package net.fernweh.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.fernweh.core.pace.Din33466
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.pace.TimeEstimate
import net.fernweh.core.track.Section
import net.fernweh.core.track.Sections
import net.fernweh.data.Library
import net.fernweh.data.Settings
import net.fernweh.data.TrailDetails
import net.fernweh.data.TrailLine
import net.fernweh.data.TrailSummary
import net.fernweh.data.details
import net.fernweh.data.summaries
import net.fernweh.data.summary
import net.fernweh.data.trailLines
import net.fernweh.maps.AreaStatus
import net.fernweh.net.ConnectionProblem
import net.fernweh.ui.OfflineOffer
import net.fernweh.ui.OfflineOfferResult
import net.fernweh.ui.PendingOffline
import net.fernweh.ui.TrailActions
import net.fernweh.ui.TrailMessage

/**
 * The selected trail with what its sheet shows: [estimate] at the trail's own pace ([trailPace])
 * or the default; [offline] is its offline map's state, if it has one.
 */
data class TrailView(
    val details: TrailDetails,
    val sections: List<Section>,
    val estimate: TimeEstimate,
    val offline: AreaStatus?,
    /** What deleting the offline map frees; null without one. */
    val offlineBytes: Long? = null,
) {
    /** The pace chosen for this trail; null when it walks at the default. */
    val trailPace: PacePreset? get() = details.summary.pace

    /** The walking time at another pace, for choosing one. */
    fun estimateAt(pace: PacePreset): TimeEstimate = Din33466.estimate(details.profile, sections, pace)
}

/**
 * The map screen. [trails] is null until the library is read; [selectedId] is the trail in the
 * route (kept even while its details load); [loadingSelection] is true until they have, so the
 * sheet never says "no data" too early. [whatsHere] lists the trails under a tap that hit several.
 */
data class MapUiState(
    val trails: List<TrailLine>? = null,
    val selectedId: String? = null,
    val selected: TrailView? = null,
    val loadingSelection: Boolean = false,
    val cursorM: Double? = null,
    val whatsHere: List<TrailSummary>? = null,
    val problem: ConnectionProblem? = null,
    val pace: PacePreset = PacePreset.SIGNPOSTS,
    val offlineOffer: OfflineOffer? = null,
) {
    /** The sheet shows this trail (not the "Which trail?" list), so it takes the trail's own heights. */
    val showsTrail: Boolean get() = selected != null && whatsHere == null

    /**
     * Whether the sheet settling hidden closes what it showed. A trail still loading was picked
     * after the sheet began to close (it opens when loaded), so it stays picked.
     */
    val closesOnHide: Boolean get() = selected != null || whatsHere != null
}

sealed interface MapAction {
    data class Select(val id: String) : MapAction
    data object Deselect : MapAction
    data class TapTrails(val ids: List<String>) : MapAction
    data class Cursor(val m: Double) : MapAction
    data class TapSelected(val lat: Double, val lon: Double) : MapAction
    data class Share(val safely: Boolean) : MapAction
    data class Rename(val name: String) : MapAction

    /** Walks the selected trail at [pace]; null: at the default pace. */
    data class SetPace(val pace: PacePreset?) : MapAction
    data object Delete : MapAction
    data object MakeOffline : MapAction
    data object ConfirmOffline : MapAction
    data object DismissOffline : MapAction
    data object RemoveOffline : MapAction
}

private sealed interface Selection {
    data object None : Selection
    data object Loading : Selection
    data class Loaded(val details: TrailDetails, val sections: List<Section>) : Selection
}

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(
    private val library: Library,
    settings: Settings,
    private val actions: TrailActions,
    problem: StateFlow<ConnectionProblem?>,
    initialTrailId: String?,
) : ViewModel() {
    private val selectedId = MutableStateFlow(initialTrailId)
    private val cursor = MutableStateFlow<Double?>(null)
    private val whatsHere = MutableStateFlow<List<TrailSummary>?>(null)
    private val offer = MutableStateFlow<PendingOffline?>(null)

    /** The selected trail's details, following renames; None once it is gone (and the id is dropped). */
    private val selection: Flow<Selection> = selectedId.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf<Selection>(Selection.None)
        flow<Selection> {
            emit(Selection.Loading)
            val details = library.details(id)
            if (details == null) {
                selectedId.compareAndSet(id, null)
                emit(Selection.None)
                return@flow
            }
            val sections = withContext(Dispatchers.Default) { Sections.of(details.profile) }
            emitAll(
                library.summary(id).map { summary ->
                    if (summary == null) Selection.None else Selection.Loaded(details.copy(summary = summary), sections)
                },
            )
        }
    }

    private val selectedView: Flow<Pair<Selection, PacePreset>> =
        combine(selection, settings.pace) { s, pace -> s to pace }

    val state: StateFlow<MapUiState> = combine(
        library.trailLines(),
        combine(selectedView, actions.offlineStatus, actions.offlineBytes) { (s, pace), areas, bytes -> Triple(s, pace, areas to bytes) },
        combine(selectedId, cursor, whatsHere, offer) { id, c, here, o -> Extras(id, c, here, o) },
        problem,
    ) { trails, (selection, pace, offline), extras, connection ->
        val (areas, bytes) = offline
        MapUiState(
            trails = trails,
            selectedId = extras.id,
            selected = (selection as? Selection.Loaded)?.let { loaded ->
                TrailView(
                    loaded.details,
                    loaded.sections,
                    Din33466.estimate(loaded.details.profile, loaded.sections, loaded.details.summary.pace ?: pace),
                    areas[loaded.details.summary.id],
                    bytes[loaded.details.summary.id],
                )
            },
            loadingSelection = selection == Selection.Loading,
            cursorM = extras.cursor,
            whatsHere = extras.whatsHere,
            problem = connection,
            pace = pace,
            offlineOffer = extras.offer?.offer,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MapUiState(selectedId = initialTrailId))

    private data class Extras(val id: String?, val cursor: Double?, val whatsHere: List<TrailSummary>?, val offer: PendingOffline?)

    private val _messages = Channel<TrailMessage>(Channel.BUFFERED)

    /** One-time messages, kept until the screen shows them. */
    val messages: Flow<TrailMessage> = _messages.receiveAsFlow()

    fun onAction(action: MapAction) {
        when (action) {
            is MapAction.Select -> select(action.id)
            MapAction.Deselect -> select(null)
            is MapAction.TapTrails -> when (action.ids.size) {
                0 -> Unit
                1 -> select(action.ids.single())
                else -> viewModelScope.launch { whatsHere.value = library.summaries(action.ids) }
            }
            is MapAction.Cursor -> cursor.value = action.m
            is MapAction.TapSelected -> state.value.selected?.let { cursor.value = it.details.profile.nearest(action.lat, action.lon) }
            else -> onTrailAction(action)
        }
    }

    private fun select(id: String?) {
        whatsHere.value = null
        cursor.value = null
        offer.value = null
        selectedId.value = id
    }

    private fun onTrailAction(action: MapAction) {
        val trail = state.value.selected?.details?.summary ?: return
        viewModelScope.launch {
            when (action) {
                is MapAction.Share -> actions.share(trail.id, action.safely)?.let { _messages.send(it) }
                is MapAction.Rename -> actions.rename(trail.id, action.name)
                is MapAction.SetPace -> library.setPace(trail.id, action.pace)
                MapAction.Delete -> {
                    select(null)
                    actions.delete(trail.id)?.let { _messages.send(it) }
                }
                else -> onOfflineAction(action, trail)
            }
        }
    }

    private suspend fun onOfflineAction(action: MapAction, trail: TrailSummary) {
        when (action) {
            MapAction.MakeOffline -> when (val result = actions.offerOffline(trail.id, trail.name)) {
                is OfflineOfferResult.Offer -> offer.value = result.pending
                is OfflineOfferResult.TooLarge -> _messages.send(TrailMessage.TooLargeForOffline(result.approxBytes))
                OfflineOfferResult.WorkOffline -> _messages.send(TrailMessage.WorkOfflineOn)
                OfflineOfferResult.NoGeometry -> Unit
            }
            MapAction.ConfirmOffline -> offer.value?.let {
                offer.value = null
                _messages.send(actions.startOffline(it))
            }
            MapAction.DismissOffline -> offer.value = null
            MapAction.RemoveOffline -> actions.removeOffline(trail.id)
            else -> Unit
        }
    }

    fun workOnline() = actions.workOnline()

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
