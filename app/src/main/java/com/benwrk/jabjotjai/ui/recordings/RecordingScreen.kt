package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * A recording's page (`docs/spec.md` 0.8 item 6): when it ran, its strap, how it ended, and each of
 * its files. Delete moves it to the bin and goes back to Main, which says so, with Undo.
 */
@Composable
fun RecordingScreen(
    viewModel: RecordingsViewModel,
    session: String,
    running: CaptureState.Running?,
    onBack: () -> Unit,
    onOpenMonitor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val list by viewModel.list.collectAsState()
    val recording = list.recordings.firstOrNull { it.id == session }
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
            Text(stringResource(R.string.recording_start_missing, recording.segments.first().header.continues.orEmpty()), color = MonitorColors.Warning)
        }
        Fact(stringResource(R.string.recording_started), RecordingText.dateAndTime(context, recording.startWallMs))
        Fact(stringResource(R.string.recording_last), RecordingText.dateAndTime(context, recording.lastWallMs))
        Fact(stringResource(R.string.recording_length), RecordingText.duration(context, recording.durationMs))
        val sensor = recording.sensor
        Fact(stringResource(R.string.recording_strap), listOfNotNull(sensor.name, sensor.address).joinToString(" · "))
        Fact(
            stringResource(R.string.recording_ended),
            if (isRunning) stringResource(R.string.ending_running) else RecordingText.ending(context, recording.ending),
        )
        Fact(stringResource(R.string.recording_size), RecordingText.size(context, recording.bytes))

        Text(stringResource(R.string.recording_files), style = MaterialTheme.typography.titleSmall, color = MonitorColors.Secondary, modifier = Modifier.padding(top = 8.dp))
        for (file in recording.segments) {
            Column {
                Text(file.file.name, color = MonitorColors.Text, style = MaterialTheme.typography.bodySmall)
                val ending = if (isRunning && file == recording.segments.last()) stringResource(R.string.ending_running) else RecordingText.ending(context, file.ending)
                Text(stringResource(R.string.recording_file, RecordingText.size(context, file.bytes), ending), color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (isRunning) {
            Text(stringResource(R.string.recording_running), color = MonitorColors.Secondary, modifier = Modifier.padding(top = 8.dp))
            Button(onClick = onOpenMonitor) { Text(stringResource(R.string.main_recording_open)) }
        } else {
            OutlinedButton(
                onClick = {
                    viewModel.delete(listOf(recording))
                    onBack()
                },
                modifier = Modifier.padding(top = 8.dp),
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
