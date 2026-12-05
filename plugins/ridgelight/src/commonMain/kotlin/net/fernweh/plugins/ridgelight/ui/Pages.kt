@file:OptIn(ExperimentalMaterial3Api::class)

package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import net.fernweh.designsystem.DataPalette
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.plugins.ridgelight.CloudStatus
import net.fernweh.plugins.ridgelight.DayEntry
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.dayOf
import net.fernweh.plugins.ridgelight.hourAndMinuteOf
import net.fernweh.plugins.ridgelight.resources.*
import net.fernweh.plugins.ridgelight.utcAt
import net.ridgelight.core.analysis.SweepEntry
import net.ridgelight.core.weather.SkyLight
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/** Forecasts lose skill after about a week: later days are shown fainter. */
internal const val ROUGH_AFTER_DAYS = 7

/** How a page's window is made: the whole screen. */
internal expect fun pageProperties(): DialogProperties

/** The system bars' icons over a page, readable on its background. */
@Composable
internal expect fun PageSystemBars(lightBackground: Boolean)

private const val HALF = 0.5f

/** A full-screen page over the sheet, with a top bar: Back (and the system's back) closes it. */
@Composable
private fun Page(
    title: String,
    subtitle: String?,
    back: () -> Unit,
    info: @Composable ColumnScope.() -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    Dialog(onDismissRequest = back, properties = pageProperties()) {
        PageSystemBars(MaterialTheme.colorScheme.surface.luminance() > HALF)
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(title, Modifier.semantics { heading() })
                            subtitle?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = { IconButton(onClick = back) { Icon(Icons.Back, stringResource(Res.string.back)) } },
                    actions = { InfoButton(title, Modifier.padding(end = 8.dp), info) },
                )
            },
            content = content,
        )
    }
}

private fun listPadding(padding: PaddingValues) =
    PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp)

/** A row that can be picked, read out as [spoken]; [chosen] is highlighted. */
@Composable
private fun PickRow(
    chosen: Boolean,
    spoken: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = androidx.compose.ui.Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(6.dp))
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .then(modifier),
    ) {
        Box(Modifier.hiddenFromReaders()) { content() }
    }
}

/** Horizontal bar split into the lights' shares, in the order of [SkyLight]. */
@Composable
internal fun SegmentBar(combined: Map<SkyLight, Double>, modifier: Modifier) {
    val total = combined.values.sum()
    val palette = LocalDataPalette.current
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
    Canvas(modifier) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (total <= 0) return@Canvas
        clipRect {
            var x = 0f
            for (light in SkyLight.entries) {
                val w = ((combined[light] ?: 0.0) / total).toFloat() * size.width
                if (w <= 0f) continue
                drawRect(palette.colour(light.dataClass()), Offset(x, 0f), Size(w, size.height))
                x += w
            }
        }
    }
}

/**
 * One start time or day: its [label], the light bar, the sun (and sun between clouds) and a star
 * for the best. [labelWidth] and [textWidth] fit every row's label and sun text, so the bars line
 * up. With a large font the bar goes below, full width: beside the texts it would have no room.
 */
@Composable
private fun Comparison(
    label: String,
    chosen: Boolean,
    combined: Map<SkyLight, Double>,
    best: Boolean,
    labelWidth: Dp,
    textWidth: Dp,
    words: SectionWords,
) {
    val labelText = @Composable { modifier: Modifier ->
        Text(label, modifier, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
    val sun = @Composable { modifier: Modifier ->
        Text(words.sunText(combined), modifier, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
    // In every row, invisible where it isn't the best, so all rows keep the same widths.
    val star = @Composable {
        Text("★", Modifier.padding(start = 4.dp).alpha(if (best) 1f else 0f), color = MaterialTheme.colorScheme.secondary)
    }
    if (largeFont()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                labelText(Modifier.weight(1f))
                sun(Modifier.padding(start = 8.dp))
                star()
            }
            SegmentBar(combined, Modifier.fillMaxWidth().height(10.dp))
        }
    } else {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            labelText(Modifier.width(labelWidth))
            SegmentBar(combined, Modifier.weight(1f).height(10.dp))
            sun(Modifier.width(textWidth).padding(start = 8.dp))
            star()
        }
    }
}

/** The width of the widest sun text among [totals], so all rows line up in any language or font size. */
@Composable
private fun sunTextWidth(totals: List<Map<SkyLight, Double>>, words: SectionWords): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall
    val density = LocalDensity.current
    return remember(totals, words, style, density) {
        val widest = totals.maxOfOrNull { measurer.measure(words.sunText(it), style).size.width } ?: 0
        with(density) { widest.toDp() } + 12.dp
    }
}

/** The width of the widest of [labels] in the rows' style. */
@Composable
private fun labelWidth(labels: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    return remember(labels, style, density) {
        with(density) { (labels.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0).toDp() } + 8.dp
    }
}

/** "09:00, 2 hours 40 minutes of sun, most sun". */
private fun spokenRow(label: String, combined: Map<SkyLight, Double>, best: Boolean, words: SectionWords) =
    listOfNotNull(label, words.spokenSun(combined), words.get(Res.string.best_spoken).takeIf { best }).joinToString(", ")

/** Sun for each start time of the day; tapping one makes it the plan's start. */
@Composable
internal fun StartTimesPage(state: RidgeLightState, words: SectionWords, actions: PlanActions, back: () -> Unit) {
    val sweep = state.sweep
    val withClouds = sweep?.any { it.skyTotals != null } == true
    Page(
        stringResource(Res.string.start_times),
        words.day(actions.plan.startUtc),
        back,
        info = {
            InfoText(stringResource(Res.string.start_times_info_what))
            InfoText(stringResource(if (withClouds) Res.string.start_times_info_clouds else Res.string.start_times_info_terrain))
            InfoText(stringResource(if (withClouds) Res.string.start_times_info_best_clouds else Res.string.start_times_info_best))
        },
    ) { padding ->
        val textWidth = sunTextWidth(sweep.orEmpty().map { it.combined }, words)
        val timeWidth = labelWidth(sweep.orEmpty().map { words.clock(it.departureUtc) })
        LazyColumn(Modifier.selectableGroup(), contentPadding = listPadding(padding), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (sweep == null) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                return@LazyColumn
            }
            val best = bestStart(sweep)
            items(sweep) { e ->
                val chosen = e.departureUtc == actions.plan.startUtc
                val label = words.clock(e.departureUtc)
                PickRow(chosen, spokenRow(label, e.combined, e === best, words), onClick = {
                    actions.set(actions.plan.copy(startUtc = e.departureUtc))
                    back()
                }) {
                    Comparison(label, chosen, e.combined, e === best, timeWidth, textWidth, words)
                }
            }
        }
    }
}

/** The plan on each forecast day; tapping one makes it the plan's date. */
@Composable
internal fun DaysPage(state: RidgeLightState, words: SectionWords, actions: PlanActions, back: () -> Unit) {
    Page(
        stringResource(Res.string.which_day),
        stringResource(Res.string.days_subtitle, words.clock(actions.plan.startUtc)),
        back,
        info = {
            InfoText(stringResource(Res.string.days_info_what))
            InfoText(stringResource(Res.string.days_info_numbers))
            InfoText(stringResource(Res.string.days_info_rough))
            Text(
                stringResource(Res.string.attribution_weather),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) { padding ->
        val days = state.days
        val textWidth = sunTextWidth(days.orEmpty().map { it.combined }, words)
        val dayWidth = labelWidth(days.orEmpty().map { words.day(it.dayUtcNoon) })
        LazyColumn(Modifier.selectableGroup(), contentPadding = listPadding(padding), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val clouds = state.clouds
            when {
                clouds is CloudStatus.Unavailable -> item {
                    Text(words.problem(clouds.reason), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { actions.retryClouds(clouds) }) { Text(stringResource(Res.string.retry)) }
                }
                days == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else -> {
                    val today = dayOf(actions.now())
                    val chosenDay = dayOf(actions.plan.startUtc)
                    val best = bestDay(days)
                    items(days) { d ->
                        val day = dayOf(d.dayUtcNoon)
                        val chosen = day == chosenDay
                        val label = words.day(d.dayUtcNoon)
                        PickRow(
                            chosen,
                            spokenRow(label, d.combined, d === best, words),
                            Modifier.alpha(if (day > today + ROUGH_AFTER_DAYS) 0.6f else 1f),
                            onClick = {
                                actions.set(actions.plan.copy(startUtc = sameTimeOn(day, actions.plan.startUtc)))
                                back()
                            },
                        ) {
                            Comparison(label, chosen, d.combined, d === best, dayWidth, textWidth, words)
                        }
                    }
                }
            }
        }
    }
}

/** The start's time of day on [day]. */
internal fun sameTimeOn(day: Long, startUtc: Long): Long = hourAndMinuteOf(startUtc).let { (h, m) -> utcAt(day, h, m) }

/**
 * Small columns side by side, heights 0..1 from [values]; [selected] is drawn with a mark under
 * it, and [faded] columns lighter.
 */
@Composable
internal fun MiniColumns(
    values: List<Double>,
    palette: DataPalette,
    modifier: Modifier,
    selected: Int? = null,
    faded: (Int) -> Boolean = { false },
) {
    val colour = palette.colour(net.fernweh.designsystem.DataClass.SUN)
    val mark = MaterialTheme.colorScheme.onSurface
    val base = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val gap = min(2.dp.toPx(), size.width / values.size / 4)
        val w = size.width / values.size - gap
        val markHeight = 3.dp.toPx()
        val bottom = size.height - markHeight - 2.dp.toPx()
        for ((i, v) in values.withIndex()) {
            val x = i * (w + gap)
            drawRect(base, Offset(x, bottom - 1.dp.toPx()), Size(w, 1.dp.toPx()))
            val h = (v.coerceIn(0.0, 1.0) * bottom).toFloat()
            if (h > 0) drawRect(if (faded(i)) colour.copy(alpha = 0.45f) else colour, Offset(x, bottom - h), Size(w, h))
            if (i == selected) drawRect(mark, Offset(x, size.height - markHeight), Size(w, markHeight))
        }
    }
}

/** A preview's headline and line, and both for screen readers. */
internal class Summary(val headline: String, val line: String, val spoken: String)

internal fun startTimesSummary(sweep: List<SweepEntry>, words: SectionWords): Summary {
    val best = bestStart(sweep) ?: return Summary(
        words.get(Res.string.no_sun),
        words.get(Res.string.at_any_start),
        words.get(Res.string.no_sun) + " " + words.get(Res.string.at_any_start),
    )
    val headline = words.get(Res.string.best, words.clock(best.departureUtc))
    return Summary(headline, words.sunPhrase(best.combined), headline + ", " + words.spokenSun(best.combined))
}

/** What the "Which day?" tile says; null while loading. */
internal fun daysSummary(state: RidgeLightState, clouds: Boolean, words: SectionWords): Summary? {
    if (!clouds) {
        val text = words.get(Res.string.needs_clouds_text)
        return Summary(words.get(Res.string.needs_clouds), text, text)
    }
    return when (state.clouds) {
        CloudStatus.Off, CloudStatus.Loading -> null
        is CloudStatus.Unavailable -> words.get(Res.string.no_forecast).let { Summary(it, words.get(Res.string.tap_to_retry), it) }
        else -> {
            val days: List<DayEntry> = state.days ?: return null
            val best = bestDay(days) ?: return Summary(
                words.get(Res.string.little_sun),
                words.get(Res.string.in_the_forecast),
                words.get(Res.string.little_sun) + " " + words.get(Res.string.in_the_forecast),
            )
            val headline = words.get(Res.string.best, words.day(best.dayUtcNoon))
            Summary(headline, words.sunPhrase(best.combined), headline + ", " + words.spokenSun(best.combined))
        }
    }
}
