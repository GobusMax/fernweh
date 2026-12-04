package net.fernweh.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import net.fernweh.designsystem.FernwehTheme
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.designsystem.DataPalette
import androidx.compose.runtime.CompositionLocalProvider
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.OfflineArea
import net.fernweh.ui.library.LibraryScreen
import net.fernweh.ui.library.LibraryViewModel
import net.fernweh.ui.map.MapScreen
import net.fernweh.ui.map.MapViewModel
import net.fernweh.ui.record.RecordingViewModel
import net.fernweh.ui.map.SelectAreaScreen
import net.fernweh.ui.map.SelectAreaViewModel
import net.fernweh.ui.offline.OfflineMapsScreen
import net.fernweh.ui.offline.OfflineMapsViewModel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.area_not_finished
import net.fernweh.ui.resources.area_ready
import net.fernweh.ui.resources.area_unnamed
import net.fernweh.ui.resources.nav_library
import net.fernweh.ui.resources.nav_map
import net.fernweh.ui.resources.nav_settings
import net.fernweh.ui.resources.offline_maps
import net.fernweh.ui.about.AboutLinks
import net.fernweh.ui.about.AboutScreen
import net.fernweh.ui.about.AccessibilityScreen
import net.fernweh.ui.about.LibrariesScreen
import net.fernweh.ui.about.PrivacyScreen
import net.fernweh.ui.about.SourcesScreen
import net.fernweh.ui.about.TerrainSourcesScreen
import net.fernweh.ui.settings.PluginScreen
import net.fernweh.ui.settings.SettingsScreen
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The whole app, shared by every platform's entry point. */
@Composable
fun App(graph: AppGraph, files: PlatformFiles) {
    val highContrast by graph.settings.highContrastLines.collectAsState(initial = false)
    FernwehTheme {
      CompositionLocalProvider(LocalDataPalette provides DataPalette.of(highContrast)) {
        val backStack = rememberNavBackStack(routeConfiguration, Route.Map())
        val tabs = rememberSaveable(saver = TabMemory.Saver) { TabMemory() }
        // Files shared to the app open the library, where the import result is shown.
        LaunchedEffect(graph.inbox) { graph.inbox.pending.collect { if (it != null) backStack.showTab(Route.Library, tabs) } }
        val fullScreen = backStack.lastOrNull() == Route.SelectArea
        val trailActions = remember(graph, files) {
            TrailActions(graph.library, graph.maps.offline, files, graph.gateway, graph::pluginTerrainTiles)
        }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        // Shown wherever the user is when a download ends, not only on the map.
        LaunchedEffect(graph.maps.offline) {
            graph.maps.offline.finished.collect { area ->
                if (snackbar.showSnackbar(area.notice(), getString(Res.string.offline_maps), duration = SnackbarDuration.Long) ==
                    SnackbarResult.ActionPerformed
                ) {
                    if (backStack.lastOrNull() != Route.OfflineMaps) backStack.add(Route.OfflineMaps)
                }
            }
        }
        // No insets for the shell itself: screens own the status bar; the navigation bar owns the bottom.
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!fullScreen) {
                    NavigationBar {
                        TabItem(backStack, tabs, Route.Map(), AppIcons.Map, stringResource(Res.string.nav_map))
                        TabItem(backStack, tabs, Route.Library, AppIcons.Library, stringResource(Res.string.nav_library))
                        TabItem(backStack, tabs, Route.Settings, AppIcons.Settings, stringResource(Res.string.nav_settings))
                    }
                }
            },
        ) { padding ->
            // Only the bottom bar's space: each screen handles the status bar itself (top app bar or full-bleed map).
            NavDisplay(
                backStack = backStack,
                // Each destination gets its own view models, cleared when it leaves the back stack;
                // otherwise `viewModel {}` returns the activity's instance and state survives a visit.
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding).fillMaxSize(),
                entryProvider = entryProvider {
                    // One map entry whatever its trail: selecting another trail updates the route in place.
                    entry<Route.Map>(clazzContentKey = { "map" }) { key ->
                        MapScreen(
                            graph,
                            viewModel { MapViewModel(graph.library, graph.settings, trailActions, graph.connectionProblem, key.trailId) },
                            viewModel { RecordingViewModel(graph.recordings, graph.recorder, graph.now) },
                            graph.plugins.trailAnalysis?.let { entry -> viewModel { graph.plugins.trailAnalysisViewModel(entry) } },
                            onSelectArea = { backStack.add(Route.SelectArea) },
                            onOfflineMaps = { backStack.add(Route.OfflineMaps) },
                            onImport = {
                                scope.launch { graph.inbox.import(files.pickGpx().map { it.name to it.bytes }) }
                            },
                            initialTrailId = key.trailId,
                            initialSheet = key.sheet,
                            onSelectionChange = { id, sheet -> backStack.selectOnMap(id, sheet) },
                        )
                    }
                    entry<Route.Library> {
                        LibraryScreen(
                            viewModel {
                                LibraryViewModel(graph.library, graph.inbox, files, trailActions, graph.maps.offline)
                            },
                            onOfflineMaps = { backStack.add(Route.OfflineMaps) },
                            onOpen = { backStack.openTrailOnMap(it) },
                        )
                    }
                    entry<Route.Settings> {
                        SettingsScreen(
                            graph,
                            onOfflineMaps = { backStack.add(Route.OfflineMaps) },
                            onPlugin = { backStack.add(Route.Plugin(it)) },
                            onAbout = { backStack.add(Route.About) },
                        )
                    }
                    entry<Route.About> {
                        AboutScreen(
                            graph.appVersion,
                            AboutLinks(
                                onPrivacy = { backStack.add(Route.Privacy) },
                                onSources = { backStack.add(Route.Sources) },
                                onAccessibility = { backStack.add(Route.Accessibility) },
                                onLibraries = { backStack.add(Route.Libraries) },
                            ),
                            onBack = { backStack.pop(Route.About) },
                        )
                    }
                    entry<Route.Privacy> {
                        val cards by graph.plugins.cards.collectAsState(emptyList())
                        PrivacyScreen(
                            cards,
                            graph.appVersion,
                            onPlugin = { backStack.add(Route.Plugin(it)) },
                            onBack = { backStack.pop(Route.Privacy) },
                        )
                    }
                    entry<Route.Sources> {
                        SourcesScreen(onTerrainSources = { backStack.add(Route.TerrainSources) }, onBack = { backStack.pop(Route.Sources) })
                    }
                    entry<Route.TerrainSources> { TerrainSourcesScreen(onBack = { backStack.pop(Route.TerrainSources) }) }
                    entry<Route.Accessibility> { AccessibilityScreen(onBack = { backStack.pop(Route.Accessibility) }) }
                    entry<Route.Libraries> { LibrariesScreen(graph.libraries, onBack = { backStack.pop(Route.Libraries) }) }
                    entry<Route.Plugin> { key ->
                        val card by remember(key.id) { graph.plugins.card(key.id) }.collectAsState(null)
                        PluginScreen(
                            card,
                            onBack = { backStack.pop(key) },
                            onConsent = { connector, granted -> scope.launch { graph.plugins.setConsent(key.id, connector, granted) } },
                            onSetOn = { on -> scope.launch { graph.plugins.setOn(key.id, on) } },
                        )
                    }
                    entry<Route.OfflineMaps> {
                        OfflineMapsScreen(
                            viewModel { OfflineMapsViewModel(graph.maps.offline, graph.gateway, graph::freeBytes) },
                            onBack = { backStack.pop(Route.OfflineMaps) },
                            onSelectArea = { backStack.add(Route.SelectArea) },
                            onShowOnMap = { target ->
                                graph.showOnMap.value = target
                                backStack.showMap()
                            },
                        )
                    }
                    entry<Route.SelectArea> {
                        SelectAreaScreen(
                            graph,
                            viewModel { SelectAreaViewModel(graph.maps.offline, graph.gateway) },
                            onDone = { backStack.pop(Route.SelectArea) },
                        )
                    }
                },
            )
        }
      }
    }
}

@Composable
private fun RowScope.TabItem(backStack: NavBackStack<NavKey>, tabs: TabMemory, route: Route.Tab, icon: ImageVector, label: String) {
    NavigationBarItem(
        selected = backStack.firstOrNull()?.let { it::class == route::class } == true,
        onClick = { backStack.showTab(route, tabs) },
        icon = { Icon(icon, contentDescription = null) },
        // Long labels ("Einstellungen") at large text sizes break with a hyphen, not mid-word.
        label = { Text(label, style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto), textAlign = TextAlign.Center) },
    )
}

/** Leaves [route] if it is on top; a second tap (or a late callback) does nothing, so the stack never empties. */
private fun NavBackStack<NavKey>.pop(route: Route) {
    if (size > 1 && lastOrNull() == route) removeAt(lastIndex)
}

private suspend fun OfflineArea.notice(): String {
    val name = record.name ?: getString(Res.string.area_unnamed)
    return getString(if (status == AreaStatus.Complete) Res.string.area_ready else Res.string.area_not_finished, name)
}

