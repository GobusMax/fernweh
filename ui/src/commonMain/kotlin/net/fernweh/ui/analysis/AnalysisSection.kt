package net.fernweh.ui.analysis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.designsystem.PatternSwatch
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.InternalPluginApi
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TrailSnapshot
import net.fernweh.plugin.host.Failure
import net.fernweh.plugin.host.OffReason
import net.fernweh.designsystem.InfoButton
import net.fernweh.plugins.ridgelight.ui.RidgeLightSection
import net.fernweh.ui.map.TrailView
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.analysis_crashed
import net.fernweh.ui.resources.analysis_estimate
import net.fernweh.ui.resources.analysis_off_api
import net.fernweh.ui.resources.analysis_off_failing
import net.fernweh.ui.resources.analysis_starting
import net.fernweh.ui.resources.analysis_terrain_note
import net.fernweh.ui.resources.analysis_timed_out
import net.fernweh.ui.resources.analysis_try_again
import net.fernweh.ui.resources.close
import net.fernweh.ui.resources.consent_allow
import net.fernweh.ui.resources.consent_text
import net.fernweh.ui.resources.plugin_turn_on
import net.fernweh.ui.resources.data_coarse_location
import net.fernweh.ui.resources.data_credentials
import net.fernweh.ui.resources.data_precise_location
import net.fernweh.ui.resources.data_route
import net.fernweh.ui.resources.info_about
import net.fernweh.ui.resources.not_now
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A plugin's analysis on the trail page: its title, with what it rests on behind ⓘ, and the run:
 * a start button before the first run, the stage while it runs, the legend afterwards, or what
 * went wrong with a way to try again. Ridge Light draws its own part once it has a result
 * (first-party; its profile is on the sheet above).
 */
@OptIn(InternalPluginApi::class)
@Composable
fun AnalysisSection(slot: AnalysisSlot) {
    val ui = slot.ui
    val run = ui.run
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                ui.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            val done = (run as? AnalysisRun.Done)?.result
            val about = listOf(stringResource(Res.string.analysis_terrain_note)) +
                listOfNotNull(done?.let { stringResource(Res.string.analysis_estimate) }) +
                done?.inputs.orEmpty().map { "${it.label}: ${it.value}" }
            InfoButton(
                title = ui.title,
                text = about.joinToString("\n\n"),
                contentDescription = stringResource(Res.string.info_about, ui.title),
                confirmLabel = stringResource(Res.string.close),
            )
        }
        val own = slot.ridgeLight?.takeIf { run is AnalysisRun.Running || run is AnalysisRun.Done }
        if (own != null && RidgeLightSection(own, ui.trailId, ui.plan, slot.now, slot.onPlan, slot.onUseConnector)) return@Column
        when (run) {
            AnalysisRun.NotStarted -> OutlinedButton(onClick = slot.onStart) { Text(slot.startLabel) }
            is AnalysisRun.Running -> Running(run)
            is AnalysisRun.Done -> Result(run.result)
            is AnalysisRun.Problem -> Retry(run.reason, slot.onRetry)
            is AnalysisRun.Failed -> {
                val message = if (run.failure == Failure.TIMED_OUT) Res.string.analysis_timed_out else Res.string.analysis_crashed
                Retry(stringResource(message, slot.pluginName), slot.onRetry)
            }
            is AnalysisRun.Off -> if (run.reason is OffReason.IncompatibleApi) {
                Note(stringResource(Res.string.analysis_off_api, slot.pluginName))
            } else {
                Text(
                    stringResource(Res.string.analysis_off_failing, slot.pluginName),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = slot.onTurnOn) { Text(stringResource(Res.string.plugin_turn_on)) }
            }
        }
    }
}

@Composable
private fun Running(run: AnalysisRun.Running) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            run.stage ?: stringResource(Res.string.analysis_starting),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        val fraction = run.fraction
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Each class with its line sample and share (spoken as the plugin's sentence). */
@Composable
private fun Result(result: AnalysisResult) {
    val values = result.summary.associate { it.label to it.value }
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = result.accessibleSummary },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        result.legend.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val palette = LocalDataPalette.current
                PatternSwatch(entry.colourIn(palette), entry.patternIn(palette), Modifier.padding(end = 12.dp))
                LabelAndValue(entry.label, values[entry.label], Modifier.weight(1f))
            }
        }
        result.summary.filter { row -> result.legend.none { it.label == row.label } }.forEach { row ->
            LabelAndValue(row.label, row.value, Modifier.fillMaxWidth())
        }
    }
}

/** A label and its value on one line, or the value on the next when both don't fit (never a word broken). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelAndValue(label: String, value: String?, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp))
        value?.let { Text(it, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")) }
    }
}

@Composable
private fun Retry(message: String, onRetry: () -> Unit) {
    Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    TextButton(onClick = onRetry) { Text(stringResource(Res.string.analysis_try_again)) }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Consent for a plugin's connector, generated from its declaration (docs/adr/0010-plugin-host.md):
 * the purpose as the title, then who sends what to whom. "Not now" changes nothing.
 */
@Composable
fun ConsentDialog(request: ConsentRequest, onAnswer: (Boolean) -> Unit) {
    val language = Locale.current.language
    val what = request.connector.dataCategories.filter { it != DataCategory.NONE }.map { stringResource(it.words()) }
        .joinToString(", ")
    val host = (request.connector.kind as? ConnectorKind.PublicApi)?.baseUrl?.removePrefix("https://")?.substringBefore('/').orEmpty()
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text(request.connector.purpose.inLanguage(language)) },
        text = { Text(stringResource(Res.string.consent_text, request.plugin.name.inLanguage(language), what, host)) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(stringResource(Res.string.consent_allow)) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(stringResource(Res.string.not_now)) } },
    )
}

internal fun DataCategory.words(): StringResource = when (this) {
    DataCategory.COARSE_LOCATION, DataCategory.NONE -> Res.string.data_coarse_location
    DataCategory.PRECISE_LOCATION -> Res.string.data_precise_location
    DataCategory.ROUTE_GEOMETRY -> Res.string.data_route
    DataCategory.CREDENTIALS -> Res.string.data_credentials
}

/** The consent question, when a plugin's control asks for a connector the user hasn't allowed yet. */
@Composable
fun AnalysisDialogs(vm: TrailAnalysisViewModel) {
    val request by vm.consentRequest.collectAsState()
    request?.let { ConsentDialog(it, vm::answerConsent) }
}
