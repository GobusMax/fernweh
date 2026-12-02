package net.fernweh.ui

import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.fernweh.core.id.HybridClock
import net.fernweh.core.record.GpsFix
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.Library
import net.fernweh.data.RecordingState
import net.fernweh.data.Recordings
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.data.platformBlobFiles
import net.fernweh.data.summary
import net.fernweh.ui.record.RecorderHost
import net.fernweh.ui.record.RecorderStatus
import net.fernweh.ui.record.RecordingAction
import net.fernweh.ui.record.RecordingEvent
import net.fernweh.ui.record.RecordingUi
import net.fernweh.ui.record.RecordingViewModel
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private class FakeHost(var allowed: Boolean = true, var answer: Boolean = true) : RecorderHost {
    override val status = MutableStateFlow(RecorderStatus.STOPPED)
    @Volatile
    var started = 0
    var asked = 0
    override fun startService() {
        started++
    }
    override fun notificationsAllowed() = allowed
    override suspend fun askNotifications(): Boolean {
        asked++
        allowed = answer
        return answer
    }
    override fun openLocationSettings() = Unit
}

/** Waits in real time: the database answers on its own threads. */
private suspend fun <T> real(block: suspend () -> T): T =
    withContext(Dispatchers.Default.limitedParallelism(1)) { withTimeout(10_000) { block() } }

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingViewModelTest {
    // A database file, as in the app: an in-memory one opened by two coroutines at once can become two databases.
    private val db = Room.databaseBuilder<FernwehDatabase>(Files.createTempDirectory("rec").resolve("library.db").toString())
        .buildLibraryDatabase()
    private var clock = 1_000_000L
    private val library = Library(db, platformBlobFiles(Files.createTempDirectory("blobs").toString()), HybridClock { clock }, { clock })
    private val recordings = Recordings(db, library) { clock }
    private val host = FakeHost()
    private val created = mutableListOf<RecordingViewModel>()

    private fun viewModel() = RecordingViewModel(recordings, host) { clock }.also { created += it }

    private suspend fun RecordingViewModel.await(predicate: (RecordingUi) -> Boolean) = real { state.first(predicate) }

    private fun fix(northM: Double, ele: Double = 1500.0) = GpsFix(46.5 + northM / 111_195.0, 7.9, ele, clock, 5.0)

    @BeforeTest
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /**
     * Runs a test and ends its view models inside it: their clock ticks on the test scheduler, which
     * only runs while the test does, so cancelling them afterwards would never finish.
     */
    private fun vmTest(body: suspend TestScope.() -> Unit) = runTest {
        try {
            body()
        } finally {
            created.forEach { it.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
        }
    }

    @AfterTest
    fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun startsAndShowsWaitingForAFix() = vmTest {
        val vm = viewModel()
        assertEquals(RecordingUi.Idle, vm.await { true })
        vm.onAction(RecordingAction.Start(precise = true))
        host.status.value = RecorderStatus.WAITING_FOR_FIX
        val active = vm.await { it is RecordingUi.Active && it.problem == RecorderStatus.WAITING_FOR_FIX } as RecordingUi.Active
        assertEquals(RecordingState.RECORDING, active.state)
        assertEquals(1, host.started)
    }

    @Test
    fun approximateLocationAsksForPrecise() = vmTest {
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = false))
        assertEquals(RecordingEvent.AskPrecise, real { vm.events.first() })
        assertEquals(0, host.started, "no recording on coarse fixes")
        assertEquals(null, real { recordings.active.first() })
    }

    @Test
    fun refusedNotificationsStillRecord() = vmTest {
        val host = this@RecordingViewModelTest.host.apply { allowed = false; answer = false }
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = true))
        val active = vm.await { it is RecordingUi.Active } as RecordingUi.Active
        assertTrue(active.notificationsOff)
        assertEquals(1, host.asked)
        assertEquals(1, host.started)
    }

    @Test
    fun statsFollowThePoints() = vmTest {
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = true))
        vm.await { it is RecordingUi.Active }
        recordings.append(fix(0.0, ele = 1500.0), newSegment = false)
        clock += 60_000
        recordings.append(fix(1000.0, ele = 1550.0), newSegment = false)
        val active = vm.await { it is RecordingUi.Active && it.distanceM > 900 } as RecordingUi.Active
        assertEquals(1000.0, active.distanceM, 5.0)
        assertEquals(50.0, active.ascentM!!, 0.1)
        assertEquals(1550.0, active.elevationM!!, 0.1)
        assertEquals(1, active.track.size)
    }

    @Test
    fun clockShowsRecordingTimeWithoutPauses() = vmTest {
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = true))
        vm.await { it is RecordingUi.Active }
        clock += 90_000
        vm.onAction(RecordingAction.Pause)
        val paused = vm.await { it is RecordingUi.Active && it.state == RecordingState.PAUSED } as RecordingUi.Active
        assertEquals(90_000L, paused.timeMs)
        clock += 600_000
        assertEquals(90_000L, (vm.await { true } as RecordingUi.Active).timeMs, "paused: the clock stands")
    }

    @Test
    fun recordingWithoutItsServiceIsInterrupted() = vmTest {
        recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        clock += 30_000
        recordings.append(fix(100.0), newSegment = false)
        val stoppedAt = clock
        clock += 3_600_000
        // A new process: the service isn't running, and this screen didn't start it.
        val vm = viewModel()
        val interrupted = assertIs<RecordingUi.Interrupted>(vm.await { it is RecordingUi.Interrupted })
        assertEquals(stoppedAt, interrupted.at)
        vm.onAction(RecordingAction.Resume(precise = true))
        vm.await { it is RecordingUi.Active && it.state == RecordingState.RECORDING }
        // The state is written before the service is started: wait for the start too.
        real { while (host.started == 0) kotlinx.coroutines.delay(10) }
        assertEquals(1, host.started)
        assertEquals(1, real { recordings.active.first() }!!.segment, "resumed in a new segment")
    }

    @Test
    fun finishEmitsTheTrail() = vmTest {
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = true))
        vm.await { it is RecordingUi.Active }
        recordings.append(fix(0.0), newSegment = false)
        clock += 60_000
        recordings.append(fix(500.0), newSegment = false)
        vm.onAction(RecordingAction.Pause)
        vm.await { it is RecordingUi.Active && it.state == RecordingState.PAUSED }
        vm.onAction(RecordingAction.Finish("Hike 1 Dec, 14:32"))
        val finished = assertIs<RecordingEvent.Finished>(real { vm.events.first() })
        assertEquals("Hike 1 Dec, 14:32", real { library.summary(finished.trailId).first() }!!.name)
        assertEquals(RecordingUi.Idle, vm.await { it == RecordingUi.Idle })
    }

    @Test
    fun finishingWhileRecordingIsRefused() = vmTest {
        val vm = viewModel()
        vm.onAction(RecordingAction.Start(precise = true))
        vm.await { it is RecordingUi.Active }
        recordings.append(fix(0.0), newSegment = false)
        vm.onAction(RecordingAction.Finish("Too soon"))
        vm.onAction(RecordingAction.Discard)
        assertEquals(RecordingState.RECORDING, real { recordings.active.first() }!!.state, "pause first")
    }

    @Test
    fun resumeWithoutPreciseLocationAsksFirst() = vmTest {
        recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        val vm = viewModel()
        vm.await { it is RecordingUi.Interrupted }
        vm.onAction(RecordingAction.Resume(precise = false))
        assertEquals(RecordingEvent.AskPrecise, real { vm.events.first() })
        assertEquals(0, host.started, "no location service without the permission")
    }
}
