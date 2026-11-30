package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.UnreadableFile
import com.benwrk.jabjotjai.ui.picker.RecoveryFailure
import com.benwrk.jabjotjai.ui.picker.ResumeOffer
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import kotlinx.coroutines.launch

/**
 * Main: Start, or the running recording, above the list of recordings by day, newest first, each
 * with its details, View and Delete on its row (`docs/spec.md` 0.8 items 3 to 5, 0.9 item 5).
 * Nothing here needs Bluetooth, which Start asks for.
 *
 * @param onStartWith starts a recording with the sensor of the newest recording, without a scan
 * @param onScan opens the scan, to start with another sensor or the first one
 * @param onOpenRecording opens a recording's page, by its id
 * @param onViewRecording opens a recording in the monitor, by its id
 */
@Composable
fun MainScreen(
    viewModel: RecordingsViewModel,
    running: CaptureState.Running?,
    failure: String?,
    onStartWith: (Sensor) -> Unit,
    onScan: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenRecording: (String) -> Unit,
    onViewRecording: (String) -> Unit,
    onOpenBin: () -> Unit,
    onResume: (RunningCapture) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val list by viewModel.list.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val inBin by viewModel.inBin.collectAsState()
    val recovery by viewModel.recovery.collectAsState()
    val notice by viewModel.notice.collectAsState()
    val nothingRecordedIds by viewModel.nothingRecordedIds.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Read again on arrival, and whenever a recording starts or ends.
    LaunchedEffect(running?.file) { viewModel.refresh() }

    // LocalResources, unlike LocalContext's, follows a configuration change such as the language.
    val resources = LocalResources.current
    LaunchedEffect(notice) {
        val shown = notice ?: return@LaunchedEffect
        val (text, action) = when (shown) {
            is Notice.Deleted -> resources.getQuantityString(R.plurals.notice_deleted, shown.deleted.size, shown.deleted.size) to
                resources.getString(R.string.notice_undo)
            is Notice.NothingRecorded -> resources.getString(R.string.notice_nothing_recorded) to resources.getString(R.string.notice_restore)
            is Notice.Failed -> resources.getString(R.string.notice_failed, shown.message) to null
        }
        val result = try {
            snackbar.showSnackbar(text, actionLabel = action, duration = SnackbarDuration.Long)
        } finally {
            // Shown once, however it ends. Leaving Main while it shows cancels this; were it kept,
            // it would come back the next time Main appears, after whatever was done meanwhile,
            // with an Undo that could name a recording already restored.
            viewModel.dismissNotice(shown)
        }
        if (result == SnackbarResult.ActionPerformed) {
            when (shown) {
                is Notice.Deleted -> viewModel.restore(shown.deleted)
                is Notice.NothingRecorded -> viewModel.restore(listOf(shown.deleted))
                is Notice.Failed -> Unit
            }
        }
    }

    val recordings = list.recordings.filter { running == null || !it.holds(running.file) }
    val lastSensor = list.recordings.firstOrNull()?.sensor?.takeIf { it.address != null }
    val today = RecordingText.day(System.currentTimeMillis())
    val days = recordings.groupBy { RecordingText.day(it.startWallMs) }
    val nothingToView = stringResource(R.string.view_nothing_recorded)

    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item(key = "top") {
                Column(Modifier.padding(top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.main_title), style = MaterialTheme.typography.headlineSmall, color = MonitorColors.Text, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenBin) {
                            Text(if (inBin.isEmpty()) stringResource(R.string.main_bin) else stringResource(R.string.main_bin_count, inBin.size))
                        }
                    }
                    failure?.let { Text(stringResource(R.string.picker_failed, it), color = MonitorColors.Alarm) }
                    if (running != null) {
                        RunningRow(running, list.recordings.firstOrNull { it.holds(running.file) }, onOpenMonitor)
                    } else {
                        // Only once the list is read: until then the sensor to start with is not known.
                        if (loaded) StartButtons(lastSensor, onStartWith, onScan)
                        when (val found = recovery) {
                            is Recovery.Found -> ResumeOffer(found.unclean, onResume = { onResume(found.unclean.running) }, onDismiss = viewModel::dismissRecovery)
                            is Recovery.Failed -> RecoveryFailure(found.message, onDismiss = viewModel::dismissRecovery)
                            Recovery.None -> Unit
                        }
                    }
                    if (loaded && recordings.isEmpty() && list.unreadable.isEmpty() && running == null) {
                        Text(stringResource(R.string.main_empty), color = MonitorColors.Secondary)
                    }
                }
            }
            for ((day, ofDay) in days) {
                item(key = "day-$day") {
                    Text(
                        RecordingText.dayHeading(context, day, today),
                        style = MaterialTheme.typography.titleSmall,
                        color = MonitorColors.Secondary,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                }
                // Every recording its own row, however short, in place of 0.8's one row of short
                // recordings per day (docs/spec.md 0.9 item 5).
                items(ofDay, key = { it.id }) { recording ->
                    RecordingRow(
                        recording,
                        onOpen = { onOpenRecording(recording.id) },
                        onDelete = { viewModel.delete(listOf(recording)) },
                        onView = { onViewRecording(recording.id) },
                        nothingRecorded = recording.id in nothingRecordedIds,
                        onNothingToView = { scope.launch { snackbar.showSnackbar(nothingToView) } },
                    )
                }
            }
            if (list.unreadable.isNotEmpty()) {
                item(key = "unreadable") { UnreadableRow(list.unreadable) }
            }
            item(key = "bottom") { Spacer(Modifier.padding(bottom = 72.dp)) }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

@Composable
private fun StartButtons(lastSensor: Sensor?, onStartWith: (Sensor) -> Unit, onScan: () -> Unit) {
    // One above the other: Start names the sensor, which leaves no room beside it on a narrow screen.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (lastSensor != null) {
            Button(onClick = { onStartWith(lastSensor) }) { Text(stringResource(R.string.main_start_with, lastSensor.name)) }
            TextButton(onClick = onScan) { Text(stringResource(R.string.main_another_sensor)) }
        } else {
            Button(onClick = onScan) { Text(stringResource(R.string.main_start)) }
        }
    }
}

@Composable
private fun RunningRow(running: CaptureState.Running, recording: Recording?, onOpenMonitor: () -> Unit) {
    val context = LocalContext.current
    val since = recording?.startWallMs?.let { RecordingText.time(context, it) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpenMonitor).padding(vertical = 8.dp)) {
        Text(
            if (since != null) stringResource(R.string.main_recording_now, since, running.sensorName) else stringResource(R.string.ending_running),
            color = MonitorColors.Ecg,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.main_recording_open), color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * One recording: when it started and for how long, then its sensor, how it ended, its interruptions
 * and its size, with an amber mark if [nothingRecorded]. Never its files (decision `0022`). Tapped,
 * it opens its page; held, it offers Delete. With [onView], its details, View and Delete are also
 * buttons on the row (`docs/spec.md` 0.9 item 5). View is greyed out where [nothingRecorded], but
 * still answers a tap, with [onNothingToView], so the greying is explained rather than dead.
 */
@Composable
internal fun RecordingRow(
    recording: Recording,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
    withDate: Boolean = false,
    onView: (() -> Unit)? = null,
    nothingRecorded: Boolean = false,
    onNothingToView: () -> Unit = {},
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val started = if (withDate) RecordingText.dateAndTime(context, recording.startWallMs) else RecordingText.time(context, recording.startWallMs)
    Box(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f)
                    .combinedClickable(onLongClick = if (onDelete != null) ({ menu = true }) else null, onClick = onOpen)
                    .padding(vertical = 8.dp),
            ) {
                Row {
                    Text(started, color = MonitorColors.Text)
                    Spacer(Modifier.width(16.dp))
                    Text(RecordingText.duration(context, recording.durationMs), color = MonitorColors.Text)
                }
                Text(details(recording, nothingRecorded), color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
            }
            if (onView != null) {
                RowAction(R.drawable.ic_info, stringResource(R.string.main_row_details, started), onClick = onOpen)
                if (nothingRecorded) {
                    RowAction(
                        R.drawable.ic_play,
                        stringResource(R.string.main_row_view, started),
                        onClick = onNothingToView,
                        tint = MonitorColors.Secondary.copy(alpha = GREYED_ALPHA),
                        unavailable = stringResource(R.string.view_unavailable),
                    )
                } else {
                    RowAction(R.drawable.ic_play, stringResource(R.string.main_row_view, started), onClick = onView)
                }
                if (onDelete != null) RowAction(R.drawable.ic_delete, stringResource(R.string.main_row_delete, started), onClick = onDelete)
            }
        }
        if (onDelete != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.main_delete)) }, onClick = {
                    menu = false
                    onDelete()
                })
            }
        }
    }
}

/**
 * A button on a recording's row, named [description] for a screen reader. Where it is [unavailable],
 * it is drawn greyed with [tint] and says so, and why, without being disabled, since a disabled
 * button would ignore the tap that explains it.
 */
@Composable
private fun RowAction(icon: Int, description: String, onClick: () -> Unit, tint: Color = MonitorColors.Secondary, unavailable: String? = null) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = description
            if (unavailable != null) stateDescription = unavailable
        },
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint)
    }
}

/** How faint a greyed-out button is drawn, as Material draws a disabled one. */
private const val GREYED_ALPHA = 0.38f

@Composable
private fun details(recording: Recording, nothingRecorded: Boolean): AnnotatedString {
    val context = LocalContext.current
    val resources = LocalResources.current
    val parts = buildList {
        add(recording.sensor.name)
        add(RecordingText.ending(context, recording.ending))
        if (recording.interruptions > 0) {
            add(resources.getQuantityString(R.plurals.main_interrupted, recording.interruptions, recording.interruptions, RecordingText.duration(context, recording.interruptedMs)))
        }
        if (recording.beginningMissing) add(resources.getString(R.string.main_beginning_missing))
        add(RecordingText.size(context, recording.bytes))
    }
    return buildAnnotatedString {
        append(parts.joinToString(" · "))
        if (nothingRecorded) {
            append(" · ")
            withStyle(SpanStyle(color = MonitorColors.Warning)) { append(resources.getString(R.string.main_nothing_recorded)) }
        }
    }
}

/**
 * Recorded data that could not be read is said so, never left out without a word; the files it is
 * in are named only once this is tapped (decision `0022`).
 */
@Composable
private fun UnreadableRow(unreadable: List<UnreadableFile>) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 16.dp)) {
        HorizontalDivider(color = MonitorColors.Divider)
        Text(
            (if (open) "▾ " else "▸ ") + stringResource(R.string.main_unreadable),
            color = MonitorColors.Warning,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp),
        )
        if (open) {
            for (file in unreadable) {
                Text("${file.file.name}: ${file.message}", color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
