package net.fernweh.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.data.ExportResult
import net.fernweh.data.Library
import net.fernweh.data.SortOrder
import net.fernweh.data.TrailSummary
import net.fernweh.ui.ImportInbox
import net.fernweh.ui.ImportSummary
import net.fernweh.ui.PlatformFiles

/** [trails] is null while the first result is loading, so the screen never shows "no trails" too early. */
data class LibraryUiState(
    val query: String = "",
    val sort: SortOrder = SortOrder.NEWEST,
    val trails: List<TrailSummary>? = null,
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
}

/** Something to tell the user once (a snackbar). */
sealed interface LibraryMessage {
    data class Imported(val summary: ImportSummary) : LibraryMessage
    data object NothingLeftToShare : LibraryMessage
    data object ExportedAll : LibraryMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val library: Library,
    private val inbox: ImportInbox,
    private val files: PlatformFiles,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(SortOrder.NEWEST)

    val state: StateFlow<LibraryUiState> = combine(query, sort) { q, s -> q to s }
        .flatMapLatest { (q, s) -> library.trails(q, s).map { LibraryUiState(q, s, it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LibraryUiState())

    private val _messages = MutableSharedFlow<LibraryMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<LibraryMessage> = _messages

    init {
        viewModelScope.launch {
            inbox.pending.filterNotNull().collect {
                _messages.emit(LibraryMessage.Imported(it))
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
                    ExportResult.NothingLeft -> _messages.emit(LibraryMessage.NothingLeftToShare)
                    ExportResult.NotFound -> Unit
                }
            }
            is LibraryAction.Rename -> viewModelScope.launch { library.rename(action.id, action.name) }
            is LibraryAction.Delete -> viewModelScope.launch { library.delete(action.id) }
            LibraryAction.ExportAll -> viewModelScope.launch {
                if (files.save(EXPORT_NAME, ZIP_MIME, library.exportAll())) _messages.emit(LibraryMessage.ExportedAll)
            }
            LibraryAction.DeleteAll -> viewModelScope.launch { library.deleteAll() }
        }
    }

    companion object {
        const val GPX_MIME = "application/gpx+xml"
        const val ZIP_MIME = "application/zip"
        const val EXPORT_NAME = "fernweh-library.zip"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
