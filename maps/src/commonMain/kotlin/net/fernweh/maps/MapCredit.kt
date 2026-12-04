package net.fernweh.maps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The base map's sources, as OpenStreetMap's attribution guideline and OpenMapTiles' licence ask. */
const val MAP_CREDIT = "© OpenMapTiles © OpenStreetMap"

/**
 * When the map credit shows (OSMF attribution guideline, 2021): from when the map appears until
 * [shownForMs] have passed or the map is touched. The full list is in About, Sources.
 */
class CreditTimer(val shownForMs: Long = SHOWN_FOR_MS) {
    fun visible(sinceStartMs: Long, touched: Boolean): Boolean = !touched && sinceStartMs < shownForMs

    private companion object {
        const val SHOWN_FOR_MS = 5_000L
    }
}

/** Once the credit was shown and went, it stays away for the rest of the session (the map tab comes back often). */
internal object CreditSession {
    var over = false
}

/**
 * The credit in a corner: a small line on a translucent background, not a bar. It goes after the
 * [timer]'s time or once [touched]; tapping it calls [onClick] (About, Sources).
 */
@Composable
internal fun MapCredit(visible: Boolean, timer: CreditTimer, onTimeUp: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(visible) {
        if (visible) {
            delay(timer.shownForMs)
            onTimeUp()
        }
    }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        // 48 dp tall to tap, though the line itself is small.
        val tap = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
        Box(tap, contentAlignment = Alignment.BottomEnd) {
            Surface(
                color = Color.White.copy(alpha = BACKGROUND_ALPHA),
                contentColor = Color(CREDIT_TEXT),
                shape = RoundedCornerShape(4.dp),
            ) {
                Text(MAP_CREDIT, Modifier.padding(horizontal = 4.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private const val BACKGROUND_ALPHA = 0.75f

/** Dark grey: 4.5:1 on the translucent white over any base map colour. */
private const val CREDIT_TEXT = 0xFF333333
