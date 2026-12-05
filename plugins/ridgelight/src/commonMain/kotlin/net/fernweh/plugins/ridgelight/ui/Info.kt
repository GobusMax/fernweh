package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import net.fernweh.plugins.ridgelight.resources.Res
import net.fernweh.plugins.ridgelight.resources.explain_topic
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/**
 * A small ⓘ that opens (and closes) a popup with [content]: explanations live here instead of on
 * the sheet (as in Ridge Light's own app).
 */
@Composable
internal fun InfoButton(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    // Tapping the button while the popup is open first dismisses it (outside tap); don't reopen it then.
    var closedAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    Box(modifier) {
        IconButton(
            onClick = { if (closedAt?.elapsedNow()?.inWholeMilliseconds?.let { it > REOPEN_MS } != false) open = !open },
            modifier = Modifier.compactTouchTarget(32.dp),
        ) {
            Icon(
                Icons.Info,
                stringResource(Res.string.explain_topic, title),
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            InfoPopup(title, {
                open = false
                closedAt = TimeSource.Monotonic.markNow()
            }, content)
        }
    }
}

private const val REOPEN_MS = 300

/** The popup itself, below (or above) what it belongs to, kept on screen. Tapping it closes it. */
@Composable
internal fun InfoPopup(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Popup(popupPositionProvider = NearAnchor, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 3.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 340.dp).clickable(onClick = dismiss),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                content()
            }
        }
    }
}

/**
 * Takes only [room] in the layout, but is a full 48 dp for fingers and screen readers, reaching a
 * little over its neighbours.
 */
internal fun Modifier.compactTouchTarget(room: Dp): Modifier = layout { measurable, _ ->
    val full = 48.dp.roundToPx()
    val size = room.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(full, full))
    layout(size, size) { placeable.place((size - full) / 2, (size - full) / 2) }
}

/** Hidden from screen readers, because something around it already says it. */
internal fun Modifier.hiddenFromReaders(): Modifier = clearAndSetSemantics {}

/** Text in an info popup. */
@Composable
internal fun InfoText(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

private object NearAnchor : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val below = anchorBounds.bottom
        val y = if (below + popupContentSize.height <= windowSize.height) below else maxOf(0, anchorBounds.top - popupContentSize.height)
        return IntOffset(x, y)
    }
}

/** The few icons the section needs (24 dp Material paths), without the icon library. */
internal object Icons {
    val Back: ImageVector = icon("Back", "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Chevron: ImageVector = icon("Chevron", "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z")
    val Info: ImageVector = icon(
        "Info",
        "M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
            "M12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8 8,3.59 8,8 -3.59,8 -8,8z",
    )

    private const val SIZE = 24f

    private fun icon(name: String, path: String) = ImageVector.Builder(name, SIZE.dp, SIZE.dp, SIZE, SIZE, autoMirror = true)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
        .build()
}
