package net.fernweh.ui.map

import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.ui.analysis.AnalysisRun
import net.fernweh.ui.analysis.AnalysisSection
import net.fernweh.ui.analysis.AnalysisSlot
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.ui.analysis.bandOf
import net.fernweh.ui.analysis.classAt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.fernweh.core.pace.Pace
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.track.Profile
import net.fernweh.core.track.Section
import net.fernweh.core.track.SectionKind
import net.fernweh.data.TrailSummary
import net.fernweh.designsystem.ElevationProfile
import net.fernweh.designsystem.ProfileSeries
import net.fernweh.designsystem.SheetHeight
import net.fernweh.maps.AreaStatus
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.RenameDialog
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.*
import net.fernweh.ui.settings.TrailPaceDialog
import net.fernweh.ui.settings.factorText
import net.fernweh.ui.sizeText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** [TrailWords] from the app's strings and the locale's number format. */
@Composable
fun rememberTrailWords(): TrailWords = TrailWords(
    unnamed = stringResource(Res.string.unnamed),
    km = stringResource(Res.string.distance_km),
    up = stringResource(Res.string.ascent_m),
    down = stringResource(Res.string.descent_m),
    hoursMinutes = stringResource(Res.string.estimate_hm),
    height = stringResource(Res.string.height_m),
    minutes = stringResource(Res.string.estimate_m),
    distanceLabel = stringResource(Res.string.label_distance),
    ascentLabel = stringResource(Res.string.label_ascent),
    descentLabel = stringResource(Res.string.label_descent),
    number = Formats::decimal,
)

/** "Relaxed (×1.20)", or "×1.15" between presets. */
@Composable
fun paceLabel(pace: Pace): String {
    val preset = pace.preset ?: return factorText(pace)
    return stringResource(Res.string.pace_option, stringResource(preset.label()), Formats.decimal(preset.factor, 2))
}

/** "Relaxed", or "×1.15" between presets. */
@Composable
fun paceName(pace: Pace): String = pace.preset?.let { stringResource(it.label()) } ?: factorText(pace)

fun PacePreset.label(): StringResource = when (this) {
    PacePreset.FAST -> Res.string.pace_fast
    PacePreset.BRISK -> Res.string.pace_brisk
    PacePreset.SIGNPOSTS -> Res.string.pace_signs
    PacePreset.RELAXED -> Res.string.pace_relaxed
    PacePreset.LEISURELY -> Res.string.pace_leisurely
}

/**
 * The sheet's content for the selected trail (docs/plans/m1-step4-feedback-1.md): each fact once.
 * - Peek: the header ([onHeaderHeight]): name, "Show whole trail", close; distance, climbs and the
 *   walking time, which opens the pace choice for this trail ([defaultPace] is the app's).
 * - Half: plus the profile, labelled with the highest and lowest point ([onHalfHeight]).
 * - Full: plus description, waypoints, recorded time and the actions.
 * Everything is laid out at once, so dragging reveals it; screen readers get only what is shown.
 */
@Composable
@Suppress("LongParameterList")
fun TrailSheetContent(
    view: TrailView,
    height: SheetHeight,
    cursorM: Double?,
    defaultPace: Pace,
    onAction: (MapAction) -> Unit,
    onShowWhole: () -> Unit,
    onClose: () -> Unit,
    onHeaderHeight: (Dp) -> Unit,
    onHalfHeight: (Dp) -> Unit,
    analysis: AnalysisSlot? = null,
) {
    val words = rememberTrailWords()
    val result = (analysis?.ui?.run as? AnalysisRun.Done)?.result?.takeIf { analysis.ui.trailId == view.details.summary.id }
    val density = LocalDensity.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.onSizeChanged { onHalfHeight(with(density) { it.height.toDp() }) }) {
            Column(Modifier.onSizeChanged { onHeaderHeight(with(density) { it.height.toDp() }) }) {
                Header(view, words, onShowWhole, onClose)
                Numbers(view, words, defaultPace) { onAction(MapAction.SetPace(it)) }
            }
            Box(Modifier.padding(top = 4.dp, bottom = 8.dp).shownTo(height >= SheetHeight.HALF)) {
                ProfileOrNote(view, cursorM, words, result) { onAction(MapAction.Cursor(it)) }
            }
        }
        Column(Modifier.shownTo(height == SheetHeight.FULL), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            analysis?.takeIf { it.ui.trailId == view.details.summary.id }?.let { AnalysisSection(it) }
            TrailPage(view, words, onAction)
        }
    }
}

/** Parts below the sheet's edge stay laid out (dragging reveals them) but out of screen readers' reach. */
private fun Modifier.shownTo(visible: Boolean): Modifier = if (visible) this else clearAndSetSemantics {}

@Composable
private fun Header(view: TrailView, words: TrailWords, onShowWhole: () -> Unit, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            view.details.summary.name.ifBlank { words.unnamed },
            // Long names ("Rigi-Panoramaweg") hyphenate at large text instead of breaking mid-word.
            style = MaterialTheme.typography.titleLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Simple),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(top = 10.dp).semantics { heading() },
        )
        IconButton(onClick = onShowWhole) { Icon(AppIcons.FitTrail, contentDescription = stringResource(Res.string.show_whole_trail)) }
        IconButton(onClick = onClose) { Icon(AppIcons.Close, contentDescription = stringResource(Res.string.close)) }
    }
}

/** Distance and climbs as plain numbers, then the walking time as a button that chooses this trail's pace. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(view: TrailView, words: TrailWords, defaultPace: Pace, onPace: (Pace?) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val time = stringResource(Res.string.estimate_about, words.duration(view.estimate.movingSeconds))
    val spokenTime = stringResource(
        Res.string.walking_time_spoken,
        words.duration(view.estimate.movingSeconds),
        paceName(view.estimate.pace),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        keyNumbers(view, words).forEach { number ->
            Text(
                number.text,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.semantics { contentDescription = number.spoken },
            )
        }
        // A trail with its own pace names it, so the time isn't mistaken for the default one.
        val ownPace = view.trailPace?.let { paceName(it) }
        AssistChip(
            onClick = { choosing = true },
            label = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                    ownPace?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            },
            trailingIcon = { Icon(AppIcons.DropDown, contentDescription = null, Modifier.size(18.dp)) },
            modifier = Modifier.semantics { contentDescription = spokenTime },
        )
    }
    if (choosing) {
        TrailPaceDialog(
            current = view.trailPace,
            default = defaultPace,
            timeAt = { pace -> words.duration(view.estimateAt(pace).movingSeconds) },
            onChoose = {
                choosing = false
                onPace(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun ProfileOrNote(view: TrailView, cursorM: Double?, words: TrailWords, analysis: AnalysisResult?, onCursor: (Double) -> Unit) {
    val profile = view.details.profile
    if (!profile.hasElevation) {
        Text(stringResource(Res.string.no_elevation), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val series = remember(profile, view.sections) { profile.toSeries(view.sections) }
    val range = remember(profile) { profile.points.mapNotNull { it.ele }.let { it.min() to it.max() } }
    val highest = words.metres(range.second)
    val lowest = words.metres(range.first)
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
            val kind = view.sections.firstOrNull { d >= it.fromM && d <= it.toM }?.kind?.let { kinds[it] }
            val light = analysis?.let { classAt(it, d) }
            listOfNotNull(describeProfilePoint(words, d, profile.at(d).ele, kind), light).joinToString(", ")
        },
        nextSectionLabel = stringResource(Res.string.next_section),
        previousSectionLabel = stringResource(Res.string.previous_section),
        modifier = Modifier.fillMaxWidth().height(PROFILE_HEIGHT),
        highest = highest,
        lowest = lowest,
        rangeDescription = stringResource(Res.string.profile_range, lowest, highest),
        cursorLabel = cursorM?.let { d -> describeProfilePoint(words, d, profile.at(d).ele, slope = null) },
        band = LocalDataPalette.current.let { palette -> remember(analysis, palette) { analysis?.let { bandOf(it, palette) }.orEmpty() } },
    )
}

/** The profile as plain numbers for the chart; NaN where a point has no elevation. */
internal fun Profile.toSeries(sections: List<Section>): ProfileSeries = ProfileSeries(
    distancesM = DoubleArray(points.size) { points[it].distanceM },
    elevationsM = DoubleArray(points.size) { points[it].ele ?: Double.NaN },
    partStarts = points.indices.filter { it > 0 && points[it].part != points[it - 1].part }.toIntArray(),
    sectionStartsM = DoubleArray(sections.size) { sections[it].fromM },
)

/** Full height: what the file says about the trail, then what can be done with it. */
@Composable
private fun TrailPage(view: TrailView, words: TrailWords, onAction: (MapAction) -> Unit) {
    view.details.summary.durationMs?.let { ms ->
        LabeledValue(stringResource(Res.string.label_recorded), words.duration(ms / MS_PER_SECOND))
    }
    view.details.description?.takeIf { it.isNotBlank() }?.let {
        Heading(stringResource(Res.string.description_title))
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }
    if (view.details.waypoints.isNotEmpty()) {
        Heading(stringResource(Res.string.waypoints_title))
        view.details.waypoints.forEach { w -> Text(w.name ?: "–", style = MaterialTheme.typography.bodyMedium) }
    }
    Spacer(Modifier.height(8.dp))
    TrailButtons(view, onAction)
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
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
    // One main action (an offline map, before a hike); sharing safely comes before the exact track;
    // Delete stands apart, last, in the error colour.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (view.offline == null) {
            FilledTonalButton(onClick = { onAction(MapAction.MakeOffline) }) { Text(stringResource(Res.string.make_offline)) }
        }
        OutlinedButton(onClick = { onAction(MapAction.Share(safely = true)) }) { Text(stringResource(Res.string.share_safely)) }
        OutlinedButton(onClick = { onAction(MapAction.Share(safely = false)) }) { Text(stringResource(Res.string.share_gpx)) }
        OutlinedButton(onClick = { renaming = true }) { Text(stringResource(Res.string.rename)) }
        if (view.offline != null) {
            OutlinedButton(onClick = { onAction(MapAction.RemoveOffline) }) { Text(stringResource(Res.string.remove_offline)) }
        }
    }
    if (view.offline is AreaStatus.Downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
    TextButton(
        onClick = { deleting = true },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.padding(top = 16.dp),
    ) { Text(stringResource(Res.string.delete)) }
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
            text = { Text(deleteText(view.offlineBytes)) },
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

/** What deleting a trail removes: its file, and its offline map with the space that frees. */
@Composable
fun deleteText(offlineBytes: Long?): String =
    freedSize(offlineBytes)?.let { stringResource(Res.string.delete_text_offline, sizeText(it)) } ?: stringResource(Res.string.delete_text)

/** The space deleting an offline map frees, worth naming; none when its tiles serve other areas too. */
fun freedSize(offlineBytes: Long?): Long? = offlineBytes?.takeIf { it > 0 }

/** The sheet height to return to when the map comes back showing [trailId] (from another tab). */
data class SheetRestore(val trailId: String, val height: SheetHeight) {
    fun forTrail(id: String): SheetHeight? = height.takeIf { id == trailId }

    companion object {
        /** From the map's route: its trail and the sheet height's name; null when either is missing. */
        fun of(trailId: String?, sheet: String?): SheetRestore? {
            val height = SheetHeight.entries.firstOrNull { it.name == sheet }
            return if (trailId != null && height != null) SheetRestore(trailId, height) else null
        }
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
/** The chart (120 dp) and the row above it for the cursor's distance and elevation. */
private val PROFILE_HEIGHT = 140.dp
