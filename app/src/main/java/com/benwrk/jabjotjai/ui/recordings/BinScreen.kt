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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.ui.components.DestructiveTextButton
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.launch

/**
 * The bin (`docs/spec.md` 0.8 item 7, 0.10; decisions `0020`, `0022`, `0037`): what it holds, each on
 * a panel with when it was deleted and until when it is kept, and icons to restore it or delete it
 * permanently. Select and Empty the bin are the top bar's two actions. Selecting, started from Select
 * or by holding a recording, shows a checkbox on each and, on the top bar, a cross in place of Back,
 * a checkbox that selects them all, how many are selected, and Restore and Delete permanently for
 * them. Deleting permanently and emptying the bin ask first; restoring does not, and says so with
 * Undo. With Restore on every recording, no action is the screen's main one, so none is filled.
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
    val scope = rememberCoroutineScope()
    val explain: (String) -> Unit = { reason -> scope.launch { snackbar.showSnackbar(reason) } }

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
                val chosen = selection.chosen(inBin)
                val noneChosen = if (chosen.isEmpty()) unavailableBecause(stringResource(R.string.bin_none_selected), explain) else null
                val selectAll = stringResource(R.string.bin_select_all)
                ScreenTopBar(
                    title = pluralStringResource(R.plurals.bin_selected, chosen.size, chosen.size),
                    onBack = { picked = BinSelection() },
                    backIcon = R.drawable.ic_close,
                    backDescription = stringResource(R.string.bin_stop_selecting),
                    beforeTitle = {
                        TriStateCheckbox(
                            state = when (selection.allChosen(inBin)) {
                                BinSelection.AllChosen.NONE -> ToggleableState.Off
                                BinSelection.AllChosen.SOME -> ToggleableState.Indeterminate
                                BinSelection.AllChosen.ALL -> ToggleableState.On
                            },
                            onClick = { picked = selection.allToggled(inBin) },
                            modifier = Modifier.semantics { contentDescription = selectAll },
                        )
                    },
                ) {
                    IconActionButton(
                        R.drawable.ic_restore,
                        stringResource(R.string.bin_selected_restore),
                        onClick = { restore(chosen) },
                        unavailable = noneChosen,
                    )
                    IconActionButton(
                        R.drawable.ic_delete_permanently,
                        stringResource(R.string.bin_selected_delete),
                        onClick = { confirming = BinConfirmation.Delete(chosen) },
                        destructive = true,
                        unavailable = noneChosen,
                    )
                }
            } else {
                val empty = if (inBin.isEmpty()) unavailableBecause(stringResource(R.string.bin_empty), explain) else null
                ScreenTopBar(title = stringResource(R.string.bin_title), onBack = onBack) {
                    IconActionButton(R.drawable.ic_checklist, stringResource(R.string.bin_select), onClick = {
                        picked = BinSelection().started()
                    }, unavailable = empty)
                    IconActionButton(
                        R.drawable.ic_delete_sweep,
                        stringResource(R.string.bin_empty_all),
                        onClick = { confirming = BinConfirmation.Empty(inBin) },
                        destructive = true,
                        unavailable = empty,
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                item(key = "top") {
                    Column(Modifier.padding(bottom = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        Text(stringResource(R.string.bin_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (inBin.isEmpty()) Text(stringResource(R.string.bin_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        val empty = asked is BinConfirmation.Empty
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(if (empty) R.string.bin_confirm_empty_title else R.string.bin_confirm_delete_title)) },
            text = { Text(pluralStringResource(if (empty) R.plurals.bin_confirm_empty_body else R.plurals.bin_confirm_delete_body, count, count)) },
            confirmButton = {
                DestructiveTextButton(stringResource(if (empty) R.string.bin_empty_all else R.string.bin_delete_permanently), onClick = {
                    confirming = null
                    picked = BinSelection()
                    viewModel.deletePermanently(asked.chosen)
                })
            },
            dismissButton = { TextActionButton(stringResource(R.string.cancel), onClick = { confirming = null }) },
        )
    }
}

/**
 * One recording in the bin, on its panel: the recording as Main lists it, with its date since the
 * bin is not grouped by day, then when it was deleted and until when it is kept. Outside selecting
 * it ends with Restore and Delete permanently, and holding it starts selecting with it chosen; while
 * selecting it starts with a checkbox, the whole panel chooses or unchooses it, and its own actions
 * are hidden (`docs/rules/ui.md`).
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
    // Drawn only: the panel, toggleable as a checkbox, takes the tap and tells a screen reader. Not
    // tappable itself, it has no 48dp target around it, so it takes the row's own start margin.
    val checkbox: (@Composable () -> Unit)? = if (selecting) {
        (
            {
                Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(start = spacing.medium))
            }
            )
    } else {
        null
    }
    val actions: (@Composable RowScope.() -> Unit)? = if (selecting) {
        null
    } else {
        {
            IconActionButton(
                R.drawable.ic_restore,
                if (started != null) stringResource(R.string.bin_row_restore, started) else stringResource(R.string.bin_row_restore_unreadable),
                onClick = onRestore,
                tooltip = stringResource(R.string.bin_restore),
            )
            IconActionButton(
                R.drawable.ic_delete_permanently,
                if (started != null) stringResource(R.string.bin_row_delete, started) else stringResource(R.string.bin_row_delete_unreadable),
                onClick = onDelete,
                tooltip = stringResource(R.string.bin_delete_permanently),
                destructive = true,
            )
        }
    }
    val onTap = if (selecting) onToggle else ({})
    val panel = Modifier.fillMaxWidth().then(
        if (selecting) {
            Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = {
                onToggle()
            })
        } else {
            Modifier
        },
    )
    Panel(panel, contentPadding = PaddingValues(bottom = spacing.small)) {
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

/** What the bin asks before it acts, and on which recordings: only what cannot be undone. */
private sealed interface BinConfirmation {
    val chosen: List<DeletedRecording>

    /** Delete one or more permanently. */
    data class Delete(override val chosen: List<DeletedRecording>) : BinConfirmation

    /** Delete everything in the bin permanently. */
    data class Empty(override val chosen: List<DeletedRecording>) : BinConfirmation
}

/** Keeps the selection across a configuration change, such as turning the device. */
private val SELECTION_SAVER = listSaver<BinSelection, String>(
    save = { listOf(it.selecting.toString()) + it.ids },
    restore = { BinSelection(selecting = it.first().toBoolean(), ids = it.drop(1).toSet()) },
)
