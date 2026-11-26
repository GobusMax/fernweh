package net.fernweh.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import net.fernweh.designsystem.FernwehTheme
import net.fernweh.ui.library.LibraryScreen
import net.fernweh.ui.library.LibraryViewModel
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.nav_library
import net.fernweh.ui.resources.nav_map
import org.jetbrains.compose.resources.stringResource

/** The whole app, shared by every platform's entry point. */
@Composable
fun App(graph: AppGraph, files: PlatformFiles) {
    FernwehTheme {
        val backStack = rememberNavBackStack(routeConfiguration, Route.Map)
        // Files shared to the app open the library, where the import result is shown.
        LaunchedEffect(graph.inbox) { graph.inbox.pending.collect { if (it != null) backStack.showTab(Route.Library) } }
        // No insets for the shell itself: screens own the status bar; the navigation bar owns the bottom.
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar {
                    TabItem(backStack, Route.Map, AppIcons.Map, stringResource(Res.string.nav_map))
                    TabItem(backStack, Route.Library, AppIcons.Library, stringResource(Res.string.nav_library))
                }
            },
        ) { padding ->
            // Only the bottom bar's space: each screen handles the status bar itself (top app bar or full-bleed map).
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding).fillMaxSize(),
                entryProvider = entryProvider {
                    entry<Route.Map> { DevMapScreen(graph.maps) }
                    entry<Route.Library> {
                        LibraryScreen(viewModel { LibraryViewModel(graph.library, graph.inbox, files) })
                    }
                },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(
    backStack: NavBackStack<NavKey>,
    route: Route,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
) {
    NavigationBarItem(
        selected = backStack.lastOrNull() == route,
        onClick = { backStack.showTab(route) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(label) },
    )
}

/** Tabs are top-level: switching replaces the stack instead of growing it. */
private fun NavBackStack<NavKey>.showTab(route: Route) {
    if (lastOrNull() == route) return
    clear()
    add(route)
}
