package net.fernweh.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import net.fernweh.data.RecordingState
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.map.TrailWords
import net.fernweh.ui.map.ascent
import net.fernweh.ui.map.distance
import net.fernweh.ui.map.metres
import net.fernweh.ui.map.rememberTrailWords
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The recording on the map (docs/plans/m1-step5-design.md): what is happening, the numbers, and
 * the controls. Finishing and discarding need a pause first; discarding asks, naming what is lost.
 * [onResume] goes through the screen's location checks, as starting does.
 */
@Composable
fun RecordingPanel(
    ui: RecordingUi,
    onAction: (RecordingAction) -> Unit,
    onResume: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val words = rememberTrailWords()
    var discarding by rememberSaveable { mutableStateOf(false) }
    val startedAt = when (ui) {
        is RecordingUi.Active -> ui.startedAt
        is RecordingUi.Interrupted -> ui.startedAt
        RecordingUi.Idle -> return
    }
    val name = stringResource(Res.string.recording_name, Formats.date(startedAt), Formats.time(startedAt))
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Status(ui)
            if (ui is RecordingUi.Active) Numbers(ui, words)
            Notes(ui, onOpenLocationSettings)
            Controls(ui, onAction, onResume, onFinish = { onAction(RecordingAction.Finish(name)) }, onDiscard = { discarding = true })
        }
    }
    if (discarding) {
        DiscardDialog(ui, words, onKeep = { discarding = false }) {
            discarding = false
            onAction(RecordingAction.Discard)
        }
    }
}

/** What the recording is doing, in words; announced when it changes. */
@Composable
private fun Status(ui: RecordingUi) {
    val active = ui as? RecordingUi.Active
    val text = when {
        ui is RecordingUi.Interrupted -> stringResource(Res.string.recording_interrupted, Formats.time(ui.at))
        active?.problem == RecorderStatus.WAITING_FOR_FIX -> stringResource(Res.string.recording_waiting)
        active?.problem == RecorderStatus.GPS_LOST -> stringResource(Res.string.recording_gps_lost)
        active?.problem == RecorderStatus.LOCATION_OFF -> stringResource(Res.string.recording_location_off)
        active?.state == RecordingState.PAUSED -> stringResource(Res.string.recording_paused)
        else -> stringResource(Res.string.recording_running)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (active?.state == RecordingState.RECORDING) {
            Box(Modifier.size(12.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        } else {
            Icon(AppIcons.Pause, contentDescription = null, Modifier.size(18.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(ui: RecordingUi.Active, words: TrailWords) {
    val (h, m) = hoursAndMinutes(ui.timeMs)
    val spokenTime = stringResource(Res.string.label_time) + ", " +
        listOfNotNull(
            pluralStringResource(Res.plurals.spoken_hours, h, h).takeIf { h > 0 },
            pluralStringResource(Res.plurals.spoken_minutes, m, m),
        ).joinToString(" ")
    val figures = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            clockText(ui.timeMs),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.semantics { contentDescription = spokenTime },
        )
        val distance = words.distance(ui.distanceM)
        Text(distance, style = figures, modifier = Modifier.semantics { contentDescription = "${words.distanceLabel}, $distance" })
        ui.ascentM?.let {
            val spoken = "${words.ascentLabel}, ${words.metres(it)}"
            Text(words.ascent(it), style = figures, modifier = Modifier.semantics { contentDescription = spoken })
        }
        ui.elevationM?.let {
            val elevation = words.metres(it)
            val label = stringResource(Res.string.label_elevation)
            Text(elevation, style = figures, modifier = Modifier.semantics { contentDescription = "$label, $elevation" })
        }
    }
}

/** A problem's way out, and that the notification is hidden when notifications are off. */
@Composable
private fun Notes(ui: RecordingUi, onOpenLocationSettings: () -> Unit) {
    val active = ui as? RecordingUi.Active ?: return
    if (active.problem == RecorderStatus.LOCATION_OFF) {
        OutlinedButton(onClick = onOpenLocationSettings) { Text(stringResource(Res.string.open_settings)) }
    }
    if (active.notificationsOff) {
        Text(
            stringResource(Res.string.recording_notifications_off),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Pause while recording (64 dp); after a pause or an interruption: resume or finish, and discard set apart. */
@Composable
@Suppress("LongParameterList")
private fun Controls(
    ui: RecordingUi,
    onAction: (RecordingAction) -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
) {
    val recording = ui is RecordingUi.Active && ui.state == RecordingState.RECORDING
    if (recording) {
        Button(onClick = { onAction(RecordingAction.Pause) }, Modifier.fillMaxWidth().heightIn(min = BIG_CONTROL)) {
            Icon(AppIcons.Pause, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(Res.string.pause), style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    // Side by side while both labels fit; stacked at large text, so no label breaks mid-word.
    val resume: @Composable (Modifier) -> Unit = { m ->
        Button(onClick = onResume, m.heightIn(min = BIG_CONTROL)) {
            Icon(AppIcons.Play, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(Res.string.resume), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
    val finish: @Composable (Modifier) -> Unit = { m ->
        FilledTonalButton(onClick = onFinish, m.heightIn(min = BIG_CONTROL)) {
            Icon(AppIcons.Stop, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(Res.string.finish), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.titleMedium
        val density = LocalDensity.current
        val widest = listOf(stringResource(Res.string.resume), stringResource(Res.string.finish))
            .maxOf { with(density) { measurer.measure(it, style).size.width.toDp() } }
        if (widest + BUTTON_CHROME <= (maxWidth - GAP) / 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                resume(Modifier.weight(1f))
                finish(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                resume(Modifier.fillMaxWidth())
                finish(Modifier.fillMaxWidth())
            }
        }
    }
    TextButton(
        onClick = onDiscard,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.padding(top = 8.dp),
    ) { Text(stringResource(Res.string.discard)) }
}

/** Discarding cannot be undone: the dialog names what is lost; keeping is the first choice. */
@Composable
private fun DiscardDialog(ui: RecordingUi, words: TrailWords, onKeep: () -> Unit, onDiscard: () -> Unit) {
    val distance = words.distance(
        when (ui) {
            is RecordingUi.Active -> ui.distanceM
            is RecordingUi.Interrupted -> ui.distanceM
            RecordingUi.Idle -> 0.0
        },
    )
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(Res.string.discard_title)) },
        text = {
            val time = (ui as? RecordingUi.Active)?.timeMs?.let { clockText(it) }
            Text(
                if (time != null) stringResource(Res.string.discard_text_time, distance, time)
                else stringResource(Res.string.discard_text, distance),
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDiscard,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(Res.string.discard_confirm)) }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(Res.string.keep_recording)) } },
    )
}

/** Recording controls are larger than the usual 48 dp: cold hands and gloves. */
private val BIG_CONTROL = 64.dp
private val GAP = 12.dp

/** A button's padding, icon and spacer around its label. */
private val BUTTON_CHROME = 88.dp
