package net.fernweh.ui

import androidx.compose.runtime.Composable
import net.fernweh.designsystem.FernwehTheme

/** The whole app, shared by every platform's entry point. */
@Composable
fun App(graph: AppGraph) {
    FernwehTheme {
        DevMapScreen(graph.maps)
    }
}
