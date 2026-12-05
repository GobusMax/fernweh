@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.fernweh.plugins.ridgelight.PlannedBreak
import net.fernweh.plugins.ridgelight.RidgeLightPlan
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.dayOf
import net.fernweh.plugins.ridgelight.hourAndMinuteOf
import net.fernweh.plugins.ridgelight.resources.*
import net.fernweh.plugins.ridgelight.uses24HourClock
import net.fernweh.plugins.ridgelight.utcAt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private const val DAY_MS = 86_400_000L
private const val SECOND_MS = 1000.0

/** The hike's planned arrival, when [state] was computed for this very [plan] (else it is about to change). */
private fun arrivalFor(state: RidgeLightState, plan: RidgeLightPlan): Long? =
    state.result.takeIf { state.plan.startUtc == plan.startUtc && state.plan.breaks == plan.breaks }?.let { it.timeAt(it.duration) }

/**
 * Date, start and return, and breaks: one row of cells, each opening its picker (as in Ridge
 * Light's own app; the pace is the trail's, on the sheet). With large fonts, two rows.
 */
@Composable
internal fun PlanRow(state: RidgeLightState, words: SectionWords, actions: PlanActions) {
    val plan = actions.plan
    var dateDialog by rememberSaveable { mutableStateOf(false) }
    var timeDialog by rememberSaveable { mutableStateOf(false) }
    var breaksDialog by rememberSaveable { mutableStateOf(false) }
    var breakDialog by rememberSaveable { mutableStateOf(false) }
    val date: @Composable (Modifier) -> Unit = { m ->
        PlanCell(stringResource(Res.string.plan_date), words.day(plan.startUtc), m) { dateDialog = true }
    }
    val start: @Composable (Modifier) -> Unit = { m ->
        val from = words.clock(plan.startUtc)
        val back = arrivalFor(state, plan)
        PlanCell(
            stringResource(if (back != null) Res.string.plan_start_back else Res.string.plan_start),
            back?.let { "$from–${words.clock(it)}" } ?: from,
            m,
        ) { timeDialog = true }
    }
    val breaks: @Composable (Modifier) -> Unit = { m ->
        val n = plan.breaks.size
        PlanCell(
            stringResource(Res.string.plan_breaks),
            if (n == 0) stringResource(Res.string.plan_no_breaks) else "☕ $n",
            m,
            spoken = if (n == 0) null else pluralStringResource(Res.plurals.spoken_breaks, n, n),
        ) { if (n == 0) breakDialog = true else breaksDialog = true }
    }
    val divider = MaterialTheme.colorScheme.outlineVariant
    OutlinedCard(Modifier.fillMaxWidth()) {
        if (largeFont()) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                date(Modifier.weight(1f))
                VerticalDivider(color = divider)
                start(Modifier.weight(1f))
            }
            HorizontalDivider(color = divider)
            breaks(Modifier.fillMaxWidth())
        } else {
            Row(Modifier.height(IntrinsicSize.Min)) {
                date(Modifier.weight(1f))
                VerticalDivider(color = divider)
                start(Modifier.weight(1.3f))
                VerticalDivider(color = divider)
                breaks(Modifier.weight(0.8f))
            }
        }
    }
    if (dateDialog) {
        DateDialog(plan.startUtc, { dateDialog = false }) {
            dateDialog = false
            actions.set(plan.copy(startUtc = it))
        }
    }
    if (timeDialog) {
        TimeDialog(stringResource(Res.string.start_title), stringResource(Res.string.set_start), plan.startUtc, { timeDialog = false }) {
            timeDialog = false
            actions.set(plan.copy(startUtc = it))
        }
    }
    if (breaksDialog) {
        BreaksDialog(state, plan.breaks, words, { breaksDialog = false }, actions::removeBreak) {
            breaksDialog = false
            breakDialog = true
        }
    }
    if (breakDialog) BreakDialog(state, null, words, { breakDialog = false }, actions::addBreak)
}

/** One tappable setting: a small caption over its value; read out as "caption, value". */
@Composable
private fun PlanCell(caption: String, value: String, modifier: Modifier, spoken: String? = null, onClick: () -> Unit) {
    Column(
        modifier
            .clickable(onClickLabel = stringResource(Res.string.change), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$caption, ${spoken ?: value}" }
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(caption, Modifier.hiddenFromReaders(), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1)
        Text(
            value,
            Modifier.hiddenFromReaders(),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Another day at the same time. The date picker counts days as UTC midnights. */
@Composable
private fun DateDialog(startUtc: Long, onDismiss: () -> Unit, onDate: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = dayOf(startUtc) * DAY_MS)
    val (hour, minute) = hourAndMinuteOf(startUtc)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onDate(utcAt(it / DAY_MS, hour, minute)) } ?: onDismiss() }) {
                Text(stringResource(Res.string.choose))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) { DatePicker(state) }
}

/** A time on the day of [atUtc], typed rather than dragged on a dial. */
@Composable
private fun TimeDialog(title: String, confirm: String, atUtc: Long, onDismiss: () -> Unit, onTime: (Long) -> Unit) {
    val (hour, minute) = hourAndMinuteOf(atUtc)
    val time = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = uses24HourClock())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(time) },
        confirmButton = { TextButton(onClick = { onTime(utcAt(dayOf(atUtc), time.hour, time.minute)) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** The planned breaks, each with its time and place, to remove; and the way to add one. */
@Composable
private fun BreaksDialog(
    state: RidgeLightState,
    breaks: List<PlannedBreak>,
    words: SectionWords,
    dismiss: () -> Unit,
    remove: (PlannedBreak) -> Unit,
    add: () -> Unit,
) {
    val title = stringResource(Res.string.breaks)
    val result = state.result
    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                InfoButton(title) {
                    InfoText(stringResource(Res.string.breaks_info_stay))
                    InfoText(stringResource(Res.string.breaks_info_add))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (breaks.isEmpty()) Text(stringResource(Res.string.no_breaks), style = MaterialTheme.typography.bodyMedium)
                for (b in breaks) {
                    val d = state.distances.engineDistance(b.atM)
                    val placed = result.breaks.minByOrNull { abs(it.distance - d) }?.takeIf { abs(it.distance - d) < 1.0 }
                    val time = placed?.let { words.clock(result.timeAt(it.stop.startSeconds)) }
                    val where = listOfNotNull(time, words.km(b.atM)).joinToString(" · ")
                    val spoken = where + ", " + words.spokenDuration(b.minutes * MINUTE_S)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            words.get(Res.string.break_row, where, words.duration(b.minutes * MINUTE_S)),
                            Modifier.weight(1f).semantics { contentDescription = spoken },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { remove(b) }) { Text(stringResource(Res.string.remove)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(Res.string.done)) } },
        dismissButton = { TextButton(onClick = add) { Text(stringResource(Res.string.add_a_break)) } },
    )
}

private val BREAK_MINUTES = listOf(10, 15, 20, 30, 45, 60, 90)
private const val DEFAULT_BREAK_MINUTES = 30

/**
 * Adds a break, either at a given [placeM] (trail metres) or at the place reached at a chosen
 * time with the current plan.
 */
@Composable
internal fun BreakDialog(state: RidgeLightState, placeM: Double?, words: SectionWords, dismiss: () -> Unit, add: (Double, Int) -> Unit) {
    val result = state.result
    val arrival = result.timeAt(result.duration)
    var minutes by rememberSaveable { mutableIntStateOf(DEFAULT_BREAK_MINUTES) }
    var at by rememberSaveable { mutableLongStateOf(result.timeAt(result.duration / 2)) }
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    val elapsed = (at - result.departureUtc) / SECOND_MS
    val trailM = placeM ?: elapsed.takeIf { it in 0.0..result.duration }?.let { trailMAtSeconds(state, it) }
    // Within the margins a break would only move the start or the arrival; the analysis drops it.
    val usable = trailM?.takeIf { it > state.distances.trailStart + END_MARGIN_M && it < state.distances.trailEnd - END_MARGIN_M }
    val title = stringResource(Res.string.add_a_break)
    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                InfoButton(title) { InfoText(stringResource(Res.string.break_info)) }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (placeM == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AssistChip(
                            onClick = { choosingTime = true },
                            label = { Text(stringResource(Res.string.break_at_time, words.clock(at))) },
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            when {
                                elapsed < 0 -> stringResource(Res.string.break_before_start, words.clock(result.departureUtc))
                                elapsed > result.duration -> stringResource(Res.string.break_after_arrival, words.clock(arrival))
                                else -> words.km(trailM ?: 0.0)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(stringResource(Res.string.break_at_place, words.km(placeM)), style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(Res.string.duration), style = MaterialTheme.typography.bodyMedium)
                // All durations in view, wrapping onto a second row, rather than scrolling the chosen one away.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in BREAK_MINUTES) {
                        val spoken = words.spokenDuration(m * MINUTE_S)
                        FilterChip(
                            selected = minutes == m,
                            onClick = { minutes = m },
                            label = { Text(words.duration(m * MINUTE_S)) },
                            modifier = Modifier.semantics { contentDescription = spoken },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                usable?.let { add(it, minutes) }
                dismiss()
            }, enabled = usable != null) { Text(stringResource(Res.string.add)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(Res.string.cancel)) } },
    )
    if (choosingTime) {
        TimeDialog(stringResource(Res.string.add_a_break), stringResource(Res.string.choose), at, { choosingTime = false }) {
            choosingTime = false
            at = it
        }
    }
}
