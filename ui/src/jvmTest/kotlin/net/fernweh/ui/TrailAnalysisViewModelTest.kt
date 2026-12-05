@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.FernwehPlugin
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.TrailAnalysisV1
import net.fernweh.plugin.api.TrailSnapshot
import net.fernweh.plugin.host.Failure
import net.fernweh.plugin.host.PluginDataStore
import net.fernweh.plugin.host.PluginPlans
import net.fernweh.plugin.host.PluginRegistry
import net.fernweh.plugin.host.PluginStorageFor
import net.fernweh.ui.analysis.AnalysisRun
import net.fernweh.ui.analysis.TrailAnalysisViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TrailAnalysisViewModelTest {
    private val data = object : PluginDataStore {
        val values = mutableMapOf<Triple<String, String?, String>, String>()

        /** While set, reads wait for it (a slow database). */
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun get(pluginId: String, trailId: String?, key: String): String? {
            gate?.await()
            return values[Triple(pluginId, trailId, key)]
        }

        override suspend fun put(pluginId: String, trailId: String?, key: String, value: String?) {
            if (value == null) values.remove(Triple(pluginId, trailId, key)) else values[Triple(pluginId, trailId, key)] = value
        }
    }
    private val plans = PluginPlans(data)
    private val runs = mutableListOf<Map<String, String>>()
    private var analysis: (Map<String, String>) -> Flow<AnalysisEvent> = { plan ->
        flow {
            emit(AnalysisEvent.Progress(Text("Loading terrain", "Gelände laden"), 0.5))
            emit(AnalysisEvent.Done(AnalysisResult(emptyList(), emptyList(), emptyList(), "Done for ${plan["start"]}", emptyList())))
        }
    }
    private val weather = net.fernweh.plugin.api.Connector(
        "weather",
        net.fernweh.plugin.api.ConnectorKind.PublicApi("https://api.example.org", listOf("/v1")),
        setOf(net.fernweh.plugin.api.DataCategory.COARSE_LOCATION),
        net.fernweh.plugin.api.Trigger.USER,
        Text("Cloud forecast", "Wolkenprognose"),
    )
    private val consents = object : net.fernweh.plugin.host.ConsentStore {
        val granted = mutableSetOf<Pair<String, String>>()

        override suspend fun isGranted(pluginId: String, connectorId: String) = (pluginId to connectorId) in granted

        override suspend fun set(pluginId: String, connectorId: String, granted: Boolean) {
            if (granted) this.granted += pluginId to connectorId else this.granted -= pluginId to connectorId
        }
    }
    private val plugin = object : FernwehPlugin {
        override val descriptor = PluginDescriptor(
            "sun", "1", 1, 1, 1, Text("Sun", "Sonne"), Text("", ""),
            listOf(Contribution.TrailAnalysis("sun", Text("Sun and shade", "Sonne und Schatten"))),
            listOf(weather),
        )

        override fun trailAnalysis() = object : TrailAnalysisV1 {
            override fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost): Flow<AnalysisEvent> {
                runs += plan
                return analysis(plan)
            }
        }
    }
    private val host = object : PluginHost {
        override val language = "en"
        override val storage = PluginStorageFor("sun", data)

        override suspend fun terrain(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit) =
            TerrainResult(emptyList(), 0)

        override suspend fun get(connectorId: String, path: String, query: Map<String, String>) = ConnectorResult.Offline

        override fun log(message: String) = Unit
    }
    private val trail = TrailSnapshot("t1", "Rigi", listOf(SnapshotPoint(0.0, 47.0, 8.5, 1000.0, 0)), 1.0)
    private val created = mutableListOf<TrailAnalysisViewModel>()
    private var language = "en"

    private lateinit var entry: PluginRegistry.PluginEntry

    private fun viewModel(ready: StateFlow<Boolean> = MutableStateFlow(true)): TrailAnalysisViewModel {
        val registry = PluginRegistry(listOf(plugin), dispatcher = Dispatchers.Unconfined)
        entry = registry.entries.single()
        return TrailAnalysisViewModel(entry, { host }, plans, consents, ready) { language }.also { created += it }
    }

    @BeforeTest
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private fun vmTest(body: suspend TestScope.() -> Unit) = runTest {
        try {
            body()
        } finally {
            created.forEach { it.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
        }
    }

    @Test
    fun aTrailNeverAnalysedOffersToStart() = vmTest {
        val vm = viewModel()
        vm.show(trail)
        val ui = vm.state.value!!
        assertEquals(AnalysisRun.NotStarted, ui.run)
        assertEquals("Sun and shade", ui.title)
        assertNull(ui.plan)
        assertEquals(emptyList(), runs, "nothing runs (or downloads) until asked")
    }

    @Test
    fun startingSavesThePlanAndRuns() = vmTest {
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        assertEquals(emptyMap(), plans.get("sun", "t1"))
        assertEquals("Done for null", assertIs<AnalysisRun.Done>(vm.state.value!!.run).result.accessibleSummary)
    }

    @Test
    fun aTrailAnalysedBeforeRunsWhenShown() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9"))
        val vm = viewModel()
        vm.show(trail)
        assertEquals(listOf(mapOf("start" to "9")), runs)
        assertIs<AnalysisRun.Done>(vm.state.value!!.run)
    }

    @Test
    fun aNewPlanIsSavedAndRunsAgain() = vmTest {
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        vm.setPlan(mapOf("start" to "10"))
        assertEquals(mapOf("start" to "10"), plans.get("sun", "t1"))
        assertEquals(mapOf("start" to "10"), vm.state.value!!.plan)
        assertEquals("Done for 10", assertIs<AnalysisRun.Done>(vm.state.value!!.run).result.accessibleSummary)
    }

    @Test
    fun progressShowsTheStage() = vmTest {
        val gate = CompletableDeferred<Unit>()
        analysis = { flow { emit(AnalysisEvent.Progress(Text("Loading terrain", "Gelände laden"), 0.25)); gate.await() } }
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        assertEquals(AnalysisRun.Running("Loading terrain", 0.25), vm.state.value!!.run)
        gate.complete(Unit)
    }

    @Test
    fun aCrashIsShownAsFailedAndCanBeRetried() = vmTest {
        analysis = { flow { error("boom") } }
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        assertEquals(AnalysisRun.Failed(Failure.CRASHED), vm.state.value!!.run)
        analysis = { flow { emit(AnalysisEvent.Problem(Text("Too short", "Zu kurz"))) } }
        vm.retry()
        assertEquals(AnalysisRun.Problem("Too short"), vm.state.value!!.run)
    }

    @Test
    fun turningThePluginOnAgainRunsAgain() = vmTest {
        analysis = { flow { error("boom") } }
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        repeat(2) { vm.retry() }
        assertIs<AnalysisRun.Off>(vm.state.value!!.run, "three failures turn it off")
        analysis = { flow { emit(AnalysisEvent.Problem(Text("Too short", "Zu kurz"))) } }
        vm.turnOn()
        assertEquals(AnalysisRun.Problem("Too short"), vm.state.value!!.run, "the trail runs again at once")
    }

    @Test
    fun aTurnedOffPluginShowsNoSectionAndComesBackFresh() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9"))
        val vm = viewModel()
        vm.show(trail)
        assertIs<AnalysisRun.Done>(vm.state.value!!.run)
        entry.turnOff()
        assertNull(vm.state.value, "no section while it is off")
        entry.turnOn()
        assertIs<AnalysisRun.Done>(vm.state.value!!.run, "it comes back with the trail")
        assertEquals(2, runs.size, "turned on again, the trail runs again")
    }

    @Test
    fun aPluginTurnedOffRunsNothing() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9"))
        val vm = viewModel()
        entry.turnOff()
        vm.show(trail)
        assertNull(vm.state.value)
        assertEquals(emptyList(), runs)
    }

    @Test
    fun nothingRunsBeforeThePluginsTurnedOffAreKnown() = vmTest {
        // A cold start restoring a trail: the Settings switch is read after the sheet is shown.
        plans.set("sun", "t1", mapOf("start" to "9"))
        val ready = MutableStateFlow(false)
        val vm = viewModel(ready)
        vm.show(trail)
        assertEquals(emptyList(), runs, "nothing runs before it is known whether the plugin is off")
        entry.turnOff()
        ready.value = true
        assertEquals(emptyList(), runs, "turned off: no run, no download")
    }

    @Test
    fun turningOffWhileThePlanLoadsKeepsIt() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9"))
        val vm = viewModel()
        data.gate = CompletableDeferred()
        vm.show(trail)
        entry.turnOff()
        data.gate!!.complete(Unit)
        entry.turnOn()
        assertEquals(listOf(mapOf("start" to "9")), runs, "turned on again, the trail runs with its saved plan")
        assertIs<AnalysisRun.Done>(vm.state.value!!.run)
    }

    @Test
    fun startingBeforeThePlanHasLoadedKeepsTheSavedPlan() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9", "breaks" to "700.0:30"))
        val vm = viewModel()
        data.gate = CompletableDeferred()
        vm.show(trail)
        vm.start()
        data.gate!!.complete(Unit)
        assertEquals(mapOf("start" to "9", "breaks" to "700.0:30"), plans.get("sun", "t1"), "the saved breaks and start stay")
        assertEquals(listOf(mapOf("start" to "9", "breaks" to "700.0:30")), runs)
    }

    @Test
    fun anotherLanguageShowsTheTrailAgainInIt() = vmTest {
        plans.set("sun", "t1", mapOf("start" to "9"))
        val vm = viewModel()
        vm.show(trail)
        assertEquals("Sun and shade", vm.state.value!!.title)
        language = "de" // chosen in Settings; the view model outlives the screens' restart
        vm.show(trail)
        assertEquals("Sonne und Schatten", vm.state.value!!.title)
        assertEquals(2, runs.size, "the plugin's own texts (legend, summary) are made again in the new language")
    }

    @Test
    fun anotherTrailStopsTheRunAndClosingClears() = vmTest {
        val gate = CompletableDeferred<Unit>()
        analysis = { flow { emit(AnalysisEvent.Progress(Text("Loading terrain", "Gelände laden"))); gate.await() } }
        plans.set("sun", "t1", emptyMap())
        val vm = viewModel()
        vm.show(trail)
        vm.show(trail.copy(id = "t2"))
        assertEquals(AnalysisRun.NotStarted, vm.state.value!!.run)
        assertEquals("t2", vm.state.value!!.trailId)
        vm.show(null)
        assertNull(vm.state.value)
    }

    @Test
    fun usingAConnectorAsksForConsentFirst() = vmTest {
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        vm.useConnector("weather", mapOf("clouds" to "true"))
        val ask = vm.consentRequest.value!!
        assertEquals("weather", ask.connector.id)
        assertEquals(emptyMap(), vm.state.value!!.plan, "nothing changes before the answer")

        vm.answerConsent(allow = false)
        assertNull(vm.consentRequest.value)
        assertEquals(emptyMap(), vm.state.value!!.plan)
        assertEquals(emptySet(), consents.granted)

        vm.useConnector("weather", mapOf("clouds" to "true"))
        vm.answerConsent(allow = true)
        assertEquals(setOf("sun" to "weather"), consents.granted)
        assertEquals(mapOf("clouds" to "true"), vm.state.value!!.plan)
        assertEquals(mapOf("clouds" to "true"), runs.last())
    }

    @Test
    fun consentAppliesThePlanToTheTrailItWasAskedFor() = vmTest {
        val vm = viewModel()
        vm.show(trail)
        vm.start()
        vm.useConnector("weather", mapOf("clouds" to "true"))
        vm.show(trail.copy(id = "t2"))
        vm.answerConsent(allow = true)

        assertEquals(mapOf("clouds" to "true"), plans.get("sun", "t1"))
        assertNull(plans.get("sun", "t2"), "the trail shown now keeps its own plan")
        assertEquals("t2", vm.state.value!!.trailId)
        assertNull(vm.state.value!!.plan)
    }

    @Test
    fun withConsentAConnectorIsUsedAtOnce() = vmTest {
        consents.set("sun", "weather", true)
        val vm = viewModel()
        vm.show(trail)
        vm.useConnector("weather", mapOf("clouds" to "true"))
        assertNull(vm.consentRequest.value)
        assertEquals(mapOf("clouds" to "true"), runs.last())
    }
}
