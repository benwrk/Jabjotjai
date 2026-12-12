package com.benwrk.jabjotjai.ui.monitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.currentHeartRate
import com.benwrk.jabjotjai.monitor.dropoutsAt
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.ui.components.BatteryGlyph
import com.benwrk.jabjotjai.ui.components.BatteryMark
import com.benwrk.jabjotjai.ui.components.DestructiveTextButton
import com.benwrk.jabjotjai.ui.components.LOW_BATTERY_PERCENTAGE
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import com.benwrk.jabjotjai.ui.theme.inCells
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

/**
 * The one bar above the full-width waveforms, standing in for the system status bar the monitor
 * hides. All but its end is the moment the monitor shows (decision `0062`): the sensor's id and
 * connection, the date and time, the sensor's contact, battery, dropouts and last RR interval, and
 * heart rate with the beat heart. At its end, set apart by a wider gap, is what is about now: the
 * beep's warning, the device's battery, Stop, which asks first, and Lock (see [LockButton]). Every icon
 * says what it is when tapped or held; those too small for a finger to tell apart say it together.
 * Where it does not fit on one row it takes as many as it needs (see [planTopBar]); where those would leave
 * the chart less than a row, as in a desktop's smallest window in the past, it keeps only the sensor,
 * heart rate, a warning, and Stop and the lock. Numbers are in a monospaced face, as on a bedside monitor,
 * so they do not shift as they change.
 *
 * At live the moment shown is now, and the clock is the device's own. In the past, and always for a
 * finished recording, the clock gives the recording's date and time at the playhead, [shownWallMs],
 * marked with the history icon.
 *
 * @param vitals the moment shown, from which the connection and the vitals are read
 * @param playheadNs the playhead, on the recording's clock, for whether heart rate is still current and
 *   how many dropouts have begun by then
 * @param shownWallMs the wall-clock time of the moment shown, or null at live, where the clock is the
 *   device's own
 * @param interrupted whether the moment shown lies in an interruption between two segments, when the
 *   connection is said to be interrupted rather than as the segment before it left it (decision `0086`)
 * @param beepError why the beat beep stopped, or null while it works or is off
 * @param onStop stops the running recording; null for a finished one, which shows no Stop
 * @param locked whether the monitor is locked; [onLockPlaced] says where the lock is in the window
 * @param cutout where the camera cut-out reaches into the bar from the top of the screen, which its first
 *   row's parts go either side of, or, where they do not fit there, every row below (decision `0134`)
 * @param heightBudget how tall the bar may be, in px, and still leave the chart a row (see [MonitorColumn]):
 *   where its rows need more, it shows only the parts a short window keeps ([TopBarPart.staysWhenShort]),
 *   if that makes it lower (decision `0137`)
 */
@Composable
internal fun MonitorTopBar(
    sensorId: String,
    sensorName: String,
    vitals: State<MonitorSnapshot>,
    frameClock: State<Long>,
    playheadNs: Long,
    shownWallMs: Long?,
    interrupted: Boolean,
    beepError: String?,
    onStop: (() -> Unit)?,
    locked: Boolean,
    onLock: () -> Unit,
    onLockPlaced: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    cutout: CutoutAtTop? = null,
    heightBudget: Int = Constraints.Infinity,
) {
    val snapshot = vitals.value
    val heartRate = snapshot.currentHeartRate(playheadNs)
    val device = rememberDeviceStatus()
    Layout(
        content = {
            // One node for each of TopBarPart, in its order, though a part may hold nothing.
            Box { SensorLabel(sensorId, sensorName, snapshot.connection, interrupted) }
            Box { ShownClock(device.value, shownWallMs) }
            Box { beepError?.let { BeepWarning(it) } }
            VitalsGrid(heartRate?.contact, snapshot.batteryPercentage, snapshot.dropoutsAt(playheadNs), heartRate?.lastRrMsToShow)
            HeartRateReadout(heartRate?.bpmToShow) {
                BeatHeart({ vitals.value.beats }, frameClock, Modifier.size(24.dp))
            }
            Box { DeviceBattery(device.value) }
            Row(horizontalArrangement = Arrangement.spacedBy(CONTROL_GAP)) {
                onStop?.let { StopButton(it) }
                LockButton(locked, onLock, onLockPlaced)
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val parts = TopBarPart.entries.zip(measurables).toMap()
        val side = TOP_BAR_SIDE.roundToPx()
        val gaps = TopBarGaps(TOP_BAR_GAP.roundToPx(), TOP_BAR_GROUP_GAP.roundToPx())
        // Unbounded only when the bar's own intrinsic width is asked for, which is its one row.
        val width = if (constraints.hasBoundedWidth) (constraints.maxWidth - 2 * side).coerceAtLeast(0) else Constraints.Infinity
        // Asked without measuring, since a part can be measured only once.
        val needs = parts.mapValues { (part, measurable) ->
            if (part == TopBarPart.CLOCK) measurable.minIntrinsicWidth(Constraints.Infinity) else measurable.naturalWidth()
        }

        // Where the camera reaches in from the top of the screen, the first row's parts either side of it,
        // each at the width it needs, or, where they do not fit there, every row below it (decision 0134).
        fun besideFor(rows: List<TopBarRow>) = cutout?.takeIf { constraints.hasBoundedWidth }?.let { hole ->
            topBarRowBesideCutout(rows.first(), constraints.maxWidth, side, hole, CUTOUT_GAP.roundToPx(), gaps, needs::getValue)
        }

        // How tall a plan's rows come out, asked without measuring: each part's height at the width its row
        // leaves it, as the parts are measured below, the end's first.
        fun heightOf(rows: List<TopBarRow>): Int {
            val beside = besideFor(rows)
            val tallest = rows.mapIndexed { index, row ->
                var room = (width - gaps.across(row.parts.filter { needs.getValue(it) > 0 })).coerceAtLeast(0)
                val heights = (row.end.asReversed() + row.start).map { part ->
                    val given = if (index == 0 && beside != null) needs.getValue(part) else room
                    room = (room - minOf(needs.getValue(part), room)).coerceAtLeast(0)
                    parts.getValue(part).maxIntrinsicHeight(given)
                }
                val height = heights.maxOrNull() ?: 0
                if (index == 0 && beside != null) maxOf(height, beside.bottom) else height
            }
            return tallest.sum() + if (cutout != null && beside == null) cutout.bottom else 0
        }
        // Only where told how tall it may be: its own width asked for, or no budget given, every part shows.
        val rows = if (constraints.hasBoundedWidth && heightBudget != Constraints.Infinity) {
            planTopBar(width, gaps, needs::getValue, heightBudget, ::heightOf)
        } else {
            planTopBar(width, gaps, needs::getValue)
        }
        val beside = besideFor(rows)
        val below = if (cutout != null && beside == null) cutout.bottom else 0

        // The parts against a row's end have their width before those at its start, so on a screen
        // too narrow for any plan it is the start's text that is cut, never Stop and the lock.
        val placed = rows.mapIndexed { index, row ->
            // The room the gaps take, wider ones included, held back from the start.
            var room = if (width == Constraints.Infinity) width else (width - gaps.across(row.parts.filter { needs.getValue(it) > 0 })).coerceAtLeast(0)
            fun measure(part: TopBarPart) = part to parts.getValue(part).measure(
                Constraints(maxWidth = if (index == 0 && beside != null) needs.getValue(part) else room),
            ).also {
                if (room != Constraints.Infinity) room = (room - it.width).coerceAtLeast(0)
            }
            val end = row.end.asReversed().map(::measure).asReversed()
            row.start.map(::measure) to end
        }

        // How wide the parts of a row that show are, with the gaps between them.
        fun across(row: List<Pair<TopBarPart, Placeable>>): Int {
            val shown = row.filter { it.second.width > 0 }
            return shown.sumOf { it.second.width } + gaps.across(shown.map { it.first })
        }
        val outer = if (constraints.hasBoundedWidth) constraints.maxWidth else placed.maxOf { (start, end) -> across(start + end) } + 2 * side
        val heights = placed.mapIndexed { index, (start, end) ->
            val tallest = (start + end).maxOf { it.second.height }
            // Beside the camera, the row reaches below it, so the rows after it are clear of it.
            if (index == 0 && beside != null) maxOf(tallest, beside.bottom) else tallest
        }
        layout(outer, constraints.constrainHeight(below + heights.sum())) {
            var top = below
            for ((index, rowAndHeight) in placed.zip(heights).withIndex()) {
                val (row, height) = rowAndHeight
                val (start, end) = row
                if (index == 0 && beside != null) {
                    // Each part where the plan beside the camera put it, from the left whatever the
                    // language: the monitor's bars run left to right (decision 0054).
                    for ((part, placeable) in start + end) {
                        beside.lefts[part]?.let { placeable.place(it, top + (height - placeable.height) / 2) }
                    }
                    top += height
                    continue
                }
                var left = side
                var before: TopBarPart? = null
                for ((part, placeable) in start.filter { it.second.width > 0 }) {
                    if (before != null) left += gaps.between(before, part)
                    placeable.placeRelative(left, top + (height - placeable.height) / 2)
                    left += placeable.width
                    before = part
                }
                var right = outer - side
                var after: TopBarPart? = null
                for ((part, placeable) in end.filter { it.second.width > 0 }.asReversed()) {
                    if (after != null) right -= gaps.between(part, after)
                    placeable.placeRelative(right - placeable.width, top + (height - placeable.height) / 2)
                    right -= placeable.width
                    after = part
                }
                top += height
            }
        }
    }
}

/** Where the top bar's first row goes beside the camera: each part's left edge, in px, and how far down the camera reaches. */
internal class TopBarRowBeside(val lefts: Map<TopBarPart, Int>, val bottom: Int)

/**
 * The top bar's first [row] laid out beside the camera cut-out reaching into it at [hole] ([besideCutout]),
 * in a bar [width] px wide with [side] at either end, each part at the width it [needs]: null where it does
 * not fit there.
 */
internal fun topBarRowBesideCutout(
    row: TopBarRow,
    width: Int,
    side: Int,
    hole: CutoutAtTop,
    clear: Int,
    gaps: TopBarGaps,
    needs: (TopBarPart) -> Int,
): TopBarRowBeside? {
    val start = row.start.filter { needs(it) > 0 }
    val end = row.end.filter { needs(it) > 0 }
    fun parts(group: List<TopBarPart>) = group.mapIndexed { index, part -> RowPart(needs(part), if (index == 0) 0 else gaps.between(group[index - 1], part)) }
    val between = if (start.isEmpty() || end.isEmpty()) 0 else gaps.between(start.last(), end.first())
    val lefts = besideCutout(width, side, hole, clear, parts(start), parts(end), between) ?: return null
    return TopBarRowBeside((start + end).zip(lefts).toMap(), hole.bottom)
}

/** The top bar's parts, in the order its layout is given them. */
internal enum class TopBarPart(
    /** Whether it is about now rather than the moment shown, and so stands apart at the bar's end. */
    val now: Boolean = false,
    /**
     * Whether it stays where the window is too short for the bar's every row and the chart (decision
     * `0137`): the sensor and its connection, heart rate, a warning, and Stop and the lock do; the clock,
     * the sensor's contact, battery, dropouts and last RR, and the device's battery give way.
     */
    val staysWhenShort: Boolean = true,
) {
    SENSOR,
    CLOCK(staysWhenShort = false),
    WARNINGS(now = true),
    VITALS(staysWhenShort = false),
    HEART,
    BATTERY(now = true, staysWhenShort = false),
    CONTROLS(now = true),
}

/** One of the top bar's rows: the parts from its start, and those against its end. */
internal data class TopBarRow(val start: List<TopBarPart>, val end: List<TopBarPart>) {
    /** Every part of the row, from its start to its end. */
    val parts: List<TopBarPart> get() = start + end
}

/** Between two of the top bar's parts: [usual], or [apart] between one about now and one about the moment shown. */
internal class TopBarGaps(private val usual: Int, private val apart: Int) {
    fun between(left: TopBarPart, right: TopBarPart): Int = if (left.now == right.now) usual else apart

    /** All the gaps between [parts], from the first to the last, each of which shows. */
    fun across(parts: List<TopBarPart>): Int = parts.zipWithNext { left, right -> between(left, right) }.sum()
}

/**
 * How the top bar may be laid out, from the lowest and widest to the tallest. What is about now stays at
 * a row's end, together where there is room and else one above the other. The last three give the sensor,
 * the clock, or both a row of its own, where squeezed beside the rest it would break what it says: an
 * identifier or a date and time never breaks (decisions `0132` and `0135`). The sixth and the seventh
 * split different rows of the fifth, so they never both fit where it does not, and which of the two comes
 * first matters only where no plan fits.
 */
internal val TOP_BAR_PLANS = listOf(
    listOf(
        TopBarRow(
            start = listOf(TopBarPart.SENSOR, TopBarPart.CLOCK),
            end = listOf(TopBarPart.VITALS, TopBarPart.HEART, TopBarPart.WARNINGS, TopBarPart.BATTERY, TopBarPart.CONTROLS),
        ),
    ),
    listOf(
        TopBarRow(start = listOf(TopBarPart.SENSOR, TopBarPart.CLOCK), end = listOf(TopBarPart.WARNINGS, TopBarPart.BATTERY, TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.HEART)),
    ),
    listOf(
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = listOf(TopBarPart.BATTERY, TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = listOf(TopBarPart.WARNINGS)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.HEART)),
    ),
    listOf(
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = listOf(TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = listOf(TopBarPart.WARNINGS, TopBarPart.BATTERY)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.HEART)),
    ),
    listOf(
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = listOf(TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = listOf(TopBarPart.BATTERY)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.WARNINGS)),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.HEART)),
    ),
    // The sensor on a row of its own, under Stop and the lock, where it has no room beside them: squeezed
    // there, in a window 229 dp wide, its id broke over two lines (decision 0135).
    listOf(
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = emptyList()),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = listOf(TopBarPart.BATTERY)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.WARNINGS)),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.HEART)),
    ),
    // The clock on a row of its own, and the device's battery under it, where the two have no room beside
    // each other: in a window 229 dp wide at a large text size the clock's date, squeezed beside the
    // battery, broke inside itself (decision 0132).
    listOf(
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = listOf(TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = emptyList()),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.BATTERY)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.WARNINGS)),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.HEART)),
    ),
    // Both, where neither the sensor beside Stop and the lock nor the clock beside the battery has room.
    listOf(
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.CONTROLS)),
        TopBarRow(start = listOf(TopBarPart.SENSOR), end = emptyList()),
        TopBarRow(start = listOf(TopBarPart.CLOCK), end = emptyList()),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.BATTERY)),
        TopBarRow(start = listOf(TopBarPart.VITALS), end = listOf(TopBarPart.WARNINGS)),
        TopBarRow(start = emptyList(), end = listOf(TopBarPart.HEART)),
    ),
)

/**
 * The first of [TOP_BAR_PLANS] whose rows all fit in [width], with [gaps] between parts; or, where none
 * does, the one whose rows are together the least too long, the first of those: a row too long squeezes the
 * part at its start, which breaks what it says. So the sensor or the clock goes on a row of its own only
 * where it is otherwise squeezed. [needs] gives the width each part must have, in px, 0 for one with nothing in it,
 * which takes no gap either: the clock's is with its date over its time, which is how it is short of
 * room, and every other part's is its full width.
 *
 * A fixed screen width could not choose the rows, since what they need changes with the text size,
 * the date and time the device's language writes, and which warnings show. With one row from a fixed
 * 600 dp, a US English date and time at the default text size left Stop no width at all at 650 dp
 * (`MonitorTopBarTest`).
 */
internal fun planTopBar(width: Int, gaps: TopBarGaps, needs: (TopBarPart) -> Int): List<TopBarRow> {
    // How much wider than the bar a row is, 0 where it fits.
    fun TopBarRow.tooLong(): Int {
        val shown = parts.filter { needs(it) > 0 }
        return (shown.sumOf(needs) + gaps.across(shown) - width).coerceAtLeast(0)
    }
    return TOP_BAR_PLANS.firstOrNull { rows -> rows.all { it.tooLong() == 0 } }
        ?: TOP_BAR_PLANS.minBy { rows -> rows.sumOf { it.tooLong().toLong() } }
}

/**
 * The top bar's rows as [planTopBar] plans them in [width], but where they are taller than [heightBudget]
 * px, as [heightOf] gives a plan's height: then the parts that give way in a short window go
 * ([TopBarPart.staysWhenShort]), and the rest are planned the same way, in fewer rows or lower ones, so
 * the chart keeps a row (decision `0137`); but only where that is lower, since on one row heart rate's
 * height alone sets the bar's. A fixed window height could not choose this either: what the bars around
 * the chart take changes with the width, the text size and whether the past is shown.
 */
internal fun planTopBar(
    width: Int,
    gaps: TopBarGaps,
    needs: (TopBarPart) -> Int,
    heightBudget: Int,
    heightOf: (List<TopBarRow>) -> Int,
): List<TopBarRow> {
    val every = planTopBar(width, gaps, needs)
    if (heightOf(every) <= heightBudget) return every
    val short = planTopBar(width, gaps) { part -> if (part.staysWhenShort) needs(part) else 0 }
        .map { row -> TopBarRow(row.start.filter { it.staysWhenShort }, row.end.filter { it.staysWhenShort }) }
        .filter { it.parts.isNotEmpty() }
    return if (heightOf(short) < heightOf(every)) short else every
}

/** Between the screen's sides and the bar's parts. */
private val TOP_BAR_SIDE = 12.dp

/** Between two of the bar's parts. */
private val TOP_BAR_GAP = 16.dp

/** Between what is about now and what is about the moment shown, twice the usual, so the two read as groups. */
private val TOP_BAR_GROUP_GAP = 32.dp

/** Between Stop's target and the lock's, whose circles stand further apart. */
private val CONTROL_GAP = 8.dp

/**
 * The sensor's id, without the model name every sensor shares, which its tip gives; and its connection as
 * an icon. While [interrupted], between two segments, the icon is the one Disconnected shows, in the faint
 * grey that stands back from the rest, and its tip in the secondary grey a tip can be read in: not an
 * alarm, since the app was stopped, not the sensor lost (decision `0086`).
 */
@Composable
private fun SensorLabel(sensorId: String, sensorName: String, connection: String?, interrupted: Boolean) {
    val (icon, color, state) = when {
        interrupted -> Triple(R.drawable.ic_link_lost, MonitorColors.Faint, R.string.monitor_interrupted)
        connection == RawEvents.CONNECTED -> Triple(R.drawable.ic_link_connected, MonitorColors.Ecg, R.string.monitor_connected)
        connection == RawEvents.CONNECTING -> Triple(R.drawable.ic_link_searching, MonitorColors.Warning, R.string.monitor_connecting)
        connection == RawEvents.DISCONNECTED -> Triple(R.drawable.ic_link_lost, MonitorColors.Alarm, R.string.monitor_disconnected)
        else -> Triple(R.drawable.ic_link_searching, MonitorColors.Warning, R.string.monitor_waiting)
    }
    WithTip(lines(sensorName, stringResource(state)), tint = if (interrupted) MonitorColors.Secondary else color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_sensor), contentDescription = null, tint = MonitorColors.Text, modifier = Modifier.size(18.dp))
            Text(
                sensorId,
                color = MonitorColors.Text,
                fontFamily = MonitorMono,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 4.dp, end = 6.dp),
            )
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
    }
}

/** A tip for several icons: what each says, on a line of its own. */
private fun lines(vararg tips: String): String = tips.joinToString("\n")

/**
 * The device's date, time and battery, which the hidden system status bar would otherwise show, read
 * once a second while the screen is started; with the format the clock writes any time in, [clock],
 * and the most characters that takes, [clockCells].
 */
private class DeviceReadings(val clock: SimpleDateFormat, val clockCells: Int, val status: DeviceStatusValues)

@Composable
private fun rememberDeviceStatus(): State<DeviceReadings> {
    val context = LocalContext.current
    val settings = rememberTimeSettings()
    val clock = remember(context, settings) { clockFormat(context) }
    val clockCells = remember(clock) { widestTime(clock) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // The first value, read once: as an argument it was read again at every recomposition, which each
    // new value brings, so the device's status was read twice a second rather than once.
    val initial = remember(context, clock) { DeviceReadings(clock, clockCells, readDeviceStatus(context, clock)) }
    return produceState(initial, context, clock, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = DeviceReadings(clock, clockCells, readDeviceStatus(context, clock))
                // Just after the next second starts, so the seconds change when the device's clock does.
                delay((1_000L - System.currentTimeMillis() % 1_000L).milliseconds)
            }
        }
    }
}

/**
 * The date and time of the moment shown: the device's own at live, where [shownWallMs] is null; and
 * otherwise [shownWallMs], the recording's at the playhead, with the history icon in place of the
 * clock, so a time in the past is not read as now (decision `0062`).
 */
@Composable
private fun ShownClock(device: DeviceReadings, shownWallMs: Long?) {
    val time = shownWallMs?.let { device.clock.format(Date(it)) } ?: device.status.time
    val (icon, tip, spoken) = if (shownWallMs == null) {
        Triple(R.drawable.ic_clock, R.string.tip_clock, R.string.spoken_clock)
    } else {
        Triple(R.drawable.ic_history, R.string.tip_clock_shown, R.string.spoken_clock_shown)
    }
    WithTip(tip = stringResource(tip), description = stringResource(spoken, time)) {
        IconValue(icon, time, device.clockCells, MonitorColors.Secondary, alignEnd = false)
    }
}

/** The device's battery, as it is now, with a bolt while charging and a plug while plugged in but not. */
@Composable
private fun DeviceBattery(device: DeviceReadings) {
    val status = device.status
    val level = percent(status.batteryPercentage)
    val (batteryTip, mark) = when (status.power) {
        DevicePower.BATTERY -> R.string.tip_device_battery to BatteryMark.NONE
        DevicePower.CHARGING -> R.string.tip_device_battery_charging to BatteryMark.CHARGING
        DevicePower.PLUGGED -> R.string.tip_device_battery_plugged to BatteryMark.PLUGGED
    }
    WithTip(stringResource(batteryTip, level)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconSlot { BatteryGlyph(status.batteryPercentage, mark, batteryColor(status.batteryPercentage), cutOut = MonitorColors.Background) }
            Value(level, PERCENT_CELLS, batteryColor(status.batteryPercentage), alignEnd = false)
        }
    }
}

private data class DeviceStatusValues(val time: String, val batteryPercentage: Int?, val power: DevicePower)

/**
 * How the device is powered: on its battery; plugged in and charging; or plugged in but not
 * charging, as when the battery is full or the operating system holds its level to spare it, as
 * the test phone's battery protection does.
 */
internal enum class DevicePower { BATTERY, CHARGING, PLUGGED }

/**
 * The [DevicePower] that a battery broadcast's [plugged] (`BatteryManager.EXTRA_PLUGGED`, "0 means
 * it is on battery") and [status] (`EXTRA_STATUS`) mean (SDK 37 source, read 2026-11-30).
 */
internal fun devicePower(plugged: Int, status: Int): DevicePower = when {
    plugged == 0 -> DevicePower.BATTERY
    status == BatteryManager.BATTERY_STATUS_CHARGING -> DevicePower.CHARGING
    else -> DevicePower.PLUGGED
}

/**
 * The date and the time to the second as the device is set to show them: the date in Android's own
 * short form for the user's language and region, and the time in their 12- or 24-hour choice.
 * `DateFormat.getDateFormat` gives "the date in short form according to the context's locale", and
 * `is24HourFormat` the user's clock preference (`android.text.format.DateFormat`, SDK 37 source,
 * read 2026-11-27). Seconds need a pattern of their own, since the system's time format has none.
 * Where there is no room for both on one line, the line breaks between them and nowhere else.
 */
private fun clockFormat(context: Context): SimpleDateFormat {
    val locale = context.resources.configuration.locales[0]
    val date = (DateFormat.getDateFormat(context) as? SimpleDateFormat)?.toPattern()
        ?: DateFormat.getBestDateTimePattern(locale, "yMd")
    val time = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hms" else "hms")
    return SimpleDateFormat("${date.unbroken()} ${time.unbroken()}", locale)
}

/**
 * This with every space one that a line does not break at, and that the app's font has; and without the
 * marks that a language written from right to left puts around a date's parts, which turned its order
 * round between the bar's other numbers.
 */
private fun String.unbroken(): String = withoutDirectionMarks().map { if (Character.isSpaceChar(it)) '\u00A0' else it }.joinToString("")

/** The most characters [format] takes: every month, a one- and a two-digit day, and two-digit hours. */
private fun widestTime(format: SimpleDateFormat): Int {
    val calendar = Calendar.getInstance()
    return (0..11).flatMap { month -> listOf(1, 28).flatMap { day -> listOf(10, 11, 22, 23).map { hour -> Triple(month, day, hour) } } }
        .maxOf { (month, day, hour) ->
            calendar.set(2026, month, day, hour, 59, 59)
            format.format(calendar.time).length
        }
}

/**
 * The date and time, the battery as a whole percentage, or null when the device cannot say
 * (`getIntProperty` returns `Integer.MIN_VALUE` on any error for apps targeting API 28 or later),
 * and how the device is powered.
 *
 * The power comes from the last battery broadcast, which the operating system keeps and hands to a
 * registration with no receiver, rather than from `BatteryManager.isCharging`: that is true only
 * while "the battery level is going up (or the battery is fully charged)" (SDK 37 source, read
 * 2026-11-30), so a device just plugged in, or held at a level by battery protection, showed no
 * sign of its charger on the test phone. No broadcast reads as on battery.
 */
private fun readDeviceStatus(context: Context, clock: SimpleDateFormat): DeviceStatusValues {
    val battery = context.getSystemService(BatteryManager::class.java)
    val changed = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return DeviceStatusValues(
        time = clock.format(Date()),
        batteryPercentage = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 },
        power = devicePower(
            plugged = changed?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0,
            status = changed?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN) ?: BatteryManager.BATTERY_STATUS_UNKNOWN,
        ),
    )
}

/** Shown only when the beat beep could not play: the device would not open an audio track, or it failed. */
@Composable
private fun BeepWarning(error: String) {
    WithTip(stringResource(R.string.monitor_beep_unavailable, error), tint = MonitorColors.Warning) {
        Icon(painterResource(R.drawable.ic_volume_off), contentDescription = null, tint = MonitorColors.Warning, modifier = Modifier.size(24.dp))
    }
}

/**
 * Skin contact as the sensor with OK, OFF when the sensor reports none, or a dash while unknown.
 * The recording's dropouts (decision `0064`), amber when there are any; the sensor's battery; the
 * last RR interval, a dash while there is none to show, as while the sensor reports no skin contact
 * (decision `0072`).
 */
@Composable
private fun VitalsGrid(contact: Boolean?, batteryPercentage: Int?, dropouts: Int, lastRrMs: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val (contactTip, contactWord, contactColor) = when (contact) {
            true -> Triple(R.string.monitor_contact_ok, R.string.monitor_contact_ok_short, MonitorColors.Text)
            false -> Triple(R.string.monitor_contact_none, R.string.monitor_contact_off_short, MonitorColors.Warning)
            null -> Triple(R.string.monitor_contact_unknown, R.string.monitor_no_value, MonitorColors.Faint)
        }
        WithTip(lines(stringResource(contactTip), stringResource(R.string.tip_dropouts, dropouts))) {
            Column {
                IconValue(R.drawable.ic_contact, stringResource(contactWord), CONTACT_CELLS, contactColor)
                IconValue(R.drawable.ic_gap, dropouts.toString(), DROPOUT_CELLS, if (dropouts > 0) MonitorColors.Warning else MonitorColors.Secondary)
            }
        }
        val level = percent(batteryPercentage)
        val rr = lastRrMs?.toString() ?: stringResource(R.string.monitor_no_value)
        WithTip(lines(stringResource(R.string.tip_sensor_battery, level), stringResource(R.string.tip_rr, rr))) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconSlot { BatteryGlyph(batteryPercentage, BatteryMark.SENSOR, batteryColor(batteryPercentage), cutOut = MonitorColors.Background) }
                    Value(level, PERCENT_CELLS, batteryColor(batteryPercentage))
                }
                IconValue(R.drawable.ic_rr, rr, RR_CELLS, MonitorColors.Ecg)
            }
        }
    }
}

@Composable
private fun IconValue(icon: Int, value: String, cells: Int, color: Color, alignEnd: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconSlot { Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(ICON)) }
        Value(value, cells, color, alignEnd)
    }
}

/** Every icon in the same width, centred, so the values after them start in one column. */
@Composable
private fun IconSlot(icon: @Composable () -> Unit) {
    Box(Modifier.width(ICON_SLOT), contentAlignment = Alignment.Center) { icon() }
}

/**
 * [value] in [cells] characters, so a longer or shorter value does not move what is beside it:
 * right-aligned, so numbers in a column line up, or left-aligned under a longer value above it.
 */
@Composable
private fun Value(value: String, cells: Int, color: Color, alignEnd: Boolean = true) {
    Text(
        if (alignEnd) value.inCells(cells) else value.padEnd(cells),
        color = color,
        fontFamily = MonitorMono,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 4.dp),
    )
}

/** Amber when low, at [LOW_BATTERY_PERCENTAGE]; grey otherwise. */
private fun batteryColor(percentage: Int?): Color = if (percentage != null &&
    percentage <= LOW_BATTERY_PERCENTAGE
) {
    MonitorColors.Warning
} else {
    MonitorColors.Secondary
}

@Composable
private fun percent(percentage: Int?): String =
    if (percentage == null) stringResource(R.string.monitor_no_value) else stringResource(R.string.monitor_percent, percentage)

/**
 * The heart rate, a dash while there is none to show, and [heart], which flashes at each beat. While
 * the sensor reports no skin contact there is none to show, and no beat to flash at (decision `0072`):
 * the number it reports then is not the heart's, and dimmed it still read as a heart rate.
 */
@Composable
private fun HeartRateReadout(bpm: Int?, heart: @Composable () -> Unit) {
    WithTip(
        tip = lines(stringResource(R.string.tip_hr), stringResource(R.string.tip_heart)),
        description = if (bpm == null) stringResource(R.string.spoken_heart_rate_none) else pluralStringResource(R.plurals.spoken_heart_rate, bpm, bpm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (bpm?.toString() ?: stringResource(R.string.monitor_no_value)).inCells(HEART_RATE_CELLS),
                color = MonitorColors.Ecg,
                fontSize = 44.sp,
                lineHeight = 44.sp,
                fontFamily = MonitorMono,
                fontWeight = FontWeight.Light,
            )
            // The labels sit between the number and the beat heart.
            Column(Modifier.padding(start = 6.dp, end = 4.dp)) {
                Text(stringResource(R.string.monitor_hr), color = MonitorColors.Ecg, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.monitor_bpm), color = MonitorColors.Ecg, style = MaterialTheme.typography.labelSmall)
            }
            heart()
        }
    }
}

/**
 * Asking whether to stop, from outside the monitor: the notification's Stop opens the app with
 * this set, and the monitor's stop icon shows the same question for it. It is asked about the
 * recording running then and about no other: unanswered when that one ended, it would otherwise greet
 * the next recording's monitor.
 */
object StopQuestion {
    private val mutableAskedAbout = MutableStateFlow<File?>(null)

    /** The segment being captured when the question was asked, or null once it is answered. */
    val askedAbout: StateFlow<File?> = mutableAskedAbout.asStateFlow()

    fun ask(running: CaptureState.Running) {
        mutableAskedAbout.value = running.file
    }

    fun answered() {
        mutableAskedAbout.value = null
    }

    /** Whether the question, asked about [askedAbout], is one to ask while the capture is in [state]. */
    fun isFor(state: CaptureState, askedAbout: File?): Boolean = askedAbout != null && askedAbout == (state as? CaptureState.Running)?.file
}

/**
 * Stop, after a question, so a stray tap does not end a night's recording: Cancel and Stop, as every question
 * before what cannot be undone is asked (`docs/rules/ui.md`). The question is kept as the device is turned.
 */
@Composable
private fun StopButton(onStop: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val askedAbout by StopQuestion.askedAbout.collectAsState()
    val state by Capture.state.collectAsState()
    val askedFromOutside = StopQuestion.isFor(state, askedAbout)
    val close = {
        asking = false
        StopQuestion.answered()
    }
    WithTip(stringResource(R.string.monitor_stop_tip), tint = MonitorColors.Alarm, onClick = { asking = true }) {
        Box(Modifier.size(40.dp).border(BorderStroke(1.dp, MonitorColors.Alarm), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_stop), contentDescription = null, tint = MonitorColors.Alarm, modifier = Modifier.size(20.dp))
        }
    }
    // Not once its recording has ended and the monitor gives way to Main: the question's window is over every page.
    if ((asking || askedFromOutside) && LocalPageShown.current) {
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.monitor_stop_title)) },
            text = {
                // The question has a window of its own, which would bring the status bar back.
                HideStatusBar()
                Text(stringResource(R.string.monitor_stop_body))
            },
            confirmButton = {
                DestructiveTextButton(stringResource(R.string.stop), onClick = {
                    close()
                    onStop()
                })
            },
            dismissButton = { TextActionButton(stringResource(R.string.cancel), onClick = close) },
        )
    }
}

private val ICON = 16.dp
private val ICON_SLOT = 18.dp

/** Room for 3-digit heart rates, 100%, 4-digit RR intervals in ms and 3-digit dropout counts. */
private const val HEART_RATE_CELLS = 3
private const val PERCENT_CELLS = 4
private const val RR_CELLS = 4
private const val DROPOUT_CELLS = 3
private const val CONTACT_CELLS = 3
