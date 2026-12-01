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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.data.Library
import net.fernweh.data.SortOrder
import net.fernweh.data.TrailSummary
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.OfflineAreas
import net.fernweh.ui.ImportInbox
import net.fernweh.ui.ImportSummary
import net.fernweh.ui.OfflineOfferResult
import net.fernweh.ui.OfflineOffer
import net.fernweh.ui.PendingOffline
import net.fernweh.ui.PlatformFiles
import net.fernweh.ui.TrailActions
import net.fernweh.ui.TrailMessage

/**
 * [trails] is null while the first result is loading, so the screen never shows "no trails" too
 * early. [offline] is the state of each trail's offline map; [offlineOffer] asks to confirm one.
 */
data class LibraryUiState(
    val query: String = "",
    val sort: SortOrder = SortOrder.NEWEST,
    val trails: List<TrailSummary>? = null,
    val offline: Map<String, AreaStatus> = emptyMap(),
    /** What deleting each trail's offline map frees, by trail id. */
    val offlineBytes: Map<String, Long> = emptyMap(),
    val offlineOffer: OfflineOffer? = null,
    /** True while the last "Export all" holds every trail there is, so deleting everything can say a copy exists. */
    val exportedAll: Boolean = false,
)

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
    data object ExportedAll : LibraryMessage

    /** From an action on one trail (share, offline map). */
    data class Trail(val message: TrailMessage) : LibraryMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val library: Library,
    private val inbox: ImportInbox,
    private val files: PlatformFiles,
    private val actions: TrailActions,
    private val offline: OfflineAreas,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(SortOrder.NEWEST)
    private val offer = MutableStateFlow<PendingOffline?>(null)
    /** The trails the last "Export all" saved; the copy counts only while they are still all there is. */
    private val exportedIds = MutableStateFlow<Set<String>?>(null)
    private val allIds = library.trails("", SortOrder.NEWEST).map { trails -> trails.map { it.id }.toSet() }

    val state: StateFlow<LibraryUiState> = combine(query, sort) { q, s -> q to s }
        .flatMapLatest { (q, s) -> library.trails(q, s).map { LibraryUiState(q, s, it) } }
        .combine(actions.offlineStatus) { ui, areas -> ui.copy(offline = areas) }
        .combine(actions.offlineBytes) { ui, bytes -> ui.copy(offlineBytes = bytes) }
        .combine(offer) { ui, o -> ui.copy(offlineOffer = o?.offer) }
        .combine(combine(exportedIds, allIds) { e, all -> e != null && e == all }) { ui, e -> ui.copy(exportedAll = e) }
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
            is LibraryAction.Share -> viewModelScope.launch { actions.share(action.id, action.safely)?.let { tell(it) } }
            is LibraryAction.Rename -> viewModelScope.launch { actions.rename(action.id, action.name) }
            is LibraryAction.Delete -> viewModelScope.launch { actions.delete(action.id)?.let { tell(it) } }
            LibraryAction.ExportAll -> viewModelScope.launch {
                val ids = allIds.first()
                if (files.save(EXPORT_NAME, ZIP_MIME, library.exportAll())) {
                    exportedIds.value = ids
                    _messages.send(LibraryMessage.ExportedAll)
                }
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
            is LibraryAction.MakeOffline -> viewModelScope.launch {
                when (val result = actions.offerOffline(action.id, action.name)) {
                    is OfflineOfferResult.Offer -> offer.value = result.pending
                    is OfflineOfferResult.TooLarge -> tell(TrailMessage.TooLargeForOffline(result.approxBytes))
                    OfflineOfferResult.WorkOffline -> tell(TrailMessage.WorkOfflineOn)
                    OfflineOfferResult.NoGeometry -> Unit
                }
            }
            LibraryAction.ConfirmOffline -> viewModelScope.launch {
                val pending = offer.value ?: return@launch
                offer.value = null
                tell(actions.startOffline(pending))
            }
            LibraryAction.DismissOffline -> offer.value = null
            is LibraryAction.RemoveOffline -> viewModelScope.launch { actions.removeOffline(action.id) }
            else -> Unit
        }
    }

    private suspend fun tell(message: TrailMessage) = _messages.send(LibraryMessage.Trail(message))

    fun workOnline() = actions.workOnline()

    companion object {
        const val ZIP_MIME = "application/zip"
        const val EXPORT_NAME = "fernweh-library.zip"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
