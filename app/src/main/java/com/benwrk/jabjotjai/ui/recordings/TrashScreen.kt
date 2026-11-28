package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.TrashedRecording
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * The trash (`docs/spec.md` 0.8 item 7, decision `0020`): what it holds, with the day each goes for
 * good, to restore or to delete for good after asking.
 */
@Composable
fun TrashScreen(viewModel: RecordingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val trashed by viewModel.trashed.collectAsState()
    var confirming by remember { mutableStateOf<List<TrashedRecording>?>(null) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "top") {
            Column(Modifier.padding(top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Text(stringResource(R.string.trash_title), style = MaterialTheme.typography.headlineSmall, color = MonitorColors.Text)
                Text(stringResource(R.string.trash_hint), color = MonitorColors.Secondary)
                if (trashed.isEmpty()) {
                    Text(stringResource(R.string.trash_empty), color = MonitorColors.Secondary)
                } else {
                    TextButton(onClick = { confirming = trashed }) { Text(stringResource(R.string.trash_empty_all), color = MonitorColors.Alarm) }
                }
            }
        }
        items(trashed, key = { it.session }) { entry ->
            Column(Modifier.padding(vertical = 4.dp)) {
                val recording = entry.contents.recordings.firstOrNull()
                if (recording != null) {
                    // With its date: the trash is not grouped by day.
                    RecordingRow(recording, onOpen = {}, onDelete = null, withDate = true)
                } else {
                    Text(stringResource(R.string.trash_unreadable), color = MonitorColors.Warning)
                }
                Text(
                    stringResource(
                        R.string.trash_entry,
                        RecordingText.dateAndTime(context, entry.trashedWallMs),
                        RecordingText.dateAndTime(context, viewModel.goesForGoodAtWallMs(entry)),
                    ),
                    color = MonitorColors.Secondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.restore(listOf(entry)) }) { Text(stringResource(R.string.trash_restore)) }
                    TextButton(onClick = { confirming = listOf(entry) }) { Text(stringResource(R.string.trash_delete_for_good), color = MonitorColors.Alarm) }
                }
            }
        }
    }

    confirming?.let { chosen ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.trash_confirm_title)) },
            text = { Text(pluralStringResource(R.plurals.trash_confirm_body, chosen.size, chosen.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = null
                    viewModel.deleteForGood(chosen)
                }) { Text(stringResource(R.string.trash_delete_for_good), color = MonitorColors.Alarm) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
