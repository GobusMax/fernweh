package net.fernweh.ui.offline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.maps.OfflineAreas
import net.fernweh.maps.OfflineSummary
import net.fernweh.net.Gateway

/** [summary] is null while the store is read for the first time, so "no areas" is never shown too early. */
data class OfflineMapsUiState(val summary: OfflineSummary? = null, val freeBytes: Long? = null)

sealed interface OfflineMapsAction {
    data class Stop(val id: Long) : OfflineMapsAction
    data class Resume(val id: Long) : OfflineMapsAction
    data class Rename(val id: Long, val name: String) : OfflineMapsAction
    data class Delete(val id: Long) : OfflineMapsAction
}

sealed interface OfflineMapsMessage {
    /** "Resume" with the offline switch on would only fail. */
    data object WorkOfflineOn : OfflineMapsMessage
}

class OfflineMapsViewModel(
    private val offline: OfflineAreas,
    private val gateway: Gateway,
    private val freeBytes: () -> Long,
) : ViewModel() {
    val state: StateFlow<OfflineMapsUiState> = offline.summary
        .map { OfflineMapsUiState(it, freeBytes()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OfflineMapsUiState())

    private val _messages = Channel<OfflineMapsMessage>(Channel.BUFFERED)
    /** One-time messages, kept until the screen shows them (none is lost while it is away). */
    val messages: Flow<OfflineMapsMessage> = _messages.receiveAsFlow()

    fun onAction(action: OfflineMapsAction) {
        when (action) {
            is OfflineMapsAction.Stop -> offline.stop(action.id)
            is OfflineMapsAction.Resume ->
                if (gateway.offline.value) _messages.trySend(OfflineMapsMessage.WorkOfflineOn) else offline.resume(action.id)
            is OfflineMapsAction.Rename -> viewModelScope.launch { offline.rename(action.id, action.name) }
            is OfflineMapsAction.Delete -> viewModelScope.launch { offline.delete(action.id) }
        }
    }

    fun workOnline() {
        gateway.offline.value = false
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
