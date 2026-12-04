package net.fernweh.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import net.fernweh.plugin.api.Trigger
import net.fernweh.plugin.host.OffReason
import net.fernweh.ui.AppIcons
import net.fernweh.ui.analysis.words
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.back
import net.fernweh.ui.resources.plugin_off_api
import net.fernweh.ui.resources.plugin_off_failing
import net.fernweh.ui.resources.plugin_on_trail_page
import net.fernweh.ui.resources.plugin_sends
import net.fernweh.ui.resources.plugin_sends_nothing
import net.fernweh.ui.resources.plugin_sends_to
import net.fernweh.ui.resources.plugin_sends_to_yours
import net.fernweh.ui.resources.plugin_terrain
import net.fernweh.ui.resources.plugin_terrain_from
import net.fernweh.ui.resources.plugin_use
import net.fernweh.ui.resources.plugin_version
import net.fernweh.ui.resources.trigger_app
import net.fernweh.ui.resources.trigger_user
import org.jetbrains.compose.resources.stringResource

/**
 * A plugin's page (docs/adr/0011-settings-and-about.md), generated from its card: what it does and
 * where that shows, why it is off, what each connector sends where and when (with the consent
 * switch), the terrain it downloads, its version.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginScreen(
    card: PluginCard?,
    onBack: () -> Unit,
    onConsent: (connectorId: String, granted: Boolean) -> Unit,
    onSetOn: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = Locale.current.language
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(card?.name?.inLanguage(language).orEmpty(), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(Res.string.back)) } },
            )
        },
    ) { padding ->
        if (card == null) return@Scaffold
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())) {
            val on = card.off == null
            val canRun = card.off !is OffReason.IncompatibleApi
            ListItem(
                headlineContent = { Text(stringResource(Res.string.plugin_use, card.name.inLanguage(language))) },
                trailingContent = { Switch(checked = on, onCheckedChange = null, enabled = canRun) },
                modifier = Modifier.toggleable(on, enabled = canRun, role = Role.Switch, onValueChange = onSetOn),
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(card.description.inLanguage(language), style = MaterialTheme.typography.bodyLarge)
                for (title in card.contributions) {
                    Text(
                        stringResource(Res.string.plugin_on_trail_page, title.inLanguage(language)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                card.off?.takeIf { it != OffReason.TurnedOff }?.let { Off(it) }
            }
            HorizontalDivider()
            for (connection in card.connections) ConnectionRow(connection, language) { onConsent(connection.connectorId, it) }
            card.terrainHost?.let { host ->
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.plugin_terrain)) },
                    supportingContent = { Text(stringResource(Res.string.plugin_terrain_from, host)) },
                )
            }
            HorizontalDivider()
            Text(
                stringResource(Res.string.plugin_version, card.version),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun Off(reason: OffReason) {
    val failing = reason is OffReason.Failing
    Text(
        stringResource(if (failing) Res.string.plugin_off_failing else Res.string.plugin_off_api),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** A connector: its purpose, then what it sends, to whom and when; a switch when it needs consent. */
@Composable
private fun ConnectionRow(connection: Connection, language: String, onConsent: (Boolean) -> Unit) {
    val what = if (connection.sends.isEmpty()) {
        stringResource(Res.string.plugin_sends_nothing)
    } else {
        stringResource(Res.string.plugin_sends, connection.sends.map { stringResource(it.words()) }.joinToString(", "))
    }
    val whenSent = stringResource(if (connection.trigger == Trigger.USER) Res.string.trigger_user else Res.string.trigger_app)
    val where = connection.host?.let { stringResource(Res.string.plugin_sends_to, it, whenSent) }
        ?: stringResource(Res.string.plugin_sends_to_yours, whenSent)
    ListItem(
        headlineContent = { Text(connection.purpose.inLanguage(language)) },
        supportingContent = { Text("$what\n$where") },
        trailingContent = if (connection.needsConsent) {
            { Switch(checked = connection.granted, onCheckedChange = null) }
        } else {
            null
        },
        modifier = if (connection.needsConsent) {
            Modifier.toggleable(connection.granted, role = Role.Switch, onValueChange = onConsent)
        } else {
            Modifier
        },
    )
}
