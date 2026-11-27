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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import net.fernweh.designsystem.FernwehTheme
import net.fernweh.ui.library.LibraryScreen
import net.fernweh.ui.library.LibraryViewModel
import net.fernweh.ui.map.MapScreen
import net.fernweh.ui.map.SelectAreaScreen
import net.fernweh.ui.map.SelectAreaViewModel
import net.fernweh.ui.offline.OfflineMapsScreen
import net.fernweh.ui.offline.OfflineMapsViewModel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.nav_library
import net.fernweh.ui.resources.nav_map
import net.fernweh.ui.resources.nav_settings
import net.fernweh.ui.settings.SettingsScreen
import org.jetbrains.compose.resources.stringResource

/** The whole app, shared by every platform's entry point. */
@Composable
fun App(graph: AppGraph, files: PlatformFiles) {
    FernwehTheme {
        val backStack = rememberNavBackStack(routeConfiguration, Route.Map)
        // Files shared to the app open the library, where the import result is shown.
        LaunchedEffect(graph.inbox) { graph.inbox.pending.collect { if (it != null) backStack.showTab(Route.Library) } }
        val fullScreen = backStack.lastOrNull() == Route.SelectArea
        // No insets for the shell itself: screens own the status bar; the navigation bar owns the bottom.
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!fullScreen) {
                    NavigationBar {
                        TabItem(backStack, Route.Map, AppIcons.Map, stringResource(Res.string.nav_map))
                        TabItem(backStack, Route.Library, AppIcons.Library, stringResource(Res.string.nav_library))
                        TabItem(backStack, Route.Settings, AppIcons.Settings, stringResource(Res.string.nav_settings))
                    }
                }
            },
        ) { padding ->
            // Only the bottom bar's space: each screen handles the status bar itself (top app bar or full-bleed map).
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding).fillMaxSize(),
                entryProvider = entryProvider {
                    entry<Route.Map> {
                        MapScreen(
                            graph,
                            onSelectArea = { backStack.add(Route.SelectArea) },
                            onOfflineMaps = { backStack.add(Route.OfflineMaps) },
                        )
                    }
                    entry<Route.Library> {
                        LibraryScreen(
                            viewModel {
                                LibraryViewModel(
                                    graph.library,
                                    graph.inbox,
                                    files,
                                    graph.maps.offline,
                                    graph.gateway,
                                    graph.pluginCorridorLayers,
                                )
                            },
                            onOfflineMaps = { backStack.add(Route.OfflineMaps) },
                        )
                    }
                    entry<Route.Settings> {
                        SettingsScreen(graph, onOfflineMaps = { backStack.add(Route.OfflineMaps) })
                    }
                    entry<Route.OfflineMaps> {
                        OfflineMapsScreen(
                            viewModel { OfflineMapsViewModel(graph.maps.offline, graph.gateway, graph::freeBytes) },
                            onBack = { backStack.removeLastOrNull() },
                            onSelectArea = { backStack.add(Route.SelectArea) },
                            onShowOnMap = { bounds ->
                                graph.showOnMap.value = bounds
                                backStack.showTab(Route.Map)
                            },
                        )
                    }
                    entry<Route.SelectArea> {
                        SelectAreaScreen(
                            graph,
                            viewModel { SelectAreaViewModel(graph.maps.offline, graph.gateway) },
                            onDone = { backStack.removeLastOrNull() },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun RowScope.TabItem(backStack: NavBackStack<NavKey>, route: Route.Tab, icon: ImageVector, label: String) {
    NavigationBarItem(
        selected = backStack.firstOrNull() == route,
        onClick = { backStack.showTab(route) },
        icon = { Icon(icon, contentDescription = null) },
        // Long labels ("Einstellungen") at large text sizes break with a hyphen, not mid-word.
        label = { Text(label, style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto), textAlign = TextAlign.Center) },
    )
}

/** Tabs are top-level: switching replaces the stack instead of growing it; the current tab goes back to its start. */
private fun NavBackStack<NavKey>.showTab(route: Route.Tab) {
    if (size == 1 && firstOrNull() == route) return
    clear()
    add(route)
}
