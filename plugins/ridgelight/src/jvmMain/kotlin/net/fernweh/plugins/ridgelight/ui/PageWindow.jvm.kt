package net.fernweh.plugins.ridgelight.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

internal actual fun pageProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false)

/** No system bars on the desktop. */
@Composable
internal actual fun PageSystemBars(lightBackground: Boolean) = Unit
