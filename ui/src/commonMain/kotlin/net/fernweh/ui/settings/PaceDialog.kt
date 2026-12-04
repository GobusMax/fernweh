package net.fernweh.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import net.fernweh.core.pace.Pace
import net.fernweh.core.pace.PacePreset
import net.fernweh.designsystem.InfoButton
import net.fernweh.ui.Formats
import net.fernweh.ui.map.label
import net.fernweh.ui.map.paceLabel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.close
import net.fernweh.ui.resources.done
import net.fernweh.ui.resources.info_about
import net.fernweh.ui.resources.pace_brisk_suits
import net.fernweh.ui.resources.pace_default_option
import net.fernweh.ui.resources.pace_factor
import net.fernweh.ui.resources.pace_fast_suits
import net.fernweh.ui.resources.pace_leisurely_suits
import net.fernweh.ui.resources.pace_preset_info
import net.fernweh.ui.resources.pace_relaxed_suits
import net.fernweh.ui.resources.pace_rule
import net.fernweh.ui.resources.pace_signs_suits
import net.fernweh.ui.resources.pace_slider_info
import net.fernweh.ui.resources.trail_pace_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * A trail's walking pace, as in Ridge Light's own app: "Default" and the five presets, each with
 * this trail's time ([timeAt]), then a slider for any pace in between with its factor and time.
 * Done applies ([onChoose] gets null for the default); the rule behind the times is behind ⓘ.
 */
@Composable
fun TrailPaceDialog(current: Pace?, default: Pace, timeAt: (Pace) -> String, onChoose: (Pace?) -> Unit, onDismiss: () -> Unit) {
    // The chosen factor; null: the default.
    var chosen by rememberSaveable { mutableStateOf(current?.factor) }
    val shown = Pace(chosen ?: default.factor)
    val title = stringResource(Res.string.trail_pace_title)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                InfoButton(
                    title = title,
                    text = paceInfo(),
                    contentDescription = stringResource(Res.string.info_about, title),
                    confirmLabel = stringResource(Res.string.close),
                )
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                PaceRow(chosen == null, stringResource(Res.string.pace_default_option, paceLabel(default)), timeAt(default)) {
                    chosen = null
                }
                for (p in PacePreset.entries) {
                    PaceRow(chosen?.let { abs(it - p.factor) < SAME } == true, stringResource(p.label()), timeAt(p.pace)) {
                        chosen = p.factor
                    }
                }
                Spacer(Modifier.height(8.dp))
                val factor = factorText(shown)
                val time = timeAt(shown)
                Row(Modifier.fillMaxWidth()) {
                    Text(factor, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(time, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                }
                PaceSlider(shown, title, "$factor, $time", onChange = { chosen = it.factor })
            }
        },
        confirmButton = {
            TextButton(onClick = { onChoose(chosen?.let(::Pace)) }) { Text(stringResource(Res.string.done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/**
 * A pace on a slider from [Pace.MIN] to [Pace.MAX], in steps of [Pace.STEP] without tick marks (as
 * in Ridge Light's app). Screen readers hear [title] and [state]; [onChangeFinished] follows a drag.
 */
@Composable
fun PaceSlider(
    pace: Pace,
    title: String,
    state: String,
    onChange: (Pace) -> Unit,
    modifier: Modifier = Modifier,
    onChangeFinished: () -> Unit = {},
) {
    Slider(
        value = pace.factor.toFloat(),
        onValueChange = { onChange(Pace.snapped(it.toDouble())) },
        onValueChangeFinished = onChangeFinished,
        valueRange = Pace.MIN.toFloat()..Pace.MAX.toFloat(),
        modifier = modifier.semantics {
            contentDescription = title
            stateDescription = state
        },
    )
}

/** "×1.15": a factor on signpost times. */
@Composable
fun factorText(pace: Pace): String = stringResource(Res.string.pace_factor, Formats.decimal(pace.factor, 2))

@Composable
private fun PaceRow(selected: Boolean, name: String, time: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 12.dp))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            time,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** The rule behind walking times, whom each preset suits, and what the slider does. */
@Composable
fun paceInfo(): String {
    val presets = PacePreset.entries.map { p ->
        stringResource(Res.string.pace_preset_info, stringResource(p.label()), factorText(p.pace), stringResource(p.suits()))
    }
    return (listOf(stringResource(Res.string.pace_rule)) + presets.joinToString("\n") + stringResource(Res.string.pace_slider_info))
        .joinToString("\n\n")
}

private fun PacePreset.suits(): StringResource = when (this) {
    PacePreset.FAST -> Res.string.pace_fast_suits
    PacePreset.BRISK -> Res.string.pace_brisk_suits
    PacePreset.SIGNPOSTS -> Res.string.pace_signs_suits
    PacePreset.RELAXED -> Res.string.pace_relaxed_suits
    PacePreset.LEISURELY -> Res.string.pace_leisurely_suits
}

private const val SAME = 1e-3
