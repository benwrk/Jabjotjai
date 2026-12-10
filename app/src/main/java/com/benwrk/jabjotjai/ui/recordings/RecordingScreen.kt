package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.rememberSecondsClock
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.launch

/**
 * A recording's page (`docs/spec.md` 0.8 item 6, 0.10): when it ran, its sensor, its interruptions,
 * its dropouts and how it ended, with what it lost in amber; its files only in a section that stays
 * closed until opened (decision `0022`). Its top bar holds the page's two actions as icons (decision `0037`):
 * Open in the monitor, which plays a finished recording back from its start or shows the running
 * one, and Move to bin, which goes back to Main, where Undo is offered. Each is greyed, and says why
 * when tapped, where it cannot be used: nothing was recorded to watch, or the recording is running.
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
    val loaded by viewModel.loaded.collectAsState()
    // Brought back straight onto this page after the operating system ended the app, the list has not
    // been read yet, and until it is, no recording can be found in it.
    LaunchedEffect(Unit) { if (!loaded) viewModel.refresh() }
    val nothingRecordedIds by viewModel.nothingRecordedIds.collectAsState()
    val segmentCounts by viewModel.segmentCounts.collectAsState()
    val live by Capture.live.collectAsState()
    val nowMonoNs by rememberSecondsClock()
    val recording = list.recordings.firstOrNull { it.id == recordingId }
    var filesOpen by remember { mutableStateOf(false) }
    val spacing = MaterialTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val explain: (String) -> Unit = { reason -> scope.launch { snackbar.showSnackbar(reason) } }
    val isRunning = recording != null && running != null && recording.holds(running.file)
    val nothingRecorded = recording != null && recording.id in nothingRecordedIds
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTopBar(title = recording?.let { RecordingText.weekdayDateAndTime(context, it.startWallMs) }.orEmpty(), onBack = onBack) {
                if (recording != null) {
                    IconActionButton(
                        R.drawable.ic_monitor,
                        stringResource(R.string.recording_open_monitor),
                        onClick = if (isRunning) onOpenMonitor else onView,
                        unavailable = if (nothingRecorded && !isRunning) unavailableBecause(stringResource(R.string.view_nothing_recorded), explain) else null,
                    )
                    IconActionButton(
                        R.drawable.ic_delete,
                        stringResource(R.string.main_delete),
                        onClick = {
                            viewModel.delete(listOf(recording))
                            onBack()
                        },
                        destructive = true,
                        unavailable = if (isRunning) unavailableBecause(stringResource(R.string.recording_running_stays), explain) else null,
                    )
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.medium),
            ) {
                if (recording == null) {
                    // Gone only once the list has been read without it.
                    if (loaded) Text(stringResource(R.string.recording_gone), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    return@Column
                }
                if (recording.beginningMissing) Text(stringResource(R.string.recording_beginning_missing), color = MaterialTheme.clinicalColors.warning)
                if (nothingRecorded) Text(stringResource(R.string.view_nothing_recorded), color = MaterialTheme.clinicalColors.warning)
                // The running recording's as the capture service's reader has read them; a finished one's as counted for the list.
                Facts(recording, isRunning, if (isRunning) live.dropouts(nowMonoNs) else RecordingDropouts.of(recording, segmentCounts))
                Files(recording, isRunning, open = filesOpen, onToggle = { filesOpen = !filesOpen })
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
    }
}

/** The recording's facts on a panel, labels in one column and values in the next, what it lost in amber. */
@Composable
private fun Facts(recording: com.benwrk.jabjotjai.recordings.Recording, isRunning: Boolean, dropouts: RecordingDropouts) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spacing = MaterialTheme.spacing
    val sensor = recording.sensor
    fun interrupted(length: (Long) -> String): String = if (recording.interruptions == 0) {
        resources.getString(R.string.recording_not_interrupted)
    } else {
        resources.getQuantityString(R.plurals.recording_interrupted, recording.interruptions, recording.interruptions, length(recording.interruptedMs))
    }

    // Its dropouts (decision 0064): none, how many and the time they lost, still being counted, or that
    // a file could not be read to count them, the last two never taken for none.
    fun droppedOut(length: (Long) -> String): String = when (dropouts) {
        is RecordingDropouts.Counted -> if (dropouts.dropouts.count == 0) {
            resources.getString(R.string.recording_no_dropouts)
        } else {
            val count = dropouts.dropouts.count
            resources.getQuantityString(R.plurals.recording_dropped_out, count, count, length(dropouts.dropouts.lostNs / 1_000_000))
        }

        is RecordingDropouts.Failed -> resources.getString(R.string.recording_dropouts_unknown, dropouts.message)

        RecordingDropouts.Counting -> resources.getString(R.string.recording_dropouts_counting)
    }
    val lostToDropouts = dropouts is RecordingDropouts.Failed || (dropouts is RecordingDropouts.Counted && dropouts.dropouts.count > 0)
    val facts = listOf(
        Fact(stringResource(R.string.recording_started), RecordingText.weekdayDateAndTime(context, recording.startWallMs)),
        Fact(stringResource(R.string.recording_last), RecordingText.weekdayDateAndTime(context, recording.lastWallMs)),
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
            lost = recording.interruptions > 0,
        ),
        Fact(
            stringResource(R.string.recording_dropouts),
            droppedOut { Durations.short(resources, it) },
            heard = droppedOut { Durations.spoken(resources, it) },
            lost = lostToDropouts,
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
                    Text(
                        fact.value,
                        color = if (fact.lost) MaterialTheme.clinicalColors.warning else Color.Unspecified,
                        modifier = fact.heard?.let { heard -> Modifier.semantics { contentDescription = heard } } ?: Modifier,
                    )
                }
            }
        }
    }
}

/**
 * The recording's files, named only when asked for (decision `0022`): one per segment today. A
 * panel that opens and closes with a tap, Material's expand icon at its end saying which it will do.
 */
@Composable
private fun Files(recording: com.benwrk.jabjotjai.recordings.Recording, isRunning: Boolean, open: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    val state = stringResource(if (open) R.string.section_open else R.string.section_closed)
    Panel(Modifier.fillMaxWidth().semantics { stateDescription = state }, onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(R.plurals.recording_files, recording.segments.size, recording.segments.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painterResource(if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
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
}

/**
 * One of a recording's facts on its page: [value] beside [label], where it differs, [heard] as a
 * screen reader says it, and whether it tells of something [lost], drawn in amber.
 */
private class Fact(val label: String, val value: String, val heard: String? = null, val lost: Boolean = false)
