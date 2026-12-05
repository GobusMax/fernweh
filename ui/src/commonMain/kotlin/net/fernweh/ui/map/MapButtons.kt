package net.fernweh.ui.map

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The bottom padding of floating map buttons [height] tall: [above] the part [covered] by the
 * sheet, but pushed no higher than just below the status bar, so a tall sheet (Ridge Light's
 * profile at Half) leaves them on the map. Null when the visible map is too short for them (the
 * sheet at Full): they would sit on the status bar.
 */
internal fun floatingBottom(mapHeight: Dp, statusBar: Dp, covered: Dp, height: Dp, above: Dp): Dp? {
    val highest = mapHeight - statusBar - height - EDGE
    val lowest = covered + EDGE
    return if (highest < lowest) null else minOf(covered + above, highest)
}

private val EDGE = 8.dp
