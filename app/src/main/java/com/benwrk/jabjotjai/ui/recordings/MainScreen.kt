package com.benwrk.jabjotjai.ui.recordings

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.DiskSpace
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.capture.SystemDeviceClock
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.recordings.UnreadableFile
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.AppSnackbarHost
import com.benwrk.jabjotjai.ui.components.ExpandIcon
import com.benwrk.jabjotjai.ui.components.FastScroller
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SaySettingsNotOpened
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.ShowTopBarWhileSelecting
import com.benwrk.jabjotjai.ui.components.SpokenSnackbar
import com.benwrk.jabjotjai.ui.components.Tooltipped
import com.benwrk.jabjotjai.ui.components.UnbrokenText
import com.benwrk.jabjotjai.ui.components.appendSensor
import com.benwrk.jabjotjai.ui.components.chosenBorder
import com.benwrk.jabjotjai.ui.components.openState
import com.benwrk.jabjotjai.ui.components.rememberAppVersion
import com.benwrk.jabjotjai.ui.components.rememberBackgroundRestricted
import com.benwrk.jabjotjai.ui.components.rememberBatteryOptimised
import com.benwrk.jabjotjai.ui.components.rememberNotificationsOff
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.picker.RecoveryFailure
import com.benwrk.jabjotjai.ui.picker.ResumeOffer
import com.benwrk.jabjotjai.ui.picker.freeSpaceFirst
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.liveStyle
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

/**
 * Main: the start, or the running recording's card, above the list of recordings by day, newest
 * first (`docs/spec.md` `main-list`, `running-card`, `start-button-group`). Nothing here needs Bluetooth,
 * which the start asks for.
 *
 * Its one filled button is its main action (`docs/rules/ui.md`): New recording, or Resume while the
 * offer to resume shows.
 *
 * @param onStartWith starts a recording with the sensor of the newest recording, without a scan
 * @param onScan opens the scan, to start with another sensor or the first one
 * @param onOpenRecording opens a recording's page, by its id
 * @param onViewRecording opens a recording in the monitor, by its id; where the window has room for two
 *   panes, it also puts the recording's page beside the list (decision `0136`)
 * @param justStarted how a recording was just started, if one was: new, here or in the picker, or
 *   resumed; its card comes in where the start was and says which; [onStartShown] once it has
 * @param justStopped the path of the segment the user just stopped with Stop, if they did: once its
 *   recording is listed, a snackbar says so with how long it is and Open; [onStopShown] once it has,
 *   or once the list is read without it, as when nothing was recorded and it went to the bin
 * @param listState where the list is scrolled to, kept while another page is open
 * @param pageBeside the id of the recording whose page shows beside the list, where the window has
 *   room for two panes (decision `0136`); its row is marked as the one chosen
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
    justStarted: JustStarted?,
    onStartShown: () -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    pageBeside: String? = null,
    justStopped: String? = null,
    onStopShown: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val list by viewModel.list.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val inBin by viewModel.inBin.collectAsState()
    // A bin that cannot be read is said so in a notice as it is read, and on its own page; Main counts nothing in it.
    val binned = inBin.listed
    val recovery by viewModel.recovery.collectAsState()
    val nothingRecordedIds by viewModel.nothingRecordedIds.collectAsState()
    val segmentCounts by viewModel.segmentCounts.collectAsState()
    // The running recording as the capture service reads it from its raw file, for its panel.
    val live by Capture.live.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    // Read again on arrival; the view model reads again whenever a recording starts or ends.
    LaunchedEffect(Unit) { viewModel.refresh() }

    ShowNotices(viewModel, snackbar)
    SaySettingsNotOpened(snackbar)
    // A recording just started says so once its card is there, "Recording resumed" where it was resumed;
    // a screen reader reads the snackbar out. Shown in a scope of its own: letting the mark go changes
    // this effect's key, which cancels the effect, and with it a snackbar shown from inside it.
    val started = stringResource(if (justStarted == JustStarted.RESUMED) R.string.main_recording_resumed else R.string.main_recording_started)
    val noticeScope = rememberCoroutineScope()
    val pageShown = LocalPageShown.current
    LaunchedEffect(justStarted, running != null, pageShown) {
        if (justStarted != null && running != null && pageShown) {
            noticeScope.launch { snackbar.showSnackbar(started) }
            onStartShown()
        }
    }

    val readWhileRunning by viewModel.readWhileRunning.collectAsState()
    val recordings = listedOnMain(list.recordings, running?.file, readWhileRunning)
    SayStopped(justStopped, recordings, gone = loaded && running == null && readWhileRunning == null, snackbar, noticeScope, onStopShown) { stopped ->
        // As a tap on its row: nothing to watch in a recording with nothing recorded, so its page opens.
        if (stopped.id in viewModel.nothingRecordedIds.value) onOpenRecording(stopped.id) else onViewRecording(stopped.id)
    }
    // The sensor New recording starts with: the one chosen in the picker, or else the newest
    // recording's, when its address is known.
    val chosenSensor by viewModel.chosenSensor.collectAsState()
    val lastSensor = sensorToStartWith(chosenSensor, list.recordings)
    // A restriction in the background (`docs/spec.md` `background-restriction-warning`): said for as long as it lasts,
    // recording or not, since it ends every recording once the app leaves the screen.
    val backgroundRestricted = rememberBackgroundRestricted()
    // Battery optimisation (`docs/spec.md` `battery-suggestion`): said in the offer to resume when it may be
    // why that recording stopped, and otherwise suggested in a panel of its own, once the list is
    // read, since a stop it follows is found there. Neither while the warning about a restriction
    // shows, which already says what the battery settings must be.
    val batterySaid = rememberBatteryOptimised() && !backgroundRestricted
    val batteryAnsweredWallMs by viewModel.batteryAnsweredWallMs.collectAsState()
    val offered = (recovery as? Recovery.Found)?.takeIf { running == null }
    // A restart is told by the counts of start-ups the app kept for each segment (decision `0120`), and
    // by the device's start only for a segment it kept none for.
    val startUps by viewModel.startUps.collectAsState()
    val bootWallMs = remember { SystemDeviceClock.bootWallMs() }
    val batteryInOffer = offered != null && batterySaid && offered.unclean.batteryMayBeWhy(startUps[offered.unclean.running.segment], bootWallMs)
    val batterySuggestion =
        if (loaded && offered == null) BatterySuggestion.of(list.recordings, batterySaid, batteryAnsweredWallMs, bootWallMs, startUps) else null
    // The space left (`docs/spec.md` `space-warning`): looked at off the main thread whenever Main shows
    // with nothing recording, as the list is read again, and on coming back to the front, as from
    // freeing space. During a recording the card says it, from what the capture service looks at.
    val space = rememberSpaceLeft(nothingRecording = running == null, listed = list) { DiskSpace.allocatableBytes(context) }
    val freeBytes by space.freeBytes.collectAsState()
    // Where the last recording could not be checked, as on a device too full even to note how it ended,
    // it is looked for again on coming back to the front too, so that space freed anywhere brings the
    // offer to resume it (decisions `0081` and `0099`).
    OnComingBack { if (viewModel.recovery.value is Recovery.Failed) viewModel.refresh() }
    // Notifications off (`docs/spec.md` `notifications-panel`): said for as long as they are, recording or not.
    val notificationsOff = rememberNotificationsOff()
    val spaceWarning = if (running == null) SpaceWarning.of(freeBytes, binned.sumOf { deleted -> deleted.contents.recordings.sumOf { it.bytes } }) else null
    val today = rememberToday()
    val days = recordings.groupBy { RecordingText.day(it.startWallMs) }
    val spacing = MaterialTheme.spacing
    // The list's items, which the list below emits in order, and the day of each for the fast scroller's bubble.
    val items = mainItems(days, list.unreadable.isNotEmpty())
    val itemDays = items.map { it.day }
    var picked by rememberSaveable(stateSaver = Selection.SAVER) { mutableStateOf(Selection()) }
    // Only what is still listed counts, so one moved to the bin since it was picked drops out.
    val ids = recordings.map { it.id }
    val selection = picked.within(ids)
    BackHandler(enabled = selection.selecting) { picked = Selection() }
    // Where the window's height is compact, the top bar scrolls away with the list, but not while selecting.
    val selecting by rememberUpdatedState(selection.selecting)
    val topBarScroll = rememberPageTopBarScroll(canScroll = remember { { !selecting } })
    ShowTopBarWhileSelecting(selection.selecting, topBarScroll, listState)

    Column(modifier.fillMaxSize().topBarScroll(topBarScroll)) {
        if (selection.selecting) {
            val chosen = selection.chosen(recordings) { it.id }
            SelectingTopBar(
                chosen = chosen.size,
                allChosen = selection.allChosen(ids),
                onToggleAll = { picked = selection.allToggled(ids) },
                onStop = { picked = Selection() },
                scrollBehavior = topBarScroll,
            ) {
                // In the controls' own colour, not red: moving to the bin can be undone (docs/rules/ui.md).
                IconActionButton(
                    R.drawable.ic_delete,
                    stringResource(R.string.main_selected_move),
                    onClick = {
                        picked = Selection()
                        viewModel.delete(chosen)
                    },
                )
            }
        } else {
            MainTopBar(
                binned = binned.size,
                onOpenBin = onOpenBin,
                binUnreadable = inBin is BinListing.Unreadable,
                onOpenSettings = onOpenSettings,
                scrollBehavior = topBarScroll,
            )
        }
        // What goes above the list: a failure to start, the warning that the app is restricted in the
        // background, the warning that space is running out, the warning that notifications are
        // off, the suggestion about battery optimisation, then the running recording's card, or the
        // offer to resume and the buttons to start one.
        val top: @Composable () -> Unit = {
            Column(Modifier.padding(bottom = spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                failure?.let { Text(stringResource(R.string.picker_failed, it), color = MaterialTheme.clinicalColors.warning) }
                if (backgroundRestricted) BackgroundRestrictedPanel()
                spaceWarning?.let { SpaceWarningPanel(it) }
                notificationsOff?.let { NotificationsOffPanel(it) }
                batterySuggestion?.let { BatterySuggestionPanel(it, today, onAnswer = viewModel::answerBatterySuggestion) }
                if (running != null) {
                    // Just started, here or in the picker, the card comes in where the start was,
                    // growing down from the top; one already running when Main opens is simply there.
                    val shown = remember { MutableTransitionState(justStarted == null) }.apply { targetState = true }
                    val enter = tween<IntSize>(MaterialTheme.liveStyle.enterMs)
                    AnimatedVisibility(
                        visibleState = shown,
                        enter = fadeIn(tween(MaterialTheme.liveStyle.enterMs)) + expandVertically(enter, expandFrom = Alignment.Top),
                    ) {
                        RunningPanel(running, list.recordings.firstOrNull { it.holds(running.file) }, live, onOpenMonitor)
                    }
                } else {
                    // The offer to resume comes first, as the main action while it shows. A device too
                    // full to resume in says so in it, and Resume waits for space (decision `0081`).
                    val offer = recovery
                    val tooFull = DiskSpace.tooFullToResume(freeBytes)
                    val noSpaceReason = stringResource(R.string.resume_no_space)
                    val noSpace = if (tooFull) {
                        unavailableBecause(noSpaceReason) { reason -> noticeScope.launch { snackbar.showSnackbar(reason) } }
                    } else {
                        null
                    }
                    when (offer) {
                        // Answering the offer answers what it said about battery optimisation too,
                        // so the panel does not say it again for the same stop.
                        is Recovery.Found -> ResumeOffer(
                            offer.unclean,
                            today,
                            onResume = {
                                // The space is looked at again first, since the last look may come
                                // before the tap, or be none yet (decision `0099`).
                                noticeScope.launch {
                                    space.resumeIfRoom(
                                        resume = {
                                            // Unless the offer went while the space was looked at, as by Dismiss.
                                            if (viewModel.recovery.value == offer) {
                                                if (batteryInOffer) viewModel.answerBatterySuggestion()
                                                onResume(offer.unclean.running)
                                            }
                                        },
                                        tooFull = { snackbar.showSnackbar(noSpaceReason) },
                                    )
                                }
                            },
                            onDismiss = {
                                if (batteryInOffer) viewModel.answerBatterySuggestion()
                                viewModel.dismissRecovery()
                            },
                            onBattery = if (batteryInOffer) viewModel::answerBatterySuggestion else null,
                            noSpace = noSpace,
                        )

                        is Recovery.Failed -> RecoveryFailure(offer.message, onDismiss = viewModel::dismissRecovery, noSpace = freeSpaceFirst(offer, tooFull))
                        Recovery.None -> Unit
                    }
                    // While the offer shows, it is answered first (`docs/spec.md` `offer-answered-first`): New
                    // recording is unavailable, and a tap on it says so.
                    val answerFirst = if (offer is Recovery.Found) {
                        unavailableBecause(stringResource(R.string.main_start_after_offer)) { reason -> noticeScope.launch { snackbar.showSnackbar(reason) } }
                    } else {
                        null
                    }
                    // Only once the list is read: until then the sensor to start with is not known.
                    if (loaded) StartButtons(lastSensor, onStartWith, onScan, main = offer !is Recovery.Found, unavailable = answerFirst)
                }
            }
        }
        // Not while the recording just stopped is left out: the list is about to be read again with it.
        val empty = loaded && recordings.isEmpty() && list.unreadable.isEmpty() && running == null && readWhileRunning == null
        Box(Modifier.weight(1f)) {
            // Nothing to list: that there are no recordings, "yet" only where the bin is known to hold none.
            val binEmpty = (inBin as? BinListing.Listed)?.deleted?.isEmpty() == true
            if (empty) EmptyMain(top, stringResource(if (binEmpty) R.string.main_empty else R.string.main_empty_binned))
            if (!empty) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = SNACKBAR_CLEARANCE),
                    verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                ) {
                    val firstDay = days.keys.firstOrNull()
                    items(items, key = { it.key }) { item ->
                        when (item) {
                            MainItem.Top -> top()
                            MainItem.Past -> Text(
                                stringResource(R.string.main_past),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = spacing.large).semantics { heading() },
                            )

                            // A day, "Sat, 28/11/2026", never broken (decision 0132).
                            is MainItem.DayHeading -> UnbrokenText(
                                RecordingText.dayHeading(context, item.day, today),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                // Close under Past recordings for the first day, apart for each after it.
                                modifier = Modifier.padding(top = if (item.day == firstDay) spacing.small else spacing.large, bottom = spacing.extraSmall),
                            )

                            // Every recording its own row, however short, in place of 0.8's one row of short
                            // recordings per day (`docs/spec.md` `main-list`).
                            is MainItem.Entry -> {
                                val recording = item.recording
                                val nothingRecorded = recording.id in nothingRecordedIds
                                MainEntry(
                                    recording,
                                    RecordingDropouts.of(recording, segmentCounts),
                                    nothingRecorded = nothingRecorded,
                                    selecting = selection.selecting,
                                    selected = recording.id in selection,
                                    onToggle = { picked = selection.toggled(recording.id) },
                                    // Nothing to watch in a recording with nothing recorded, so its page opens.
                                    onOpen = { if (nothingRecorded) onOpenRecording(recording.id) else onViewRecording(recording.id) },
                                    onDetails = { onOpenRecording(recording.id) },
                                    onMoveToBin = { viewModel.delete(listOf(recording)) },
                                    // Not while selecting, whose checkboxes say which rows are chosen.
                                    pageBeside = recording.id == pageBeside && !selection.selecting,
                                )
                            }

                            MainItem.Unreadable -> UnreadableRow(list.unreadable, Modifier.padding(top = spacing.large))
                        }
                    }
                }
            }
            FastScroller(
                listState,
                labelAt = { index -> RecordingText.dayAt(itemDays, index)?.let { RecordingText.dayHeading(context, it, today) } },
                Modifier.align(Alignment.TopEnd),
            )
            AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
        }
    }
}

/** How the recording Main has just seen start was started, which it says as its card comes in. */
enum class JustStarted {
    /** By New recording, on Main or after the picker. */
    NEW,

    /** By Resume, in the offer or in a notice, or by the app itself after an update. */
    RESUMED,
}

/**
 * The sensor New recording starts with: the one [chosen] in the picker, or else the newest of [recordings]'s,
 * where its address is known; null where there is none to start with, when New recording opens the picker.
 */
internal fun sensorToStartWith(chosen: Sensor?, recordings: List<Recording>): Sensor? =
    chosen ?: recordings.firstOrNull()?.sensor?.takeIf { it.address != null }

/**
 * Says that the recording of the segment at [justStopped], which the user stopped with Stop, has stopped,
 * once it is among [listed]: "Recording stopped · 2h15m08s", heard with the length in words, with Open, which
 * does [onOpen] with it, as a start says so; a stop used to say nothing. [onShown] once it has said so, or once
 * the list has been read since the stop without it ([gone]), as when nothing was recorded and it went to the
 * bin, which says so itself; it is then never said, so a later Restore does not bring it up.
 */
@Composable
private fun SayStopped(
    justStopped: String?,
    listed: List<Recording>,
    gone: Boolean,
    snackbar: SnackbarHostState,
    scope: CoroutineScope,
    onShown: () -> Unit,
    onOpen: (Recording) -> Unit,
) {
    val segment = justStopped?.let(::File)
    val stopped = segment?.let { file -> listed.firstOrNull { it.holds(file) } }
    val notListed = segment != null && stopped == null && gone
    val pageShown = LocalPageShown.current
    val resources = LocalResources.current
    val shown by rememberUpdatedState(onShown)
    val open by rememberUpdatedState(onOpen)
    LaunchedEffect(stopped?.id, notListed, pageShown) {
        if (!pageShown) return@LaunchedEffect
        if (stopped != null) {
            val said = SpokenSnackbar(
                message = resources.getString(R.string.main_recording_stopped, Durations.short(resources, stopped.durationMs)),
                spoken = resources.getString(R.string.main_recording_stopped_heard, Durations.spoken(resources, stopped.durationMs)),
                actionLabel = resources.getString(R.string.notice_open),
            )
            // In a scope of its own, as the start's is: letting the mark go cancels this effect.
            scope.launch { if (snackbar.showSnackbar(said) == SnackbarResult.ActionPerformed) open(stopped) }
            shown()
        } else if (notListed) {
            shown()
        }
    }
}

/** One of the items of Main's list, by its [key], with the [day] the fast scroller's bubble names for it. */
internal sealed interface MainItem {
    val key: String
    val day: LocalDate?

    /** What goes above the list: warnings, the running recording's card, or the offer and the buttons to start one. */
    data object Top : MainItem {
        override val key = "top"
        override val day: LocalDate? = null
    }

    /** "Past recordings", over the first day. */
    data object Past : MainItem {
        override val key = "past"
        override val day: LocalDate? = null
    }

    data class DayHeading(override val day: LocalDate) : MainItem {
        override val key get() = "day-$day"
    }

    data class Entry(val recording: Recording, override val day: LocalDate) : MainItem {
        override val key get() = recording.id
    }

    /** The files that cannot be read. */
    data object Unreadable : MainItem {
        override val key = "unreadable"
        override val day: LocalDate? = null
    }
}

/**
 * Main's list's items, in order: the top, then, where there are any [days], "Past recordings" and each
 * day's heading and its recordings, then the files that cannot be read, where there are [unreadable]
 * ones. The list and the fast scroller's days ([mainItemDays]) are both drawn from it, so they cannot
 * drift apart, as when the heading was left out of the days and the bubble named the next day.
 */
internal fun mainItems(days: Map<LocalDate, List<Recording>>, unreadable: Boolean): List<MainItem> = buildList {
    add(MainItem.Top)
    if (days.isNotEmpty()) add(MainItem.Past)
    for ((day, ofDay) in days) {
        add(MainItem.DayHeading(day))
        ofDay.mapTo(this) { MainItem.Entry(it, day) }
    }
    if (unreadable) add(MainItem.Unreadable)
}

/** The day of each of Main's list's items, in order, for the fast scroller's bubble ([RecordingText.dayAt]). */
internal fun mainItemDays(days: Map<LocalDate, List<Recording>>, unreadable: Boolean): List<LocalDate?> =
    mainItems(days, unreadable).map { it.day }

/**
 * Main's top bar: the app's name with its version and credit beside it (decision `0038`), then its two
 * actions (`docs/rules/ui.md`). The bin as its icon, with how many recordings it holds, [binned], as a badge,
 * and only while it holds any: an empty bin has nothing to show. It appears with the snackbar that says a
 * recording was moved there. Material's badge is red by default; red is kept for alarms and destructive
 * actions (docs/rules/ui.md). Where the bin could not be read ([binUnreadable]), its icon shows with a
 * warning's amber mark in place of the count, and is heard so, so that the bin's page, which says why, can
 * still be reached; hidden then, as an empty bin is, a bin that could not be read looked empty. Then the
 * settings page's cog, always ([onOpenSettings], decision `0141`).
 * With [scrollBehavior], it scrolls away with the list where the window's height is compact.
 */
@Composable
internal fun MainTopBar(
    binned: Int,
    onOpenBin: () -> Unit,
    binUnreadable: Boolean = false,
    onOpenSettings: () -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    ScreenTopBar(title = stringResource(R.string.app_name), onBack = null, afterTitle = { room -> Signature(room) }, scrollBehavior = scrollBehavior) {
        if (binned > 0 || binUnreadable) {
            val binDescription = if (binUnreadable) {
                stringResource(R.string.main_bin_unreadable)
            } else {
                pluralStringResource(R.plurals.main_bin_holding, binned, binned)
            }
            val (badgeColour, onBadge) = if (binUnreadable) {
                MaterialTheme.clinicalColors.warning to MaterialTheme.clinicalColors.onWarning
            } else {
                MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            }
            Tooltipped(stringResource(R.string.main_bin)) {
                IconButton(onClick = onOpenBin, modifier = Modifier.semantics { contentDescription = binDescription }) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = badgeColour, contentColor = onBadge) {
                                Text(
                                    if (binUnreadable) stringResource(R.string.main_bin_unreadable_mark) else "$binned",
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                            }
                        },
                    ) { Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        IconActionButton(R.drawable.ic_settings, stringResource(R.string.main_settings), onClick = onOpenSettings)
    }
}

/**
 * Main with nothing to list (`docs/spec.md` `main-empty`): [top], the card, in the middle of the
 * screen, and under it, in the middle of the space left, [saying]. Where they do not fit, as with a
 * first run's warnings above New recording in landscape or at a large text size, they stand one under
 * the other and scroll. A plain column gave what came last, New recording, only the height left over,
 * none once the warnings filled the screen, and could not scroll to it.
 */
@Composable
internal fun EmptyMain(top: @Composable () -> Unit, saying: String, modifier: Modifier = Modifier) {
    val spacing = MaterialTheme.spacing
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Inside the scroll there is no height to share out, so the screen's is taken from here.
        val screenHeight = constraints.maxHeight
        Layout(
            content = {
                Box { top() }
                Text(saying, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = spacing.large),
        ) { (card, words), limits ->
            val width = limits.maxWidth
            val placedCard = card.measure(Constraints(minWidth = width, maxWidth = width))
            val placedWords = words.measure(Constraints(maxWidth = width))
            val gap = spacing.large.roundToPx()
            val cardTop = ((screenHeight - placedCard.height) / 2).coerceAtLeast(0)
            val cardBottom = cardTop + placedCard.height
            val wordsTop = cardBottom + ((screenHeight - cardBottom - placedWords.height) / 2).coerceAtLeast(gap)
            layout(width, maxOf(screenHeight, wordsTop + placedWords.height + gap)) {
                placedCard.place(0, cardTop)
                placedWords.place((width - placedWords.width) / 2, wordsTop)
            }
        }
    }
}

/**
 * Today, as Main's days are counted by [now], kept current for as long as Main is composed: looked at
 * again whenever the screen comes back, as after a night with the app left open behind a recording,
 * and as each day starts while it shows. Computed once, it headed the day before's recordings "Today"
 * until something else changed the screen. A wait for midnight may end late on a device that has
 * slept, so coming back is what keeps it right after a night.
 */
@Composable
internal fun rememberToday(now: () -> Long = System::currentTimeMillis): LocalDate {
    var today by remember { mutableStateOf(RecordingText.day(now())) }
    LifecycleResumeEffect(Unit) {
        today = RecordingText.day(now())
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(RecordingText.untilNextDayMs(now()).milliseconds)
            today = RecordingText.day(now())
        }
    }
    return today
}

/**
 * Calls [action] each time the screen comes back to the front after leaving it, as from another app or
 * a screen of the operating system's; not as it is first shown, when what it shows is looked at anyway.
 */
@Composable
internal fun OnComingBack(action: () -> Unit) {
    val latest by rememberUpdatedState(action)
    // Read only in the effect, so setting it composes nothing again.
    var left by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (left) latest()
        onPauseOrDispose { left = true }
    }
}

/**
 * What Main lists of [recordings]: not the one [running], which has its card; nor the one that was
 * running when the list was read, [readWhileRunning], which is listed as it was then, without its end.
 * Once Stop has ended it, its row would otherwise say for a moment that it stopped with no record of
 * how, with the length it had when last read, until the list is read again.
 */
internal fun listedOnMain(recordings: List<Recording>, running: File?, readWhileRunning: File?): List<Recording> =
    recordings.filter { recording -> listOfNotNull(running, readWhileRunning).none(recording::holds) }

/**
 * One recording on Main, on its panel (`docs/rules/ui.md`, decision `0037`). A tap does [onOpen]:
 * the recording opens in the monitor. Its ⋮ menu holds Details and Move to bin, and holding it starts
 * selecting with it chosen. While selecting it starts with a checkbox, the whole panel chooses or
 * unchooses it, and its menu is hidden. The row inside then takes no tap of its own, so a screen
 * reader hears the panel as one checkbox named by the recording, rather than an unnamed checkbox and
 * then a row that does not say whether it is chosen.
 *
 * Where its page shows beside the list ([pageBeside], decision `0136`), its panel is a raised grey edged
 * in the controls' steel blue, as Material marks the item a list-detail layout shows, and a screen reader
 * hears it as selected. Material's own selected colour, the secondary container, left the grey of its
 * details below WCAG's 4.5:1. The highest surface container is the same grey as the surface variant in
 * the app's scheme, so Material gave text on it the variant's grey, the time included.
 */
@Composable
internal fun MainEntry(
    recording: Recording,
    dropouts: RecordingDropouts,
    nothingRecorded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onMoveToBin: () -> Unit,
    pageBeside: Boolean = false,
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
                    // In the menu's own colour, not red: moving to the bin can be undone (docs/rules/ui.md).
                    DropdownMenuItem(text = { Text(stringResource(R.string.main_delete)) }, onClick = {
                        menu = false
                        onMoveToBin()
                    })
                }
            }
        }
    }
    val panel = when {
        selecting -> Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
        pageBeside -> Modifier.semantics { this.selected = true }
        else -> Modifier
    }
    val container = if (pageBeside) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
    Panel(panel, color = container, border = if (pageBeside) chosenBorder() else null, contentPadding = PaddingValues()) {
        RecordingRow(
            recording,
            dropouts,
            onOpen = if (selecting) null else onOpen,
            nothingRecorded = nothingRecorded,
            onLongClick = onToggle,
            leading = checkbox,
            trailing = more,
        )
    }
}

/**
 * One recording: when it started, on Main when it ended too (`docs/spec.md` `main-row`), and for
 * how long, then its sensor, how it ended, its size and what it lost, in amber: its interruptions,
 * its [dropouts], a missing beginning, and nothing recorded where [nothingRecorded]. Never its files
 * (decision `0022`). A tap does [onOpen] and holding it [onLongClick]; with no [onOpen] it takes
 * neither, and what it says joins the panel around it, as the panel that chooses it while selecting.
 * [leading] goes before it and [trailing] at its end, as Main puts its menu there and the bin its
 * buttons, and both a checkbox before it while selecting; or, where the row is too narrow beside
 * [trailing] for its date, its times or its length whole, [trailing] goes under it, at the row's end
 * (see [RowOrEndUnder]). [footer] goes under what it says, in line with it, as the bin puts when a recording
 * was moved there. It draws no panel of its own: Main and the bin each put it on theirs.
 */
@Composable
internal fun RecordingRow(
    recording: Recording,
    dropouts: RecordingDropouts,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    withDate: Boolean = false,
    nothingRecorded: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spacing = MaterialTheme.spacing
    val started = if (withDate) RecordingText.dateAndTime(context, recording.startWallMs) else RecordingText.time(context, recording.startWallMs)
    val length = Durations.short(resources, recording.durationMs)
    // What must each be whole on a line: the date and the time it started, each one word (RecordingText),
    // the time it ended on Main, and its length, which has no space to break at either.
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current
    val whole = listOfNotNull(
        if (withDate) RecordingText.date(context, recording.startWallMs) else null,
        RecordingText.time(context, recording.startWallMs),
        if (withDate) null else RecordingText.time(context, recording.lastWallMs),
        length,
    )
    val widest = remember(whole, style, measurer) { whole.maxOf { measurer.measure(it, style).size.width } }
    val needs = with(LocalDensity.current) { widest + 2 * spacing.medium.roundToPx() }
    RowOrEndUnder(
        needs,
        modifier,
        leading = leading,
        trailing = trailing?.let { actions -> @Composable { Row(verticalAlignment = Alignment.CenterVertically) { actions() } } },
    ) {
        // A clickable node keeps what it says to itself, apart from a clickable panel around it, as
        // `SelectingRowsTest` shows (Compose 1.13.0).
        Column(
            Modifier
                .then(if (onOpen != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = onOpen) else Modifier)
                .padding(horizontal = spacing.medium, vertical = spacing.small),
        ) {
            // The length goes under the time when both do not fit on one line, as at a large font
            // size.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.large)) {
                // The bin, with each start's date, keeps to the start, broken only between the date and
                // the time; Main shows the end too.
                if (withDate) UnbrokenText(started) else TimeRange(recording, started)
                val spoken = Durations.spoken(resources, recording.durationMs)
                Text(
                    length,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            }
            val lines = details(recording, dropouts, nothingRecorded)
            val detailsColor = MaterialTheme.colorScheme.onSurfaceVariant
            val detailsStyle = MaterialTheme.typography.bodySmall
            Text(
                lines.first,
                color = detailsColor,
                style = detailsStyle,
                modifier = Modifier.semantics { contentDescription = lines.firstSpoken },
                inlineContent = sensorInlineContent(detailsColor),
            )
            lines.ending?.let { Text(it, style = detailsStyle) }
            lines.lost?.let { lost ->
                Text(lost, style = detailsStyle, modifier = Modifier.semantics { lines.lostSpoken?.let { contentDescription = it } })
            }
            footer?.invoke()
        }
    }
}

/**
 * [leading], [content] and [trailing] in a row, [content] taking the width the other two leave and each
 * centred in the row's height, where that width is at least [contentNeeds] px; otherwise [content] as wide
 * as [leading] leaves it, and [trailing] under it at the row's end. A recording's row needs its date, its
 * times and its length each whole on a line (decision `0132`), and beside the bin's two buttons, 96 dp, a
 * window 229 dp wide left them too little, which broke the date inside its year.
 */
@Composable
private fun RowOrEndUnder(
    contentNeeds: Int,
    modifier: Modifier,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    // Each its own node, in the order they are read, though the first or the last may hold nothing.
    Layout(contents = listOf(leading ?: {}, content, trailing ?: {}), modifier = modifier) { (before, middle, after), constraints ->
        val start = before.firstOrNull()?.measure(Constraints())
        val end = after.firstOrNull()?.measure(Constraints())
        val startWidth = start?.width ?: 0
        val endWidth = end?.width ?: 0
        // Unbounded only where the row's own width is asked for, which is one row of all three.
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            startWidth + middle.single().maxIntrinsicWidth(Constraints.Infinity) + endWidth
        }
        val besideEnd = width - startWidth - endWidth >= contentNeeds || end == null
        val main = middle.single().measure(Constraints.fixedWidth((width - startWidth - if (besideEnd) endWidth else 0).coerceAtLeast(0)))
        val startHeight = start?.height ?: 0
        val endHeight = end?.height ?: 0
        val height = if (besideEnd) maxOf(startHeight, main.height, endHeight) else maxOf(startHeight, main.height) + endHeight
        val upper = if (besideEnd) height else height - endHeight
        layout(width, height) {
            start?.placeRelative(0, (upper - startHeight) / 2)
            main.placeRelative(startWidth, (upper - main.height) / 2)
            if (end != null) {
                if (besideEnd) end.placeRelative(width - endWidth, (height - endHeight) / 2) else end.placeRelative(width - endWidth, upper)
            }
        }
    }
}

/**
 * When [recording] ran, from [started] to its last moment, in the device's time format (`docs/spec.md`
 * `main-row`): "17:44–17:46". One that ended on a later day than it started, as Main's days are
 * counted, has the number of days raised after the end, as a flight's arrival does: "23:50–01:10⁺¹".
 * A screen reader hears it in words, "23:50 to 01:10 the next day", never the dash or "plus one".
 */
@Composable
private fun TimeRange(recording: Recording, started: String) {
    val context = LocalContext.current
    val ended = RecordingText.time(context, recording.lastWallMs)
    val daysLater = RecordingText.daysLater(recording.startWallMs, recording.lastWallMs)
    // Each time is one word (RecordingText), so a narrow row at a large font size breaks after the dash
    // rather than between "1:10" and "AM".
    val range = stringResource(R.string.main_row_range, started, ended)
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
 * A recording's details under its time, a line each (`docs/spec.md` `main-row`), as the running
 * recording's card has them: its sensor and size; how it ended, only when it was not stopped as a
 * recording usually is, by Stop, in amber as a warning, as a note that cannot be read, a technical
 * fault, is too (docs/rules/ui.md); and what it lost, in amber: what [lostParts] names,
 * and nothing recorded. A line with nothing to say is not drawn. Each line as shown and as a screen
 * reader says it, a length in words (see [Durations.spoken]) and parts separated by commas rather
 * than dots.
 */
private class RowDetails(
    val first: AnnotatedString,
    val firstSpoken: String,
    val ending: AnnotatedString?,
    val lost: AnnotatedString?,
    val lostSpoken: String?,
)

@Composable
private fun details(recording: Recording, dropouts: RecordingDropouts, nothingRecorded: Boolean): RowDetails {
    val context = LocalContext.current
    val resources = LocalResources.current
    val warning = MaterialTheme.clinicalColors.warning
    val size = RecordingText.size(context, recording.bytes)

    fun lost(length: (Long) -> String): List<String> = buildList {
        addAll(lostParts(resources, recording, dropouts, length = length))
        if (nothingRecorded) add(resources.getString(R.string.main_nothing_recorded))
    }

    val sensor = SensorName.of(recording.sensor.name)
    val first = buildAnnotatedString {
        appendSensor(sensor, sensor.spokenKind(resources.getString(R.string.sensor_spoken)))
        append(" · $size")
    }
    val ending = recording.ending
    val stoppedAsUsual = ending is SegmentEnding.Ended && ending.reason == CaptureService.STOP_BY_USER
    val lostShown = lost { Durations.short(resources, it) }
    return RowDetails(
        first = first,
        firstSpoken = "${recording.sensor.name}, $size",
        ending = if (stoppedAsUsual) null else AnnotatedString(RecordingText.ending(context, ending), SpanStyle(color = warning)),
        lost = lostShown.takeIf { it.isNotEmpty() }?.let { AnnotatedString(it.joinToString(" · "), SpanStyle(color = warning)) },
        lostSpoken = lost { Durations.spoken(resources, it) }.takeIf { it.isNotEmpty() }?.joinToString(", "),
    )
}

/**
 * What [recording] lost, as its row and Main's panel for the running recording word it: its
 * interruptions and the time they lost; its [dropouts] and theirs (decision `0064`), or that they
 * could not be counted, and nothing while they are still being counted; and a missing beginning.
 * Each length is written by [length], given in ms, but the dropouts' by [dropoutsLength] where it is
 * given, as the running recording's card writes it while a dropout goes on and the length counts up.
 */
internal fun lostParts(
    resources: Resources,
    recording: Recording,
    dropouts: RecordingDropouts,
    dropoutsLength: ((Long) -> String)? = null,
    length: (Long) -> String,
): List<String> = buildList {
    if (recording.interruptions > 0) {
        add(resources.getQuantityString(R.plurals.main_interrupted, recording.interruptions, recording.interruptions, length(recording.interruptedMs)))
    }
    when (dropouts) {
        is RecordingDropouts.Counted -> dropouts.dropouts.takeIf { it.count > 0 }?.let { lost ->
            add(resources.getQuantityString(R.plurals.main_dropouts, lost.count, lost.count, (dropoutsLength ?: length)(lost.lostNs / NS_PER_MS)))
        }

        is RecordingDropouts.Failed -> add(resources.getString(R.string.main_dropouts_unknown))

        RecordingDropouts.Counting -> Unit
    }
    if (recording.beginningMissing) add(resources.getString(R.string.main_beginning_missing))
}

private const val NS_PER_MS = 1_000_000L

/**
 * Beside the app's name on Main's top bar, small and in the grey of secondary text: the version
 * running, above "by benwrk" (decision `0038`); and nothing where the [room] the name leaves is too
 * narrow for both whole, as in a window 229 dp wide with the bin showing, where the name was cut short
 * to make room for them (decision `0135`).
 */
@Composable
private fun Signature(room: Dp) {
    val style = MaterialTheme.typography.labelSmall
    val colour = MaterialTheme.colorScheme.onSurfaceVariant
    val version = rememberAppVersion()
    val by = stringResource(R.string.main_by)
    val measurer = rememberTextMeasurer()
    val gap = MaterialTheme.spacing.small
    val needs = with(LocalDensity.current) { listOf(version, by).maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() } + gap
    if (needs > room) return
    Column(Modifier.padding(start = gap)) {
        Text(version, style = style, color = colour, maxLines = 1)
        Text(by, style = style, color = colour, maxLines = 1)
    }
}

/**
 * Recorded data that could not be read is said so, never left out without a word, in amber; the
 * files it is in are named only once this is tapped (decision `0022`). It opens and closes as a
 * recording's files do on its page, with Material's expand icon at its end, heard as open or closed.
 */
@Composable
private fun UnreadableRow(unreadable: List<UnreadableFile>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val state = openState(open)
    Panel(modifier.fillMaxWidth().semantics { stateDescription = state }, onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.main_unreadable), color = MaterialTheme.clinicalColors.warning, modifier = Modifier.weight(1f))
            ExpandIcon(open)
        }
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

/** An invisible character a line is never broken at, between the two it joins. */
private const val WORD_JOINER = '\u2060'
