package com.benwrk.jabjotjai.ui.recordings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.ui.components.DestructiveActionButton
import com.benwrk.jabjotjai.ui.components.DestructiveTextButton
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The bin (`docs/spec.md` 0.8 item 7, 0.10; decisions `0020`, `0022`): what it holds, each on a
 * panel with when it was deleted and until when it is kept, and icons to restore it or delete it
 * permanently. Holding a recording starts selecting: a checkbox on each, and on the top bar the
 * count, Select all, and Restore and Delete permanently for the selected; the cross or Back stops.
 * Deleting permanently, restoring more than one and emptying the bin ask first; restoring one does
 * not, and the page says it was restored, as Main says a deleted one went to the bin. With
 * Restore on every recording, no action is the screen's main one, so none is filled.
 */
@Composable
fun BinScreen(viewModel: RecordingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val inBin by viewModel.inBin.collectAsState()
    var picked by rememberSaveable(stateSaver = SELECTION_SAVER) { mutableStateOf(BinSelection()) }
    // Only what is still in the bin counts, so one restored or deleted since it was picked drops out.
    val selection = picked.within(inBin)
    var confirming by remember { mutableStateOf<BinConfirmation?>(null) }
    val spacing = MaterialTheme.spacing
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.refresh() }
    ShowNotices(viewModel, snackbar)
    BackHandler(enabled = selection.selecting) { picked = BinSelection() }

    fun restore(chosen: List<DeletedRecording>) {
        picked = BinSelection()
        viewModel.restore(chosen, say = true)
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selection.selecting) {
                ScreenTopBar(
                    title = pluralStringResource(R.plurals.bin_selected, selection.ids.size, selection.ids.size),
                    onBack = { picked = BinSelection() },
                    backIcon = R.drawable.ic_close,
                    backDescription = stringResource(R.string.bin_stop_selecting),
                ) {
                    IconActionButton(R.drawable.ic_select_all, stringResource(R.string.bin_select_all), onClick = { picked = selection.all(inBin) })
                    IconActionButton(R.drawable.ic_restore, stringResource(R.string.bin_selected_restore), onClick = {
                        val chosen = selection.chosen(inBin)
                        if (chosen.size > 1) confirming = BinConfirmation.Restore(chosen) else restore(chosen)
                    })
                    IconActionButton(
                        R.drawable.ic_delete_permanently,
                        stringResource(R.string.bin_selected_delete),
                        onClick = { confirming = BinConfirmation.Delete(selection.chosen(inBin)) },
                        destructive = true,
                    )
                }
            } else {
                ScreenTopBar(title = stringResource(R.string.bin_title), onBack = onBack)
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                item(key = "top") {
                    Column(Modifier.padding(bottom = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        Text(stringResource(R.string.bin_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (inBin.isEmpty()) {
                            Text(stringResource(R.string.bin_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            DestructiveActionButton(stringResource(R.string.bin_empty_all), onClick = { confirming = BinConfirmation.Empty(inBin) })
                        }
                    }
                }
                items(inBin, key = { it.id }) { entry ->
                    BinEntry(
                        entry,
                        keptUntilWallMs = viewModel.keptUntilWallMs(entry),
                        selecting = selection.selecting,
                        selected = entry in selection,
                        onToggle = { picked = selection.toggled(entry) },
                        onRestore = { restore(listOf(entry)) },
                        onDelete = { confirming = BinConfirmation.Delete(listOf(entry)) },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
    }

    confirming?.let { asked ->
        val count = asked.chosen.size
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = {
                Text(
                    when (asked) {
                        is BinConfirmation.Delete -> stringResource(R.string.bin_confirm_delete_title)
                        is BinConfirmation.Empty -> stringResource(R.string.bin_confirm_empty_title)
                        is BinConfirmation.Restore -> pluralStringResource(R.plurals.bin_confirm_restore_title, count, count)
                    },
                )
            },
            text = {
                Text(
                    when (asked) {
                        is BinConfirmation.Delete -> pluralStringResource(R.plurals.bin_confirm_delete_body, count, count)
                        is BinConfirmation.Empty -> pluralStringResource(R.plurals.bin_confirm_empty_body, count, count)
                        is BinConfirmation.Restore -> pluralStringResource(R.plurals.bin_confirm_restore_body, count, count)
                    },
                )
            },
            confirmButton = {
                if (asked is BinConfirmation.Restore) {
                    TextActionButton(stringResource(R.string.bin_restore), onClick = {
                        confirming = null
                        restore(asked.chosen)
                    })
                } else {
                    val label = if (asked is BinConfirmation.Empty) R.string.bin_empty_all else R.string.bin_delete_permanently
                    DestructiveTextButton(stringResource(label), onClick = {
                        confirming = null
                        picked = BinSelection()
                        viewModel.deletePermanently(asked.chosen)
                    })
                }
            },
            dismissButton = { TextActionButton(stringResource(R.string.cancel), onClick = { confirming = null }) },
        )
    }
}

/**
 * One recording in the bin, on its panel: the recording as Main lists it, with its date since the
 * bin is not grouped by day, then when it was deleted and until when it is kept. Outside selecting
 * it ends with Restore and Delete permanently, and holding it selects it; while selecting it starts
 * with a checkbox, and a tap or a hold selects or unselects it.
 */
@Composable
private fun BinEntry(
    entry: DeletedRecording,
    keptUntilWallMs: Long,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    val recording = entry.contents.recordings.firstOrNull()
    val started = recording?.let { RecordingText.dateAndTime(context, it.startWallMs) }
    val checkbox: (@Composable () -> Unit)? = if (selecting) ({ Checkbox(checked = selected, onCheckedChange = { onToggle() }) }) else null
    val actions: (@Composable RowScope.() -> Unit)? = if (selecting) {
        null
    } else {
        {
            IconActionButton(
                R.drawable.ic_restore,
                if (started != null) stringResource(R.string.bin_row_restore, started) else stringResource(R.string.bin_row_restore_unreadable),
                onClick = onRestore,
            )
            IconActionButton(
                R.drawable.ic_delete_permanently,
                if (started != null) stringResource(R.string.bin_row_delete, started) else stringResource(R.string.bin_row_delete_unreadable),
                onClick = onDelete,
                destructive = true,
            )
        }
    }
    val onTap = if (selecting) onToggle else ({})
    Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = spacing.small)) {
        if (recording != null) {
            RecordingRow(recording, onOpen = onTap, onDelete = null, withDate = true, onLongClick = onToggle, leading = checkbox, trailing = actions)
        } else {
            Row(Modifier.combinedClickable(onLongClick = onToggle, onClick = onTap), verticalAlignment = Alignment.CenterVertically) {
                checkbox?.invoke()
                Text(
                    stringResource(R.string.bin_unreadable),
                    color = MaterialTheme.clinicalColors.warning,
                    modifier = Modifier.weight(1f).padding(horizontal = spacing.medium, vertical = spacing.small),
                )
                actions?.invoke(this)
            }
        }
        Text(
            stringResource(
                R.string.bin_entry,
                RecordingText.dateAndTime(context, entry.deletedWallMs),
                RecordingText.dateAndTime(context, keptUntilWallMs),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = spacing.medium),
        )
    }
}

/** What the bin is asking before it acts, and on which recordings. */
private sealed interface BinConfirmation {
    val chosen: List<DeletedRecording>

    /** Delete one or more permanently. */
    data class Delete(override val chosen: List<DeletedRecording>) : BinConfirmation

    /** Delete everything in the bin permanently. */
    data class Empty(override val chosen: List<DeletedRecording>) : BinConfirmation

    /** Restore more than one. */
    data class Restore(override val chosen: List<DeletedRecording>) : BinConfirmation
}

/** Keeps the selection by its ids across a configuration change, such as turning the device. */
private val SELECTION_SAVER = listSaver<BinSelection, String>(save = { it.ids.toList() }, restore = { BinSelection(it.toSet()) })
