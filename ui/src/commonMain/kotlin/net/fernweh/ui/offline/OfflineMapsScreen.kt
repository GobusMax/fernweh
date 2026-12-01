package net.fernweh.ui.offline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.fernweh.maps.AreaKind
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.Bounds
import net.fernweh.maps.OfflineArea
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.MapTarget
import net.fernweh.ui.RenameDialog
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.area_downloading
import net.fernweh.ui.resources.area_incomplete
import net.fernweh.ui.resources.area_kind_trail
import net.fernweh.ui.resources.area_options
import net.fernweh.ui.resources.area_unnamed
import net.fernweh.ui.resources.area_waiting
import net.fernweh.ui.resources.back
import net.fernweh.ui.resources.cancel
import net.fernweh.ui.resources.delete
import net.fernweh.ui.resources.delete_area_text
import net.fernweh.ui.resources.delete_title
import net.fernweh.ui.resources.download_area
import net.fernweh.ui.resources.offline_empty_text
import net.fernweh.ui.resources.offline_empty_title
import net.fernweh.ui.resources.offline_maps
import net.fernweh.ui.resources.rename
import net.fernweh.ui.resources.resume
import net.fernweh.ui.resources.show_on_map
import net.fernweh.ui.resources.stop
import net.fernweh.ui.resources.storage_free
import net.fernweh.ui.resources.storage_used
import net.fernweh.ui.resources.turn_off
import net.fernweh.ui.resources.work_offline_on
import net.fernweh.ui.sizeText
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The offline areas on this phone: storage use, progress, stop and resume, rename, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineMapsScreen(
    viewModel: OfflineMapsViewModel,
    onBack: () -> Unit,
    onSelectArea: () -> Unit,
    onShowOnMap: (MapTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect {
            val result = snackbar.showSnackbar(getString(Res.string.work_offline_on), actionLabel = getString(Res.string.turn_off))
            if (result == SnackbarResult.ActionPerformed) viewModel.workOnline()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.offline_maps), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(AppIcons.Back, stringResource(Res.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val summary = state.summary
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 16.dp)) {
            item { StorageHeader(summary?.storedBytes, state.freeBytes, onSelectArea) }
            when {
                summary == null -> Unit
                summary.areas.isEmpty() -> item { EmptyAreas() }
                else -> items(summary.areas, key = { it.id }) { area ->
                    AreaRow(area, viewModel::onAction, onShowOnMap)
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun StorageHeader(storedBytes: Long?, freeBytes: Long?, onSelectArea: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (storedBytes != null) {
            val used = sizeText(storedBytes)
            val free = freeBytes?.let { sizeText(it) }
            Text(
                listOfNotNull(stringResource(Res.string.storage_used, used), free?.let { stringResource(Res.string.storage_free, it) })
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            )
        }
        FilledTonalButton(onClick = onSelectArea) {
            Icon(AppIcons.Download, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(Res.string.download_area))
        }
    }
    HorizontalDivider()
}

@Composable
private fun EmptyAreas() {
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.offline_empty_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(Res.string.offline_empty_text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AreaRow(area: OfflineArea, onAction: (OfflineMapsAction) -> Unit, onShowOnMap: (MapTarget) -> Unit) {
    val name = area.record.name ?: stringResource(Res.string.area_unnamed)
    val line = statusLine(area)
    // Showing an unnamed area also names it, after the place the map shows there.
    val show = { onShowOnMap(MapTarget(area.record.bounds, area.id.takeIf { area.record.name == null })) }
    val showLabel = stringResource(Res.string.show_on_map)
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(if (area.record.kind == AreaKind.TRAIL) AppIcons.Route else AppIcons.Map, contentDescription = null)
        Column(
            Modifier.weight(1f).clickable(onClickLabel = showLabel, onClick = show).clearAndSetSemantics {
                contentDescription = "$name, $line"
                onClick(label = showLabel) { show(); true }
            },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            (area.status as? AreaStatus.Downloading)?.progress?.let { p ->
                LinearProgressIndicator(progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total }, Modifier.fillMaxWidth())
            }
        }
        when (area.status) {
            is AreaStatus.Downloading, AreaStatus.Queued ->
                TextButton(onClick = { onAction(OfflineMapsAction.Stop(area.id)) }) { Text(stringResource(Res.string.stop)) }
            is AreaStatus.Incomplete ->
                TextButton(onClick = { onAction(OfflineMapsAction.Resume(area.id)) }) { Text(stringResource(Res.string.resume)) }
            AreaStatus.Complete -> Unit
        }
        AreaMenu(
            name = name,
            onShow = show,
            onRename = { renaming = true },
            onDelete = { deleting = true },
        )
    }
    if (renaming) {
        RenameDialog(area.record.name.orEmpty(), onDismiss = { renaming = false }) {
            renaming = false
            onAction(OfflineMapsAction.Rename(area.id, it))
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(Res.string.delete_title, name)) },
            text = { Text(stringResource(Res.string.delete_area_text, sizeText(area.usage.exclusiveBytes))) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    onAction(OfflineMapsAction.Delete(area.id))
                }) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** Kind, state, size and date in words, so nothing depends on the icon or the progress bar. */
@Composable
private fun statusLine(area: OfflineArea): String {
    val size = sizeText(area.usage.bytes)
    val stored = if (area.usage.tiles == 0) 1.0 else area.usage.storedTiles.toDouble() / area.usage.tiles
    val state = when (val s = area.status) {
        AreaStatus.Complete -> Formats.date(area.record.createdAt)
        AreaStatus.Queued -> stringResource(Res.string.area_waiting)
        is AreaStatus.Downloading -> stringResource(
            Res.string.area_downloading,
            Formats.percent(if (s.progress.total == 0) 0.0 else s.progress.done.toDouble() / s.progress.total),
        )
        is AreaStatus.Incomplete -> stringResource(Res.string.area_incomplete, Formats.percent(stored))
    }
    val kind = if (area.record.kind == AreaKind.TRAIL) stringResource(Res.string.area_kind_trail) else null
    // Unnamed areas (nothing labelled there, as on a glacier) are told apart by their centre.
    val words = rememberCoordinateWords()
    val centre = area.record.bounds.takeIf { area.record.name == null }
        ?.let { b -> coordinates((b.south + b.north) / 2, (b.west + b.east) / 2, words) }
    return listOfNotNull(kind, centre, state, size).joinToString("  ·  ")
}

@Composable
private fun AreaMenu(name: String, onShow: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.More, stringResource(Res.string.area_options, name)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun item(action: () -> Unit) = { open = false; action() }
            DropdownMenuItem(text = { Text(stringResource(Res.string.show_on_map)) }, onClick = item(onShow))
            DropdownMenuItem(text = { Text(stringResource(Res.string.rename)) }, onClick = item(onRename))
            DropdownMenuItem(text = { Text(stringResource(Res.string.delete)) }, onClick = item(onDelete))
        }
    }
}
