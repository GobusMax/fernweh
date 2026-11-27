package net.fernweh.ui

import androidx.compose.runtime.Composable
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.size_gb
import net.fernweh.ui.resources.size_mb
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** A storage size with its unit, wrapping as one ("38 MB", "4.1 GB"). */
@Composable
fun sizeText(bytes: Long): String = when {
    bytes >= GB -> stringResource(Res.string.size_gb, Formats.gigabytes(bytes))
    else -> stringResource(Res.string.size_mb, Formats.megabytes(bytes))
}

/** [sizeText] outside composition (snackbars). */
suspend fun sizeTextNow(bytes: Long): String = when {
    bytes >= GB -> getString(Res.string.size_gb, Formats.gigabytes(bytes))
    else -> getString(Res.string.size_mb, Formats.megabytes(bytes))
}

private const val GB = 1_000_000_000L
