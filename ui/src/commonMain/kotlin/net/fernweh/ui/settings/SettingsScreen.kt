package net.fernweh.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import net.fernweh.core.pace.Pace
import net.fernweh.data.MapTurning
import net.fernweh.ui.AppGraph
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.map.label
import net.fernweh.ui.map.paceLabel
import net.fernweh.designsystem.InfoButton
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.about
import net.fernweh.ui.resources.about_summary
import net.fernweh.ui.resources.hiking_pace
import net.fernweh.ui.resources.language
import net.fernweh.ui.resources.map_turning
import net.fernweh.ui.resources.offline_maps
import net.fernweh.ui.resources.offline_maps_none
import net.fernweh.ui.resources.offline_maps_summary
import net.fernweh.ui.resources.pace_fastest
import net.fernweh.ui.resources.pace_slowest
import net.fernweh.ui.resources.info_about
import net.fernweh.ui.resources.close
import net.fernweh.ui.resources.plugin_may_send
import net.fernweh.ui.resources.plugin_turned_off
import net.fernweh.ui.resources.plugin_use
import net.fernweh.plugin.host.OffReason
import net.fernweh.ui.resources.plugins_heading
import net.fernweh.ui.resources.settings_title
import net.fernweh.ui.resources.work_offline
import net.fernweh.ui.resources.work_offline_hint
import net.fernweh.ui.resources.high_contrast_lines
import net.fernweh.ui.resources.high_contrast_lines_info
import net.fernweh.ui.resources.turning_info
import net.fernweh.ui.resources.turning_angle
import net.fernweh.ui.resources.degrees
import net.fernweh.ui.resources.turning_start_easy
import net.fernweh.ui.resources.turning_start_clear
import net.fernweh.ui.sizeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings (docs/adr/0011-settings-and-about.md): working offline and the offline maps; pace, map
 * turning and language; the plugins; About.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    graph: AppGraph,
    onOfflineMaps: () -> Unit,
    onPlugin: (String) -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val workOffline by graph.gateway.offline.collectAsState()
    val summary by graph.maps.offline.summary.collectAsState()
    val pace by graph.settings.pace.collectAsState(Pace.SIGNPOSTS)
    val turning by graph.settings.mapTurning.collectAsState(MapTurning.DEFAULT)
    val highContrast by graph.settings.highContrastLines.collectAsState(false)
    // Read once: choosing a language restarts the screens in it.
    val language = remember { LanguageChoice.of(graph.languages.chosen()) }
    var choosingLanguage by rememberSaveable { mutableStateOf(false) }
    val plugins by graph.plugins.cards.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.settings_title), Modifier.semantics { heading() }) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())) {
            SwitchRow(stringResource(Res.string.work_offline), workOffline, stringResource(Res.string.work_offline_hint)) {
                graph.gateway.offline.value = it
            }
            ListItem(
                headlineContent = { Text(stringResource(Res.string.offline_maps)) },
                supportingContent = {
                    val s = summary
                    Text(
                        when {
                            s == null -> ""
                            s.areas.isEmpty() -> stringResource(Res.string.offline_maps_none)
                            else -> pluralStringResource(
                                Res.plurals.offline_maps_summary,
                                s.areas.size,
                                s.areas.size,
                                sizeText(s.storedBytes),
                            )
                        },
                    )
                },
                leadingContent = { Icon(AppIcons.Download, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOfflineMaps),
            )
            HorizontalDivider()
            DefaultPace(pace) { scope.launch { graph.settings.setPace(it) } }
            Turning(turning) { scope.launch { graph.settings.setMapTurning(it) } }
            SwitchRow(stringResource(Res.string.high_contrast_lines), highContrast, stringResource(Res.string.high_contrast_lines_info)) {
                scope.launch { graph.settings.setHighContrastLines(it) }
            }
            if (graph.languages.canChoose) {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.language)) },
                    supportingContent = { Text(language.label()) },
                    modifier = Modifier.clickable { choosingLanguage = true },
                )
            }
            HorizontalDivider()
            PluginRows(plugins, onPlugin) { id, on -> scope.launch { graph.plugins.setOn(id, on) } }
            ListItem(
                headlineContent = { Text(stringResource(Res.string.about)) },
                supportingContent = { Text(stringResource(Res.string.about_summary)) },
                modifier = Modifier.clickable(onClick = onAbout),
            )
        }
    }
    if (choosingLanguage) {
        LanguageDialog(
            current = language,
            onChoose = {
                choosingLanguage = false
                graph.languages.choose(it.tag)
            },
            onDismiss = { choosingLanguage = false },
        )
    }
}

/**
 * The default walking pace on a slider, as in Ridge Light's app; saved when the drag ends. The
 * value is named where a preset sits; ⓘ holds the rule and the presets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DefaultPace(pace: Pace, onSave: (Pace) -> Unit) {
    var dragged by remember(pace) { mutableStateOf(pace) }
    val title = stringResource(Res.string.hiking_pace)
    val label = paceLabel(dragged)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The value goes below the title when both don't fit (large text), so neither breaks mid-word.
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Simple),
                )
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InfoFor(title, paceInfo())
        }
        Column(Modifier.padding(end = 12.dp)) {
            PaceSlider(dragged, title, label, onChange = { dragged = it }, onChangeFinished = { onSave(dragged) })
            SliderEnds(stringResource(Res.string.pace_fastest), stringResource(Res.string.pace_slowest))
        }
    }
}

/** A setting that is on or off, with what it does behind ⓘ ([info]). */
@Composable
private fun SwitchRow(title: String, checked: Boolean, info: String?, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                info?.let { InfoFor(title, it) }
                Switch(checked = checked, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
private fun InfoFor(title: String, text: String) = InfoButton(
    title = title,
    text = text,
    contentDescription = stringResource(Res.string.info_about, title),
    confirmLabel = stringResource(Res.string.close),
)

/**
 * Two-finger turning: a switch, and how far the fingers must twist before the map turns (greyed
 * out while off). The angle is saved when the drag ends.
 */
@Composable
private fun Turning(turning: MapTurning, onSave: (MapTurning) -> Unit) {
    val title = stringResource(Res.string.map_turning)
    SwitchRow(title, turning.on, stringResource(Res.string.turning_info)) { onSave(turning.copy(on = it)) }
    var degrees by remember(turning) { mutableStateOf(turning.startDegrees) }
    val angle = stringResource(Res.string.turning_angle)
    val state = stringResource(Res.string.degrees, degrees.roundToInt().toString())
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        Slider(
            value = degrees.toFloat(),
            onValueChange = { degrees = it.roundToInt().toDouble() },
            onValueChangeFinished = { onSave(turning.copy(startDegrees = degrees)) },
            valueRange = MapTurning.MIN.toFloat()..MapTurning.MAX.toFloat(),
            enabled = turning.on,
            modifier = Modifier.semantics {
                contentDescription = angle
                stateDescription = state
            },
        )
        SliderEnds(stringResource(Res.string.turning_start_easy), stringResource(Res.string.turning_start_clear), enabled = turning.on)
    }
}

/** Words under a slider's two ends; the slider's own value is spoken, so these are only seen. */
@Composable
internal fun SliderEnds(start: String, end: String, enabled: Boolean = true) {
    val colour = MaterialTheme.colorScheme.onSurfaceVariant.let { if (enabled) it else it.copy(alpha = DISABLED) }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Text(start, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colour)
        Text(end, style = MaterialTheme.typography.labelMedium, color = colour)
    }
}

private const val DISABLED = 0.38f

/** The "Plugins" heading and a row per plugin: what it adds, where it may send, or that it is off. */
@Composable
private fun PluginRows(plugins: List<PluginCard>, onPlugin: (String) -> Unit, onSetOn: (String, Boolean) -> Unit) {
    if (plugins.isEmpty()) return
    val language = Locale.current.language
    Text(
        stringResource(Res.string.plugins_heading),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
    for (plugin in plugins) {
        val parts = plugin.contributions.map { it.inLanguage(language) } +
            plugin.maySendTo.map { stringResource(Res.string.plugin_may_send, it) }
        ListItem(
            headlineContent = { Text(plugin.name.inLanguage(language)) },
            supportingContent = {
                if (plugin.off != null && plugin.off != OffReason.TurnedOff) {
                    Text(stringResource(Res.string.plugin_turned_off), color = MaterialTheme.colorScheme.error)
                } else {
                    Text(parts.joinToString(" · "))
                }
            },
            trailingContent = {
                val name = plugin.name.inLanguage(language)
                val use = stringResource(Res.string.plugin_use, name)
                Switch(
                    checked = plugin.off == null,
                    onCheckedChange = { onSetOn(plugin.id, it) },
                    enabled = plugin.off !is OffReason.IncompatibleApi,
                    modifier = Modifier.semantics { contentDescription = use },
                )
            },
            modifier = Modifier.clickable { onPlugin(plugin.id) },
        )
    }
    HorizontalDivider()
}
