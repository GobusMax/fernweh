package net.fernweh.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.track.Profile
import net.fernweh.core.track.Section
import net.fernweh.core.track.SectionKind
import net.fernweh.data.TrailSummary
import net.fernweh.designsystem.ElevationProfile
import net.fernweh.designsystem.InfoButton
import net.fernweh.designsystem.ProfileSeries
import net.fernweh.designsystem.SheetHeight
import net.fernweh.maps.AreaStatus
import net.fernweh.ui.Formats
import net.fernweh.ui.RenameDialog
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** [TrailWords] from the app's strings and the locale's number format. */
@Composable
fun rememberTrailWords(): TrailWords {
    val names = PacePreset.entries.associateWith { stringResource(it.label()) }
    return TrailWords(
        unnamed = stringResource(Res.string.unnamed),
        climb = stringResource(Res.string.section_climb),
        descent = stringResource(Res.string.section_descent),
        flat = stringResource(Res.string.section_flat),
        km = stringResource(Res.string.distance_km),
        up = stringResource(Res.string.ascent_m),
        down = stringResource(Res.string.descent_m),
        grade = stringResource(Res.string.grade_percent),
        hoursMinutes = stringResource(Res.string.estimate_hm),
        minutes = stringResource(Res.string.estimate_m),
        summary = stringResource(Res.string.trail_summary),
        summaryFlat = stringResource(Res.string.trail_summary_flat),
        paceName = { names.getValue(it) },
        number = Formats::decimal,
    )
}

fun PacePreset.label(): StringResource = when (this) {
    PacePreset.FAST -> Res.string.pace_fast
    PacePreset.BRISK -> Res.string.pace_brisk
    PacePreset.SIGNPOSTS -> Res.string.pace_signs
    PacePreset.RELAXED -> Res.string.pace_relaxed
    PacePreset.LEISURELY -> Res.string.pace_leisurely
}

/**
 * The sheet's content for the selected trail (docs/plans/m1-step4-design.md, goal 2):
 * Peek: name and key numbers; Half: plus the profile and the numbers; Full: the trail page.
 * Buttons change the height without dragging. [onShowRange] shows a stretch on the map.
 */
@Composable
fun TrailSheetContent(
    view: TrailView,
    height: SheetHeight,
    cursorM: Double?,
    onAction: (MapAction) -> Unit,
    onHeight: (SheetHeight) -> Unit,
    onShowRange: (Double, Double) -> Unit,
    onHeaderHeight: (Dp) -> Unit = {},
) {
    val words = rememberTrailWords()
    val trail = view.details.summary
    val density = LocalDensity.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = height == SheetHeight.FULL).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The header is what Peek shows; its height (it grows with the font size) sets Peek's.
        Column(
            Modifier.onSizeChanged { onHeaderHeight(with(density) { it.height.toDp() }) },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                trail.name.ifBlank { words.unnamed },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                keyNumbers(view, words),
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HeightButtons(height, onHeight)
        }
        if (height == SheetHeight.HALF || height == SheetHeight.FULL) {
            ProfileOrNote(view, cursorM, words) { onAction(MapAction.Cursor(it)) }
            Numbers(view, words)
        }
        if (height == SheetHeight.FULL) TrailPage(view, words, onAction, onShowRange)
    }
}

private fun keyNumbers(view: TrailView, words: TrailWords): String {
    val trail = view.details.summary
    return listOfNotNull(
        words.distance(trail.distanceM),
        trail.ascentM?.let { words.ascent(it) },
        fill("≈ %1\$s", words.duration(view.estimate.movingSeconds)),
    ).joinToString("  ·  ")
}

@Composable
private fun HeightButtons(height: SheetHeight, onHeight: (SheetHeight) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (height != SheetHeight.FULL) {
            OutlinedButton(onClick = { onHeight(SheetHeight.FULL) }) { Text(stringResource(Res.string.show_details)) }
        }
        if (height != SheetHeight.PEEK) TextButton(onClick = { onHeight(SheetHeight.PEEK) }) { Text(stringResource(Res.string.show_map)) }
    }
}

@Composable
private fun ProfileOrNote(view: TrailView, cursorM: Double?, words: TrailWords, onCursor: (Double) -> Unit) {
    val profile = view.details.profile
    if (!profile.hasElevation) {
        Text(stringResource(Res.string.no_elevation), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val series = remember(profile, view.sections) { profile.toSeries(view.sections) }
    val at = stringResource(Res.string.profile_at)
    val height = stringResource(Res.string.height_m)
    val kinds = mapOf(
        SectionKind.CLIMB to stringResource(Res.string.profile_climbing),
        SectionKind.DESCENT to stringResource(Res.string.profile_descending),
        SectionKind.FLAT to stringResource(Res.string.profile_level),
    )
    ElevationProfile(
        series = series,
        cursorM = cursorM,
        onCursor = onCursor,
        describe = { d ->
            val ele = profile.at(d).ele?.let { fill(height, words.number(it, 0)) }.orEmpty()
            val kind = view.sections.firstOrNull { d >= it.fromM && d <= it.toM }?.kind?.let { kinds[it] }.orEmpty()
            fill(at, words.distance(d), ele, kind)
        },
        nextSectionLabel = stringResource(Res.string.next_section),
        previousSectionLabel = stringResource(Res.string.previous_section),
        modifier = Modifier.fillMaxWidth().height(120.dp),
    )
}

/** The profile as plain numbers for the chart; NaN where a point has no elevation. */
internal fun Profile.toSeries(sections: List<Section>): ProfileSeries = ProfileSeries(
    distancesM = DoubleArray(points.size) { points[it].distanceM },
    elevationsM = DoubleArray(points.size) { points[it].ele ?: Double.NaN },
    partStarts = points.indices.filter { it > 0 && points[it].part != points[it - 1].part }.toIntArray(),
    sectionStartsM = DoubleArray(sections.size) { sections[it].fromM },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(view: TrailView, words: TrailWords) {
    val trail = view.details.summary
    val elevations = view.details.profile.points.mapNotNull { it.ele }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Number(stringResource(Res.string.label_distance), words.distance(trail.distanceM))
        trail.ascentM?.let { Number(stringResource(Res.string.label_ascent), words.ascent(it)) }
        trail.descentM?.let { Number(stringResource(Res.string.label_descent), words.descent(it)) }
        val height = stringResource(Res.string.height_m)
        elevations.maxOrNull()?.let { Number(stringResource(Res.string.label_highest), fill(height, words.number(it, 0))) }
        elevations.minOrNull()?.let { Number(stringResource(Res.string.label_lowest), fill(height, words.number(it, 0))) }
        trail.durationMs?.let { Number(stringResource(Res.string.label_recorded), words.duration(it / MS_PER_SECOND)) }
        Number(stringResource(Res.string.label_estimate), fill("≈ %1\$s", words.duration(view.estimate.movingSeconds)))
    }
}

@Composable
private fun Number(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

/** The full trail page: summary, explanations, sections, description, waypoints and actions. */
@Composable
private fun TrailPage(view: TrailView, words: TrailWords, onAction: (MapAction) -> Unit, onShowRange: (Double, Double) -> Unit) {
    HorizontalDivider()
    Text(summaryParagraph(view, words), style = MaterialTheme.typography.bodyLarge)
    Explanations(view)
    if (view.sections.isNotEmpty()) {
        Heading(stringResource(Res.string.sections_title))
        val showOnMap = stringResource(Res.string.show_on_map)
        view.sections.forEach { section ->
            Text(
                sectionLine(section, words),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { onShowRange(section.fromM, section.toM) }
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction(showOnMap) { onShowRange(section.fromM, section.toM); true })
                    }
                    .padding(vertical = 12.dp),
            )
        }
    }
    view.details.description?.let {
        Heading(stringResource(Res.string.description_title))
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }
    if (view.details.waypoints.isNotEmpty()) {
        Heading(stringResource(Res.string.waypoints_title))
        view.details.waypoints.forEach { w -> Text(w.name ?: "–", style = MaterialTheme.typography.bodyMedium) }
    }
    HorizontalDivider()
    TrailButtons(view, onAction)
}

@Composable
private fun Explanations(view: TrailView) {
    val pace = stringResource(view.estimate.pace.label())
    val factor = Formats.decimal(view.estimate.pace.factor, 2)
    val estimateText = stringResource(Res.string.estimate_info_text, pace, factor) +
        if (view.estimate.usesElevation) "" else " " + stringResource(Res.string.estimate_info_flat)
    val ok = stringResource(Res.string.ok)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.label_estimate), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        InfoButton(stringResource(Res.string.estimate_info_title), estimateText, stringResource(Res.string.about_estimate), ok)
    }
    if (view.details.profile.hasElevation) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.elevation_source_file), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            InfoButton(
                stringResource(Res.string.ascent_info_title),
                stringResource(Res.string.ascent_info_text),
                stringResource(Res.string.about_ascent),
                ok,
            )
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrailButtons(view: TrailView, onAction: (MapAction) -> Unit) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val name = view.details.summary.name
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (view.offline == null) {
            OutlinedButton(onClick = { onAction(MapAction.MakeOffline) }) { Text(stringResource(Res.string.make_offline)) }
        } else {
            OutlinedButton(onClick = { onAction(MapAction.RemoveOffline) }) { Text(stringResource(Res.string.remove_offline)) }
        }
        OutlinedButton(onClick = { onAction(MapAction.Share(safely = false)) }) { Text(stringResource(Res.string.share_gpx)) }
        OutlinedButton(onClick = { onAction(MapAction.Share(safely = true)) }) { Text(stringResource(Res.string.share_safely)) }
        OutlinedButton(onClick = { renaming = true }) { Text(stringResource(Res.string.rename)) }
        OutlinedButton(onClick = { deleting = true }) { Text(stringResource(Res.string.delete)) }
    }
    if (view.offline is AreaStatus.Downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (renaming) {
        RenameDialog(name, onDismiss = { renaming = false }) {
            renaming = false
            onAction(MapAction.Rename(it))
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(Res.string.delete_title, name.ifBlank { stringResource(Res.string.unnamed) })) },
            text = { Text(stringResource(Res.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    onAction(MapAction.Delete)
                }) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** Several trails were under the finger: which one? (OsmAnd's "What's here".) */
@Composable
fun WhatsHereContent(trails: List<TrailSummary>, onSelect: (String) -> Unit) {
    val words = rememberTrailWords()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            stringResource(Res.string.whats_here_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        trails.forEach { t ->
            Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onSelect(t.id) }.padding(vertical = 8.dp)) {
                Text(t.name.ifBlank { words.unnamed }, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(words.distance(t.distanceM), t.ascentM?.let { words.ascent(it) }).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val MS_PER_SECOND = 1000.0
