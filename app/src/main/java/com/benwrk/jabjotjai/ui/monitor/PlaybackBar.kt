package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.JUMP_NS
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.atEnd
import com.benwrk.jabjotjai.monitor.elapsedText
import com.benwrk.jabjotjai.monitor.paused
import com.benwrk.jabjotjai.monitor.positionNs
import com.benwrk.jabjotjai.monitor.speed
import com.benwrk.jabjotjai.monitor.withBeep
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.rememberAppVersion
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import com.benwrk.jabjotjai.ui.theme.inCells
import kotlin.math.roundToInt

/**
 * The recording's timeline and its controls, laid out like a video player's and kept quiet so the
 * waveforms stay what the eye goes to: a thin line across the full width, from the recording's start
 * to now, over a row of small grey controls.
 *
 * Dragging the line shows the moment under the finger, paused; letting go jumps there and plays on
 * as before the drag, and letting go at its very end goes live. The arrows either side of play jump
 * 15 seconds back or forward. At live the time is the live mark and LIVE, and takes no tap, since there
 * is nothing to switch; in the past it counts back from live, or from the recording's start, and a tap
 * switches between the two. Going live from the past is the replay banner's ([ReplayBanner]), or a drag
 * to the line's end (decision `0133`). The speaker mutes or unmutes the beat beep, and the slider beside
 * it sets its volume; dragging that to nothing mutes it. The cog opens the display settings.
 *
 * A [finished] recording's line runs from its start to its last line. It has no live; its time counts
 * from its start and is no control; and at its end, play and the forward jump are off, since there is
 * nothing after it.
 * Its speaker and volume are the same beep's, which follows it (decision `0096`). It plays on for a
 * second past its last line, to [endNs], so the waveforms draw the last of it; the knob then stays at
 * the line's end and the time at the recording's length, which is counted to its last line, as Main
 * counts it.
 *
 * Where nothing was recorded the line is a thin dim grey stretch (decision `0077`), so that where a
 * recording has its gaps shows at a glance while the line still runs from its start to its end: each
 * as long as its gap, and at least [TIMELINE_MIN_GAP] wide, so a dropout of seconds in a night still
 * shows.
 *
 * @param startNs the recording's start, or null until its header has been read, or for a finished
 *   recording until its segments have been
 * @param nowNs the real time, which moves the playhead
 * @param endNs where playing ends: now for the running recording, a second after a finished one's last
 *   line (see [com.benwrk.jabjotjai.monitor.finishedEndNs])
 * @param onSeek where a drag ends, [TIMELINE_END] at the line's very end
 * @param recordedToNs where the line ends and the recording's length is counted to, shown under the
 *   playhead's time: a finished recording's last line, and now, [endNs], for the running one
 * @param gaps where the line has nothing recorded, between [startNs] and [recordedToNs] (see [com.benwrk.jabjotjai.monitor.timelineGaps])
 */
@Composable
fun PlaybackBar(
    playback: Playback,
    startNs: Long?,
    nowNs: Long,
    endNs: Long,
    settings: DisplaySettings,
    onSettings: ((DisplaySettings) -> DisplaySettings) -> Unit,
    onTogglePause: () -> Unit,
    onScrub: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onJump: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    finished: Boolean = false,
    gaps: List<TimelineGap> = emptyList(),
    recordedToNs: Long = endNs,
) {
    val live = playback is Playback.Live
    val lengthNs = if (startNs == null) 0L else (recordedToNs - startNs).coerceAtLeast(1L)
    // Each gap as fractions of the line, as the knob's place is.
    val gapFractions = remember(gaps, startNs, lengthNs) {
        if (startNs == null) {
            emptyList()
        } else {
            gaps.map { gap -> ((gap.fromNs - startNs).toFloat() / lengthNs).coerceIn(0f, 1f)..((gap.toNs - startNs).toFloat() / lengthNs).coerceIn(0f, 1f) }
        }
    }
    val atEnd = playback.atEnd(nowNs)
    var dragging by remember { mutableStateOf<Float?>(null) }
    // The moment dragged to. A running recording's line grows under a finger held still, so where the
    // knob is comes to mean a later moment, while the screen still shows this one.
    var draggedToNs by remember { mutableStateOf<Long?>(null) }
    val positionNs = draggedToNs ?: if (live) endNs else playback.positionNs(nowNs)
    val fraction = dragging ?: if (startNs == null || live) 1f else ((positionNs - startNs).toFloat() / lengthNs).coerceIn(0f, 1f)
    val endDrag = {
        // At the line's very end it means where playing ends: live for the running recording, and a
        // second past a finished one's last line, so its waveforms show the last of it. Asked for as the end
        // itself rather than as [endNs], the moment the bar was last drawn for, which the monitor's clock
        // moves once a second: more than a second behind the player's own clock, a seek there lands in the
        // past rather than live (PlaybackBarLiveTest).
        val target = if (dragging == 1f) TIMELINE_END else draggedToNs
        dragging = null
        draggedToNs = null
        if (target != null) onSeek(target)
    }
    // The slider never says a drag has finished when it leaves the screen during one, as it does when
    // the device is turned: the monitor then stayed paused in the past, out of reach of Play and LIVE
    // (the test phone, 2026-12-01, and `MonitorPlaybackTest`). So the drag ends here, where the finger was.
    val endDragNow by rememberUpdatedState(endDrag)
    LifecycleStartEffect(Unit) { onStopOrDispose { endDragNow() } }

    // The playhead's time from the recording's start, and back from its end, in whole seconds: the
    // moment the knob stands for, which while dragging is the one under the finger. Never past the
    // recording's length, which a finished recording plays a second beyond.
    val fromStartNs = if (startNs == null) 0L else (positionNs - startNs).coerceIn(0L, lengthNs)
    val fromStart = fromStartNs / 1_000_000_000L
    val behind = (lengthNs - fromStartNs) / 1_000_000_000L
    // How long the recording has run, shown under the playhead's time.
    val recordingSeconds = lengthNs / 1_000_000_000L
    val resources = LocalResources.current
    val spokenFromStart = Durations.spoken(resources, fromStart * 1_000)
    val spokenLength = Durations.spoken(resources, recordingSeconds * 1_000)
    val timeline = stringResource(R.string.playback_timeline)
    // A gap ends where recording resumes, so its last moment is no longer in it.
    val inGap = gaps.any { positionNs >= it.fromNs && positionNs < it.toNs }
    val timelineAt = when {
        live && dragging == null -> stringResource(R.string.spoken_live)
        inGap -> stringResource(R.string.spoken_timeline_in_gap, spokenFromStart, spokenLength)
        else -> stringResource(R.string.spoken_timeline_at, spokenFromStart, spokenLength)
    }
    Column(modifier) {
        Timeline(
            value = fraction,
            gaps = gapFractions,
            onValueChange = {
                if (startNs != null) {
                    val target = startNs + (it * lengthNs).toLong()
                    dragging = it
                    draggedToNs = target
                    onScrub(target)
                }
            },
            onValueChangeFinished = endDrag,
            enabled = startNs != null,
            active = dragging != null,
            description = timeline,
            where = timelineAt,
            // The line reaches the screen's edges, where a swipe in is the operating system's back
            // gesture; grabbing the knob at live there closed the monitor instead of dragging it (seen
            // 2026-11-28).
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).systemGestureExclusion(),
        )
        PlaybackControls(
            transport = {
                JumpButton(R.drawable.ic_jump_back, pluralStringResource(R.plurals.playback_jump_back, JUMP_SECONDS, JUMP_SECONDS), enabled = startNs != null) {
                    onJump(-JUMP_NS)
                }
                SmallIconButton(
                    icon = if (playback.paused) R.drawable.ic_play else R.drawable.ic_pause,
                    description = stringResource(if (playback.paused) R.string.playback_play else R.string.playback_pause),
                    onClick = onTogglePause,
                    enabled = !finished || (startNs != null && !(playback.paused && atEnd)),
                )
                JumpButton(
                    R.drawable.ic_jump_forward,
                    pluralStringResource(R.plurals.playback_jump_forward, JUMP_SECONDS, JUMP_SECONDS),
                    enabled = startNs != null && !live && !atEnd,
                ) {
                    onJump(JUMP_NS)
                }
            },
            time = {
                // At live the live mark, but for a drag from it, which shows the moment under the finger.
                val atLive = live && draggedToNs == null
                val countsFromStart = settings.timeFromStart || finished
                val time = if (countsFromStart) elapsedText(fromStart) else stringResource(R.string.playback_behind, elapsedText(behind))
                val spokenTime = when {
                    atLive -> stringResource(R.string.spoken_time_live, spokenLength)
                    countsFromStart -> stringResource(R.string.spoken_timeline_at, spokenFromStart, spokenLength)
                    else -> stringResource(R.string.spoken_time_behind, Durations.spoken(resources, behind * 1_000), spokenLength)
                }
                // The playhead's time, and under it how long the recording has run. In the past a tap
                // switches the time between behind live and from the start. At live it would change nothing
                // shown, and a finished recording has no live to count back from, so there it is no control.
                val switch = if (finished || atLive) {
                    Modifier
                } else {
                    Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.playback_time_switch)) {
                        onSettings { it.copy(timeFromStart = !it.timeFromStart) }
                    }
                }
                Column(
                    switch
                        .semantics(mergeDescendants = true) { contentDescription = spokenTime }
                        .sizeIn(minWidth = TARGET_SIZE, minHeight = TARGET_SIZE)
                        .padding(horizontal = TIME_PADDING),
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Said in words by the description, so a screen reader is not given the digits too.
                    // Cleared around them, not on each, so a test still finds them where they are drawn.
                    Column(
                        Modifier.clearAndSetSemantics { },
                        // Right-aligned, so the digits line up when the time above has a minus, and LIVE
                        // stands over the length's end. The length, always as wide as the time, keeps the
                        // column as wide at live as in the past.
                        horizontalAlignment = Alignment.End,
                    ) {
                        if (atLive) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LiveDot()
                                Text(
                                    stringResource(R.string.playback_live),
                                    color = MonitorColors.Text,
                                    fontFamily = MonitorMono,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        } else {
                            Text(
                                time.inCells(TIME_CELLS),
                                color = MonitorColors.Secondary,
                                fontFamily = MonitorMono,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Text(
                            elapsedText(recordingSeconds).inCells(TIME_CELLS),
                            color = MonitorColors.Faint,
                            fontFamily = MonitorMono,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            },
            sound = { sliderWidth -> BeepVolume(settings, onSettings, sliderWidth) },
            end = {
                SpeedButton(playback, onSpeed)
                SmallIconButton(R.drawable.ic_settings, stringResource(R.string.display_open), onOpenSettings)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}

/**
 * The playback bar's controls, each with its full [TARGET_SIZE] target, on one row where they all fit
 * and otherwise on two, as [planPlayback] lays them out: [transport] and [time] above, [sound] and [end]
 * below; or on three, [time] above [transport], where the two do not fit side by side. Held upright a
 * phone has room for five such targets and the time, not for all seven controls and the time. The credit
 * stands in whatever the row with [sound] has left.
 *
 * @param sound the beep's speaker and its volume slider, given the slider's width; on a screen too
 *   narrow for both, the slider gives way
 */
@Composable
private fun PlaybackControls(
    transport: @Composable () -> Unit,
    time: @Composable () -> Unit,
    sound: @Composable (sliderWidth: Dp?) -> Unit,
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Each part is one node, so the layout finds them in this order.
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) { transport() }
            Box { time() }
            Row(verticalAlignment = Alignment.CenterVertically) { end() }
            BoxWithConstraints {
                val sliderWidth = volumeSliderWidth(maxWidth)
                Row(verticalAlignment = Alignment.CenterVertically) { sound(sliderWidth) }
            }
            Credit()
        },
        modifier = modifier,
    ) { (transportPart, timePart, endPart, soundPart, creditPart), constraints ->
        val width = constraints.maxWidth
        val plan = planPlayback(
            width = width,
            transport = transportPart.naturalWidth(),
            time = timePart.naturalWidth(),
            sound = (TARGET_SIZE + MIN_VOLUME_SLIDER_WIDTH).roundToPx(),
            end = endPart.naturalWidth(),
            inset = ((TARGET_SIZE - SMALL_ICON) / 2 - TIME_PADDING).roundToPx(),
        )
        fun Measurable.within(room: Int) = measure(Constraints(maxWidth = room.coerceAtLeast(0)))
        val transportPlaceable = transportPart.within(width)
        // Beside the transport on one row or two; on three, a row of its own.
        val timePlaceable = timePart.within(if (plan.rows == 3) width else width - transportPlaceable.width)
        val endPlaceable = endPart.within(width)
        // What stands before the sound on its row, whose slider and the credit share what that and the end leave.
        val before = if (plan.rows == 1) transportPlaceable.width + timePlaceable.width else 0
        val soundPlaceable = soundPart.within(width - before - endPlaceable.width)
        val creditPlaceable = creditPart.measure(Constraints.fixedWidth((width - before - endPlaceable.width - soundPlaceable.width).coerceAtLeast(0)))

        fun Placeable.PlacementScope.placeRow(parts: List<Pair<Placeable, Int>>, top: Int, height: Int) {
            for ((part, left) in parts) part.placeRelative(left, top + (height - part.height) / 2)
        }

        // One after another from the row's start.
        fun inTurn(vararg parts: Placeable): List<Pair<Placeable, Int>> = parts.toList().zip(parts.toList().runningFold(0) { left, part -> left + part.width })
        val rows = when (plan.rows) {
            // The credit before the sound, so that it stands between the time and the volume.
            1 -> listOf(inTurn(transportPlaceable, timePlaceable, creditPlaceable, soundPlaceable, endPlaceable))
            2 -> listOf(listOf(transportPlaceable to 0, timePlaceable to plan.timeLeft), inTurn(soundPlaceable, creditPlaceable, endPlaceable))
            else -> listOf(listOf(timePlaceable to plan.timeLeft), listOf(transportPlaceable to 0), inTurn(soundPlaceable, creditPlaceable, endPlaceable))
        }
        val heights = rows.map { row -> row.maxOf { it.first.height } }
        layout(width, constraints.constrainHeight(heights.sum())) {
            var top = 0
            for ((row, height) in rows.zip(heights)) {
                placeRow(row, top, height)
                top += height
            }
        }
    }
}

/** The width this takes on one line, asked without measuring it, since a part can be measured only once. */
internal fun Measurable.naturalWidth(): Int = maxIntrinsicWidth(Constraints.Infinity)

/**
 * How the playback bar's controls are laid out: on [rows], one, two or three, and where the time's left
 * edge is across its row, [timeLeft] px.
 */
internal data class PlaybackPlan(val rows: Int, val timeLeft: Int)

/**
 * How the playback bar's controls fit in [width], from the widths its parts need, in px: on one row where
 * they all fit, the time beside the transport; and otherwise on two, the sound and the end on the lower,
 * and the time at the end of the upper, [inset] in from it, so that its digits end where the cog's icon
 * does below (decision `0133`). There it stands under the timeline's end, so at live its LIVE is under
 * the knob, and balances the transport at the row's start. Where the row is too narrow for the transport
 * and the time, the time takes a row of its own, at the same place, and the transport goes under it: a
 * timecode never breaks (decision `0135`), and squeezed after the transport in a window 229 dp wide the
 * time broke, "−0:00:1" over "5". The window's width could not choose the rows, since what they need
 * changes with the text size, nor could the device or which way it is held.
 */
internal fun planPlayback(width: Int, transport: Int, time: Int, sound: Int, end: Int, inset: Int): PlaybackPlan = when {
    transport + time + sound + end <= width -> PlaybackPlan(rows = 1, timeLeft = transport)
    transport + time <= width -> PlaybackPlan(rows = 2, timeLeft = maxOf(transport, width - time - inset))
    else -> PlaybackPlan(rows = 3, timeLeft = (width - time - inset).coerceAtLeast(0))
}

/**
 * What a drag to the timeline's very end seeks to: past the end of any recording, which a seek keeps to where
 * playing ends, live for the running recording and the end of a finished one (`Playback.seek`).
 */
internal const val TIMELINE_END = Long.MAX_VALUE

/** The least width and height of what takes a tap on the monitor's bars (`docs/rules/ui.md`). */
internal val TARGET_SIZE = 48.dp

/** The height the timeline takes on the screen, half the height it takes touches over. */
private val TIMELINE_HEIGHT = 24.dp

/**
 * How far above itself the timeline takes touches, over the foot of the chart: a full target for a
 * finger, without taking its height from the traces. A finger held to read the chart reads the same
 * anywhere above.
 */
private val TIMELINE_REACH = TARGET_SIZE - TIMELINE_HEIGHT

/** The colours of a slider drawn as a thin line with a small dot: the timeline's and the volume's. */
@Composable
private fun thinSliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = MonitorColors.Text,
    activeTrackColor = MonitorColors.Text.copy(alpha = 0.75f),
    inactiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
    disabledActiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
    disabledInactiveTrackColor = MonitorColors.Secondary.copy(alpha = 0.3f),
)

/** A thin slider's knob: a small dot, centred in the slider's height below [reachAbove], and none while not [enabled]. */
@Composable
private fun ThinSliderDot(size: Dp, enabled: Boolean, reachAbove: Dp = 0.dp) {
    Box(Modifier.fillMaxHeight().padding(top = reachAbove), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).background(if (enabled) MonitorColors.Text else Color.Transparent, CircleShape))
    }
}

/**
 * The recording's timeline: a thin line, dim and thinner over [gaps], given as fractions of the line,
 * with a small dot that grows while [active]. It takes touches over [TARGET_SIZE], [TIMELINE_REACH] of which
 * is over the foot of the chart, where it takes no room.
 *
 * A drag along it is made finer as the finger moves up from it ([FineScrub], decision `0063`), and
 * says the speed in use in a tip above the finger. A screen reader names it by [description] and
 * where it is by [where].
 */
@Composable
private fun Timeline(
    value: Float,
    gaps: List<ClosedFloatingPointRange<Float>>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean,
    active: Boolean,
    description: String,
    where: String,
    modifier: Modifier = Modifier,
) {
    val colors = thinSliderColors()
    // Material 3 1.5 takes a custom thumb and track only on a slider that keeps a state of its own,
    // so the state is kept here and follows [value], which the bar moves as the knob is dragged.
    val state = remember { SliderState(value) }
    SideEffect { state.value = value }
    val scrub = remember { FineScrub() }
    // Where the finger is, in the timeline's own place, and the speed the knob follows it at, while
    // it is down; and how far down the screen the timeline is, which the tip is kept within.
    var finger by remember { mutableStateOf<Offset?>(null) }
    var speed by remember { mutableStateOf(ScrubSpeed.FULL) }
    var topInRoot by remember { mutableFloatStateOf(0f) }
    val knobMoved by rememberUpdatedState(onValueChange)
    Box(
        Modifier
            .reachingUp(TIMELINE_REACH)
            .then(modifier)
            .height(TARGET_SIZE)
            .onPlaced { topInRoot = it.positionInRoot().y }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // How far above the line a place is, in dp. The line is centred below the reach.
                val lineY = (TIMELINE_REACH + (TARGET_SIZE - TIMELINE_REACH) / 2).toPx()
                fun aboveDp(y: Float) = (lineY - y) / density
                // The finger is watched on the way in, before the slider sees it, and nothing is taken
                // from it, so the slider takes taps and drags as it always has.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    scrub.start(aboveDp(down.position.y))
                    speed = scrub.speed
                    finger = down.position
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            finger = change.position
                            // Coming down draws the knob back toward the finger. The slider hears
                            // only sideways movement, so this tells the bar itself.
                            if (scrub.moveTo(aboveDp(change.position.y))) knobMoved(scrub.knob)
                            speed = scrub.speed
                        }
                    } finally {
                        finger = null
                    }
                }
            },
    ) {
        Slider(
            state = state,
            // The slider gives the finger's place; the knob goes where the speed takes it.
            onValueChange = { onValueChange(scrub.along(it)) },
            // A key or a screen reader moves the slider too, with no finger and so no height. Ended
            // here rather than when the finger lifts: the slider applies each movement after the
            // pointer event that brought it, so one can still arrive after the lift.
            onValueChangeFinished = {
                scrub.end()
                onValueChangeFinished()
            },
            enabled = enabled,
            colors = colors,
            // The thumb and the track each fill the slider's height, so that the dot and the line are
            // both centred in the part of it below the reach.
            thumb = { ThinSliderDot(if (active) TIMELINE_DOT + 4.dp else TIMELINE_DOT, enabled, reachAbove = TIMELINE_REACH) },
            track = { sliderState -> TimelineLine(sliderState.coercedValueAsFraction, gaps, enabled, colors) },
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = description
                stateDescription = where
            },
        )
        val at = finger
        // Once the finger has moved, not for a tap.
        if (state.isDragging && at != null) ScrubSpeedTip(speed, at, topInRoot)
    }
}

/**
 * The timeline's line, centred below the reach, with the part before the knob at [fraction] brighter,
 * and over [gaps] a thinner stretch in the dim grey of the part ahead of the knob, either side of it
 * (decision `0077`): behind the knob it shows by its grey, ahead of it by its thinness. Material's own
 * track draws no gaps. The slider places the knob at its fraction of the track's width, so the line
 * is drawn at the same fractions.
 */
@Composable
private fun TimelineLine(fraction: Float, gaps: List<ClosedFloatingPointRange<Float>>, enabled: Boolean, colors: SliderColors) {
    val played = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
    val ahead = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor
    Box(Modifier.fillMaxHeight().padding(top = TIMELINE_REACH), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(TIMELINE_LINE_HEIGHT)) {
            val knobX = fraction * size.width
            val gapHeight = TIMELINE_GAP_HEIGHT.toPx()
            for (piece in linePieces(size.width, gaps, TIMELINE_MIN_GAP.toPx())) {
                val from = piece.range.start
                val to = piece.range.endInclusive
                if (piece.gap) {
                    drawRect(ahead, Offset(from, (size.height - gapHeight) / 2), Size(to - from, gapHeight))
                    continue
                }
                val playedTo = to.coerceAtMost(knobX)
                if (playedTo > from) drawRect(played, Offset(from, 0f), Size(playedTo - from, size.height))
                val aheadFrom = from.coerceAtLeast(knobX)
                if (to > aheadFrom) drawRect(ahead, Offset(aheadFrom, 0f), Size(to - aheadFrom, size.height))
            }
        }
    }
}

/**
 * The speed the knob follows the finger at, in words, in a tip centred [SCRUB_TIP_ABOVE_FINGER]
 * above the [finger], where the finger does not hide it; and, but at the finest, that sliding up
 * makes it finer. It takes no room, is kept within the timeline's width and below the top of the
 * window, [topInRoot] being how far down the window the timeline's top is.
 */
@Composable
private fun ScrubSpeedTip(speed: ScrubSpeed, finger: Offset, topInRoot: Float) {
    val above = with(LocalDensity.current) { SCRUB_TIP_ABOVE_FINGER.roundToPx() }
    Layout(
        content = {
            Column(
                Modifier.background(MonitorColors.Tip, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(speed.words), color = MonitorColors.Text, style = MaterialTheme.typography.bodySmall)
                if (speed != ScrubSpeed.FINE) {
                    Text(stringResource(R.string.scrub_finer), color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    ) { measurables, constraints ->
        val tip = measurables.single().measure(Constraints(maxWidth = constraints.maxWidth))
        layout(0, 0) {
            val x = (finger.x - tip.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - tip.width).coerceAtLeast(0))
            val y = (finger.y - above - tip.height).roundToInt().coerceAtLeast(-topInRoot.roundToInt())
            tip.place(x, y)
        }
    }
}

/** How far above the finger the speed's tip stands: clear of a fingertip, which a 48 dp target is sized for. */
private val SCRUB_TIP_ABOVE_FINGER = 56.dp

/** The timeline's knob, and its line's thickness, and the thickness of the line over a gap. */
private val TIMELINE_DOT = 10.dp
private val TIMELINE_LINE_HEIGHT = 3.dp
private val TIMELINE_GAP_HEIGHT = 1.dp

/** The narrowest a gap in the timeline's line is drawn, however short it is. */
internal val TIMELINE_MIN_GAP = 3.dp

/** A stretch of the timeline's line, in px along it: recorded, or a [gap], with nothing recorded in it. */
internal data class LinePiece(val range: ClosedFloatingPointRange<Float>, val gap: Boolean)

/**
 * The timeline's line along [width] px, from its start to its end, in pieces: its [gaps], given as
 * fractions of the line, and what lies between them, oldest first. A gap narrower than [minGapPx] is
 * widened about its middle to that, kept within the line, so that a dropout of a few seconds in a
 * night still shows, and gaps that then meet or overlap are one piece.
 */
internal fun linePieces(width: Float, gaps: List<ClosedFloatingPointRange<Float>>, minGapPx: Float): List<LinePiece> {
    val drawnGaps = gaps.map { fractions ->
        var from = fractions.start * width
        var to = fractions.endInclusive * width
        if (to - from < minGapPx) {
            val middle = ((from + to) / 2).coerceIn(minGapPx / 2, (width - minGapPx / 2).coerceAtLeast(minGapPx / 2))
            from = middle - minGapPx / 2
            to = middle + minGapPx / 2
        }
        from.coerceAtLeast(0f)..to.coerceAtMost(width)
    }.sortedBy { it.start }
    val pieces = ArrayList<LinePiece>()
    var drawnTo = 0f
    for (gap in drawnGaps) {
        val last = pieces.lastOrNull()
        if (gap.start > drawnTo) {
            pieces += LinePiece(drawnTo..gap.start, gap = false)
            pieces += LinePiece(gap, gap = true)
        } else if (last != null && last.gap) {
            pieces[pieces.size - 1] = LinePiece(last.range.start..maxOf(last.range.endInclusive, gap.endInclusive), gap = true)
        } else {
            pieces += LinePiece(gap, gap = true)
        }
        drawnTo = maxOf(drawnTo, gap.endInclusive)
    }
    if (width > drawnTo) pieces += LinePiece(drawnTo..width, gap = false)
    return pieces
}

/** The beep's volume: a thin line with a small dot, taking touches over [TARGET_SIZE]. */
@Composable
private fun VolumeSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val colors = thinSliderColors()
    val state = remember { SliderState(value) }
    SideEffect { state.value = value }
    Slider(
        state = state,
        onValueChange = onValueChange,
        colors = colors,
        thumb = { ThinSliderDot(VOLUME_DOT, enabled = true) },
        track = { sliderState ->
            Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(VOLUME_LINE_HEIGHT),
                    colors = colors,
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                )
            }
        },
        modifier = modifier.height(TARGET_SIZE),
    )
}

/** The volume slider's knob, and its line's thickness. */
private val VOLUME_DOT = 8.dp
private val VOLUME_LINE_HEIGHT = 3.dp

/**
 * Laid out [by] shorter than it is, with its top that far above its place, over what is there. Given
 * less height than [by], as in a window too short for the monitor's bars, it takes none: a layout's
 * height below zero throws.
 */
private fun Modifier.reachingUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - by.roundToPx()).coerceAtLeast(0)) { placeable.place(0, -by.roundToPx()) }
}

/** A small grey icon button, fainter while not [enabled], as the jump buttons are. */
@Composable
private fun SmallIconButton(icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    val tint = if (enabled) MonitorColors.Secondary else MonitorColors.Secondary.copy(alpha = 0.38f)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(TARGET_SIZE)) {
        Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(SMALL_ICON))
    }
}

/** How big a small icon button's icon is, in its [TARGET_SIZE] target. */
private val SMALL_ICON = 20.dp

/** Either side of the playhead's time and the recording's length, within their target. */
private val TIME_PADDING = 8.dp

/**
 * Left clear at each end of the volume slider: Material's slider reaches that far past itself for a
 * screen reader, over the speaker's target (`IncreaseHorizontalSemanticsBounds`, material3 1.5.0
 * source, read 2026-12-05; `uiautomator dump` on an emulator the same day gave the speaker 38 dp).
 */
private val SLIDER_REACH = 10.dp

/** The volume slider's width when there is room for it, the room at its ends included. */
internal val VOLUME_SLIDER_WIDTH = 72.dp + SLIDER_REACH * 2

/** The narrowest the volume slider is drawn; with less room the speaker shows alone. */
internal val MIN_VOLUME_SLIDER_WIDTH = TARGET_SIZE + SLIDER_REACH * 2

/**
 * The volume slider's width when the speaker and the slider have [available] between them: the full
 * width where it fits, less where it does not, and null, for no slider, below the narrowest that is
 * still usable.
 */
internal fun volumeSliderWidth(available: Dp): Dp? =
    (available - TARGET_SIZE).coerceAtMost(VOLUME_SLIDER_WIDTH).takeIf { it >= MIN_VOLUME_SLIDER_WIDTH }

/**
 * Mute and volume for the beat beep, like a video player's: the speaker mutes or unmutes, and the
 * slider, [sliderWidth] wide or left out where it is null, shows nothing while muted. Unmuting a
 * volume left near nothing brings it back to full.
 */
@Composable
private fun BeepVolume(settings: DisplaySettings, onSettings: ((DisplaySettings) -> DisplaySettings) -> Unit, sliderWidth: Dp?) {
    SmallIconButton(
        icon = if (settings.beep) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
        description = stringResource(if (settings.beep) R.string.playback_beep_mute else R.string.playback_beep_unmute),
        onClick = { onSettings { it.withBeep(!it.beep) } },
    )
    if (sliderWidth == null) return
    val description = stringResource(R.string.playback_beep_volume)
    VolumeSlider(
        value = if (settings.beep) settings.beepVolume else 0f,
        onValueChange = { volume ->
            // Dragging to nothing mutes and keeps the last volume heard, for unmuting.
            onSettings { if (volume > 0f) it.copy(beep = true, beepVolume = volume) else it.copy(beep = false) }
        },
        modifier = Modifier.width(sliderWidth).padding(horizontal = SLIDER_REACH).semantics { contentDescription = description },
    )
}

/** The speed, and a menu of the others. Faster than 1× needs something to catch up on, so not at live. */
@Composable
private fun SpeedButton(playback: Playback, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val speed = stringResource(R.string.playback_speed, plainNumber(playback.speed))
    val spoken = stringResource(R.string.spoken_speed, speed)
    Box {
        Text(
            speed.inCells(SPEED_CELLS),
            color = MonitorColors.Secondary,
            fontFamily = MonitorMono,
            style = MaterialTheme.typography.labelMedium,
            softWrap = false,
            modifier = Modifier
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.playback_speed_change)) { open = true }
                .semantics { contentDescription = spoken }
                .sizeIn(minWidth = TARGET_SIZE, minHeight = TARGET_SIZE)
                .wrapContentSize()
                .padding(horizontal = 10.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (speed in Playback.SPEEDS) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.playback_speed, plainNumber(speed))) },
                    enabled = playback !is Playback.Live || speed <= 1f,
                    onClick = {
                        open = false
                        onSpeed(speed)
                    },
                )
            }
        }
    }
}

/** The jump buttons' seconds, drawn inside their arrows. */
private const val JUMP_SECONDS = (JUMP_NS / 1_000_000_000L).toInt()

/** A circular arrow with the seconds it jumps inside it, as a video player draws it; grey when [enabled] is off. */
@Composable
private fun JumpButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) MonitorColors.Secondary else MonitorColors.Secondary.copy(alpha = 0.38f)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(TARGET_SIZE)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
            // The arrow's circle is centred a twelfth of the icon below its middle.
            // The seconds keep the arrow's size, whatever the text size, or they would run over it.
            val secondsSize = with(LocalDensity.current) { 7.dp.toSp() }
            Text(
                JUMP_SECONDS.toString(),
                color = tint,
                fontSize = secondsSize,
                lineHeight = secondsSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp).clearAndSetSemantics { },
            )
        }
    }
}

/** Room for the times up to 99 hours, with the minus of a time behind live, and for "0.5×". */
private const val TIME_CELLS = 9
private const val SPEED_CELLS = 4

/**
 * The credit, as one line: the app's name, its version and its author, then where it was made
 * (decision 0018). It is small and very faint, in the space the controls leave: between the time and the
 * volume where they take one row, and between the volume and the speed on the lower of two; and only where
 * it fits whole with room either side; otherwise the space stays empty. The version is read
 * from the installed app, so it is the one running.
 */
@Composable
private fun Credit() {
    val version = rememberAppVersion()
    val text = stringResource(R.string.credit, stringResource(R.string.app_name), version)
    val style = MaterialTheme.typography.labelSmall.copy(color = MonitorColors.Secondary.copy(alpha = CREDIT_ALPHA), fontSize = CREDIT_FONT_SIZE)
    // A new measurer comes with a new density, so the width is measured again when the text size changes.
    val measurer = rememberTextMeasurer()
    val width = remember(text, style, measurer) { measurer.measure(text, style).size.width }
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth - with(LocalDensity.current) { (CREDIT_MARGIN * 2).roundToPx() }
        if (width <= room) Text(text, style = style, maxLines = 1)
    }
}

/** How strongly the credit is drawn, against the secondary text colour. */
private const val CREDIT_ALPHA = 0.35f

/** The credit's size, smaller than the smallest of Material's label styles. */
private val CREDIT_FONT_SIZE = 9.sp

/** The least room either side of the credit. */
private val CREDIT_MARGIN = 16.dp
