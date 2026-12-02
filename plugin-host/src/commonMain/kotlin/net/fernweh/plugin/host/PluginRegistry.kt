@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugin.host

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.FernwehPlugin
import net.fernweh.plugin.api.PLUGIN_API_LEVEL
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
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
 * something is analysed, on [dispatcher], with a time limit of [timeoutMs].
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
        private val analysis by lazy { plugin.trailAnalysis() }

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
            try {
                withTimeout(timeoutMs) {
                    val events = analysis?.analyse(trail, plan, host) ?: error("${descriptor.id} has no trail analysis")
                    // In this coroutine (not flowOn), so events sent before a crash still arrive.
                    withContext(dispatcher) { events.collect { send(RunEvent.Event(it)) } }
                }
            } catch (e: TimeoutCancellationException) {
                fail("timed out after $timeoutMs ms", e)
                send(RunEvent.Failed(Failure.TIMED_OUT))
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                // A plugin is code we don't control: anything it throws ends its run, not the app.
                fail(e.message ?: e::class.simpleName ?: "error", e)
                send(RunEvent.Failed(Failure.CRASHED))
            }
        }

        private fun fail(message: String, cause: Throwable) {
            failures++
            log("Plugin ${descriptor.id} failed ($failures/$maxFailures): $message; ${cause::class.simpleName}")
            if (failures >= maxFailures) _status.value = PluginStatus.Off(OffReason.Failing(message))
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 120_000L
        const val DEFAULT_MAX_FAILURES = 3
    }
}

typealias PluginEntry = PluginRegistry.PluginEntry
