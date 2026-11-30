package com.benwrk.jabjotjai.ui.monitor

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.currentHeartRate
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import com.benwrk.jabjotjai.ui.theme.inCells
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

/**
 * The one bar above the full-width waveforms, standing in for the system status bar the monitor
 * hides: the sensor's id and connection, the device's time and battery, warnings, the sensor's
 * contact, battery, gaps and last RR interval, heart rate with the beat heart, Stop, which asks
 * first, and Lock (see [LockButton]). Every icon says what it is when tapped or held. Where it does
 * not fit on one row it takes two (see [planTopBar]). Numbers are in a monospaced face, as on a
 * bedside monitor, so they do not shift as they change.
 *
 * For the running recording the connection is always as it is now; the vitals are at the playhead.
 * A finished recording being played back has no now: its connection is at the playhead too, and
 * there is no Stop.
 *
 * @param live the running recording as it is now, or null for a finished one
 * @param playheadNs the playhead, on the recording's clock, for whether heart rate is still current
 * @param beepError why the beat beep stopped, or null while it works or is off
 * @param onStop stops the running recording; null for a finished one, which shows no Stop
 * @param locked whether the monitor is locked; [onLockPlaced] says where the lock is in the window
 */
@Composable
fun MonitorTopBar(
    sensorId: String,
    sensorName: String,
    live: MonitorSnapshot?,
    vitals: State<MonitorSnapshot>,
    frameClock: State<Long>,
    playheadNs: Long,
    beepError: String?,
    onStop: (() -> Unit)?,
    locked: Boolean,
    onLock: () -> Unit,
    onLockPlaced: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = vitals.value
    val heartRate = snapshot.currentHeartRate(playheadNs)
    val start: @Composable () -> Unit = {
        SensorLabel(sensorId, sensorName, (live ?: snapshot).connection)
        DeviceStatus()
    }
    val warnings: @Composable () -> Unit = {
        BatteryOptimisationWarning()
        beepError?.let { BeepWarning(it) }
    }
    val vitalsGrid: @Composable () -> Unit = {
        VitalsGrid(heartRate?.contact, snapshot.batteryPercentage, snapshot.gaps, heartRate?.lastRrMs)
    }
    val heart: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeartRateReadout(heartRate?.bpm)
            WithTip(stringResource(R.string.tip_heart), Modifier.padding(start = 4.dp)) {
                BeatHeart({ vitals.value.beats }, frameClock, Modifier.size(24.dp))
            }
        }
    }
    val spacing = Arrangement.spacedBy(TOP_BAR_GAP)
    val controls: @Composable () -> Unit = {
        onStop?.let { StopButton(it) }
        LockButton(locked, onLock, onLockPlaced)
    }
    // Each part is one node, however many it holds or none, so the layout finds them in this order.
    Layout(
        content = {
            Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) { start() }
            Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) { warnings() }
            Box { vitalsGrid() }
            Box { heart() }
            Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) { controls() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val (startPart, warningsPart, vitalsPart, heartPart, controlsPart) = measurables
        val side = TOP_BAR_SIDE.roundToPx()
        val edge = TOP_BAR_EDGE.roundToPx()
        val gap = TOP_BAR_GAP.roundToPx()

        // A width each part needs to stay on one line, asked without measuring it, since a part can
        // be measured only once.
        fun Measurable.natural() = maxIntrinsicWidth(Constraints.Infinity)
        // Unbounded only when the bar's own intrinsic width is asked for, which is its one row.
        val plan = planTopBar(
            width = if (constraints.hasBoundedWidth) (constraints.maxWidth - 2 * side).coerceAtLeast(0) else Constraints.Infinity,
            gap = gap,
            start = startPart.natural(),
            warnings = warningsPart.natural(),
            vitals = vitalsPart.natural(),
            heart = heartPart.natural(),
            controls = controlsPart.natural(),
        )

        fun Measurable.within(width: Int) = measure(Constraints(maxWidth = width))
        val all = plan.width
        val start = startPart.within(plan.startRoom)
        val warnings = warningsPart.within(all)
        val vitals = vitalsPart.within(plan.vitalsRoom)
        val heart = heartPart.within(all)
        val controls = controlsPart.within(all)
        val outer = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            2 * side +
                listOf(start, warnings, vitals, heart, controls).filter { it.width > 0 }.let { shown -> shown.sumOf { it.width } + gap * (shown.size - 1) }
        }

        // From the right edge leftwards, each after a gap from the last, skipping a part with nothing in it.
        fun Placeable.PlacementScope.fromRight(parts: List<Placeable>, top: Int, height: Int) {
            var right = outer - side
            for (part in parts.filter { it.width > 0 }) {
                right -= part.width
                part.placeRelative(right, top + (height - part.height) / 2)
                right -= gap
            }
        }
        if (plan.oneRow) {
            val height = maxOf(start.height, warnings.height, vitals.height, heart.height, controls.height)
            layout(outer, constraints.constrainHeight(height + 2 * edge)) {
                start.placeRelative(side, edge + (height - start.height) / 2)
                fromRight(listOf(controls, heart, vitals, warnings), edge, height)
            }
        } else {
            val first = maxOf(start.height, warnings.height, controls.height)
            val second = maxOf(vitals.height, heart.height)
            val secondTop = first + 3 * edge
            layout(outer, constraints.constrainHeight(first + second + 4 * edge)) {
                start.placeRelative(side, edge + (first - start.height) / 2)
                fromRight(listOf(controls, warnings), edge, first)
                vitals.placeRelative(side, secondTop + (second - vitals.height) / 2)
                fromRight(listOf(heart), secondTop, second)
            }
        }
    }
}

/**
 * Where the top bar's parts go, from the widths they need on one line, in px: on one row if all of
 * them fit in [width] with a [gap] between each, and otherwise on two, the start, the warnings and
 * the controls above, the vitals and heart rate below.
 *
 * The parts are given their room in order of what must stay whole. On two rows the warnings and
 * Stop and the lock are given theirs before the start, and heart rate before the vitals, so only
 * the start's text and the vitals can be short of room: they then wrap onto more lines rather than
 * being cut off or running under the controls. A fixed screen width could not choose the rows,
 * since what one row needs changes with the text size, the date and time the device's language
 * writes, and which warnings show. With one row from a fixed 600 dp, a US English date and time at
 * the default text size left Stop no width at all at 650 dp (`MonitorTopBarTest`).
 *
 * @param warnings 0 while no warning shows, when it takes no gap either
 * @return [TopBarPlan.startRoom] and [TopBarPlan.vitalsRoom], the widths those may take
 */
internal fun planTopBar(width: Int, gap: Int, start: Int, warnings: Int, vitals: Int, heart: Int, controls: Int): TopBarPlan {
    fun row(vararg parts: Int): Int {
        val shown = parts.filter { it > 0 }
        return shown.sum() + gap * (shown.size - 1).coerceAtLeast(0)
    }
    if (row(start, warnings, vitals, heart, controls) <= width) return TopBarPlan(oneRow = true, width = width, startRoom = width, vitalsRoom = width)
    val beside = row(warnings, controls)
    return TopBarPlan(
        oneRow = false,
        width = width,
        startRoom = (width - beside - if (beside > 0) gap else 0).coerceAtLeast(0),
        vitalsRoom = (width - heart - if (heart > 0) gap else 0).coerceAtLeast(0),
    )
}

/** How [planTopBar] lays out the top bar; every width is in px, within the bar's side padding. */
internal data class TopBarPlan(val oneRow: Boolean, val width: Int, val startRoom: Int, val vitalsRoom: Int)

/** Between the screen's sides and the bar's parts. */
private val TOP_BAR_SIDE = 12.dp

/** Above and below each of the bar's rows. */
private val TOP_BAR_EDGE = 2.dp

/** Between two of the bar's parts, and between the items within one. */
private val TOP_BAR_GAP = 16.dp

/** The sensor's id, without the model name every sensor shares, which its tip gives; and its connection as an icon. */
@Composable
private fun SensorLabel(sensorId: String, sensorName: String, connection: String?) {
    val (icon, color, state) = when (connection) {
        RawEvents.CONNECTED -> Triple(R.drawable.ic_link_connected, MonitorColors.Ecg, R.string.monitor_connected)
        RawEvents.CONNECTING -> Triple(R.drawable.ic_link_searching, MonitorColors.Warning, R.string.monitor_connecting)
        RawEvents.DISCONNECTED -> Triple(R.drawable.ic_link_lost, MonitorColors.Alarm, R.string.monitor_disconnected)
        else -> Triple(R.drawable.ic_link_searching, MonitorColors.Warning, R.string.monitor_waiting)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        WithTip(sensorName) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_sensor), contentDescription = null, tint = MonitorColors.Text, modifier = Modifier.size(18.dp))
                Text(
                    sensorId,
                    color = MonitorColors.Text,
                    fontFamily = MonitorMono,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        WithTip(stringResource(state), Modifier.padding(start = 6.dp), tint = color) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
    }
}

/** The device's date, time and battery, which the hidden system status bar would otherwise show. */
@Composable
private fun DeviceStatus() {
    val context = LocalContext.current
    val clock = remember(context) { clockFormat(context) }
    val clockCells = remember(clock) { widestTime(clock) }
    val status by produceState(readDeviceStatus(context, clock), context, clock) {
        while (true) {
            value = readDeviceStatus(context, clock)
            // Just after the next second starts, so the seconds change when the device's clock does.
            delay((1_000L - System.currentTimeMillis() % 1_000L).milliseconds)
        }
    }
    Column {
        WithTip(stringResource(R.string.tip_clock)) {
            IconValue(R.drawable.ic_clock, status.time, clockCells, MonitorColors.Secondary)
        }
        val level = percent(status.batteryPercentage)
        val (tip, mark) = when (status.power) {
            DevicePower.BATTERY -> R.string.tip_device_battery to BatteryMark.NONE
            DevicePower.CHARGING -> R.string.tip_device_battery_charging to BatteryMark.CHARGING
            DevicePower.PLUGGED -> R.string.tip_device_battery_plugged to BatteryMark.PLUGGED
        }
        WithTip(stringResource(tip, level)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconSlot { BatteryGlyph(status.batteryPercentage, mark, batteryColor(status.batteryPercentage)) }
                Value(level, PERCENT_CELLS, batteryColor(status.batteryPercentage), alignEnd = false)
            }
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
 */
private fun clockFormat(context: Context): SimpleDateFormat {
    val locale = context.resources.configuration.locales[0]
    val date = (DateFormat.getDateFormat(context) as? SimpleDateFormat)?.toPattern()
        ?: DateFormat.getBestDateTimePattern(locale, "yMd")
    val time = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hms" else "hms")
    return SimpleDateFormat("$date $time", locale)
}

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

/**
 * Shown only while battery optimisation is on, which may refuse the restart that resumes a
 * recording the operating system stopped (decision `0013`). A tap asks it to let the app run
 * unrestricted (decision `0017`) and a long press explains why. It is looked at again whenever the
 * monitor comes back on screen, so it goes once that has been allowed.
 */
@Composable
private fun BatteryOptimisationWarning() {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var optimised by remember { mutableStateOf(!power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleResumeEffect(power) {
        optimised = !power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    if (!optimised) return
    WithTip(
        stringResource(R.string.monitor_battery_optimised_detail),
        tint = MonitorColors.Warning,
        onClick = { askToRunUnrestricted(context) },
    ) {
        Icon(
            painterResource(R.drawable.ic_battery_alert),
            contentDescription = stringResource(R.string.monitor_battery_optimised),
            tint = MonitorColors.Warning,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Opens the operating system's request to let this app ignore battery optimisation, a dialog the
 * `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission allows (`Settings` in the SDK 37 source, read
 * 2026-11-28). Where a device does not offer it, the list of apps and their battery optimisation
 * opens instead. Lint's BatteryLife says the request goes against Google Play's policy on acceptable
 * uses; the app is not distributed on Google Play, and decision `0017` chose this request.
 */
@SuppressLint("BatteryLife")
private fun askToRunUnrestricted(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
    try {
        context.startActivity(request)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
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
 * The gap count, amber when there are any; the sensor's battery; the last RR interval.
 */
@Composable
private fun VitalsGrid(contact: Boolean?, batteryPercentage: Int?, gaps: Int, lastRrMs: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            val (contactTip, contactWord, contactColor) = when (contact) {
                true -> Triple(R.string.monitor_contact_ok, R.string.monitor_contact_ok_short, MonitorColors.Text)
                false -> Triple(R.string.monitor_contact_none, R.string.monitor_contact_off_short, MonitorColors.Warning)
                null -> Triple(R.string.monitor_contact_unknown, R.string.monitor_no_value, DARK)
            }
            WithTip(stringResource(contactTip)) {
                IconValue(R.drawable.ic_contact, stringResource(contactWord), CONTACT_CELLS, contactColor)
            }
            val gapColor = if (gaps > 0) MonitorColors.Warning else MonitorColors.Secondary
            WithTip(stringResource(R.string.tip_gaps, gaps)) {
                IconValue(R.drawable.ic_gap, gaps.toString(), GAP_CELLS, gapColor)
            }
        }
        Column {
            val level = percent(batteryPercentage)
            WithTip(stringResource(R.string.tip_sensor_battery, level)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconSlot { BatteryGlyph(batteryPercentage, BatteryMark.SENSOR, batteryColor(batteryPercentage)) }
                    Value(level, PERCENT_CELLS, batteryColor(batteryPercentage))
                }
            }
            val rr = lastRrMs?.toString() ?: stringResource(R.string.monitor_no_value)
            WithTip(stringResource(R.string.tip_rr, rr)) {
                IconValue(R.drawable.ic_rr, rr, RR_CELLS, MonitorColors.Ecg)
            }
        }
    }
}

@Composable
private fun IconValue(icon: Int, value: String, cells: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconSlot { Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(ICON)) }
        Value(value, cells, color)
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

/** What a battery glyph carries inside it, to tell the device's from the sensor's. */
private enum class BatteryMark { NONE, CHARGING, PLUGGED, SENSOR }

/**
 * A battery on its side, filled to [percentage] from the left as the system status bar draws it,
 * carrying [mark]: the sensor's has the sensor icon in it; the device's a bolt while charging, and
 * a plug while plugged in but not charging. The mark is cut out of the fill once that reaches past
 * the middle, and drawn in the battery's colour before then, so it shows either way.
 */
@Composable
private fun BatteryGlyph(percentage: Int?, mark: BatteryMark, color: Color) {
    val sensor = painterResource(R.drawable.ic_sensor)
    Canvas(Modifier.size(width = 18.dp, height = 10.dp)) {
        val width = size.width
        val height = size.height
        val stroke = 1.dp.toPx()
        val body = Size(width * 0.9f, height)
        val level = (percentage ?: 0).coerceIn(0, 100)
        drawRect(color, Offset(body.width, height * 0.3f), Size(width - body.width, height * 0.4f))
        drawRoundRect(color, Offset.Zero, body, CornerRadius(1.5.dp.toPx()), style = Stroke(stroke))
        drawRect(color, Offset(stroke, stroke), Size((body.width - 2 * stroke) * level / 100f, height - 2 * stroke))
        val centre = Offset(body.width / 2, height / 2)
        val markColor = if (level >= 50) MonitorColors.Background else color
        when (mark) {
            BatteryMark.NONE -> Unit
            BatteryMark.CHARGING -> {
                val bolt = Path().apply {
                    moveTo(centre.x + height * 0.15f, height * 0.1f)
                    lineTo(centre.x - height * 0.28f, height * 0.56f)
                    lineTo(centre.x, height * 0.56f)
                    lineTo(centre.x - height * 0.15f, height * 0.9f)
                    lineTo(centre.x + height * 0.28f, height * 0.44f)
                    lineTo(centre.x, height * 0.44f)
                    close()
                }
                drawPath(bolt, markColor)
            }

            BatteryMark.PLUGGED -> {
                // A plug on its side, prongs to the right and its cord to the left.
                val unit = height
                drawRect(markColor, Offset(centre.x - unit * 0.22f, centre.y - unit * 0.24f), Size(unit * 0.34f, unit * 0.48f))
                for (prongTop in listOf(-0.17f, 0.07f)) {
                    drawRect(markColor, Offset(centre.x + unit * 0.12f, centre.y + unit * prongTop), Size(unit * 0.24f, unit * 0.1f))
                }
                drawRect(markColor, Offset(centre.x - unit * 0.4f, centre.y - unit * 0.05f), Size(unit * 0.18f, unit * 0.1f))
            }

            BatteryMark.SENSOR -> {
                // A square as tall as the battery, named so; the IDE's UnnecessaryVariable would inline it.
                @Suppress("UnnecessaryVariable")
                val side = height
                translate(left = centre.x - side / 2, top = centre.y - side / 2) {
                    with(sensor) { draw(Size(side, side), colorFilter = ColorFilter.tint(markColor)) }
                }
            }
        }
    }
}

/**
 * Amber when low, from the level at which the status bar warns. On the test phone that is 15 %:
 * the framework's `config_lowBatteryWarningLevel`, with no overlay replacing it (`cmd overlay
 * lookup`), and with the phone on battery and its level set with `dumpsys battery set level`, One
 * UI's status bar turned its battery red at 15, not at 16 (Galaxy S25, One UI 9.0, 2026-12-01).
 */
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

@Composable
private fun HeartRateReadout(bpm: Int?) {
    WithTip(stringResource(R.string.tip_hr)) {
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
            Column(Modifier.padding(start = 6.dp)) {
                Text(stringResource(R.string.monitor_hr), color = MonitorColors.Ecg, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.monitor_bpm), color = MonitorColors.Ecg, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * Asking whether to stop, from outside the monitor: the notification's Stop opens the app with
 * this set, and the monitor's stop icon shows the same question for it.
 */
object StopQuestion {
    private val mutableAsked = MutableStateFlow(false)
    val asked: StateFlow<Boolean> = mutableAsked.asStateFlow()

    fun ask() {
        mutableAsked.value = true
    }

    fun answered() {
        mutableAsked.value = false
    }
}

/** Stop, after a question, so a stray tap does not end a night's recording. */
@Composable
private fun StopButton(onStop: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val askedFromOutside by StopQuestion.asked.collectAsState()
    val close = {
        asking = false
        StopQuestion.answered()
    }
    WithTip(stringResource(R.string.monitor_stop_tip), tint = MonitorColors.Alarm, onClick = { asking = true }) {
        Box(Modifier.size(40.dp).border(BorderStroke(1.dp, MonitorColors.Alarm), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_stop), contentDescription = null, tint = MonitorColors.Alarm, modifier = Modifier.size(20.dp))
        }
    }
    if (asking || askedFromOutside) {
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.monitor_stop_title)) },
            text = {
                // The question has a window of its own, which would bring the status bar back.
                HideStatusBar()
                Text(stringResource(R.string.monitor_stop_body))
            },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    onStop()
                }) { Text(stringResource(R.string.stop), color = MonitorColors.Alarm) }
            },
            dismissButton = {
                TextButton(onClick = close) { Text(stringResource(R.string.monitor_stop_keep)) }
            },
        )
    }
}

private val ICON = 16.dp
private val ICON_SLOT = 18.dp

/** An icon that is off: there, so the grid keeps its shape, but barely visible. */
private val DARK = Color(0xFF3A3A3A)

private const val LOW_BATTERY_PERCENTAGE = 15

/** Room for 3-digit heart rates, 100%, 4-digit RR intervals in ms and 3-digit gap counts. */
private const val HEART_RATE_CELLS = 3
private const val PERCENT_CELLS = 4
private const val RR_CELLS = 4
private const val GAP_CELLS = 3
private const val CONTACT_CELLS = 3
