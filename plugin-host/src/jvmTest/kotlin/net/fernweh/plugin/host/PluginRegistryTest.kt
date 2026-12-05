@file:OptIn(ExperimentalTrailAnalysis::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package net.fernweh.plugin.host

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.host.PluginRegistry.Companion.DEFAULT_MAX_FAILURES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PluginRegistryTest {
    @Test
    fun incompatiblePluginIsTurnedOffWithAReason() {
        val old = FakePlugin(descriptor("old", min = 0, max = 0))
        val current = FakePlugin(descriptor("current"))
        val registry = PluginRegistry(listOf(old, current), hostApi = 1)

        val off = assertIs<PluginStatus.Off>(registry.entry("old")!!.status.value)
        assertEquals(OffReason.IncompatibleApi(min = 0, max = 0, host = 1), off.reason)
        assertEquals(PluginStatus.Active, registry.entry("current")!!.status.value)
        assertEquals(0, old.created + current.created, "only descriptors are read until something is analysed")
    }

    @Test
    fun duplicateIdsAreRefused() {
        val error = runCatching { PluginRegistry(listOf(FakePlugin(), FakePlugin())) }.exceptionOrNull()
        assertIs<IllegalArgumentException>(error)
    }

    @Test
    fun failuresAreContained() = runTest {
        var calls = 0
        val plugin = FakePlugin { _, _ ->
            flow {
                calls++
                emit(AnalysisEvent.Progress(Text("Working", "Arbeite")))
                error("boom")
            }
        }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        repeat(3) {
            val events = entry.analyse(trail, emptyMap(), host = noHost).toList()
            assertIs<RunEvent.Event>(events.first(), "progress before the crash still arrives")
            assertEquals(RunEvent.Failed(Failure.CRASHED), events.last())
        }
        assertEquals(PluginStatus.Off(OffReason.Failing("boom")), entry.status.value)
        assertEquals(listOf<RunEvent>(RunEvent.Failed(Failure.TURNED_OFF)), entry.analyse(trail, emptyMap(), noHost).toList())
        assertEquals(3, calls, "a plugin turned off is not called again")
    }

    @Test
    fun aPluginTurnedOffForFailingCanBeTurnedOnAgain() = runTest {
        var fail = true
        val plugin = FakePlugin { _, _ -> flow { if (fail) error("boom") else emit(AnalysisEvent.Problem(Text("Done", "Fertig"))) } }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!
        repeat(3) { entry.analyse(trail, emptyMap(), noHost).toList() }
        assertIs<PluginStatus.Off>(entry.status.value)

        fail = false
        entry.turnOn()
        assertEquals(PluginStatus.Active, entry.status.value)
        assertIs<RunEvent.Event>(entry.analyse(trail, emptyMap(), noHost).toList().single(), "it runs again")
        fail = true
        repeat(2) { entry.analyse(trail, emptyMap(), noHost).toList() }
        assertEquals(PluginStatus.Active, entry.status.value, "failures count afresh after turning it on")
        assertEquals(2, plugin.created, "like a restart, turning it on starts from a fresh analysis (no state from the failures)")
    }

    @Test
    fun aPluginTurnedOffStopsItsRunAndComesBackFresh() = runTest {
        val plugin = FakePlugin { _, _ -> flow { awaitCancellation() } }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!
        val events = async { entry.analyse(trail, emptyMap(), noHost).toList() }
        delay(1_000)
        entry.turnOff()
        assertEquals(PluginStatus.Off(OffReason.TurnedOff), entry.status.value)
        assertEquals(listOf<RunEvent>(RunEvent.Failed(Failure.TURNED_OFF)), events.await(), "the run in progress ends")
        assertEquals(listOf<RunEvent>(RunEvent.Failed(Failure.TURNED_OFF)), entry.analyse(trail, emptyMap(), noHost).toList())

        entry.turnOn()
        assertEquals(PluginStatus.Active, entry.status.value)
        assertEquals(1, plugin.created)
        val again = async { entry.analyse(trail, emptyMap(), noHost).toList() }
        delay(1_000)
        assertEquals(2, plugin.created, "turned on again, it starts from a fresh analysis")
        again.cancel()
    }

    @Test
    fun turningOffIsNotAFailure() = runTest {
        val entry = PluginRegistry(listOf(FakePlugin()), maxFailures = 1).entry("test")!!
        entry.turnOff()
        entry.turnOn()
        entry.turnOff()
        entry.turnOn()
        assertEquals(PluginStatus.Active, entry.status.value)
    }

    @Test
    fun anIncompatiblePluginStaysOff() {
        val entry = PluginRegistry(listOf(FakePlugin(descriptor("old", min = 0, max = 0))), hostApi = 1).entry("old")!!
        entry.turnOn()
        assertEquals(PluginStatus.Off(OffReason.IncompatibleApi(0, 0, 1)), entry.status.value)
        entry.turnOff()
        assertEquals(PluginStatus.Off(OffReason.IncompatibleApi(0, 0, 1)), entry.status.value)
    }

    @Test
    fun aHangingAnalysisTimesOut() = runTest {
        val plugin = FakePlugin { _, _ -> flow { awaitCancellation() } }
        val entry = PluginRegistry(listOf(plugin), timeoutMs = 120_000, dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        assertEquals(listOf<RunEvent>(RunEvent.Failed(Failure.TIMED_OUT)), entry.analyse(trail, emptyMap(), noHost).toList())
        assertEquals(120_000, testScheduler.currentTime)
        assertEquals(PluginStatus.Active, entry.status.value, "one timeout doesn't turn it off")
    }

    @Test
    fun timeInTheHostDoesNotCountTowardsThePluginsLimit() = runTest {
        val done = AnalysisEvent.Problem(Text("Done", "Fertig"))
        val plugin = FakePlugin { _, host -> flow { host.terrain(emptyList(), emptyList()) { _, _ -> }; emit(done) } }
        // Terrain over a slow connection: ten minutes of downloads are the host's time, not the plugin's.
        val slowHost = object : PluginHost by noHost {
            override suspend fun terrain(
                needs: List<TerrainNeed>,
                around: List<SnapshotPoint>,
                onProgress: (Int, Int) -> Unit,
            ): TerrainResult {
                delay(600_000)
                return TerrainResult(emptyList(), 0)
            }
        }
        val entry = PluginRegistry(listOf(plugin), timeoutMs = 120_000, dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        assertEquals(listOf<RunEvent>(RunEvent.Event(done)), entry.analyse(trail, emptyMap(), slowHost).toList())
    }

    @Test
    fun workAfterTheResultHasNoTimeLimit() = runTest {
        // Ridge Light compares start times and days after its result: that may take long, and the result stands.
        val done = AnalysisEvent.Done(AnalysisResult(emptyList(), emptyList(), emptyList(), "Done", emptyList()))
        val plugin = FakePlugin { _, _ -> flow { emit(done); delay(600_000) } }
        val entry = PluginRegistry(listOf(plugin), timeoutMs = 120_000, dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        assertEquals(listOf<RunEvent>(RunEvent.Event(done)), entry.analyse(trail, emptyMap(), noHost).toList())
    }

    @Test
    fun aCrashAfterTheResultKeepsTheResultAndDoesNotCount() = runTest {
        val done = AnalysisEvent.Done(AnalysisResult(emptyList(), emptyList(), emptyList(), "Done", emptyList()))
        val plugin = FakePlugin { _, _ -> flow { emit(done); error("boom") } }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        repeat(DEFAULT_MAX_FAILURES) {
            assertEquals(listOf<RunEvent>(RunEvent.Event(done)), entry.analyse(trail, emptyMap(), noHost).toList())
        }
        assertEquals(PluginStatus.Active, entry.status.value, "the user got the result each time: not failing")
    }

    @Test
    fun aGoodRunResetsNothingButPassesEverythingOn() = runTest {
        val done = AnalysisEvent.Problem(Text("Too short", "Zu kurz"))
        val plugin = FakePlugin { _, _ -> flow { emit(done) } }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!
        assertEquals(listOf<RunEvent>(RunEvent.Event(done)), entry.analyse(trail, emptyMap(), noHost).toList())
    }
}
