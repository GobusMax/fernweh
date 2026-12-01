package net.fernweh.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Fixed data colours for trails on the map (docs/plans/m1-step4-design.md). The same in light and
 * dark mode, because the map style is light in both; each reaches 3:1 against the base map's
 * areas (ContrastTest), and the white casings keep them visible over dark hillshade. They stay
 * apart from Ridge Light's sun and shade colours (amber, grey), which colour trails in step 6.
 */
object TrailColors {
    /** Every trail of the library: purple. */
    val line = Color(0xFF7A2E8A)
    val lineCasing = Color.White

    /** The selected trail: crimson, drawn wider than the others. */
    val selected = Color(0xFFB0164F)
    val selectedCasing = Color.White

    /** The profile cursor on the map. */
    val cursor = Color(0xFF1F1B16)

    /** The user's position. */
    val you = Color(0xFF0B57D0)

    /** The track being recorded: dark green, in hue far from the trails, the position and Ridge Light's amber. */
    val recording = Color(0xFF1B5E20)
    val recordingCasing = Color.White
}

/** WCAG contrast ratio between two colours (1 to 21). */
fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (maxOf(la, lb) + LIGHT_OFFSET) / (minOf(la, lb) + LIGHT_OFFSET)
}

private const val LIGHT_OFFSET = 0.05
