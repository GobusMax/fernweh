package net.fernweh.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.data.ExportResult
import net.fernweh.data.Library
import net.fernweh.data.SortOrder
import net.fernweh.data.TrailSummary
import net.fernweh.maps.AreaKind
import net.fernweh.maps.AreaPlan
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.CorridorLayer
import net.fernweh.maps.OfflineAreas
import net.fernweh.net.Gateway
import net.fernweh.ui.ImportInbox
import net.fernweh.ui.ImportSummary
import net.fernweh.ui.PlatformFiles

/**
 * [trails] is null while the first result is loading, so the screen never shows "no trails" too
 * early. [offline] is the state of each trail's offline map; [offlineOffer] asks to confirm one.
 */
data class LibraryUiState(
    val query: String = "",
    val sort: SortOrder = SortOrder.NEWEST,
    val trails: List<TrailSummary>? = null,
    val offline: Map<String, AreaStatus> = emptyMap(),
    val offlineOffer: OfflineOffer? = null,
)

/**
 * "Make available offline" for [name], about [approxBytes] to download ([alreadyStored]: nothing
 * to download), waiting for the user's yes.
 */
data class OfflineOffer(val trailId: String, val name: String, val approxBytes: Long, val alreadyStored: Boolean = false)

sealed interface LibraryAction {
    data class Search(val query: String) : LibraryAction
    data class Sort(val order: SortOrder) : LibraryAction
    data object Import : LibraryAction
    data class Share(val id: String, val safely: Boolean) : LibraryAction
    data class Rename(val id: String, val name: String) : LibraryAction
    data class Delete(val id: String) : LibraryAction
    data object ExportAll : LibraryAction
    data object DeleteAll : LibraryAction
    data class MakeOffline(val id: String, val name: String) : LibraryAction
    data object ConfirmOffline : LibraryAction
    data object DismissOffline : LibraryAction
    data class RemoveOffline(val id: String) : LibraryAction
}

/** Something to tell the user once (a snackbar). */
sealed interface LibraryMessage {
    data class Imported(val summary: ImportSummary) : LibraryMessage
    data object NothingLeftToShare : LibraryMessage
    data object ExportedAll : LibraryMessage
    data class OfflineStarted(val name: String) : LibraryMessage
    data class TooLargeForOffline(val approxBytes: Long) : LibraryMessage
    data object WorkOfflineOn : LibraryMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val library: Library,
    private val inbox: ImportInbox,
    private val files: PlatformFiles,
    private val offline: OfflineAreas,
    private val gateway: Gateway,
    private val pluginLayers: List<CorridorLayer>,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(SortOrder.NEWEST)
    private val offer = MutableStateFlow<Pair<OfflineOffer, AreaPlan>?>(null)

    private val trailAreas = offline.summary.map { summary ->
        summary?.areas.orEmpty().mapNotNull { area -> area.record.trailId?.let { it to area.status } }.toMap()
    }

    val state: StateFlow<LibraryUiState> = combine(query, sort) { q, s -> q to s }
        .flatMapLatest { (q, s) -> library.trails(q, s).map { LibraryUiState(q, s, it) } }
        .combine(trailAreas) { ui, areas -> ui.copy(offline = areas) }
        .combine(offer) { ui, o -> ui.copy(offlineOffer = o?.first) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LibraryUiState())

    private val _messages = Channel<LibraryMessage>(Channel.BUFFERED)
    /** One-time messages, kept until the screen shows them (none is lost while it is away). */
    val messages: Flow<LibraryMessage> = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            inbox.pending.filterNotNull().collect {
                _messages.send(LibraryMessage.Imported(it))
                inbox.shown(it)
            }
        }
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.Search -> query.value = action.query
            is LibraryAction.Sort -> sort.value = action.order
            LibraryAction.Import -> viewModelScope.launch { inbox.import(files.pickGpx().map { it.name to it.bytes }) }
            is LibraryAction.Share -> viewModelScope.launch {
                when (val result = library.export(action.id, action.safely)) {
                    is ExportResult.Gpx -> files.share(result.fileName, GPX_MIME, result.bytes)
                    ExportResult.NothingLeft -> _messages.send(LibraryMessage.NothingLeftToShare)
                    ExportResult.NotFound -> Unit
                }
            }
            is LibraryAction.Rename -> viewModelScope.launch {
                library.rename(action.id, action.name)
                offline.renameTrail(action.id, action.name)
            }
            is LibraryAction.Delete -> viewModelScope.launch {
                library.delete(action.id)
                offline.deleteTrail(action.id)
            }
            LibraryAction.ExportAll -> viewModelScope.launch {
                if (files.save(EXPORT_NAME, ZIP_MIME, library.exportAll())) _messages.send(LibraryMessage.ExportedAll)
            }
            LibraryAction.DeleteAll -> viewModelScope.launch {
                library.deleteAll()
                offline.deleteAllTrails()
            }
            is LibraryAction.MakeOffline, LibraryAction.ConfirmOffline, LibraryAction.DismissOffline, is LibraryAction.RemoveOffline ->
                onOfflineAction(action)
        }
    }

    private fun onOfflineAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.MakeOffline -> viewModelScope.launch { offerOffline(action.id, action.name) }
            LibraryAction.ConfirmOffline -> viewModelScope.launch {
                val (o, plan) = offer.value ?: return@launch
                offer.value = null
                offline.start(plan, o.name, AreaKind.TRAIL, o.trailId)
                _messages.send(LibraryMessage.OfflineStarted(o.name))
            }
            LibraryAction.DismissOffline -> offer.value = null
            is LibraryAction.RemoveOffline -> viewModelScope.launch { offline.deleteTrail(action.id) }
            else -> Unit
        }
    }

    /** Works out the trail's corridor and asks the user, or says why it cannot be downloaded. */
    private suspend fun offerOffline(id: String, name: String) {
        if (gateway.offline.value) return _messages.send(LibraryMessage.WorkOfflineOn)
        val lines = library.document(id)?.lines()?.filter { it.isNotEmpty() }.orEmpty()
        if (lines.isEmpty()) return
        val plan = offline.planTrail(lines, pluginLayers)
        if (!plan.toFetch.withinLimits) return _messages.send(LibraryMessage.TooLargeForOffline(plan.toFetch.approxBytes))
        offer.value = OfflineOffer(id, name, plan.toFetch.approxBytes, alreadyStored = plan.toFetch.tiles == 0) to plan
    }

    fun workOnline() {
        gateway.offline.value = false
    }

    companion object {
        const val GPX_MIME = "application/gpx+xml"
        const val ZIP_MIME = "application/zip"
        const val EXPORT_NAME = "fernweh-library.zip"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
