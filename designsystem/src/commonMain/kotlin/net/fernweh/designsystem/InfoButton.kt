package net.fernweh.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp

/**
 * An "(i)" that explains a number: how it is computed and what it assumes. Opens a dialog with
 * [title] and [text]; [contentDescription] names the button for screen readers ("About ascent").
 */
@Composable
fun InfoButton(title: String, text: String, contentDescription: String, confirmLabel: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) { Icon(InfoIcon, contentDescription) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            // Long German words hyphenate at large text instead of breaking mid-word.
            title = { Text(title, style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Simple)) },
            // At large text the whole text stays reachable.
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
            confirmButton = { TextButton(onClick = { open = false }) { Text(confirmLabel) } },
        )
    }
}

/** Material "info" outline (24 dp, Apache 2.0). */
private val InfoIcon: ImageVector = ImageVector.Builder("Info", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        addPathNodes(
            "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
                "M12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z",
        ),
        fill = SolidColor(Color.Black),
    )
    .build()
