package net.fernweh.ui.map

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import net.fernweh.maps.YouAreHere
import net.fernweh.ui.record.RecordingAction
import net.fernweh.ui.record.RecordingEvent
import net.fernweh.ui.record.RecordingViewModel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.continue_label
import net.fernweh.ui.resources.not_now
import net.fernweh.ui.resources.open_settings
import net.fernweh.ui.resources.precise_text
import net.fernweh.ui.resources.precise_title
import net.fernweh.ui.resources.record_needs_precise
import net.fernweh.ui.resources.record_reason_text
import net.fernweh.ui.resources.record_reason_title
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What starting a recording is waiting for: the reason before the location dialog, or precise location. */
enum class RecordAsk { REASON, PRECISE }

/**
 * Starting a recording from the map (docs/plans/m1-step5-design.md): precise location is needed,
 * asked with the reason first; approximate location asks for precise; a refusal offers the
 * settings. The system dialog pauses the app, so its answer is read when the app is back.
 */
@Stable
class RecordStart {
    var asking: RecordAsk? by mutableStateOf(null)

    /** The system was asked for location; the recording starts once it is allowed. */
    var awaitingAnswer by mutableStateOf(false)

    /** The Record button. */
    fun begin(you: YouAreHere, onRefused: () -> Unit, start: () -> Unit) {
        when {
            you.permission == YouAreHere.Permission.GRANTED && you.precise -> start()
            you.permission == YouAreHere.Permission.GRANTED -> asking = RecordAsk.PRECISE
            you.permission == YouAreHere.Permission.DENIED -> onRefused()
            else -> asking = RecordAsk.REASON
        }
    }
}

/** The dialogs and effects of [RecordStart], and the recording's events ([onFinished]: the new trail). */
@Composable
@Suppress("LongParameterList")
fun RecordStartFlow(
    starter: RecordStart,
    recording: RecordingViewModel,
    you: YouAreHere,
    location: LocationControl,
    snackbar: SnackbarHostState,
    onFinished: (String) -> Unit,
) {
    val start = {
        recording.onAction(RecordingAction.Start(precise = true))
        location.followForRecording()
    }
    LaunchedEffect(recording) {
        recording.events.collect { event ->
            when (event) {
                RecordingEvent.AskPrecise -> starter.asking = RecordAsk.PRECISE
                is RecordingEvent.Finished -> onFinished(event.trailId)
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(starter.awaitingAnswer) {
        if (!starter.awaitingAnswer) return@LaunchedEffect
        lifecycle.awaitDialogAnswer()
        starter.awaitingAnswer = false
        when {
            you.permission == YouAreHere.Permission.GRANTED && you.precise -> start()
            you.permission == YouAreHere.Permission.GRANTED -> offerSettings(snackbar, you, getString(Res.string.record_needs_precise))
            else -> Unit // refused: the Record button offers the settings next time
        }
    }
    starter.asking?.let { ask ->
        AlertDialog(
            onDismissRequest = { starter.asking = null },
            title = { Text(stringResource(if (ask == RecordAsk.REASON) Res.string.record_reason_title else Res.string.precise_title)) },
            text = { Text(stringResource(if (ask == RecordAsk.REASON) Res.string.record_reason_text else Res.string.precise_text)) },
            confirmButton = {
                TextButton(onClick = {
                    starter.asking = null
                    starter.awaitingAnswer = true
                    you.requestPermission()
                }) { Text(stringResource(Res.string.continue_label)) }
            },
            dismissButton = { TextButton(onClick = { starter.asking = null }) { Text(stringResource(Res.string.not_now)) } },
        )
    }
}

/**
 * Waits for the answer to a system permission dialog: the dialog pauses the app, and the answer is
 * known once it is back (a moment later). No pause within 1.5 s: the system answered without one.
 */
internal suspend fun Lifecycle.awaitDialogAnswer() {
    withTimeoutOrNull(DIALOG_APPEARS_MS) { currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) } }
    currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
    delay(ANSWER_SETTLE_MS)
}

/** A refusal's way out: the app's settings, from a snackbar. */
internal suspend fun offerSettings(snackbar: SnackbarHostState, you: YouAreHere, message: String) {
    val result = snackbar.showSnackbar(message, getString(Res.string.open_settings), withDismissAction = true)
    if (result == SnackbarResult.ActionPerformed) you.openSettings()
}

private const val ANSWER_SETTLE_MS = 500L
private const val DIALOG_APPEARS_MS = 1_500L
