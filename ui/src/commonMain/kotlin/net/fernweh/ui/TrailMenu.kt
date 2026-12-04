package net.fernweh.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import net.fernweh.data.Origin
import net.fernweh.ui.map.deleteText
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.delete
import net.fernweh.ui.resources.delete_title
import net.fernweh.ui.resources.make_offline
import net.fernweh.ui.resources.remove_offline
import net.fernweh.ui.resources.rename
import net.fernweh.ui.resources.share
import net.fernweh.ui.resources.share_hide_ends
import net.fernweh.ui.resources.share_menu
import net.fernweh.ui.resources.share_title
import net.fernweh.ui.resources.trail_options
import org.jetbrains.compose.resources.stringResource

/** Whether "Hide start, end and times" starts on when sharing: for the user's own recordings (their door). */
fun hidesEndsByDefault(origin: Origin): Boolean = origin == Origin.RECORDING

/** What the trail menu does; [onShare] gets whether start, end and times are hidden. */
class TrailMenuActions(
    val onShare: (hideEnds: Boolean) -> Unit,
    val onMakeOffline: () -> Unit,
    val onRemoveOffline: () -> Unit,
    val onRename: (String) -> Unit,
    val onDelete: () -> Unit,
)

/**
 * ⋮ with what can be done with a trail, on its sheet and in the Library: Share…, Make available
 * offline (or Remove offline map), Rename, and Delete last in the error colour. Sharing, renaming
 * and deleting ask first. [name] is shown, [storedName] is what renaming starts from.
 */
@Composable
@Suppress("LongParameterList")
fun TrailMenu(
    name: String,
    storedName: String,
    origin: Origin,
    hasOffline: Boolean,
    offlineBytes: Long?,
    actions: TrailMenuActions,
) {
    var open by remember { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.More, stringResource(Res.string.trail_options, name)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun item(action: () -> Unit) = { open = false; action() }
            DropdownMenuItem(text = { Text(stringResource(Res.string.share_menu)) }, onClick = item { sharing = true })
            if (hasOffline) {
                DropdownMenuItem(text = { Text(stringResource(Res.string.remove_offline)) }, onClick = item(actions.onRemoveOffline))
            } else {
                DropdownMenuItem(text = { Text(stringResource(Res.string.make_offline)) }, onClick = item(actions.onMakeOffline))
            }
            DropdownMenuItem(text = { Text(stringResource(Res.string.rename)) }, onClick = item { renaming = true })
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) },
                onClick = item { deleting = true },
            )
        }
    }
    if (sharing) {
        ShareDialog(name, origin, onDismiss = { sharing = false }) {
            sharing = false
            actions.onShare(it)
        }
    }
    if (renaming) {
        RenameDialog(storedName, onDismiss = { renaming = false }) {
            renaming = false
            actions.onRename(it)
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(Res.string.delete_title, name)) },
            text = { Text(deleteText(offlineBytes)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    actions.onDelete()
                }) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** Sharing a trail as GPX: one switch hides start, end and times (on by default for recordings). */
@Composable
fun ShareDialog(name: String, origin: Origin, onDismiss: () -> Unit, onShare: (hideEnds: Boolean) -> Unit) {
    var hideEnds by rememberSaveable { mutableStateOf(hidesEndsByDefault(origin)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.share_title, name)) },
        text = {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.share_hide_ends)) },
                trailingContent = { Switch(checked = hideEnds, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.toggleable(hideEnds, role = Role.Switch) { hideEnds = it },
            )
        },
        confirmButton = { TextButton(onClick = { onShare(hideEnds) }) { Text(stringResource(Res.string.share)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
