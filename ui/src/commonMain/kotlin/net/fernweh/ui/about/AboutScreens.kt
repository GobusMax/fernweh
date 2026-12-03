package net.fernweh.ui.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import net.fernweh.plugin.api.Trigger
import net.fernweh.ui.AppIcons
import net.fernweh.ui.analysis.words
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.a11y_gaps
import net.fernweh.ui.resources.a11y_gaps_text
import net.fernweh.ui.resources.a11y_report
import net.fernweh.ui.resources.a11y_report_text
import net.fernweh.ui.resources.a11y_target
import net.fernweh.ui.resources.a11y_works
import net.fernweh.ui.resources.a11y_works_text
import net.fernweh.ui.resources.about
import net.fernweh.ui.resources.about_free_software
import net.fernweh.ui.resources.about_licence
import net.fernweh.ui.resources.about_licence_name
import net.fernweh.ui.resources.about_source_code
import net.fernweh.ui.resources.about_version
import net.fernweh.ui.resources.accessibility
import net.fernweh.ui.resources.back
import net.fernweh.ui.resources.open_source_libraries
import net.fernweh.ui.resources.opens_in_browser
import net.fernweh.ui.resources.plugin_sends
import net.fernweh.ui.resources.plugin_sends_nothing
import net.fernweh.ui.resources.plugin_terrain
import net.fernweh.ui.resources.privacy
import net.fernweh.ui.resources.privacy_allowed
import net.fernweh.ui.resources.privacy_area
import net.fernweh.ui.resources.privacy_backup
import net.fernweh.ui.resources.privacy_connector_to
import net.fernweh.ui.resources.privacy_every_request
import net.fernweh.ui.resources.privacy_intro
import net.fernweh.ui.resources.privacy_map_tiles
import net.fernweh.ui.resources.privacy_not_allowed
import net.fernweh.ui.resources.privacy_same_area
import net.fernweh.ui.resources.privacy_sent
import net.fernweh.ui.resources.privacy_terrain_plugins
import net.fernweh.ui.resources.privacy_work_offline
import net.fernweh.ui.resources.source_mapterhorn
import net.fernweh.ui.resources.source_natural_earth
import net.fernweh.ui.resources.source_open_meteo
import net.fernweh.ui.resources.source_openfreemap
import net.fernweh.ui.resources.source_openmaptiles
import net.fernweh.ui.resources.source_osm
import net.fernweh.ui.resources.sources
import net.fernweh.ui.resources.terrain_sources
import net.fernweh.ui.resources.terrain_sources_intro
import net.fernweh.ui.resources.trigger_app
import net.fernweh.ui.resources.trigger_user
import net.fernweh.ui.settings.PluginCard
import org.jetbrains.compose.resources.stringResource

// About and its pages (docs/adr/0011-settings-and-about.md). Links open in the browser, which is
// not the app: nothing here goes through the gateway.

private const val LICENCE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val SOURCE_URL = "https://github.com/GobusMax/fernweh"
private const val ISSUES_URL = "https://github.com/GobusMax/fernweh/issues"
private const val TERRAIN_SOURCES_FILE = "files/mapterhorn-sources.json"

/** Where About leads. */
class AboutLinks(
    val onPrivacy: () -> Unit,
    val onSources: () -> Unit,
    val onAccessibility: () -> Unit,
    val onLibraries: () -> Unit,
)

@Composable
fun AboutScreen(version: String, links: AboutLinks, onBack: () -> Unit) = Page(stringResource(Res.string.about), onBack) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(Res.string.about_version, version), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.about_free_software), style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
    PageRow(stringResource(Res.string.privacy), onClick = links.onPrivacy)
    PageRow(stringResource(Res.string.sources), onClick = links.onSources)
    PageRow(stringResource(Res.string.accessibility), onClick = links.onAccessibility)
    PageRow(stringResource(Res.string.open_source_libraries), onClick = links.onLibraries)
    HorizontalDivider()
    LinkRow(stringResource(Res.string.about_licence), stringResource(Res.string.about_licence_name), LICENCE_URL)
    LinkRow(stringResource(Res.string.about_source_code), SOURCE_URL.removePrefix("https://"), SOURCE_URL)
}

/** The privacy statement, generated from the map's sources and the plugins' [cards]; a connector row leads to its plugin. */
@Composable
fun PrivacyScreen(cards: List<PluginCard>, version: String, onPlugin: (String) -> Unit, onBack: () -> Unit) =
    Page(stringResource(Res.string.privacy), onBack) {
        val language = Locale.current.language
        Paragraph(stringResource(Res.string.privacy_intro))
        Heading(stringResource(Res.string.privacy_sent))
        for (recipient in privacyRecipients(cards)) {
            when (recipient) {
                is MapTiles -> ListItem(
                    headlineContent = { Text(stringResource(Res.string.privacy_map_tiles)) },
                    supportingContent = { Text(stringResource(Res.string.privacy_area, recipient.host)) },
                )
                is Terrain -> ListItem(
                    headlineContent = { Text(stringResource(Res.string.plugin_terrain)) },
                    supportingContent = {
                        val names = recipient.analysedBy.joinToString(", ") { it.inLanguage(language) }
                        // Always after the map tiles: "the same area" says it once.
                        Text(
                            if (names.isEmpty()) {
                                stringResource(Res.string.privacy_same_area, recipient.host)
                            } else {
                                stringResource(Res.string.privacy_terrain_plugins, recipient.host, names)
                            },
                        )
                    },
                )
                is PluginConnection -> ConnectionRecipient(recipient, language) { onPlugin(recipient.pluginId) }
            }
        }
        HorizontalDivider()
        Paragraph(stringResource(Res.string.privacy_every_request, version))
        Paragraph(stringResource(Res.string.privacy_work_offline))
        Paragraph(stringResource(Res.string.privacy_backup))
    }

@Composable
private fun ConnectionRecipient(recipient: PluginConnection, language: String, onClick: () -> Unit) {
    val c = recipient.connection
    val whenSent = stringResource(if (c.trigger == Trigger.USER) Res.string.trigger_user else Res.string.trigger_app)
    val what = if (c.sends.isEmpty()) {
        stringResource(Res.string.plugin_sends_nothing)
    } else {
        stringResource(Res.string.plugin_sends, c.sends.map { stringResource(it.words()) }.joinToString(", "))
    }
    val consent = when {
        !c.needsConsent -> null
        c.granted -> stringResource(Res.string.privacy_allowed)
        else -> stringResource(Res.string.privacy_not_allowed)
    }
    ListItem(
        headlineContent = { Text(c.purpose.inLanguage(language)) },
        supportingContent = {
            val to = stringResource(Res.string.privacy_connector_to, recipient.plugin.inLanguage(language), recipient.host, whenSent)
            Text(listOfNotNull(to, what, consent).joinToString("\n"))
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** Whose data the map and the analyses are built from, with their licences. */
@Composable
fun SourcesScreen(onTerrainSources: () -> Unit, onBack: () -> Unit) = Page(stringResource(Res.string.sources), onBack) {
    val count by produceState(0) { value = readTerrainSources(Res.readBytes(TERRAIN_SOURCES_FILE).decodeToString()).size }
    LinkRow("OpenStreetMap", stringResource(Res.string.source_osm), "https://www.openstreetmap.org/copyright")
    LinkRow("OpenMapTiles", stringResource(Res.string.source_openmaptiles), "https://openmaptiles.org")
    LinkRow("OpenFreeMap", stringResource(Res.string.source_openfreemap), "https://openfreemap.org")
    LinkRow("Natural Earth", stringResource(Res.string.source_natural_earth), "https://www.naturalearthdata.com")
    PageRow("Mapterhorn", stringResource(Res.string.source_mapterhorn, count), onTerrainSources)
    LinkRow("Open-Meteo", stringResource(Res.string.source_open_meteo), "https://open-meteo.com")
}

/** Mapterhorn's elevation datasets, each with its producer, licence and website. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerrainSourcesScreen(onBack: () -> Unit) {
    val sources by produceState(emptyList<TerrainSource>()) {
        value = readTerrainSources(Res.readBytes(TERRAIN_SOURCES_FILE).decodeToString())
    }
    PageFrame(stringResource(Res.string.terrain_sources), onBack) { modifier ->
        LazyColumn(modifier) {
            item { LinkRow("Mapterhorn", stringResource(Res.string.terrain_sources_intro), "https://mapterhorn.com/attribution") }
            items(byProducer(sources)) { (producer, datasets) ->
                LinkRow(producer, datasets.joinToString("\n") { "${it.name} · ${it.license}" }, datasets.first().website)
            }
        }
    }
}

/** The accessibility statement: the target, how it was checked, what works, known gaps, where to report. */
@Composable
fun AccessibilityScreen(onBack: () -> Unit) = Page(stringResource(Res.string.accessibility), onBack) {
    Paragraph(stringResource(Res.string.a11y_target))
    Heading(stringResource(Res.string.a11y_works))
    Paragraph(stringResource(Res.string.a11y_works_text))
    Heading(stringResource(Res.string.a11y_gaps))
    Paragraph(stringResource(Res.string.a11y_gaps_text))
    Heading(stringResource(Res.string.a11y_report))
    LinkRow(stringResource(Res.string.a11y_report_text), ISSUES_URL.removePrefix("https://"), ISSUES_URL)
}

/** Every library in the app with its version and licences; a row opens its website, else its licence. */
@Composable
fun LibrariesScreen(read: suspend () -> String?, onBack: () -> Unit) {
    val libraries by produceState(emptyList<OpenSourceLibrary>()) { value = read()?.let(::readLibraries).orEmpty() }
    PageFrame(stringResource(Res.string.open_source_libraries), onBack) { modifier ->
        LazyColumn(modifier) {
            items(libraries) { lib ->
                val about = listOfNotNull(lib.version) + lib.licences.map { it.name }
                val url = lib.website ?: lib.licences.firstNotNullOfOrNull { it.url }
                if (url != null) LinkRow(lib.name, about.joinToString(" · "), url) else PageRow(lib.name, about.joinToString(" · ")) {}
            }
        }
    }
}

/** A page of About: a title with Back, and scrolling content. */
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    PageFrame(title, onBack) { modifier -> Column(modifier.verticalScroll(rememberScrollState()), content = content) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageFrame(title: String, onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(Res.string.back)) } },
            )
        },
    ) { padding -> content(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) }
}

/** A row leading to another page of the app. */
@Composable
internal fun PageRow(headline: String, supporting: String? = null, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(headline) },
    supportingContent = supporting?.let { { Text(it) } },
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
)

/** A row opening [url] in the browser, marked as such. */
@Composable
internal fun LinkRow(headline: String, supporting: String, url: String) {
    val uri = LocalUriHandler.current
    ListItem(
        headlineContent = { Text(headline) },
        supportingContent = { Text(supporting) },
        trailingContent = { Icon(AppIcons.OpenInNew, stringResource(Res.string.opens_in_browser)) },
        modifier = Modifier.clickable(role = Role.Button) { runCatching { uri.openUri(url) } },
    )
}

@Composable
private fun Paragraph(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

@Composable
private fun Heading(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
)

