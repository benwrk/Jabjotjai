package com.benwrk.jabjotjai.ui.recordings

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.UnreadableFile
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.DestructiveMenuItem
import com.benwrk.jabjotjai.ui.components.FastScroller
import com.benwrk.jabjotjai.ui.components.FilledActionButton
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.OutlinedActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SENSOR_MARK
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.components.Tooltipped
import com.benwrk.jabjotjai.ui.components.appendSensor
import com.benwrk.jabjotjai.ui.components.rememberAppVersion
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.withSensor
import com.benwrk.jabjotjai.ui.picker.RecoveryFailure
import com.benwrk.jabjotjai.ui.picker.ResumeOffer
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Main: Start, or the running recording, above the list of recordings by day, newest first, each
 * with its details, View and Delete on its row (`docs/spec.md` 0.8 items 3 to 5, 0.9 item 5).
 * Nothing here needs Bluetooth, which Start asks for.
 *
 * Its one filled button is its main action (`docs/rules/ui.md`): Start, or Resume while the offer to
 * resume shows, or Open the monitor while a recording runs.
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
    val nothingRecordedIds by viewModel.nothingRecordedIds.collectAsState()
    // The running recording as the capture service reads it from its raw file, for its panel.
    val live by Capture.live.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    // Read again on arrival, and whenever a recording starts or ends.
    LaunchedEffect(running?.file) { viewModel.refresh() }

    ShowNotices(viewModel, snackbar)

    val recordings = list.recordings.filter { running == null || !it.holds(running.file) }
    val lastSensor = list.recordings.firstOrNull()?.sensor?.takeIf { it.address != null }
    val today = RecordingText.day(System.currentTimeMillis())
    val days = recordings.groupBy { RecordingText.day(it.startWallMs) }
    val spacing = MaterialTheme.spacing
    val listState = rememberLazyListState()
    // The day of each of the list's items, in the order the list below emits them, for the fast
    // scroller's bubble: the top, then each day's heading and its recordings, then any unreadable files.
    val itemDays = buildList {
        add(null)
        for ((day, ofDay) in days) repeat(1 + ofDay.size) { add(day) }
        if (list.unreadable.isNotEmpty()) add(null)
    }
    var picked by rememberSaveable(stateSaver = Selection.SAVER) { mutableStateOf(Selection()) }
    // Only what is still listed counts, so one moved to the bin since it was picked drops out.
    val ids = recordings.map { it.id }
    val selection = picked.within(ids)
    BackHandler(enabled = selection.selecting) { picked = Selection() }

    Column(modifier.fillMaxSize()) {
        if (selection.selecting) {
            val chosen = selection.chosen(recordings) { it.id }
            SelectingTopBar(
                chosen = chosen.size,
                allChosen = selection.allChosen(ids),
                onToggleAll = { picked = selection.allToggled(ids) },
                onStop = { picked = Selection() },
            ) {
                IconActionButton(
                    R.drawable.ic_delete,
                    stringResource(R.string.main_selected_move),
                    onClick = {
                        picked = Selection()
                        viewModel.delete(chosen)
                    },
                    destructive = true,
                )
            }
        } else {
            ScreenTopBar(title = stringResource(R.string.app_name), onBack = null, afterTitle = { Signature() }) {
                // The bin as its icon, with how many recordings it holds as a badge. Material's badge is
                // red by default; red is kept for alarms and destructive actions (docs/rules/ui.md).
                val binDescription = if (inBin.isEmpty()) {
                    stringResource(
                        R.string.main_bin,
                    )
                } else {
                    pluralStringResource(R.plurals.main_bin_holding, inBin.size, inBin.size)
                }
                Tooltipped(stringResource(R.string.main_bin)) {
                    IconButton(onClick = onOpenBin, modifier = Modifier.semantics { contentDescription = binDescription }) {
                        BadgedBox(
                            badge = {
                                if (inBin.isNotEmpty()) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Text("${inBin.size}", modifier = Modifier.clearAndSetSemantics {})
                                    }
                                }
                            },
                        ) { Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = SNACKBAR_CLEARANCE),
                verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
            ) {
                item(key = "top") {
                    Column(Modifier.padding(bottom = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        failure?.let { Text(stringResource(R.string.picker_failed, it), color = MaterialTheme.clinicalColors.technical) }
                        if (running != null) {
                            RunningPanel(running, list.recordings.firstOrNull { it.holds(running.file) }, live, onOpenMonitor)
                        } else {
                            // The offer to resume comes first, as the main action while it shows.
                            val offer = recovery
                            when (offer) {
                                is Recovery.Found -> ResumeOffer(offer.unclean, onResume = {
                                    onResume(offer.unclean.running)
                                }, onDismiss = viewModel::dismissRecovery)

                                is Recovery.Failed -> RecoveryFailure(offer.message, onDismiss = viewModel::dismissRecovery)
                                Recovery.None -> Unit
                            }
                            // Only once the list is read: until then the sensor to start with is not known.
                            if (loaded) StartButtons(lastSensor, onStartWith, onScan, main = offer !is Recovery.Found)
                        }
                        if (loaded && recordings.isEmpty() && list.unreadable.isEmpty() && running == null) {
                            Text(stringResource(R.string.main_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (days.isNotEmpty()) {
                    item(key = "past") {
                        Text(
                            stringResource(R.string.main_past),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = spacing.large).semantics { heading() },
                        )
                    }
                }
                val firstDay = days.keys.firstOrNull()
                for ((day, ofDay) in days) {
                    item(key = "day-$day") {
                        Text(
                            RecordingText.dayHeading(context, day, today),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            // Close under Past recordings for the first day, apart for each after it.
                            modifier = Modifier.padding(top = if (day == firstDay) spacing.small else spacing.large, bottom = spacing.extraSmall),
                        )
                    }
                    // Every recording its own row, however short, in place of 0.8's one row of short
                    // recordings per day (docs/spec.md 0.9 item 5).
                    items(ofDay, key = { it.id }) { recording ->
                        val nothingRecorded = recording.id in nothingRecordedIds
                        MainEntry(
                            recording,
                            nothingRecorded = nothingRecorded,
                            selecting = selection.selecting,
                            selected = recording.id in selection,
                            onToggle = { picked = selection.toggled(recording.id) },
                            // Nothing to watch in a recording with nothing recorded, so its page opens.
                            onOpen = { if (nothingRecorded) onOpenRecording(recording.id) else onViewRecording(recording.id) },
                            onDetails = { onOpenRecording(recording.id) },
                            onMoveToBin = { viewModel.delete(listOf(recording)) },
                        )
                    }
                }
                if (list.unreadable.isNotEmpty()) {
                    item(key = "unreadable") { UnreadableRow(list.unreadable, Modifier.padding(top = spacing.large)) }
                }
            }
            FastScroller(
                listState,
                labelAt = { index -> RecordingText.dayAt(itemDays, index)?.let { RecordingText.dayShort(context, it, today) } },
                Modifier.align(Alignment.TopEnd),
            )
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
        }
    }
}

/**
 * One recording on Main, on its panel (`docs/rules/ui.md`, decision `0037`). A tap does [onOpen]:
 * the recording opens in the monitor. Its ⋮ menu holds Details and Move to bin, and holding it starts
 * selecting with it chosen. While selecting it starts with a checkbox, the whole panel chooses or
 * unchooses it, and its menu is hidden.
 */
@Composable
private fun MainEntry(
    recording: Recording,
    nothingRecorded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onMoveToBin: () -> Unit,
) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    var menu by remember { mutableStateOf(false) }
    // Drawn only: the panel, toggleable as a checkbox, takes the tap and tells a screen reader. Not
    // tappable itself, it has no 48dp target around it, so it takes the row's own start margin.
    val checkbox: (@Composable () -> Unit)? = if (selecting) {
        { Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(start = spacing.medium)) }
    } else {
        null
    }
    val more: (@Composable RowScope.() -> Unit)? = if (selecting) {
        null
    } else {
        {
            Box {
                IconActionButton(
                    R.drawable.ic_more_vert,
                    stringResource(R.string.main_row_more, RecordingText.time(context, recording.startWallMs)),
                    onClick = { menu = true },
                    tooltip = stringResource(R.string.main_row_more_tooltip),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.main_details)) }, onClick = {
                        menu = false
                        onDetails()
                    })
                    DestructiveMenuItem(stringResource(R.string.main_delete)) {
                        menu = false
                        onMoveToBin()
                    }
                }
            }
        }
    }
    val panel = if (selecting) Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() }) else Modifier
    Panel(panel, contentPadding = PaddingValues()) {
        RecordingRow(
            recording,
            onOpen = if (selecting) onToggle else onOpen,
            nothingRecorded = nothingRecorded,
            onLongClick = onToggle,
            leading = checkbox,
            trailing = more,
        )
    }
}

/**
 * Start, naming the newest recording's sensor by its icon and id ("Start with ⦿ 600D732D"), and
 * Another sensor beside it, or below it where the line is too narrow for both, as in portrait at a
 * large font size. Start is the [main] action, filled, unless the offer to resume is, when it is tonal.
 */
@Composable
private fun StartButtons(lastSensor: Sensor?, onStartWith: (Sensor) -> Unit, onScan: () -> Unit, main: Boolean) {
    val icons = sensorInlineContent()
    val start: @Composable (AnnotatedString, () -> Unit) -> Unit = { text, onClick ->
        if (main) FilledActionButton(text, onClick, inlineContent = icons) else TonalActionButton(text, onClick, inlineContent = icons)
    }
    val spacing = MaterialTheme.spacing
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.small)) {
        if (lastSensor != null) {
            val name = SensorName.of(lastSensor.name)
            start(withSensor(stringResource(R.string.main_start_with, SENSOR_MARK), name, name.spokenKind(stringResource(R.string.sensor_spoken)))) {
                onStartWith(lastSensor)
            }
            OutlinedActionButton(stringResource(R.string.main_another_sensor), onClick = onScan)
        } else {
            start(AnnotatedString(stringResource(R.string.main_start)), onScan)
        }
    }
}

/**
 * One recording: when it started, on Main when it ended too (`docs/spec.md` 0.9 item 7), and for
 * how long, then its sensor, how it ended, its size and its interruptions, with what it lost in
 * amber: its interruptions, a missing beginning, and nothing recorded where [nothingRecorded]. Never
 * its files (decision `0022`). A tap does [onOpen] and holding it
 * [onLongClick]; [leading] goes before it and [trailing] at its end, as Main puts its menu there and
 * the bin its buttons, and both a checkbox before it while selecting. It draws no panel of its own:
 * Main and the bin each put it on theirs.
 */
@Composable
internal fun RecordingRow(
    recording: Recording,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    withDate: Boolean = false,
    nothingRecorded: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    val started = if (withDate) RecordingText.dateAndTime(context, recording.startWallMs) else RecordingText.time(context, recording.startWallMs)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Column(
            Modifier.weight(1f)
                .combinedClickable(onLongClick = onLongClick, onClick = onOpen)
                .padding(horizontal = spacing.medium, vertical = spacing.small),
        ) {
            // The length goes under the time when both do not fit on one line, as at a large font
            // size.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.large)) {
                // The bin, with each start's date, keeps to the start; Main shows the end too.
                if (withDate) Text(started) else TimeRange(recording, started)
                val resources = LocalResources.current
                val spoken = Durations.spoken(resources, recording.durationMs)
                Text(
                    Durations.short(resources, recording.durationMs),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            }
            val (shown, spoken) = details(recording, nothingRecorded)
            val detailsColor = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                shown,
                color = detailsColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { contentDescription = spoken },
                inlineContent = sensorInlineContent(detailsColor),
            )
        }
        trailing?.invoke(this)
    }
}

/**
 * When [recording] ran, from [started] to its last moment, in the device's time format (`docs/spec.md`
 * 0.9 item 7): "17:44–17:46". One that ended on a later day than it started, as Main's days are
 * counted, has the number of days raised after the end, as a flight's arrival does: "23:50–01:10⁺¹".
 * A screen reader hears it in words, "23:50 to 01:10 the next day", never the dash or "plus one".
 */
@Composable
private fun TimeRange(recording: Recording, started: String) {
    val context = LocalContext.current
    val ended = RecordingText.time(context, recording.lastWallMs)
    val daysLater = RecordingText.daysLater(recording.startWallMs, recording.lastWallMs)
    // Each time is kept on one line, its spaces made no-break ones, so a narrow row at a large font
    // size breaks after the dash rather than between "1:10" and "AM".
    val range = stringResource(R.string.main_row_range, started.replace(' ', NO_BREAK_SPACE), ended.replace(' ', NO_BREAK_SPACE))
    val raised = stringResource(R.string.main_row_days_later, daysLater)
    // Raised by the superscript baseline shift, in the type scale's smallest label size and the
    // grey of the length beside it.
    val raisedStyle = SpanStyle(
        fontSize = MaterialTheme.typography.labelSmall.fontSize,
        baselineShift = BaselineShift.Superscript,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val heard = if (daysLater > 0) {
        pluralStringResource(R.plurals.main_row_range_heard_later, daysLater, started, ended, daysLater)
    } else {
        stringResource(R.string.main_row_range_heard, started, ended)
    }
    Text(
        buildAnnotatedString {
            append(range)
            if (daysLater > 0) {
                // Joined to the end time, so a line never breaks between it and its day count.
                append(WORD_JOINER)
                withStyle(raisedStyle) { append(raised) }
            }
        },
        modifier = Modifier.semantics { contentDescription = heard },
    )
}

/**
 * A recording's details under its time, as shown, and as a screen reader says them: the same
 * parts, each length in words (see [Durations.spoken]), separated by commas rather than dots.
 */
@Composable
private fun details(recording: Recording, nothingRecorded: Boolean): Pair<AnnotatedString, String> {
    val context = LocalContext.current
    val resources = LocalResources.current
    val warning = MaterialTheme.clinicalColors.warning

    // Each part, and whether it tells of something lost, which is a warning and so in amber
    // (docs/rules/ui.md): what [lostParts] names, and nothing recorded.
    fun parts(length: (Long) -> String): List<Pair<String, Boolean>> = buildList {
        add(recording.sensor.name to false)
        add(RecordingText.ending(context, recording.ending) to false)
        add(RecordingText.size(context, recording.bytes) to false)
        addAll(lostParts(resources, recording, length).map { it to true })
        if (nothingRecorded) add(resources.getString(R.string.main_nothing_recorded) to true)
    }

    val sensor = SensorName.of(recording.sensor.name)
    val spokenKind = sensor.spokenKind(resources.getString(R.string.sensor_spoken))
    val shown = buildAnnotatedString {
        // The sensor, the first part, as its icon and id.
        appendSensor(sensor, spokenKind)
        for ((text, lost) in parts { Durations.short(resources, it) }.drop(1)) {
            append(" · ")
            if (lost) withStyle(SpanStyle(color = warning)) { append(text) } else append(text)
        }
    }
    return shown to parts { Durations.spoken(resources, it) }.joinToString(", ") { it.first }
}

/**
 * What [recording] lost, as its row and Main's panel for the running recording word it: its
 * interruptions and the time they lost, and a missing beginning, each with its lengths written by
 * [length].
 */
internal fun lostParts(resources: Resources, recording: Recording, length: (Long) -> String): List<String> = buildList {
    if (recording.interruptions > 0) {
        add(resources.getQuantityString(R.plurals.main_interrupted, recording.interruptions, recording.interruptions, length(recording.interruptedMs)))
    }
    if (recording.beginningMissing) add(resources.getString(R.string.main_beginning_missing))
}

/**
 * Beside the app's name on Main's top bar, small and in the grey of secondary text: the version
 * running, above "by benwrk" (decision `0038`).
 */
@Composable
private fun Signature() {
    val style = MaterialTheme.typography.labelSmall
    val colour = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(start = MaterialTheme.spacing.small)) {
        Text(rememberAppVersion(), style = style, color = colour, maxLines = 1)
        Text(stringResource(R.string.main_by), style = style, color = colour, maxLines = 1)
    }
}

/**
 * Recorded data that could not be read is said so, never left out without a word, in amber; the
 * files it is in are named only once this is tapped (decision `0022`).
 */
@Composable
private fun UnreadableRow(unreadable: List<UnreadableFile>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Panel(modifier.fillMaxWidth(), onClick = { open = !open }) {
        Text((if (open) "▾ " else "▸ ") + stringResource(R.string.main_unreadable), color = MaterialTheme.clinicalColors.warning)
        if (open) {
            // By name, not destructured as the IDE's DestructuringDeclaration inspection offers:
            // destructuring goes by field order, which a later change to UnreadableFile could move.
            @Suppress("DestructuringDeclaration")
            for (file in unreadable) {
                Text(
                    "${file.file.name}: ${file.message}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = MaterialTheme.spacing.extraSmall),
                )
            }
        }
    }
}

/**
 * Room under the list for a snackbar, so one that offers Undo never covers the last recording: a
 * one-line snackbar's 48 dp and its margins.
 */
private val SNACKBAR_CLEARANCE = 72.dp

/** A space a line is never broken at. */
private const val NO_BREAK_SPACE = '\u00A0'

/** An invisible character a line is never broken at, between the two it joins. */
private const val WORD_JOINER = '\u2060'
