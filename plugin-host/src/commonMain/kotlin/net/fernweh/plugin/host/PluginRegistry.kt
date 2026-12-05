@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugin.host

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.FernwehPlugin
import net.fernweh.plugin.api.PLUGIN_API_LEVEL
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult
import net.fernweh.plugin.api.TrailAnalysisV1
import net.fernweh.plugin.api.TrailSnapshot

sealed interface PluginStatus {
    data object Active : PluginStatus

    data class Off(val reason: OffReason) : PluginStatus
}

sealed interface OffReason {
    /** The plugin needs host API [min]..[max]; this host has [host]. */
    data class IncompatibleApi(val min: Int, val max: Int, val host: Int) : OffReason

    /** It failed too often this session; [lastError] is the last failure's message. */
    data class Failing(val lastError: String) : OffReason

    /** The user turned it off. */
    data object TurnedOff : OffReason
}

/** What a run of a plugin brings: the plugin's own events, or the host's word that it failed. */
sealed interface RunEvent {
    data class Event(val event: AnalysisEvent) : RunEvent

    data class Failed(val failure: Failure) : RunEvent
}

enum class Failure { CRASHED, TIMED_OUT, TURNED_OFF }

/**
 * The plugins the app ships (docs/adr/0010-plugin-host.md): an explicit list, read by their
 * descriptors first. A plugin outside the host's API range is turned off with the reason; one that
 * fails [maxFailures] times in a session is turned off too. Plugin code is only called when
 * something is analysed, on [dispatcher], with a limit of [timeoutMs] on its own time: time in the
 * host's calls (terrain downloads, connector requests) doesn't count, a slow connection isn't the
 * plugin's fault.
 */
class PluginRegistry(
    plugins: List<FernwehPlugin>,
    hostApi: Int = PLUGIN_API_LEVEL,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val maxFailures: Int = DEFAULT_MAX_FAILURES,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val log: (String) -> Unit = {},
) {
    val entries: List<PluginEntry> = plugins.map { plugin ->
        val d = plugin.descriptor
        val status = if (hostApi in d.minHostApi..d.maxHostApi) {
            PluginStatus.Active
        } else {
            log("Plugin ${d.id} needs host API ${d.minHostApi}..${d.maxHostApi}, host has $hostApi: turned off")
            PluginStatus.Off(OffReason.IncompatibleApi(d.minHostApi, d.maxHostApi, hostApi))
        }
        PluginEntry(plugin, status)
    }

    init {
        val ids = entries.map { it.descriptor.id }
        require(ids.size == ids.toSet().size) { "Duplicate plugin ids: $ids" }
    }

    val descriptors: List<PluginDescriptor> get() = entries.map { it.descriptor }

    fun entry(id: String): PluginEntry? = entries.firstOrNull { it.descriptor.id == id }

    /** One plugin, its status, and the only way to run it. */
    inner class PluginEntry internal constructor(private val plugin: FernwehPlugin, initial: PluginStatus) {
        val descriptor: PluginDescriptor = plugin.descriptor
        private val _status = MutableStateFlow(initial)
        val status: StateFlow<PluginStatus> = _status.asStateFlow()
        private var failures = 0
        /** The plugin's analysis, made when first needed and again after [turnOn] (as a restart would). */
        private var analysis: TrailAnalysisV1? = null

        private fun analysis(): TrailAnalysisV1? = analysis ?: plugin.trailAnalysis().also { analysis = it }

        /**
         * Runs the plugin's trail analysis. Its events pass through; a crash or timeout ends the
         * run with [RunEvent.Failed] instead of reaching the caller, and counts as a failure.
         * Cancelling the collection cancels the analysis.
         */
        fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost): Flow<RunEvent> = channelFlow {
            if (_status.value != PluginStatus.Active) {
                send(RunEvent.Failed(Failure.TURNED_OFF))
                return@channelFlow
            }
            val timed = TimedHost(host)
            var timedOut = false
            var turnedOff = false
            // Once the result is out, the user has their answer: what the plugin does after it (Ridge
            // Light's comparisons) has no time limit, and a crash there doesn't take the result away.
            val delivered = CompletableDeferred<Unit>()
            try {
                val events = analysis()?.analyse(trail, plan, timed) ?: error("${descriptor.id} has no trail analysis")
                coroutineScope {
                    // In this coroutine (not flowOn), so events sent before a crash still arrive.
                    val run = launch {
                        withContext(dispatcher) {
                            events.collect {
                                send(RunEvent.Event(it))
                                if (it is AnalysisEvent.Done) delivered.complete(Unit)
                            }
                        }
                    }
                    val watch = launch {
                        timed.awaitPluginTime(timeoutMs) { delivered.isCompleted }
                        if (!delivered.isCompleted) {
                            timedOut = true
                            run.cancel()
                        }
                    }
                    val off = launch {
                        _status.first { it != PluginStatus.Active }
                        turnedOff = true
                        run.cancel()
                    }
                    run.join()
                    watch.cancel()
                    off.cancel()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                if (delivered.isCompleted) {
                    log("Plugin ${descriptor.id} failed after its result: ${e.message ?: e::class.simpleName}")
                    return@channelFlow
                }
                // A plugin is code we don't control: anything it throws ends its run, not the app.
                fail(e.message ?: e::class.simpleName ?: "error", e::class.simpleName)
                send(RunEvent.Failed(Failure.CRASHED))
                return@channelFlow
            }
            if (turnedOff) {
                send(RunEvent.Failed(Failure.TURNED_OFF))
            } else if (timedOut) {
                fail("took more than $timeoutMs ms of its own time", null)
                send(RunEvent.Failed(Failure.TIMED_OUT))
            }
        }

        /**
         * Turns a plugin that the user turned off, or that failed too often, back on: its failures
         * count afresh and its analysis is made anew. One turned off for its API range stays off: it
         * can't work with this host.
         */
        fun turnOn() {
            val reason = (_status.value as? PluginStatus.Off)?.reason
            if (reason !is OffReason.Failing && reason !is OffReason.TurnedOff) return
            failures = 0
            analysis = null // whatever it kept from its failures goes, as with a restart
            _status.value = PluginStatus.Active
            log("Plugin ${descriptor.id} turned on again")
        }

        /** Turns the plugin off at the user's request; a run in progress ends with [Failure.TURNED_OFF]. */
        fun turnOff() {
            if ((_status.value as? PluginStatus.Off)?.reason is OffReason.IncompatibleApi) return
            _status.value = PluginStatus.Off(OffReason.TurnedOff)
            log("Plugin ${descriptor.id} turned off")
        }

        private fun fail(message: String, cause: String?) {
            failures++
            log("Plugin ${descriptor.id} failed ($failures/$maxFailures): $message${cause?.let { "; $it" }.orEmpty()}")
            if (failures >= maxFailures) _status.value = PluginStatus.Off(OffReason.Failing(message))
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 120_000L
        const val DEFAULT_MAX_FAILURES = 3
    }
}

/**
 * [host] as a plugin's run sees it, keeping track of the plugin's own time: the run's time while
 * no host call (terrain, a connector request) is under way, counted in steps of [TICK_MS].
 */
private class TimedHost(private val host: PluginHost) : PluginHost by host {
    private val lock = Mutex()
    private var calls = 0

    /** Returns once the plugin has used [limitMs] of its own time, or once [stop] says so (checked every second). */
    suspend fun awaitPluginTime(limitMs: Long, stop: () -> Boolean) {
        var used = 0L
        while (used < limitMs && !stop()) {
            val step = minOf(TICK_MS, limitMs - used)
            delay(step)
            if (lock.withLock { calls == 0 }) used += step
        }
    }

    private suspend fun <T> call(block: suspend () -> T): T {
        lock.withLock { calls++ }
        try {
            return block()
        } finally {
            withContext(NonCancellable) { lock.withLock { calls-- } }
        }
    }

    override suspend fun terrain(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit): TerrainResult =
        call { host.terrain(needs, around, onProgress) }

    override suspend fun get(connectorId: String, path: String, query: Map<String, String>): ConnectorResult =
        call { host.get(connectorId, path, query) }

    private companion object {
        const val TICK_MS = 1_000L
    }
}

typealias PluginEntry = PluginRegistry.PluginEntry
