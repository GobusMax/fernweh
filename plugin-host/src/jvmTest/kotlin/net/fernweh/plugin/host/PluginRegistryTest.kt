@file:OptIn(ExperimentalTrailAnalysis::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package net.fernweh.plugin.host

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.Text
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
        val plugin = FakePlugin { _ ->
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
    fun aHangingAnalysisTimesOut() = runTest {
        val plugin = FakePlugin { _ -> flow { awaitCancellation() } }
        val entry = PluginRegistry(listOf(plugin), timeoutMs = 120_000, dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!

        assertEquals(listOf<RunEvent>(RunEvent.Failed(Failure.TIMED_OUT)), entry.analyse(trail, emptyMap(), noHost).toList())
        assertEquals(120_000, testScheduler.currentTime)
        assertEquals(PluginStatus.Active, entry.status.value, "one timeout doesn't turn it off")
    }

    @Test
    fun aGoodRunResetsNothingButPassesEverythingOn() = runTest {
        val done = AnalysisEvent.Problem(Text("Too short", "Zu kurz"))
        val plugin = FakePlugin { _ -> flow { emit(done) } }
        val entry = PluginRegistry(listOf(plugin), dispatcher = StandardTestDispatcher(testScheduler)).entry("test")!!
        assertEquals(listOf<RunEvent>(RunEvent.Event(done)), entry.analyse(trail, emptyMap(), noHost).toList())
    }
}
