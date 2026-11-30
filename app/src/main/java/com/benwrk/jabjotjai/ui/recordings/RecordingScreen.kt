package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.DestructiveActionButton
import com.benwrk.jabjotjai.ui.components.FilledActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.Unavailable
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * A recording's page (`docs/spec.md` 0.8 item 6): when it ran, its sensor, its interruptions and
 * how it ended; its files only in a section that stays closed until opened (decision `0022`).
 * View plays a finished recording back in the monitor (0.8 item 11), as the page's one filled
 * button; the running one has the monitor instead. Delete moves it to the bin and goes back to
 * Main, which says so, with Undo.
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
    val spacing = MaterialTheme.spacing
    Column(modifier.fillMaxSize()) {
        ScreenTopBar(title = recording?.let { RecordingText.dateAndTime(context, it.startWallMs) }.orEmpty(), onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(spacing.medium),
        ) {
            if (recording == null) {
                Text(stringResource(R.string.recording_gone), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val isRunning = running != null && recording.holds(running.file)
            if (recording.beginningMissing) {
                Text(stringResource(R.string.recording_beginning_missing), color = MaterialTheme.clinicalColors.warning)
            }
            val sensor = recording.sensor
            val resources = LocalResources.current
            fun interrupted(length: (Long) -> String): String = if (recording.interruptions == 0) {
                resources.getString(R.string.recording_not_interrupted)
            } else {
                resources.getQuantityString(R.plurals.recording_interrupted, recording.interruptions, recording.interruptions, length(recording.interruptedMs))
            }

            val facts = listOf(
                Fact(stringResource(R.string.recording_started), RecordingText.dateAndTime(context, recording.startWallMs)),
                Fact(stringResource(R.string.recording_last), RecordingText.dateAndTime(context, recording.lastWallMs)),
                Fact(
                    stringResource(R.string.recording_length),
                    Durations.short(resources, recording.durationMs),
                    heard = Durations.spoken(resources, recording.durationMs),
                ),
                Fact(stringResource(R.string.recording_sensor), listOfNotNull(sensor.name, sensor.address).joinToString(" · ")),
                Fact(
                    stringResource(R.string.recording_interruptions),
                    interrupted { Durations.short(resources, it) },
                    heard = interrupted { Durations.spoken(resources, it) },
                ),
                Fact(
                    stringResource(R.string.recording_ended),
                    if (isRunning) stringResource(R.string.ending_running) else RecordingText.ending(context, recording.ending),
                ),
                Fact(stringResource(R.string.recording_size), RecordingText.size(context, recording.bytes)),
            )
            // The labels' column is as wide as the widest label as drawn, so the values line up and no
            // label breaks inside a word at a large font size, as a fixed width did.
            val measurer = rememberTextMeasurer()
            val labelStyle = LocalTextStyle.current
            val labelWidth = with(LocalDensity.current) { facts.maxOf { measurer.measure(it.label, labelStyle).size.width }.toDp() }
            Panel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                    for (fact in facts) {
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
                            Text(fact.label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(labelWidth))
                            Text(fact.value, modifier = fact.heard?.let { heard -> Modifier.semantics { contentDescription = heard } } ?: Modifier)
                        }
                    }
                }
            }

            // The files are named only when asked for (decision `0022`): one per segment today.
            Panel(Modifier.fillMaxWidth(), onClick = { filesOpen = !filesOpen }) {
                Text(
                    (if (filesOpen) "▾ " else "▸ ") + pluralStringResource(R.plurals.recording_files, recording.segments.size, recording.segments.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (filesOpen) {
                    Column(Modifier.padding(top = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                        recording.segments.first().header.continues?.takeIf { recording.beginningMissing }?.let { missing ->
                            Text(
                                stringResource(R.string.recording_continues_missing, missing),
                                color = MaterialTheme.clinicalColors.warning,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        for (segment in recording.segments) {
                            Column {
                                Text(segment.file.name, style = MaterialTheme.typography.bodySmall)
                                val ending = if (isRunning &&
                                    segment == recording.segments.last()
                                ) {
                                    stringResource(R.string.ending_running)
                                } else {
                                    RecordingText.ending(context, segment.ending)
                                }
                                Text(
                                    stringResource(R.string.recording_file, RecordingText.size(context, segment.bytes), ending),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            if (isRunning) {
                Text(stringResource(R.string.recording_running), color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledActionButton(stringResource(R.string.main_recording_open), onClick = onOpenMonitor)
            } else {
                val nothingRecorded = recording.id in nothingRecordedIds
                // Greyed where nothing was recorded, the reason under it, and a screen reader hears it
                // unavailable (docs/spec.md 0.9 item 5); its tap does nothing more, the reason being in view.
                FilledActionButton(
                    stringResource(R.string.recording_view),
                    onClick = onView,
                    unavailable = if (nothingRecorded) Unavailable(stringResource(R.string.view_unavailable)) {} else null,
                )
                if (nothingRecorded) Text(stringResource(R.string.view_nothing_recorded), color = MaterialTheme.clinicalColors.warning)
                DestructiveActionButton(
                    stringResource(R.string.main_delete),
                    onClick = {
                        viewModel.delete(listOf(recording))
                        onBack()
                    },
                )
            }
        }
    }
}

/** One of a recording's facts on its page: [value] beside [label], and where it differs, [heard] as a screen reader says it. */
private class Fact(val label: String, val value: String, val heard: String? = null)
