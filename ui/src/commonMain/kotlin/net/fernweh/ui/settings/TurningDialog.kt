package net.fernweh.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import net.fernweh.data.MapTurning
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.map_turning
import net.fernweh.ui.resources.turning_clear
import net.fernweh.ui.resources.turning_clear_text
import net.fernweh.ui.resources.turning_easy
import net.fernweh.ui.resources.turning_easy_text
import net.fernweh.ui.resources.turning_off
import net.fernweh.ui.resources.turning_off_text
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Whether two fingers turn the map: off (north always up), only with a clear twist, or easily. */
@Composable
fun TurningDialog(current: MapTurning, onChoose: (MapTurning) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.map_turning)) },
        text = {
            Column(Modifier.selectableGroup()) {
                MapTurning.entries.forEach { turning ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(selected = turning == current, role = Role.RadioButton) { onChoose(turning) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = turning == current, onClick = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(stringResource(turning.label()))
                            Text(
                                stringResource(turning.explanation()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

fun MapTurning.label(): StringResource = when (this) {
    MapTurning.OFF -> Res.string.turning_off
    MapTurning.CLEAR_TWIST -> Res.string.turning_clear
    MapTurning.EASY -> Res.string.turning_easy
}

private fun MapTurning.explanation(): StringResource = when (this) {
    MapTurning.OFF -> Res.string.turning_off_text
    MapTurning.CLEAR_TWIST -> Res.string.turning_clear_text
    MapTurning.EASY -> Res.string.turning_easy_text
}
