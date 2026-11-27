package net.fernweh.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import net.fernweh.ui.AppGraph
import net.fernweh.ui.AppIcons
import net.fernweh.ui.sizeText
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.offline_maps
import net.fernweh.ui.resources.offline_maps_none
import net.fernweh.ui.resources.offline_maps_summary
import net.fernweh.ui.resources.settings_title
import net.fernweh.ui.resources.work_offline
import net.fernweh.ui.resources.work_offline_hint
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Settings. For now working offline and the offline maps; the rest comes in M1 step 7. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(graph: AppGraph, onOfflineMaps: () -> Unit, modifier: Modifier = Modifier) {
    val workOffline by graph.gateway.offline.collectAsState()
    val summary by graph.maps.offline.summary.collectAsState()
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
            HorizontalDivider()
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
        }
    }
}
