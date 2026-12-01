package net.fernweh.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.fernweh.core.pace.PacePreset
import net.fernweh.ui.Formats
import net.fernweh.ui.map.label
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.pace_default_option
import net.fernweh.ui.resources.pace_brisk_suits
import net.fernweh.ui.resources.pace_fast_suits
import net.fernweh.ui.resources.pace_leisurely_suits
import net.fernweh.ui.resources.pace_option
import net.fernweh.ui.resources.pace_relaxed_suits
import net.fernweh.ui.resources.pace_rule
import net.fernweh.ui.resources.pace_signs_suits
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Choosing a walking pace. In Settings ([timeAt] null) each pace shows its factor and whom it
 * suits. For a trail, each pace also shows the trail's time at that pace, and [default] adds
 * "Default (<pace>)" on top, which [onChoose] reports as null. The rule behind the times closes
 * the list.
 */
@Composable
@Suppress("LongParameterList")
fun PaceDialog(
    title: String,
    current: PacePreset?,
    onChoose: (PacePreset?) -> Unit,
    onDismiss: () -> Unit,
    default: PacePreset? = null,
    timeAt: ((PacePreset) -> String)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                default?.let { d ->
                    PaceOption(
                        selected = current == null,
                        title = stringResource(Res.string.pace_default_option, stringResource(d.label())),
                        detail = null,
                        time = timeAt?.invoke(d),
                    ) { onChoose(null) }
                }
                PacePreset.entries.forEach { pace ->
                    PaceOption(
                        selected = pace == current,
                        title = stringResource(Res.string.pace_option, stringResource(pace.label()), Formats.decimal(pace.factor, 2)),
                        detail = stringResource(pace.suits()),
                        time = timeAt?.invoke(pace),
                    ) { onChoose(pace) }
                }
                Text(
                    stringResource(Res.string.pace_rule),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun PaceOption(selected: Boolean, title: String, detail: String?, time: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        time?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

private fun PacePreset.suits(): StringResource = when (this) {
    PacePreset.FAST -> Res.string.pace_fast_suits
    PacePreset.BRISK -> Res.string.pace_brisk_suits
    PacePreset.SIGNPOSTS -> Res.string.pace_signs_suits
    PacePreset.RELAXED -> Res.string.pace_relaxed_suits
    PacePreset.LEISURELY -> Res.string.pace_leisurely_suits
}
