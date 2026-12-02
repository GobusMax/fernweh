package net.fernweh.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.fernweh.core.geo.LatLon
import net.fernweh.core.record.recordingTimeMs
import net.fernweh.core.track.TrackStats
import net.fernweh.data.ActiveRecording
import net.fernweh.data.RecordedPoint
import net.fernweh.data.RecordingState
import net.fernweh.data.Recordings
import net.fernweh.data.parts

/** The recording panel: nothing to show, a recording in progress, or one whose service died. */
sealed interface RecordingUi {
    data object Idle : RecordingUi

    /** [problem]: the GPS is not delivering (waiting, lost, location off), shown with its way out. */
    data class Active(
        val startedAt: Long,
        val state: RecordingState,
        val timeMs: Long,
        val distanceM: Double,
        val ascentM: Double?,
        val elevationM: Double?,
        val problem: RecorderStatus?,
        val notificationsOff: Boolean,
        val track: List<List<LatLon>>,
    ) : RecordingUi

    /** The app's process ended while recording; [at] is the last point's time. */
    data class Interrupted(val startedAt: Long, val at: Long, val distanceM: Double, val track: List<List<LatLon>>) : RecordingUi
}

sealed interface RecordingAction {
    /** [precise]: the location permission covers precise location (approximate can't record). */
    data class Start(val precise: Boolean) : RecordingAction
    data object Pause : RecordingAction
    /** [precise]: as for [Start]; without it, the service can't run (and Android would refuse it). */
    data class Resume(val precise: Boolean) : RecordingAction
    data class Finish(val name: String) : RecordingAction
    data object Discard : RecordingAction
}

sealed interface RecordingEvent {
    /** Only approximate location is allowed: ask for precise before recording. */
    data object AskPrecise : RecordingEvent
    data class Finished(val trailId: String) : RecordingEvent
}

/**
 * Recording on the map (docs/plans/m1-step5-design.md). The database's recording is the truth;
 * the service follows it. Finishing and discarding need a pause first (or an interrupted
 * recording); the clock counts recording time only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordingViewModel(
    private val recordings: Recordings,
    private val host: RecorderHost,
    private val now: () -> Long,
) : ViewModel() {
    /** This screen started or resumed the service, so its brief absence isn't an interruption. */
    private val startedHere = MutableStateFlow(false)
    private val notificationsOff = MutableStateFlow(false)

    private val _events = Channel<RecordingEvent>(Channel.BUFFERED)
    val events: Flow<RecordingEvent> = _events.receiveAsFlow()

    private val points: Flow<List<RecordedPoint>> = recordings.active.map { it?.id }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else recordings.points(id) }

    /** Once a second while recording, so the clock runs between points. */
    private val ticks: Flow<Unit> = recordings.active.map { it?.state == RecordingState.RECORDING }.distinctUntilChanged()
        .flatMapLatest { running ->
            if (!running) {
                flowOf(Unit)
            } else {
                flow {
                    while (true) {
                        emit(Unit)
                        delay(TICK_MS)
                    }
                }
            }
        }

    val state: StateFlow<RecordingUi> = combine(
        combine(recordings.active, points) { a, p -> a to p },
        combine(host.status, startedHere, notificationsOff) { s, here, off -> Triple(s, here, off) },
        ticks,
    ) { (active, pts), (status, here, off), _ -> ui(active, pts, status, here, off) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RecordingUi.Idle)

    private fun ui(
        active: ActiveRecording?,
        points: List<RecordedPoint>,
        status: RecorderStatus,
        here: Boolean,
        off: Boolean,
    ): RecordingUi {
        if (active == null) return RecordingUi.Idle
        val parts = points.parts()
        val stats = TrackStats.of(parts)
        val track = parts.map { part -> part.map { LatLon(it.lat, it.lon) } }
        if (isInterrupted(active, status, here)) {
            val at = points.lastOrNull()?.time ?: active.segmentStartedAt ?: active.startedAt
            return RecordingUi.Interrupted(active.startedAt, at, stats.distanceM, track)
        }
        val recording = active.state == RecordingState.RECORDING
        return RecordingUi.Active(
            startedAt = active.startedAt,
            state = active.state,
            timeMs = recordingTimeMs(active.activeMs, active.segmentStartedAt.takeIf { recording }, now()),
            distanceM = stats.distanceM,
            ascentM = stats.ascentM,
            elevationM = points.lastOrNull()?.ele,
            problem = status.takeIf { recording && it in PROBLEMS },
            notificationsOff = off,
            track = track,
        )
    }

    private fun isInterrupted(active: ActiveRecording, status: RecorderStatus, here: Boolean) =
        active.state == RecordingState.RECORDING && status == RecorderStatus.STOPPED && !here

    fun onAction(action: RecordingAction) {
        viewModelScope.launch {
            when (action) {
                is RecordingAction.Start -> start(action.precise)
                RecordingAction.Pause -> recordings.pause()
                is RecordingAction.Resume -> if (!action.precise) {
                    _events.send(RecordingEvent.AskPrecise)
                } else {
                    startedHere.value = true
                    recordings.resume()
                    host.startService()
                }
                is RecordingAction.Finish -> if (mayEnd()) {
                    startedHere.value = false
                    recordings.finish(action.name)?.let { _events.send(RecordingEvent.Finished(it)) }
                }
                RecordingAction.Discard -> if (mayEnd()) {
                    startedHere.value = false
                    recordings.discard()
                }
            }
        }
    }

    private suspend fun start(precise: Boolean) {
        if (!precise) {
            _events.send(RecordingEvent.AskPrecise)
            return
        }
        if (!host.notificationsAllowed()) notificationsOff.value = !host.askNotifications()
        startedHere.value = true
        recordings.start()
        host.startService()
    }

    /** Pause first: only a paused or interrupted recording can be finished or discarded. */
    private suspend fun mayEnd(): Boolean {
        val active = recordings.active.first() ?: return false
        return active.state == RecordingState.PAUSED || isInterrupted(active, host.status.value, startedHere.value)
    }

    private companion object {
        const val TICK_MS = 1_000L
        const val STOP_TIMEOUT_MS = 5_000L
        val PROBLEMS = setOf(RecorderStatus.WAITING_FOR_FIX, RecorderStatus.GPS_LOST, RecorderStatus.LOCATION_OFF)
    }
}
