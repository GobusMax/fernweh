package net.fernweh.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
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
import net.fernweh.ui.resources.plugins_heading
import net.fernweh.ui.resources.settings_title
import net.fernweh.ui.resources.work_offline
import net.fernweh.ui.resources.work_offline_hint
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
    val turning by graph.settings.mapTurning.collectAsState(MapTurning.EASY)
    var choosingTurning by rememberSaveable { mutableStateOf(false) }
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
            ListItem(
                headlineContent = { Text(stringResource(Res.string.work_offline)) },
                supportingContent = { Text(stringResource(Res.string.work_offline_hint)) },
                trailingContent = { Switch(checked = workOffline, onCheckedChange = null) },
                modifier = Modifier.toggleable(workOffline, role = Role.Switch) { graph.gateway.offline.value = it },
            )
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
            ListItem(
                headlineContent = { Text(stringResource(Res.string.map_turning)) },
                supportingContent = { Text(stringResource(turning.label())) },
                modifier = Modifier.clickable { choosingTurning = true },
            )
            if (graph.languages.canChoose) {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.language)) },
                    supportingContent = { Text(language.label()) },
                    modifier = Modifier.clickable { choosingLanguage = true },
                )
            }
            HorizontalDivider()
            PluginRows(plugins, onPlugin)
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
    if (choosingTurning) {
        TurningDialog(
            current = turning,
            onChoose = {
                choosingTurning = false
                scope.launch { graph.settings.setMapTurning(it) }
            },
            onDismiss = { choosingTurning = false },
        )
    }
}

/**
 * The default walking pace on a slider, as in Ridge Light's app; saved when the drag ends. The
 * value is named where a preset sits; ⓘ holds the rule and the presets.
 */
@Composable
private fun DefaultPace(pace: Pace, onSave: (Pace) -> Unit) {
    var dragged by remember(pace) { mutableStateOf(pace) }
    val title = stringResource(Res.string.hiking_pace)
    val label = paceLabel(dragged)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            InfoButton(
                title = title,
                text = paceInfo(),
                contentDescription = stringResource(Res.string.info_about, title),
                confirmLabel = stringResource(Res.string.close),
            )
        }
        Column(Modifier.padding(end = 12.dp)) {
            PaceSlider(dragged, title, label, onChange = { dragged = it }, onChangeFinished = { onSave(dragged) })
            SliderEnds(stringResource(Res.string.pace_fastest), stringResource(Res.string.pace_slowest))
        }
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
private fun PluginRows(plugins: List<PluginCard>, onPlugin: (String) -> Unit) {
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
                if (plugin.off != null) {
                    Text(stringResource(Res.string.plugin_turned_off), color = MaterialTheme.colorScheme.error)
                } else {
                    Text(parts.joinToString(" · "))
                }
            },
            modifier = Modifier.clickable { onPlugin(plugin.id) },
        )
    }
    HorizontalDivider()
}
