package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * A recording's page (`docs/spec.md` 0.8 item 6): when it ran, its sensor, its interruptions and
 * how it ended; its files only in a section that stays closed until opened (decision `0022`).
 * View plays a finished recording back in the monitor (0.8 item 11); the running one has the
 * monitor instead. Delete moves it to the bin and goes back to Main, which says so, with Undo.
 */
@Composable
fun RecordingScreen(
    viewModel: RecordingsViewModel,
    recordingId: String,
    running: CaptureState.Running?,
    onBack: () -> Unit,
    onOpenMonitor: () -> Unit,
    onView: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val list by viewModel.list.collectAsState()
    val nothingRecordedIds by viewModel.nothingRecordedIds.collectAsState()
    val recording = list.recordings.firstOrNull { it.id == recordingId }
    var filesOpen by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        if (recording == null) {
            Text(stringResource(R.string.recording_gone), color = MonitorColors.Secondary)
            return@Column
        }
        val isRunning = running != null && recording.holds(running.file)
        Text(RecordingText.dateAndTime(context, recording.startWallMs), style = MaterialTheme.typography.headlineSmall, color = MonitorColors.Text)
        if (recording.beginningMissing) {
            Text(stringResource(R.string.recording_beginning_missing), color = MonitorColors.Warning)
        }
        Fact(stringResource(R.string.recording_started), RecordingText.dateAndTime(context, recording.startWallMs))
        Fact(stringResource(R.string.recording_last), RecordingText.dateAndTime(context, recording.lastWallMs))
        Fact(stringResource(R.string.recording_length), RecordingText.duration(context, recording.durationMs))
        val sensor = recording.sensor
        Fact(stringResource(R.string.recording_sensor), listOfNotNull(sensor.name, sensor.address).joinToString(" · "))
        Fact(
            stringResource(R.string.recording_interruptions),
            if (recording.interruptions == 0) {
                stringResource(R.string.recording_not_interrupted)
            } else {
                pluralStringResource(R.plurals.recording_interrupted, recording.interruptions, recording.interruptions, RecordingText.duration(context, recording.interruptedMs))
            },
        )
        Fact(
            stringResource(R.string.recording_ended),
            if (isRunning) stringResource(R.string.ending_running) else RecordingText.ending(context, recording.ending),
        )
        Fact(stringResource(R.string.recording_size), RecordingText.size(context, recording.bytes))

        // The files are named only when asked for (decision `0022`): one per segment today.
        Text(
            (if (filesOpen) "▾ " else "▸ ") + pluralStringResource(R.plurals.recording_files, recording.segments.size, recording.segments.size),
            style = MaterialTheme.typography.titleSmall,
            color = MonitorColors.Secondary,
            modifier = Modifier.fillMaxWidth().clickable { filesOpen = !filesOpen }.padding(top = 8.dp, bottom = 4.dp),
        )
        if (filesOpen) {
            recording.segments.first().header.continues?.takeIf { recording.beginningMissing }?.let { missing ->
                Text(stringResource(R.string.recording_continues_missing, missing), color = MonitorColors.Warning, style = MaterialTheme.typography.bodySmall)
            }
            for (segment in recording.segments) {
                Column {
                    Text(segment.file.name, color = MonitorColors.Text, style = MaterialTheme.typography.bodySmall)
                    val ending = if (isRunning && segment == recording.segments.last()) stringResource(R.string.ending_running) else RecordingText.ending(context, segment.ending)
                    Text(stringResource(R.string.recording_file, RecordingText.size(context, segment.bytes), ending), color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (isRunning) {
            Text(stringResource(R.string.recording_running), color = MonitorColors.Secondary, modifier = Modifier.padding(top = 8.dp))
            Button(onClick = onOpenMonitor) { Text(stringResource(R.string.main_recording_open)) }
        } else {
            if (recording.id in nothingRecordedIds) {
                // Greyed out as a disabled button is, but not disabled, which would make it ignore a tap;
                // the reason is under it, and a screen reader hears it unavailable (docs/spec.md 0.9 item 5).
                val unavailable = stringResource(R.string.view_unavailable)
                val enabled = ButtonDefaults.buttonColors()
                Button(
                    onClick = {},
                    colors = ButtonDefaults.buttonColors(containerColor = enabled.disabledContainerColor, contentColor = enabled.disabledContentColor),
                    modifier = Modifier.padding(top = 8.dp).semantics { stateDescription = unavailable },
                ) { Text(stringResource(R.string.recording_view)) }
                Text(stringResource(R.string.view_nothing_recorded), color = MonitorColors.Warning)
            } else {
                Button(onClick = onView, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.recording_view)) }
            }
            OutlinedButton(
                onClick = {
                    viewModel.delete(listOf(recording))
                    onBack()
                },
            ) { Text(stringResource(R.string.main_delete), color = MonitorColors.Alarm) }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Text(label, color = MonitorColors.Secondary, modifier = Modifier.width(120.dp))
        Text(value, color = MonitorColors.Text)
    }
}
