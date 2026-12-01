package net.fernweh.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.fernweh.data.ImportProblem
import net.fernweh.data.SortOrder
import net.fernweh.data.TrailSummary
import net.fernweh.maps.AreaStatus
import net.fernweh.ui.AppIcons
import net.fernweh.ui.Formats
import net.fernweh.ui.LabeledFab
import net.fernweh.ui.OfflineOfferDialog
import net.fernweh.ui.RenameDialog
import net.fernweh.ui.TrailMessage
import net.fernweh.ui.actionLabel
import net.fernweh.ui.map.deleteText
import net.fernweh.ui.resources.Res
import net.fernweh.ui.timingFor
import net.fernweh.ui.resources.export_first
import net.fernweh.ui.resources.exported_copy
import net.fernweh.ui.resources.*
import net.fernweh.ui.sizeText
import net.fernweh.ui.text
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The user's trails: search, sort, import, share, make available offline, rename, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, onOfflineMaps: () -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val trail = (message as? LibraryMessage.Trail)?.message
            val action = trail?.actionLabel()
            // Messages with an action wait for the user; others stay 10 s. All can be closed.
            val shown = snackbar.showSnackbar(
                message.text(),
                actionLabel = action,
                withDismissAction = true,
                duration = timingFor(action),
            )
            if (shown == SnackbarResult.ActionPerformed) {
                if (trail == TrailMessage.WorkOfflineOn) viewModel.workOnline() else onOfflineMaps()
            }
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.library_title), Modifier.semantics { heading() }) },
                actions = {
                    SortMenu(state.sort) { viewModel.onAction(LibraryAction.Sort(it)) }
                    OverflowMenu(
                        onExportAll = { viewModel.onAction(LibraryAction.ExportAll) },
                        onDeleteAll = { confirmDeleteAll = true },
                        enabled = !state.trails.isNullOrEmpty(),
                    )
                },
            )
        },
        floatingActionButton = {
            LabeledFab(stringResource(Res.string.import_gpx), AppIcons.Add, onClick = { viewModel.onAction(LibraryAction.Import) })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // The field owns its text synchronously; the search follows it. Feeding the field from the
            // (asynchronous) search result would move the cursor while typing.
            var query by rememberSaveable { mutableStateOf(state.query) }
            SearchField(query) {
                query = it
                viewModel.onAction(LibraryAction.Search(it))
            }
            val trails = state.trails
            when {
                trails == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                trails.isEmpty() && state.query.isBlank() -> EmptyLibrary { viewModel.onAction(LibraryAction.Import) }
                trails.isEmpty() -> Text(
                    stringResource(Res.string.no_results, state.query.trim()),
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(trails, key = { it.id }) { trail ->
                        TrailRow(trail, state.offline[trail.id], state.offlineBytes[trail.id], viewModel::onAction) { onOpen(trail.id) }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    state.offlineOffer?.let {
        OfflineOfferDialog(it, onConfirm = { viewModel.onAction(LibraryAction.ConfirmOffline) }) {
            viewModel.onAction(LibraryAction.DismissOffline)
        }
    }
    if (confirmDeleteAll) {
        DeleteAllDialog(
            count = state.trails?.size ?: 0,
            exported = state.exportedAll,
            onExport = { viewModel.onAction(LibraryAction.ExportAll) },
            onDelete = {
                confirmDeleteAll = false
                viewModel.onAction(LibraryAction.DeleteAll)
            },
            onDismiss = { confirmDeleteAll = false },
        )
    }
}

/**
 * Deleting every trail cannot be undone: the dialog offers the copy its text recommends ("Export
 * all first" stays in the dialog) and says when one is saved.
 */
@Composable
private fun DeleteAllDialog(count: Int, exported: Boolean, onExport: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.delete_all_title)) },
        text = {
            // The export sits with the text that recommends it, where it can wrap at any text size.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pluralStringResource(Res.plurals.delete_all_text, count, count))
                if (exported) {
                    Text(
                        stringResource(Res.string.exported_copy),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else {
                    OutlinedButton(onClick = onExport) { Text(stringResource(Res.string.export_first)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(Res.string.delete_all_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(Res.string.search_hint)) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) { Icon(AppIcons.Close, stringResource(Res.string.clear_search)) }
            }
        },
        singleLine = true,
    )
}

@Composable
private fun SortMenu(current: SortOrder, onSort: (SortOrder) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.Sort, stringResource(Res.string.sort)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (order in SortOrder.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(order.label())) },
                    leadingIcon = { RadioButton(selected = order == current, onClick = null) },
                    onClick = {
                        open = false
                        onSort(order)
                    },
                )
            }
        }
    }
}

@Composable
private fun OverflowMenu(onExportAll: () -> Unit, onDeleteAll: () -> Unit, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.More, stringResource(Res.string.more_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.export_all)) }, enabled = enabled, onClick = {
                open = false
                onExportAll()
            })
            DropdownMenuItem(text = { Text(stringResource(Res.string.delete_all)) }, enabled = enabled, onClick = {
                open = false
                onDeleteAll()
            })
        }
    }
}

@Composable
private fun EmptyLibrary(onImport: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(Res.string.empty_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(Res.string.empty_text), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onImport) { Text(stringResource(Res.string.import_gpx)) }
    }
}

@Composable
@Suppress("LongParameterList")
private fun TrailRow(
    trail: TrailSummary,
    offline: AreaStatus?,
    offlineBytes: Long?,
    onAction: (LibraryAction) -> Unit,
    onOpen: () -> Unit,
) {
    val name = trail.name.ifEmpty { stringResource(Res.string.unnamed) }
    val date = Formats.date(trail.startedAt ?: trail.createdAt)
    val km = Formats.decimal(trail.distanceM / 1000, 1)
    val ascent = trail.ascentM?.let { Formats.integer(it.toLong()) }
    val duration = trail.durationMs?.takeIf { it >= MINUTE_MS }?.let { durationText(it) }
    val spoken = listOfNotNull(
        name,
        date,
        stringResource(Res.string.row_spoken_distance, km),
        ascent?.let { stringResource(Res.string.row_spoken_ascent, it) },
        duration,
        offline?.let { offlineText(it) },
    ).joinToString(", ")
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val showOnMap = stringResource(Res.string.show_on_map)
        Column(
            Modifier.weight(1f).clickable(onClick = onOpen).clearAndSetSemantics {
                contentDescription = spoken
                onClick(label = showOnMap) { onOpen(); true }
            },
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val numbers = listOfNotNull(
                date,
                stringResource(Res.string.distance_km, km),
                ascent?.let { stringResource(Res.string.ascent_m, it) },
                duration,
            ).joinToString("  ·  ")
            Text(
                numbers,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            offline?.let { OfflineLabel(it) }
        }
        TrailMenu(
            name = name,
            hasOffline = offline != null,
            onMakeOffline = { onAction(LibraryAction.MakeOffline(trail.id, name)) },
            onRemoveOffline = { onAction(LibraryAction.RemoveOffline(trail.id)) },
            onShare = { onAction(LibraryAction.Share(trail.id, safely = false)) },
            onShareSafely = { onAction(LibraryAction.Share(trail.id, safely = true)) },
            onRename = { renaming = true },
            onDelete = { deleting = true },
        )
    }
    if (renaming) {
        RenameDialog(trail.name, onDismiss = { renaming = false }) {
            renaming = false
            onAction(LibraryAction.Rename(trail.id, it))
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(Res.string.delete_title, name)) },
            text = { Text(deleteText(offlineBytes)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    onAction(LibraryAction.Delete(trail.id))
                }) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** The trail's offline map in words, with an icon once it is complete. */
@Composable
private fun OfflineLabel(status: AreaStatus) {
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (status == AreaStatus.Complete) {
            Icon(AppIcons.OfflinePin, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            offlineText(status),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun offlineText(status: AreaStatus): String = when (status) {
    AreaStatus.Complete -> stringResource(Res.string.trail_offline)
    AreaStatus.Queued -> stringResource(Res.string.trail_offline_waiting)
    is AreaStatus.Downloading -> stringResource(
        Res.string.trail_offline_downloading,
        Formats.percent(if (status.progress.total == 0) 0.0 else status.progress.done.toDouble() / status.progress.total),
    )
    is AreaStatus.Incomplete -> stringResource(Res.string.trail_offline_incomplete)
}

@Suppress("LongParameterList")
@Composable
private fun TrailMenu(
    name: String,
    hasOffline: Boolean,
    onMakeOffline: () -> Unit,
    onRemoveOffline: () -> Unit,
    onShare: () -> Unit,
    onShareSafely: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.More, stringResource(Res.string.trail_options, name)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun item(action: () -> Unit) = { open = false; action() }
            // Sharing safely first: the exact track (with start, end and times) is the deliberate choice.
            DropdownMenuItem(
                text = {
                    Column {
                        Text(stringResource(Res.string.share_safely))
                        Text(
                            stringResource(Res.string.share_safely_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = item(onShareSafely),
            )
            DropdownMenuItem(text = { Text(stringResource(Res.string.share_gpx)) }, onClick = item(onShare))
            if (hasOffline) {
                DropdownMenuItem(text = { Text(stringResource(Res.string.remove_offline)) }, onClick = item(onRemoveOffline))
            } else {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(Res.string.make_offline))
                            Text(
                                stringResource(Res.string.make_offline_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = item(onMakeOffline),
                )
            }
            DropdownMenuItem(text = { Text(stringResource(Res.string.rename)) }, onClick = item(onRename))
            DropdownMenuItem(text = { Text(stringResource(Res.string.delete)) }, onClick = item(onDelete))
        }
    }
}

private const val MINUTE_MS = 60_000L

@Composable
private fun durationText(ms: Long): String {
    val minutes = ms / MINUTE_MS
    return if (minutes < 60) stringResource(Res.string.duration_m, minutes.toInt())
    else stringResource(Res.string.duration_hm, (minutes / 60).toInt(), (minutes % 60).toInt())
}

private fun SortOrder.label(): StringResource = when (this) {
    SortOrder.NEWEST -> Res.string.sort_newest
    SortOrder.NAME -> Res.string.sort_name
    SortOrder.LONGEST -> Res.string.sort_longest
    SortOrder.MOST_ASCENT -> Res.string.sort_ascent
}

private suspend fun LibraryMessage.text(): String = when (this) {
    LibraryMessage.ExportedAll -> getString(Res.string.exported_all)
    is LibraryMessage.Trail -> message.text()
    is LibraryMessage.Imported -> buildList {
        if (summary.imported > 0) add(getPluralString(Res.plurals.imported, summary.imported, summary.imported))
        summary.alreadyThere.forEach { add(getString(Res.string.already_there, it)) }
        summary.failed.forEach { (name, problem) -> add(getString(Res.string.not_imported, name, getString(problem.label()))) }
    }.joinToString("\n")
}

private fun ImportProblem?.label(): StringResource = when (this) {
    ImportProblem.NOT_GPX -> Res.string.problem_not_gpx
    ImportProblem.BAD_COORDINATES -> Res.string.problem_bad_coordinates
    ImportProblem.NO_POINTS -> Res.string.problem_no_points
    ImportProblem.TOO_LARGE -> Res.string.problem_too_large
    null -> Res.string.problem_unreadable
}
