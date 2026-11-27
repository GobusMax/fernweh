package net.fernweh.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.maps.AreaPlan
import net.fernweh.maps.Bounds
import net.fernweh.maps.OfflineAreas
import net.fernweh.net.Gateway

/** [plan] is null while the map moves or the plan is being worked out, so no stale size is shown. */
data class SelectAreaUiState(val plan: AreaPlan? = null, val workOffline: Boolean = false) {
    val canDownload: Boolean get() = plan != null && plan.toFetch.withinLimits && !workOffline
}

/** Choosing an area to download: its size against the provider's limits, then the download. */
class SelectAreaViewModel(private val offline: OfflineAreas, private val gateway: Gateway) : ViewModel() {
    private val plan = MutableStateFlow<AreaPlan?>(null)
    private var planning: Job? = null

    val state: StateFlow<SelectAreaUiState> = combine(plan, gateway.offline) { p, off -> SelectAreaUiState(p, off) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SelectAreaUiState())

    /** The map started moving: the frame's area is about to change. */
    fun onMoving() {
        planning?.cancel()
        plan.value = null
    }

    /** The map came to rest with [bounds] in the frame. */
    fun onFrame(bounds: Bounds) {
        planning?.cancel()
        plan.value = null
        planning = viewModelScope.launch { plan.value = offline.planRegion(bounds) }
    }

    fun workOnline() {
        gateway.offline.value = false
    }

    /** Starts the download of the area in the frame, named [name]; false if it cannot start. */
    suspend fun download(name: String?): Boolean {
        val current = state.value
        val p = current.plan ?: return false
        if (!current.canDownload) return false
        offline.start(p, name)
        return true
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
