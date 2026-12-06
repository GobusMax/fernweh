@file:OptIn(ExperimentalLayoutApi::class)

package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.designsystem.PatternSwatch
import net.fernweh.plugins.ridgelight.CloudOutcome
import net.fernweh.plugins.ridgelight.CloudStatus
import net.fernweh.plugins.ridgelight.PlannedBreak
import net.fernweh.plugins.ridgelight.RidgeLightPlan
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.Words
import net.fernweh.plugins.ridgelight.resources.*
import net.ridgelight.core.analysis.Light
import net.ridgelight.core.weather.Sky
import net.ridgelight.core.weather.SkyAt
import net.ridgelight.core.weather.SkyLight
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** What the sun card and its dialogs do to the plan. */
internal class PlanActions(
    val plan: RidgeLightPlan,
    val now: () -> Long,
    private val onPlan: (Map<String, String>) -> Unit,
    private val onUseConnector: (String, Map<String, String>) -> Unit,
) {
    fun set(p: RidgeLightPlan) = onPlan(p.toMap())

    /** Clouds on goes through the host, which asks for consent to the forecast first. */
    fun clouds(on: Boolean) =
        if (on) onUseConnector(RidgeLightPlugin.OPEN_METEO, plan.copy(clouds = true).toMap()) else set(plan.copy(clouds = false))

    /** A fresh forecast: one stored before now no longer counts. */
    fun refresh() = set(plan.copy(forecastAfter = now()))

    /** After a refused consent, the switch asks again; otherwise the forecast is fetched again. */
    fun retryClouds(status: CloudStatus) =
        if ((status as? CloudStatus.Unavailable)?.reason == CloudOutcome.NoConsent) clouds(true) else refresh()

    fun addBreak(atM: Double, minutes: Int) = set(plan.copy(breaks = (plan.breaks + PlannedBreak(atM, minutes)).sortedBy { it.atM }))

    fun removeBreak(b: PlannedBreak) = set(plan.copy(breaks = plan.breaks - b))
}

/** Time in sun, with the clouds when they are on: what the sun card answers first. */
internal fun combinedLight(state: RidgeLightState): Map<SkyLight, Double> = state.sky?.totals ?: SkyLight.ofTerrain(state.result.totals)

/**
 * The half-height part, as in Ridge Light's own app: the profile coloured by light with its bars
 * to drag along, and where the hiker is at the cursor. The legend is behind its ⓘ.
 */
@Composable
internal fun SunProfile(state: RidgeLightState, words: SectionWords, cursorM: Double?, onCursor: (Double) -> Unit, actions: PlanActions) {
    val result = state.result
    val combined = combinedLight(state)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val t = cursorM?.let { secondsAtTrailM(state, it) }
        val readout = readoutAt(state, t ?: 0.0, words)
        val changes = remember(result, state.sky) { lightChanges(result, state.sky) }
        val now = t ?: -1.0
        fun go(seconds: Double?): Boolean = seconds?.let { onCursor(trailMAtSeconds(state, it)); true } ?: false
        val accessibility = listOf(
            CustomAccessibilityAction(stringResource(Res.string.profile_next_change)) { go(changes.firstOrNull { it > now + 1 }) },
            CustomAccessibilityAction(stringResource(Res.string.profile_previous_change)) { go(changes.lastOrNull { it < now - 1 }) },
            CustomAccessibilityAction(stringResource(Res.string.profile_next_break)) {
                go(result.breaks.firstOrNull { it.stop.startSeconds > now + 1 }?.stop?.startSeconds)
            },
        )
        Box {
            ProfileChart(
                state, words, t, { onCursor(trailMAtSeconds(state, it)) },
                hint = if (cursorM == null) stringResource(Res.string.drag_hint) else null,
                cloudsNote = cloudsNote(state, actions.plan.clouds),
                description = words.get(Res.string.profile_description, words.spokenSun(combined)),
                position = readout.spoken,
                actions = accessibility,
            )
            InfoButton(stringResource(Res.string.reading_the_profile), Modifier.align(Alignment.TopEnd)) {
                ProfileInfo(combined, actions.plan.clouds, words)
            }
        }
        Readout(state, readout, words, actions)
    }
}

/** Time in sun, and sun between clouds as "+…" in its own colour, like the profile. */
@Composable
internal fun SunHeadline(state: RidgeLightState, words: SectionWords) = Headline(combinedLight(state), words)

/**
 * "Clouds" and its switch as one control (the label switches too), its ⓘ, and below them how the
 * forecast is getting on (or what the number includes).
 */
@Composable
internal fun CloudsRow(state: RidgeLightState, words: SectionWords, actions: PlanActions) {
    val clouds = stringResource(Res.string.clouds)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .toggleable(value = actions.plan.clouds, role = Role.Switch, onValueChange = actions::clouds)
                    .heightIn(min = 48.dp)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(clouds, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.width(12.dp))
                // The row is the control: the switch only shows its state.
                Switch(checked = actions.plan.clouds, onCheckedChange = null)
            }
            InfoButton(clouds) { CloudsInfo(state, actions.plan.clouds, words) }
        }
        CloudStatusLine(state, combinedLight(state), words) { actions.retryClouds(state.clouds) }
    }
}

/** Font scale set high enough in the system that single-line layouts would cut text off. */
@Composable
internal fun largeFont(): Boolean = LocalDensity.current.fontScale > LARGE_FONT

private const val LARGE_FONT = 1.25f

/** Sun between clouds in text: a darker gold on light backgrounds, a lighter one on dark (4.5:1). */
@Composable
internal fun partlyText(): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFFE2BE76) else Color(0xFF8A6420)

/** Sun, and sun between clouds as "+…" in its own colour, like the profile; wraps with large fonts. */
@Composable
private fun Headline(combined: Map<SkyLight, Double>, words: SectionWords) {
    val sun = combined[SkyLight.SUN] ?: 0.0
    val partly = combined[SkyLight.SUN_AND_CLOUDS] ?: 0.0
    val onlyBetween = sun < MINUTE_S && partly >= MINUTE_S
    val spoken = words.spokenSun(combined)
    FlowRow(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!onlyBetween) Text(words.duration(sun), fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
        if (partly >= MINUTE_S) {
            Text(
                (if (onlyBetween) "" else "+") + words.duration(partly),
                fontSize = if (onlyBetween) 30.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                color = partlyText(),
                modifier = Modifier.alignByBaseline(),
            )
        }
        Text(
            stringResource(Res.string.in_sun),
            Modifier.alignByBaseline().padding(start = 2.dp),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
        )
    }
}

/** One line under the headline: what the number includes, or how the cloud forecast is getting on. */
@Composable
private fun CloudStatusLine(state: RidgeLightState, combined: Map<SkyLight, Double>, words: SectionWords, retry: () -> Unit) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // One line, so nothing moves when Clouds is switched; with large fonts, room to wrap instead.
    val lines = if (largeFont()) 3 else 1
    val result = state.result
    when (val clouds = state.clouds) {
        CloudStatus.Off -> Text(
            words.get(Res.string.status_terrain_share, Words.percent(result.sunShare, words.language)),
            style = small,
            color = muted,
            maxLines = lines,
        )
        CloudStatus.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.status_loading), style = small, color = muted, maxLines = lines)
        }
        is CloudStatus.Unavailable -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                words.problem(clouds.reason),
                Modifier.weight(1f, fill = false),
                style = small,
                color = MaterialTheme.colorScheme.error,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = retry) { Text(stringResource(Res.string.retry), style = MaterialTheme.typography.labelMedium) }
        }
        CloudStatus.NotForDate, is CloudStatus.Ready -> {
            val terrain = result.seconds(Light.SUN)
            val id = when {
                clouds == CloudStatus.NotForDate -> Res.string.status_no_forecast_for_date
                (combined[SkyLight.SUN_AND_CLOUDS] ?: 0.0) < MINUTE_S -> Res.string.status_terrain_alone
                (combined[SkyLight.SUN] ?: 0.0) < MINUTE_S -> Res.string.status_only_between
                else -> Res.string.status_plus_between
            }
            val spoken = words.get(id, words.spokenDuration(terrain))
            Text(
                words.get(id, words.duration(terrain)),
                Modifier.semantics { contentDescription = spoken },
                style = small,
                color = muted,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Written into the empty Clouds bar when there is no cloud forecast to show. */
@Composable
private fun cloudsNote(state: RidgeLightState, on: Boolean): String? = when {
    !on || state.clouds == CloudStatus.Off -> stringResource(Res.string.clouds_note_off)
    else -> when (state.clouds) {
        CloudStatus.Loading -> stringResource(Res.string.clouds_note_loading)
        is CloudStatus.Unavailable -> stringResource(Res.string.clouds_note_none)
        CloudStatus.NotForDate -> stringResource(Res.string.clouds_note_not_yet)
        else -> null
    }
}

/** A light's mark in legends and the readout: a dot, or its line sample with high-contrast lines. */
@Composable
internal fun LightMark(light: SkyLight, size: Dp = 10.dp) {
    val palette = LocalDataPalette.current
    val colour = palette.colour(light.dataClass())
    if (palette.highContrast) {
        PatternSwatch(colour, palette.pattern(light.dataPattern()))
    } else {
        Box(Modifier.size(size).background(colour, CircleShape))
    }
}

/** The colours with their times, and the Clouds bar's shades. */
@Composable
private fun ColumnScope.ProfileInfo(combined: Map<SkyLight, Double>, clouds: Boolean, words: SectionWords) {
    val shown = if (clouds) SkyLight.entries else listOf(SkyLight.SUN, SkyLight.SHADE, SkyLight.DARK, SkyLight.UNKNOWN)
    for (light in shown) {
        val s = combined[light] ?: 0.0
        if (light == SkyLight.UNKNOWN && s < MINUTE_S / 2) continue
        Row(verticalAlignment = Alignment.CenterVertically) {
            LightMark(light)
            Spacer(Modifier.width(8.dp))
            Text(words.label(light), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                words.duration(s),
                Modifier.semantics { contentDescription = words.spokenDuration(s) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Text(stringResource(Res.string.clouds_bar), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (s in listOf(Sky.CLEAR, Sky.THIN_CLOUD, Sky.PARTLY_CLOUDY, Sky.OVERCAST, Sky.IN_CLOUD)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(width = 14.dp, height = 8.dp)
                        .background(grey.copy(alpha = skyAlpha(s)), RoundedCornerShape(1.dp))
                        .border(0.5.dp, grey.copy(alpha = 0.4f), RoundedCornerShape(1.dp)),
                )
                Spacer(Modifier.width(4.dp))
                Text(words.skyShort(s), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** When the forecast was fetched, and whose it is. */
@Composable
private fun CloudsInfo(state: RidgeLightState, on: Boolean, words: SectionWords) {
    val clouds = state.clouds
    if (on && clouds is CloudStatus.Ready) InfoText(stringResource(Res.string.forecast_from, words.clock(clouds.fetchedAt)))
    Text(
        stringResource(Res.string.attribution_weather),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** What the readout says at one moment: two lines, the same for screen readers, its light, and where (trail metres). */
internal class ReadoutText(
    val title: String,
    val detail: String,
    val spoken: String,
    val light: SkyLight,
    val atBreak: Boolean,
    val trailM: Double,
)

/** The readout [t] seconds after departure. */
internal fun readoutAt(state: RidgeLightState, t: Double, words: SectionWords): ReadoutText {
    val result = state.result
    val sky = state.sky
    val moment = result.momentAt(t.coerceIn(0.0, result.duration))
    val trailM = state.distances.trailDistance(moment.distance)
    val k = moment.breakIndex
    if (k != null) {
        val b = result.breaks[k]
        val byLight = b.pieces.indices.groupBy { p -> SkyLight.of(b.pieces[p].sample.light, sky?.breakSky?.get(k)?.get(p)?.sky) }
            .mapValues { (_, ps) -> ps.sumOf { b.pieces[it].endSeconds - b.pieces[it].startSeconds } }
            .entries.sortedBy { it.key.ordinal }
        val from = words.clock(result.timeAt(b.stop.startSeconds))
        val to = words.clock(result.timeAt(b.stop.endSeconds))
        val km = words.km(trailM)
        return ReadoutText(
            title = words.get(Res.string.readout_break, from, to, km),
            detail = byLight.joinToString(" · ") { "${words.label(it.key)} ${words.duration(it.value)}" },
            spoken = words.get(Res.string.readout_break_spoken, from, to, km) + ". " +
                byLight.joinToString(", ") { "${words.label(it.key)} ${words.spokenDuration(it.value)}" },
            light = byLight.maxBy { it.value }.key,
            atBreak = true,
            trailM = trailM,
        )
    }
    val i = result.schedule.stepAt(t)
    val skyAt = sky?.stepSky?.get(i)
    val light = SkyLight.of(result.samples[i].light, skyAt?.sky)
    val elevation = result.route.elevationAt(moment.distance).let { if (it.isFinite()) " · " + words.metres(it) else "" }
    val title = words.get(Res.string.readout_place, words.clock(result.timeAt(t)), words.km(trailM)) + elevation
    val sun = moment.sample.sun.apparentAltitude.let { if (it > 0) " · " + words.get(Res.string.readout_sun_up, it.roundToInt()) else "" }
    val clear = skyAt?.takeIf { light == SkyLight.SUN }?.let { " · " + words.skyLabel(it.sky) } ?: ""
    val detail = words.label(light, skyAt) + sun + clear
    return ReadoutText(title, detail, "$title. $detail".replace(" · ", ", "), light, atBreak = false, trailM = trailM)
}

/** Breaks this close to the trail's ends would only move the start or the arrival. */
internal const val END_MARGIN_M = 50.0

/**
 * Where the hiker is at the cursor, in what light, and "Break here". Its height stays the same
 * while the cursor moves (the sheet's half height follows it): the button keeps its place where
 * no break can be added, and each line keeps the room of its widest text on this trail.
 */
@Composable
private fun Readout(state: RidgeLightState, readout: ReadoutText, words: SectionWords, actions: PlanActions) {
    var breakDialog by rememberSaveable { mutableStateOf(false) }
    val room = remember(state, words) { readoutRoom(state, words) }
    val inside = readout.trailM > state.distances.trailStart + END_MARGIN_M && readout.trailM < state.distances.trailEnd - END_MARGIN_M
    val canAdd = !readout.atBreak && inside
    val label = stringResource(Res.string.add_a_break)
    val breakHere = @Composable {
        TextButton(
            onClick = { breakDialog = true },
            enabled = canAdd,
            modifier = if (canAdd) Modifier.semantics { contentDescription = label } else Modifier.alpha(0f).hiddenFromReaders(),
        ) {
            Text(stringResource(Res.string.break_here), Modifier.hiddenFromReaders())
        }
    }
    val lines = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            LightMark(readout.light)
            Spacer(Modifier.width(8.dp))
            // The profile already reads this out as its position.
            ReadoutLines(readout, room, Modifier.weight(1f).hiddenFromReaders())
        }
    }
    if (largeFont()) {
        // With large text the button would squeeze the reading into a narrow column: it goes below.
        Column(horizontalAlignment = Alignment.End) {
            lines(Modifier.fillMaxWidth())
            breakHere()
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            lines(Modifier.weight(1f))
            breakHere()
        }
    }
    if (breakDialog) BreakDialog(state, readout.trailM, words, { breakDialog = false }) { m, minutes -> actions.addBreak(m, minutes) }
}

/** The reading's two lines, each in the room of its widest text on this trail (invisible behind it). */
@Composable
private fun ReadoutLines(readout: ReadoutText, room: ReadoutRoom, modifier: Modifier) = Column(modifier) {
    val title = MaterialTheme.typography.bodyMedium
    Box {
        for (t in room.titles) Text(t, Modifier.alpha(0f), style = title, fontWeight = FontWeight.SemiBold)
        Text(readout.title, style = title, fontWeight = FontWeight.SemiBold)
    }
    Box {
        for (d in room.details) Text(d, Modifier.alpha(0f), style = MaterialTheme.typography.bodySmall)
        Text(readout.detail, style = MaterialTheme.typography.bodySmall)
    }
}

/** The texts the reading needs room for on a trail: its widest title and details, and each break's own. */
internal class ReadoutRoom(val titles: List<String>, val details: List<String>)

/**
 * The reading's room, built from the widest parts rather than sampled: the longest clock time of
 * the hike, the last kilometre, the widest height, and every light with every sky and a two-digit
 * sun altitude; breaks with their own texts.
 */
internal fun readoutRoom(state: RidgeLightState, words: SectionWords): ReadoutRoom {
    val result = state.result
    val clock = ((0..(result.duration / HALF_HOUR_S).toInt()).map { it * HALF_HOUR_S } + result.duration)
        .map { words.clock(result.timeAt(it)) }.maxBy { it.length }
    val heights = result.route.steps.flatMap { listOf(it.start.distance, it.end.distance) }
        .map { result.route.elevationAt(it) }.filter { it.isFinite() }
    val metres = listOfNotNull(heights.minOrNull(), heights.maxOrNull()).map { " · " + words.metres(it) }.maxByOrNull { it.length } ?: ""
    val walkingTitle = words.get(Res.string.readout_place, clock, words.km(state.distances.trailEnd)) + metres
    val skies: List<SkyAt?> = if (state.sky == null) listOf(null) else Sky.entries.flatMap { listOf(SkyAt(it, false), SkyAt(it, true)) }
    val sunUp = " · " + words.get(Res.string.readout_sun_up, WIDEST_ALTITUDE)
    val walkingDetails = combinedLight(state).filterValues { it > 0 }.keys.flatMap { light ->
        skies.map { sky ->
            words.label(light, sky) + (if (light != SkyLight.DARK) sunUp else "") +
                (sky?.takeIf { light == SkyLight.SUN }?.let { " · " + words.skyLabel(it.sky) } ?: "")
        }
    }
    val breaks = result.breaks.map { readoutAt(state, (it.stop.startSeconds + it.stop.endSeconds) / 2, words) }
    return ReadoutRoom((listOf(walkingTitle) + breaks.map { it.title }).distinct(), (walkingDetails + breaks.map { it.detail }).distinct())
}

private const val HALF_HOUR_S = 1800.0
private const val WIDEST_ALTITUDE = 88

/** The thin bar while a new plan is computed; it keeps its room so nothing moves. */
@Composable
internal fun Busy(busy: Boolean) {
    Box(Modifier.fillMaxWidth().height(2.dp)) { if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) }
}
