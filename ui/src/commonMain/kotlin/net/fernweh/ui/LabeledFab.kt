package net.fernweh.ui

import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * An extended floating action button with icon and label. Material3 1.12.0-alpha03 leaves the
 * label out of the accessibility tree (seen on API 34, debug and release), so the button is
 * named explicitly; otherwise a screen reader announces an unnamed button.
 */
@Composable
fun LabeledFab(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        text = { Text(label) },
        modifier = modifier.semantics { contentDescription = label },
    )
}
