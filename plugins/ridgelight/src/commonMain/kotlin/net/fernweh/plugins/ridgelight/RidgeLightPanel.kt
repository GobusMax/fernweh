@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package net.fernweh.plugins.ridgelight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import net.fernweh.plugin.api.InternalPluginApi
import net.fernweh.plugins.ridgelight.resources.Res
import net.fernweh.plugins.ridgelight.resources.cancel
import net.fernweh.plugins.ridgelight.resources.choose
import net.fernweh.plugins.ridgelight.resources.clouds_help
import net.fernweh.plugins.ridgelight.resources.clouds_switch
import net.fernweh.plugins.ridgelight.resources.other_day
import net.fernweh.plugins.ridgelight.resources.set_start
import net.fernweh.plugins.ridgelight.resources.start_chip
import net.fernweh.plugins.ridgelight.resources.start_title
import net.fernweh.plugins.ridgelight.resources.today
import net.fernweh.plugins.ridgelight.resources.tomorrow
import org.jetbrains.compose.resources.stringResource

/**
 * Ridge Light's own controls on a trail's sheet (first-party, so not part of the plugin API):
 * when to start, and whether to include the cloud forecast. [onPlan] gets the whole new plan;
 * [onUseConnector] asks the host for a plan that uses a connector (the host asks for consent first).
 */
@InternalPluginApi
@Composable
fun RidgeLightPlanControls(
    plan: Map<String, String>,
    nowMs: Long,
    onPlan: (Map<String, String>) -> Unit,
    onUseConnector: (connectorId: String, plan: Map<String, String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = RidgeLightPlan.from(plan, nowMs)
    var choosing by rememberSaveable { mutableStateOf(false) }
    val language = Locale.current.language
    val chip = stringResource(Res.string.start_chip, dayText(p.startUtc, language), clockText(p.startUtc))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AssistChip(
            onClick = { choosing = true },
            label = { Text(chip, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")) },
            trailingIcon = { Icon(DropDown, contentDescription = null, Modifier.size(18.dp)) },
            modifier = Modifier.semantics { contentDescription = chip },
        )
        CloudsSwitch(p.clouds) { on ->
            if (on) onUseConnector(RidgeLightPlugin.OPEN_METEO, p.copy(clouds = true).toMap()) else onPlan(p.copy(clouds = false).toMap())
        }
    }
    if (choosing) {
        StartDialog(
            startUtc = p.startUtc,
            today = dayOf(nowMs),
            language = language,
            onStart = {
                choosing = false
                onPlan(p.copy(startUtc = it).toMap())
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun CloudsSwitch(on: Boolean, onClouds: (Boolean) -> Unit) {
    // The whole row is the switch (one target, one announcement); the switch only shows the state.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = on, role = Role.Switch, onValueChange = onClouds),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(Res.string.clouds_switch), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.clouds_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

/** Day (today, tomorrow or any other) and time, typed rather than dragged on a dial. */
@Composable
private fun StartDialog(startUtc: Long, today: Long, language: String, onStart: (Long) -> Unit, onDismiss: () -> Unit) {
    var day by rememberSaveable { mutableLongStateOf(dayOf(startUtc)) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    val (hour, minute) = hourAndMinuteOf(startUtc)
    val time = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = uses24HourClock())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.start_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = day == today, onClick = { day = today }, label = { Text(stringResource(Res.string.today)) })
                    FilterChip(
                        selected = day == today + 1,
                        onClick = { day = today + 1 },
                        label = { Text(stringResource(Res.string.tomorrow)) },
                    )
                    val other = day != today && day != today + 1
                    FilterChip(
                        selected = other,
                        onClick = { pickingDay = true },
                        label = { Text(if (other) dayText(utcAt(day, NOON, 0), language) else stringResource(Res.string.other_day)) },
                    )
                }
                TimeInput(time)
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(utcAt(day, time.hour, time.minute)) }) { Text(stringResource(Res.string.set_start)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
    if (pickingDay) {
        // The date picker counts days as UTC midnights.
        val state = rememberDatePickerState(initialSelectedDateMillis = day * DAY_MS)
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = it / DAY_MS }
                    pickingDay = false
                }) { Text(stringResource(Res.string.choose)) }
            },
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text(stringResource(Res.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

private const val DAY_MS = 86_400_000L
private const val NOON = 12

private val DropDown: ImageVector = ImageVector.Builder("DropDown", 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes("M7,10l5,5 5,-5z"), fill = SolidColor(Color.Black))
    .build()
