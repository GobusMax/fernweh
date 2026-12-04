package net.fernweh.plugin.api

import kotlinx.coroutines.flow.Flow

/** One point of a trail, as a plugin sees it: [distanceM] along it, [part] its track segment. */
public data class SnapshotPoint(val distanceM: Double, val lat: Double, val lon: Double, val ele: Double?, val part: Int)

/** A trail handed to a plugin, immutable: its points and the walking pace's time factor. */
public data class TrailSnapshot(val id: String, val name: String, val points: List<SnapshotPoint>, val paceFactor: Double)

/**
 * Analyses a trail (docs/adr/0002-plugin-api.md): emits progress, then one result or a problem.
 * The host draws the result; collecting stops (cancels) the analysis.
 */
@ExperimentalTrailAnalysis
public interface TrailAnalysisV1 {
    /** [plan] holds the plugin's own settings for this trail (stored by the host, see [PluginStorage]). */
    public fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost): Flow<AnalysisEvent>
}

public sealed interface AnalysisEvent {
    /** What is happening now ("Loading terrain"), and how far, when known (0..1). */
    public data class Progress(val stage: Text, val fraction: Double? = null) : AnalysisEvent

    public data class Done(val result: AnalysisResult) : AnalysisEvent

    /** The analysis can't run, and why, in words for the user ("This trail has no points"). */
    public data class Problem(val reason: Text) : AnalysisEvent
}

/**
 * What an analysis found, as data the host draws: [stretches] of the trail in classes the [legend]
 * names, [summary] rows, a sentence for screen readers, and the [inputs] it rests on (results are
 * estimates; the inputs say from what).
 */
public data class AnalysisResult(
    val stretches: List<ClassedStretch>,
    val legend: List<LegendEntry>,
    val summary: List<SummaryRow>,
    val accessibleSummary: String,
    val inputs: List<SummaryRow>,
)

/** A stretch of the trail, from [fromM] to [toM] along it, in class [classId]. */
public data class ClassedStretch(val fromM: Double, val toM: Double, val classId: String)

/**
 * How the host shows a class: a label, a colour from the host's tokens and a line pattern. The host
 * draws the pattern when the user turned on high-contrast lines, so give each class its own.
 */
public data class LegendEntry(val classId: String, val label: String, val colour: DataColour, val pattern: LinePattern)

/**
 * The host's data colours. The host picks the shades: its default look, or high-contrast ones that
 * it checks against the map. PARTLY_SUN is sun between clouds; CLOUDED is sun behind clouds.
 */
public enum class DataColour { SUN, SHADE, NIGHT, UNKNOWN, PARTLY_SUN, CLOUDED }

public enum class LinePattern { SOLID, DASHED, DOTTED, DASH_DOT, LONG_DASH, DASH_DOT_DOT }

public data class SummaryRow(val label: String, val value: String)
