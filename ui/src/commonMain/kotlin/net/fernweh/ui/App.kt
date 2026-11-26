package net.fernweh.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import net.fernweh.designsystem.FernwehTheme
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.library_empty
import org.jetbrains.compose.resources.stringResource

/** The whole app, shared by every platform's entry point. */
@Composable
fun App() {
    FernwehTheme {
        Scaffold { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.library_empty), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
