package com.benwrk.jabjotjai.ui.recordings

import android.content.Context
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.SegmentCount
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.DestructiveTextButton
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.ShowTopBarWhileSelecting
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.launch
import java.io.File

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
    val listing by viewModel.inBin.collectAsState()
    // What the bin holds. One that cannot be listed shows nothing in it, and says why, never that it is empty.
    val inBin = listing.listed
    val unreadable = (listing as? BinListing.Unreadable)?.let { stringResource(R.string.bin_list_failed, it.message) }
    val segmentCounts by viewModel.segmentCounts.collectAsState()
    val nothingRecorded by viewModel.nothingRecordedInBin.collectAsState()
    var picked by rememberSaveable(stateSaver = Selection.SAVER) { mutableStateOf(Selection()) }
    // Only what is still in the bin counts, so one restored or deleted since it was picked drops out.
    val ids = inBin.map { it.id }
    val selection = picked.within(ids)
    // What is asked, by the ids of the recordings it is about, kept as the device is turned: the question
    // stays, about those of them still in the bin.
    var asking by rememberSaveable(stateSaver = BinQuestion.SAVER) { mutableStateOf<BinQuestion?>(null) }
    val confirming = asking?.let { question ->
        val chosen = inBin.filter { it.id in question.ids }
        if (question.empty) BinConfirmation.Empty(chosen) else BinConfirmation.Delete(chosen)
    }
    val spacing = MaterialTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val explain: (String) -> Unit = { reason -> scope.launch { snackbar.showSnackbar(reason) } }

    LaunchedEffect(Unit) { viewModel.refresh() }
    ShowNotices(viewModel, snackbar)
    BackHandler(enabled = selection.selecting) { picked = Selection() }

    fun restore(chosen: List<DeletedRecording>) {
        picked = Selection()
        viewModel.restore(chosen, say = true)
    }

    // Where the window's height is compact, the top bar scrolls away with the list, but not while selecting.
    val list = rememberLazyListState()
    val selecting by rememberUpdatedState(selection.selecting)
    val topBarScroll = rememberPageTopBarScroll(canScroll = remember { { !selecting } })
    ShowTopBarWhileSelecting(selection.selecting, topBarScroll, list)

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().topBarScroll(topBarScroll)) {
            if (selection.selecting) {
                val chosen = selection.chosen(inBin) { it.id }
                SelectingTopBar(
                    chosen = chosen.size,
                    allChosen = selection.allChosen(ids),
                    onToggleAll = { picked = selection.allToggled(ids) },
                    onStop = { picked = Selection() },
                    scrollBehavior = topBarScroll,
                ) {
                    IconActionButton(
                        R.drawable.ic_restore,
                        stringResource(R.string.bin_selected_restore),
                        onClick = { restore(chosen) },
                    )
                    IconActionButton(
                        R.drawable.ic_delete_permanently,
                        stringResource(R.string.bin_selected_delete),
                        onClick = { asking = BinQuestion.delete(chosen) },
                        destructive = true,
                    )
                }
            } else {
                val empty = when {
                    unreadable != null -> unavailableBecause(unreadable, explain)
                    inBin.isEmpty() -> unavailableBecause(stringResource(R.string.bin_empty), explain)
                    else -> null
                }
                ScreenTopBar(title = stringResource(R.string.bin_title), onBack = onBack, scrollBehavior = topBarScroll) {
                    IconActionButton(
                        R.drawable.ic_delete_sweep,
                        stringResource(R.string.bin_empty_all),
                        onClick = { asking = BinQuestion.empty(inBin) },
                        destructive = true,
                        unavailable = empty,
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                item(key = "top") {
                    Column(Modifier.padding(bottom = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        Text(stringResource(R.string.bin_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when {
                            unreadable != null -> Text(unreadable, color = MaterialTheme.clinicalColors.warning)
                            inBin.isEmpty() -> Text(stringResource(R.string.bin_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(inBin, key = { it.id }) { entry ->
                    BinEntry(
                        entry,
                        segmentCounts,
                        nothingRecorded = entry.contents.recordings.firstOrNull()?.id in nothingRecorded,
                        keptUntilWallMs = viewModel.keptUntilWallMs(entry),
                        selecting = selection.selecting,
                        selected = entry.id in selection,
                        onToggle = { picked = selection.toggled(entry.id) },
                        onRestore = { restore(listOf(entry)) },
                        onDelete = { asking = BinQuestion.delete(listOf(entry)) },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
    }

    // Not once the bin gives way to another page, as it does when the running recording ends or the
    // notification's Stop opens the monitor: the question's window is over every page.
    val pageShown = LocalPageShown.current
    confirming?.takeIf { pageShown && it.chosen.isNotEmpty() }?.let { asked ->
        val count = asked.chosen.size
        val empty = asked is BinConfirmation.Empty
        val resources = LocalResources.current
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(if (empty) R.string.bin_confirm_empty_title else R.string.bin_confirm_delete_title)) },
            text = {
                if (empty) {
                    Text(pluralStringResource(R.plurals.bin_confirm_empty_body, count, count))
                } else {
                    val spoken = deletePermanentlyBody(context, asked.chosen) { Durations.spoken(resources, it) }
                    Text(
                        deletePermanentlyBody(context, asked.chosen) { Durations.short(resources, it) },
                        modifier = Modifier.semantics { contentDescription = spoken },
                    )
                }
            },
            confirmButton = {
                DestructiveTextButton(stringResource(if (empty) R.string.bin_empty_all else R.string.bin_delete_permanently), onClick = {
                    asking = null
                    picked = Selection()
                    viewModel.deletePermanently(asked.chosen)
                })
            },
            dismissButton = { TextActionButton(stringResource(R.string.cancel), onClick = { asking = null }) },
        )
    }
}

/**
 * One recording in the bin, on its panel: the recording as Main lists it, with its date since the
 * bin is not grouped by day, then when it was deleted and until when it is kept. Outside selecting
 * it ends with Restore and Delete permanently, and holding it starts selecting with it chosen; while
 * selecting it starts with a checkbox, the whole panel chooses or unchooses it, and its own actions
 * are hidden (`docs/rules/ui.md`). The row inside then takes no tap of its own, so a screen reader
 * hears the panel as one checkbox named by the recording.
 */
@Composable
internal fun BinEntry(
    entry: DeletedRecording,
    segmentCounts: Map<File, SegmentCount>,
    nothingRecorded: Boolean,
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
    // Outside selecting a tap does nothing, and holding the row starts selecting.
    val onTap: (() -> Unit)? = if (selecting) null else ({})
    val panel = Modifier.fillMaxWidth().then(
        if (selecting) {
            Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = {
                onToggle()
            })
        } else {
            Modifier
        },
    )
    // When it was moved to the bin and until when it is kept, under what the row says and in line with it, so
    // that while selecting it moves in with the row beside the checkbox; it stood at the panel's edge, under
    // the checkbox.
    val binned: @Composable () -> Unit = {
        Text(
            stringResource(
                R.string.bin_entry,
                RecordingText.dateAndTime(context, entry.deletedWallMs),
                RecordingText.dateAndTime(context, keptUntilWallMs),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = spacing.small),
        )
    }
    Panel(panel, contentPadding = PaddingValues()) {
        if (recording != null) {
            RecordingRow(
                recording,
                RecordingDropouts.of(recording, segmentCounts),
                onOpen = onTap,
                withDate = true,
                nothingRecorded = nothingRecorded,
                onLongClick = onToggle,
                leading = checkbox,
                trailing = actions,
                footer = binned,
            )
        } else {
            Row(onTap?.let { Modifier.combinedClickable(onLongClick = onToggle, onClick = it) } ?: Modifier, verticalAlignment = Alignment.CenterVertically) {
                checkbox?.invoke()
                Column(Modifier.weight(1f).padding(horizontal = spacing.medium, vertical = spacing.small)) {
                    Text(stringResource(R.string.bin_unreadable), color = MaterialTheme.clinicalColors.warning)
                    binned()
                }
                actions?.invoke(this)
            }
        }
    }
}

/**
 * What deleting [chosen] permanently removes, as its dialog says it, each length written by [length]:
 * one recording by when it started, with its date, and how long it is, since its icon sits beside the
 * next row's and a tap one row off would otherwise be confirmed blind; one that cannot be read as
 * such; several by their count, each having been chosen by its own checkbox.
 */
internal fun deletePermanentlyBody(context: Context, chosen: List<DeletedRecording>, length: (Long) -> String): String {
    val one = chosen.singleOrNull() ?: return context.resources.getQuantityString(R.plurals.bin_confirm_delete_body, chosen.size, chosen.size)
    val recording = one.contents.recordings.firstOrNull() ?: return context.getString(R.string.bin_confirm_delete_unreadable)
    return context.getString(R.string.bin_confirm_delete_one, RecordingText.dateAndTime(context, recording.startWallMs), length(recording.durationMs))
}

/**
 * What the bin is asking before it acts, by the [ids] of the recordings it is about: whether to [empty] the bin,
 * or to delete them permanently. Plain values, so the question is kept as the activity is recreated, as when the
 * device is turned, where the recordings themselves are read again.
 */
internal data class BinQuestion(val empty: Boolean, val ids: List<String>) {
    companion object {
        fun delete(chosen: List<DeletedRecording>) = BinQuestion(empty = false, ids = chosen.map { it.id })

        fun empty(inBin: List<DeletedRecording>) = BinQuestion(empty = true, ids = inBin.map { it.id })

        /** Kept as one string: what it asks, then each id, a line each. */
        val SAVER = Saver<BinQuestion?, String>(
            save = { question -> question?.let { (listOf(if (it.empty) EMPTY else DELETE) + it.ids).joinToString("\n") } },
            restore = { saved -> saved.lines().let { lines -> BinQuestion(empty = lines.first() == EMPTY, ids = lines.drop(1)) } },
        )

        private const val EMPTY = "empty"
        private const val DELETE = "delete"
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
