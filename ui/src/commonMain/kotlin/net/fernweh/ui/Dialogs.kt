package net.fernweh.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.download
import net.fernweh.ui.resources.make_offline_text
import net.fernweh.ui.resources.make_offline_text_stored
import net.fernweh.ui.resources.make_offline_title
import net.fernweh.ui.resources.name_label
import net.fernweh.ui.resources.rename
import net.fernweh.ui.resources.save
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // The whole name starts selected, so typing replaces it.
    var name by remember { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.rename)) },
        text = {
            OutlinedTextField(
                name,
                { name = it },
                Modifier.focusRequester(focus),
                label = { Text(stringResource(Res.string.name_label)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.text) }, enabled = name.text.isNotBlank()) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** Asks before a trail's map is downloaded, with its size (or that it is all on the phone already). */
@Composable
fun OfflineOfferDialog(offer: OfflineOffer, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.make_offline_title, offer.name)) },
        text = {
            Text(
                if (offer.alreadyStored) stringResource(Res.string.make_offline_text_stored)
                else stringResource(Res.string.make_offline_text, sizeText(offer.approxBytes)),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.download)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
