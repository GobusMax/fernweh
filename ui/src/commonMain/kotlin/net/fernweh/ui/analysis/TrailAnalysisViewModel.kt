package net.fernweh.ui.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.Connector
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.TrailSnapshot
import net.fernweh.plugin.host.ConsentStore
import net.fernweh.plugin.host.Connectors
import net.fernweh.plugin.host.Failure
import net.fernweh.plugin.host.OffReason
import net.fernweh.plugin.host.PluginEntry
import net.fernweh.plugin.host.PluginPlans
import net.fernweh.plugin.host.PluginStatus
import net.fernweh.plugin.host.RunEvent

/** Where an analysis of the shown trail stands. */
sealed interface AnalysisRun {
    /** Never analysed: the sheet offers to start (which may download terrain). */
    data object NotStarted : AnalysisRun

    data class Running(val stage: String?, val fraction: Double?) : AnalysisRun

    data class Done(val result: AnalysisResult) : AnalysisRun

    /** The plugin couldn't analyse the trail, and says why. */
    data class Problem(val reason: String) : AnalysisRun

    /** The plugin crashed or took too long. */
    data class Failed(val failure: Failure) : AnalysisRun

    /** The plugin is turned off (incompatible, or failed too often). */
    data class Off(val reason: OffReason) : AnalysisRun
}

/** Asking whether [plugin]'s [connector] may send its data, before [plan] (which uses it) applies to trail [trailId]. */
data class ConsentRequest(val plugin: PluginDescriptor, val connector: Connector, val trailId: String, val plan: Map<String, String>)

/** The analysis section of a trail's sheet: [title] from the plugin, the trail's [plan] (null: never analysed). */
data class TrailAnalysisUi(
    val pluginId: String,
    val trailId: String,
    val title: String,
    val plan: Map<String, String>?,
    val run: AnalysisRun,
)

/**
 * Runs one plugin's trail analysis for the trail the map shows (docs/plans/m1-step6-design.md):
 * nothing runs for a trail never analysed until the user starts it; a trail analysed before runs
 * again when shown, with its saved plan. A new trail, or closing it, stops the run in progress.
 */
class TrailAnalysisViewModel(
    private val entry: PluginEntry,
    private val host: (PluginDescriptor) -> PluginHost,
    private val plans: PluginPlans,
    private val consents: ConsentStore,
    private val ready: StateFlow<Boolean>,
    private val language: () -> String,
) : ViewModel() {
    private val _state = MutableStateFlow<TrailAnalysisUi?>(null)

    /** The section for the shown trail; null without a trail, and while the user has turned the plugin off. */
    val state: StateFlow<TrailAnalysisUi?> = combine(_state, entry.status) { ui, status -> ui.takeUnless { status.turnedOff } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _consentRequest = MutableStateFlow<ConsentRequest?>(null)

    /** A connector waiting for the user's consent before [ConsentRequest.plan] applies. */
    val consentRequest: StateFlow<ConsentRequest?> = _consentRequest.asStateFlow()

    /** The plugin whose analysis this runs. */
    val descriptor: PluginDescriptor get() = entry.descriptor

    private var trail: TrailSnapshot? = null

    /** The language [state]'s texts were made in. */
    private var shownIn: String? = null
    private var job: Job? = null
    private val pluginId = entry.descriptor.id

    init {
        // Turned off in Settings: the run stops. Turned on again (here or in Settings): what showed
        // "turned off" runs again, afresh.
        viewModelScope.launch {
            entry.status.collect { status ->
                if (status.turnedOff) {
                    job?.cancel()
                    _state.update { it?.copy(run = AnalysisRun.Off(OffReason.TurnedOff)) }
                } else if (status == PluginStatus.Active && _state.value?.run is AnalysisRun.Off) {
                    // Turned off before its plan was read: read it now (a trail never analysed stays not started).
                    if (_state.value?.plan != null) retry() else trail?.let(::load)
                }
            }
        }
    }

    /** Turns the plugin back on after it failed too often; the trail then runs again. */
    fun turnOn() = entry.turnOn()

    private val title: String
        get() = entry.descriptor.contributions.filterIsInstance<Contribution.TrailAnalysis>().firstOrNull()?.title?.inLanguage(language())
            ?: entry.descriptor.name.inLanguage(language())

    /**
     * Shows [snapshot] (null: no trail). The same trail at the same pace, in the same language,
     * keeps its result; in another language (chosen in Settings) it runs again, as the plugin's
     * own texts are made in the language of the run.
     */
    fun show(snapshot: TrailSnapshot?) {
        val sameTrail = snapshot?.let(::keyOf) == trail?.let(::keyOf)
        val shownAlready = _state.value != null && shownIn == language()
        if (sameTrail && (snapshot == null || shownAlready)) return
        job?.cancel()
        trail = snapshot
        shownIn = language()
        if (snapshot == null) {
            _state.value = null
            return
        }
        _state.value = TrailAnalysisUi(pluginId, snapshot.id, title, null, AnalysisRun.NotStarted)
        load(snapshot)
    }

    /** Reads [snapshot]'s saved plan and, if it has one, analyses it with it. */
    private fun load(snapshot: TrailSnapshot) {
        job?.cancel()
        _state.update { it?.copy(run = AnalysisRun.NotStarted) }
        job = viewModelScope.launch {
            val plan = plans.get(pluginId, snapshot.id)
            _state.update { it?.copy(plan = plan) }
            if (plan != null) run(snapshot, plan)
        }
    }

    /**
     * Analyses the shown trail with its saved plan, or the plugin's defaults (its plan from now on).
     * Read again here: tapped before the plan was read, the defaults would overwrite it.
     */
    fun start() = _state.value?.plan?.let(::setPlan) ?: runWith { plans.get(pluginId, it.id) ?: emptyMap() }

    /** Saves [plan] for the shown trail and analyses it with it. */
    fun setPlan(plan: Map<String, String>) {
        _state.update { it?.copy(plan = plan) }
        runWith { plan }
    }

    /** Saves the plan [planOf] gives for the shown trail and analyses it with it. */
    private fun runWith(planOf: suspend (TrailSnapshot) -> Map<String, String>) {
        val snapshot = trail ?: return
        job?.cancel()
        job = viewModelScope.launch {
            val plan = planOf(snapshot)
            _state.update { it?.copy(plan = plan) }
            plans.set(pluginId, snapshot.id, plan)
            run(snapshot, plan)
        }
    }

    fun retry() = _state.value?.plan?.let(::setPlan) ?: Unit

    /**
     * The plugin's panel wants [plan], which uses connector [connectorId]: applied at once if the
     * connector sends nothing about the user or they agreed before; otherwise the user is asked first.
     */
    fun useConnector(connectorId: String, plan: Map<String, String>) {
        val connector = entry.descriptor.connectors.firstOrNull { it.id == connectorId } ?: return
        val trailId = trail?.id ?: return
        viewModelScope.launch {
            if (!Connectors.needsConsent(connector.dataCategories) || consents.isGranted(pluginId, connectorId)) {
                applyPlan(trailId, plan)
            } else {
                _consentRequest.value = ConsentRequest(entry.descriptor, connector, trailId, plan)
            }
        }
    }

    /** The user's answer to [consentRequest]: allowing records consent and applies the plan; refusing changes nothing. */
    fun answerConsent(allow: Boolean) {
        val request = _consentRequest.value ?: return
        _consentRequest.value = null
        if (!allow) return
        viewModelScope.launch {
            consents.set(pluginId, request.connector.id, true)
            applyPlan(request.trailId, request.plan)
        }
    }

    /** [plan] for trail [trailId]: run at once if it is still shown, else kept for when it is. */
    private suspend fun applyPlan(trailId: String, plan: Map<String, String>) {
        if (trail?.id == trailId) setPlan(plan) else plans.set(pluginId, trailId, plan)
    }

    private suspend fun run(snapshot: TrailSnapshot, plan: Map<String, String>) {
        // At a cold start the plugins the user turned off are read in the background: wait for them.
        ready.first { it }
        (entry.status.value as? PluginStatus.Off)?.let { off ->
            _state.update { it?.copy(run = AnalysisRun.Off(off.reason)) }
            return
        }
        _state.update { it?.copy(run = AnalysisRun.Running(null, null)) }
        entry.analyse(snapshot, plan, host(entry.descriptor)).collect { event ->
            val run = when (event) {
                is RunEvent.Event -> when (val e = event.event) {
                    is AnalysisEvent.Progress -> AnalysisRun.Running(e.stage.inLanguage(language()), e.fraction)
                    is AnalysisEvent.Done -> AnalysisRun.Done(e.result)
                    is AnalysisEvent.Problem -> AnalysisRun.Problem(e.reason.inLanguage(language()))
                }
                is RunEvent.Failed -> (entry.status.value as? PluginStatus.Off)?.let { AnalysisRun.Off(it.reason) }
                    ?: AnalysisRun.Failed(event.failure)
            }
            _state.update { it?.copy(run = run) }
        }
    }

    private fun keyOf(t: TrailSnapshot) = Triple(t.id, t.paceFactor, t.points)
}

private val PluginStatus.turnedOff: Boolean get() = (this as? PluginStatus.Off)?.reason == OffReason.TurnedOff
