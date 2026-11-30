package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The bin (`docs/spec.md` 0.8 item 7, decisions `0020`, `0022`): what it holds, each on a panel with
 * the day it goes for good, to restore or to delete for good after asking. With one Restore per
 * recording, no action is the screen's main one, so none is filled. A restored recording leaves
 * the list, so the page says it was restored, as Main says a deleted one went to the bin.
 */
@Composable
fun BinScreen(viewModel: RecordingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val inBin by viewModel.inBin.collectAsState()
    var confirming by remember { mutableStateOf<List<DeletedRecording>?>(null) }
    val spacing = MaterialTheme.spacing
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.refresh() }
    ShowNotices(viewModel, snackbar)

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTopBar(title = stringResource(R.string.bin_title), onBack = onBack)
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
                            DestructiveActionButton(stringResource(R.string.bin_empty_all), onClick = { confirming = inBin })
                        }
                    }
                }
                items(inBin, key = { it.id }) { entry ->
                    Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = spacing.small)) {
                        val recording = entry.contents.recordings.firstOrNull()
                        if (recording != null) {
                            // With its date: the bin is not grouped by day.
                            RecordingRow(recording, onOpen = {}, onDelete = null, withDate = true)
                        } else {
                            Text(
                                stringResource(R.string.bin_unreadable),
                                color = MaterialTheme.clinicalColors.warning,
                                modifier = Modifier.padding(horizontal = spacing.medium, vertical = spacing.small),
                            )
                        }
                        Text(
                            stringResource(
                                R.string.bin_entry,
                                RecordingText.dateAndTime(context, entry.deletedWallMs),
                                RecordingText.dateAndTime(context, viewModel.goesForGoodAtWallMs(entry)),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = spacing.medium),
                        )
                        Row(
                            Modifier.padding(start = spacing.medium, end = spacing.medium, top = spacing.small),
                            horizontalArrangement = Arrangement.spacedBy(spacing.small),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TonalActionButton(stringResource(R.string.bin_restore), onClick = { viewModel.restore(listOf(entry), say = true) })
                            DestructiveTextButton(stringResource(R.string.bin_delete_for_good), onClick = { confirming = listOf(entry) })
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
    }

    confirming?.let { chosen ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.bin_confirm_title)) },
            text = { Text(pluralStringResource(R.plurals.bin_confirm_body, chosen.size, chosen.size)) },
            confirmButton = {
                DestructiveTextButton(stringResource(R.string.bin_delete_for_good), onClick = {
                    confirming = null
                    viewModel.deleteForGood(chosen)
                })
            },
            dismissButton = { TextActionButton(stringResource(R.string.cancel), onClick = { confirming = null }) },
        )
    }
}
