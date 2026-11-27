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
import net.fernweh.ui.resources.hiking_pace
import net.fernweh.ui.resources.pace_brisk_suits
import net.fernweh.ui.resources.pace_fast_suits
import net.fernweh.ui.resources.pace_leisurely_suits
import net.fernweh.ui.resources.pace_option
import net.fernweh.ui.resources.pace_relaxed_suits
import net.fernweh.ui.resources.pace_rule
import net.fernweh.ui.resources.pace_signs_suits
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The pace for walking times: one choice, each with its factor and whom it suits, and the rule behind it. */
@Composable
fun PaceDialog(current: PacePreset, onChoose: (PacePreset) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.hiking_pace)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PacePreset.entries.forEach { pace ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(selected = pace == current, role = Role.RadioButton) { onChoose(pace) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = pace == current, onClick = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(stringResource(Res.string.pace_option, stringResource(pace.label()), Formats.decimal(pace.factor, 2)))
                            Text(
                                stringResource(pace.suits()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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

private fun PacePreset.suits(): StringResource = when (this) {
    PacePreset.FAST -> Res.string.pace_fast_suits
    PacePreset.BRISK -> Res.string.pace_brisk_suits
    PacePreset.SIGNPOSTS -> Res.string.pace_signs_suits
    PacePreset.RELAXED -> Res.string.pace_relaxed_suits
    PacePreset.LEISURELY -> Res.string.pace_leisurely_suits
}
