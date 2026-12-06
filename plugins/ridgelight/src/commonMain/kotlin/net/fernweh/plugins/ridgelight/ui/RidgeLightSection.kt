package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.plugin.api.InternalPluginApi
import net.fernweh.plugins.ridgelight.CloudStatus
import net.fernweh.plugins.ridgelight.RidgeLightPlan
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.dayOf
import net.fernweh.plugins.ridgelight.resources.Res
import net.fernweh.plugins.ridgelight.resources.start_times
import net.fernweh.plugins.ridgelight.resources.which_day
import org.jetbrains.compose.resources.stringResource

/** The plugin's state when it is for [trailId]. */
@Composable
private fun stateFor(plugin: RidgeLightPlugin, trailId: String): RidgeLightState? {
    val state by plugin.state.collectAsState()
    return state?.takeIf { it.trailId == trailId }
}

private fun actionsFor(
    state: RidgeLightState,
    plan: Map<String, String>?,
    now: () -> Long,
    onPlan: (Map<String, String>) -> Unit,
    onUseConnector: (String, Map<String, String>) -> Unit,
) = PlanActions(plan?.let { RidgeLightPlan.from(it, now()) } ?: state.plan, now, onPlan, onUseConnector)

/**
 * Ridge Light's profile on a trail's sheet, as in its own app (first-party, not part of the
 * plugin API), all the sheet shows at half height: the profile coloured by light with its bars,
 * and the readout at the cursor (the plan and the time in sun are in [RidgeLightSection]). [cursorM] and [onCursor] are in the trail's own
 * metres, shared with the map. [plan] is the host's (newer than the shown result while [busy]);
 * [onPlan] gets a whole new plan, [onUseConnector] one that uses a connector (the host asks for
 * consent first).
 *
 * Returns false, drawing nothing, when there is no result for [trailId]: the app draws its own
 * profile then.
 */
@InternalPluginApi
@Composable
fun RidgeLightProfile(
    plugin: RidgeLightPlugin,
    trailId: String,
    plan: Map<String, String>?,
    now: () -> Long,
    busy: Boolean,
    cursorM: Double?,
    onCursor: (Double) -> Unit,
    onPlan: (Map<String, String>) -> Unit,
    onUseConnector: (String, Map<String, String>) -> Unit,
    modifier: Modifier = Modifier,
): Boolean {
    val state = stateFor(plugin, trailId) ?: return false
    val words = rememberSectionWords()
    val actions = actionsFor(state, plan, now, onPlan, onUseConnector)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Busy(busy)
        SunProfile(state, words, cursorM, onCursor, actions)
    }
    return true
}

/**
 * Ridge Light's part of the trail page, below its profile: the time in sun, the plan row, the
 * Clouds switch with the forecast's status, and the "Start times" and "Which day?" tiles, opening
 * their pages. Returns false, drawing nothing, when there is no result for
 * [trailId].
 */
@InternalPluginApi
@Composable
fun RidgeLightSection(
    plugin: RidgeLightPlugin,
    trailId: String,
    plan: Map<String, String>?,
    now: () -> Long,
    onPlan: (Map<String, String>) -> Unit,
    onUseConnector: (String, Map<String, String>) -> Unit,
): Boolean {
    val state = stateFor(plugin, trailId) ?: return false
    val words = rememberSectionWords()
    val actions = actionsFor(state, plan, now, onPlan, onUseConnector)
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SunHeadline(state, words)
        PlanRow(state, words, actions)
        CloudsRow(state, words, actions)
        PreviewTiles(state, words, actions) { page = it }
    }
    when (page) {
        START_TIMES -> StartTimesPage(state, words, actions) { page = null }
        DAYS -> DaysPage(state, words, actions) { page = null }
    }
    return true
}

private const val START_TIMES = "start-times"
private const val DAYS = "days"

@Composable
private fun PreviewTiles(state: RidgeLightState, words: SectionWords, actions: PlanActions, open: (String) -> Unit) {
    val palette = LocalDataPalette.current
    // Both tiles as tall as the taller one (they differ only with large fonts).
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val sweep = state.sweep
        val starts = sweep?.let { startTimesSummary(it, words) }
        Tile(stringResource(Res.string.start_times), starts?.spoken, Modifier.weight(1f), true, { open(START_TIMES) }) {
            if (sweep == null || starts == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                TileText(starts, maxLines = 1)
                MiniColumns(
                    sweep.map { if (it.duration > 0) it.expectedSun / it.duration else 0.0 },
                    palette,
                    Modifier.fillMaxWidth().weight(1f).heightIn(min = 20.dp),
                    selected = sweep.indexOfFirst { it.departureUtc == actions.plan.startUtc }.takeIf { it >= 0 },
                )
            }
        }
        // Always there, so nothing moves when Clouds is switched; it needs the forecast to work.
        val days = daysSummary(state, actions.plan.clouds, words)
        Tile(stringResource(Res.string.which_day), days?.spoken, Modifier.weight(1f), actions.plan.clouds, {
            (state.clouds as? CloudStatus.Unavailable)?.let { actions.retryClouds(it) }
            open(DAYS)
        }) {
            if (days == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                val list = state.days
                val ready = actions.plan.clouds && state.clouds !is CloudStatus.Unavailable && list != null
                TileText(days, maxLines = if (ready) 1 else 2, muted = state.clouds is CloudStatus.Unavailable)
                if (ready && list != null) {
                    val today = dayOf(actions.now())
                    val chosen = dayOf(actions.plan.startUtc)
                    MiniColumns(
                        list.map { if (it.duration > 0) it.expectedSun / it.duration else 0.0 },
                        palette,
                        Modifier.fillMaxWidth().weight(1f).heightIn(min = 20.dp),
                        selected = list.indexOfFirst { dayOf(it.dayUtcNoon) == chosen }.takeIf { it >= 0 },
                        faded = { dayOf(list[it].dayUtcNoon) > today + ROUGH_AFTER_DAYS },
                    )
                }
            }
        }
    }
}

@Composable
private fun TileText(summary: Summary, maxLines: Int, muted: Boolean = false) {
    val large = largeFont()
    Text(summary.headline, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = if (large) 2 else 1)
    Text(
        summary.line,
        style = MaterialTheme.typography.bodySmall,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        maxLines = if (large) 3 else maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A tile that opens a page; read out as its title and [spoken] summary. */
@Composable
private fun Tile(
    title: String,
    spoken: String?,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    Card(
        onClick = onClick,
        enabled = enabled,
        // Disabled only fades the content a little (below), keeping it readable: it says what to do.
        colors = CardDefaults.cardColors(
            containerColor = container,
            disabledContainerColor = container,
            disabledContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.fillMaxHeight().heightIn(min = 104.dp)
            .semantics { contentDescription = listOfNotNull(title, spoken).joinToString(". ") },
    ) {
        Column(
            Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 10.dp).height(IntrinsicSize.Min).heightIn(min = 86.dp)
                .alpha(if (enabled) 1f else 0.8f).hiddenFromReaders(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = if (largeFont()) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Chevron, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}
