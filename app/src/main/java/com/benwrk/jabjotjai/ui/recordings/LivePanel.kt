package com.benwrk.jabjotjai.ui.recordings

import android.content.res.Resources
import android.util.Log
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.LiveReading
import com.benwrk.jabjotjai.capture.NotificationContent
import com.benwrk.jabjotjai.monitor.dropoutGoingOnAt
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.FrameHoles
import com.benwrk.jabjotjai.raw.FrameStamps
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.BatteryGlyph
import com.benwrk.jabjotjai.ui.components.BatteryMark
import com.benwrk.jabjotjai.ui.components.ChooseSensorIcon
import com.benwrk.jabjotjai.ui.components.LOW_BATTERY_PERCENTAGE
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SENSOR_MARK
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.Tooltipped
import com.benwrk.jabjotjai.ui.components.Unavailable
import com.benwrk.jabjotjai.ui.components.appendSensor
import com.benwrk.jabjotjai.ui.components.greyedIf
import com.benwrk.jabjotjai.ui.components.heardAs
import com.benwrk.jabjotjai.ui.components.rememberFrameClock
import com.benwrk.jabjotjai.ui.components.rememberSecondsClock
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.withSensor
import com.benwrk.jabjotjai.ui.monitor.BeatHeart
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.liveStyle
import com.benwrk.jabjotjai.ui.theme.signalColors
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.CancellationException
import java.io.File
import kotlin.math.abs

/**
 * The running recording on Main (`docs/spec.md` `running-card`): as a list row
 * has it, when it started, with a red mark that flashes before it, and for how long, and its sensor,
 * size and what it lost, with a chevron at the top right for the monitor a tap opens; then a strip
 * of the last seconds of ECG from edge to edge; and under it the connection, the dropouts, the
 * sensor's battery and skin contact as the monitor shows them, judged stale as the notification's
 * are ([NotificationContent]), with the heart rate at the row's end and the monitor's heart after
 * it, lit at each beat. Until the sensor has sent anything, the strip's and the readings' place says
 * that the recording waits for it, and what to do (decision `0052`); and so it does whenever the
 * device's Bluetooth is off, saying to turn it on (decision `0061`). Which streams have sent nothing
 * for a minute it says in amber with what it lost (decision `0078`). A tap opens the monitor, as a
 * row's does. It is there to be glanced at: it shows what is current or nothing, so a heart rate gone
 * stale is a dash, never the last number, and so is one the sensor reports without skin contact
 * (decision `0072`).
 */
@Composable
internal fun RunningPanel(running: CaptureState.Running, recording: Recording?, live: LiveReading, onOpenMonitor: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spacing = MaterialTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    // Read here, so the card is composed again each second: the length, the size and the readings.
    val nowMonoNs by rememberSecondsClock()
    // The space left as the capture service last looked, so the card and the notification agree.
    val freeSpace by Capture.freeSpace.collectAsState()
    val content = NotificationContent.of(live.snapshot, nowMonoNs, readFailed = live.readError != null, screenOn = true, freeBytes = freeSpace)
    val tail = rememberRunningTail(running.file)
    val frameClock = rememberFrameClock()
    // The strip runs from edge to edge of the card, and only the text and readings are inset.
    Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = spacing.medium), onClick = onOpenMonitor) {
        val inset = Modifier.padding(horizontal = spacing.medium)
        Row(inset, verticalAlignment = Alignment.CenterVertically) {
            // A row's title, as RecordingRow lays it out.
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(spacing.large)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.small)) {
                    LiveMark(stringResource(R.string.main_live_mark))
                    if (recording != null) Text(RecordingText.time(context, recording.startWallMs))
                }
                if (recording != null) {
                    val lengthMs = (System.currentTimeMillis() - recording.startWallMs).coerceAtLeast(0)
                    val spoken = Durations.spoken(resources, lengthMs)
                    // As wide as the longest a length is written, so whether the title takes a second
                    // line does not change as the recording grows. It counts up as it is watched, so it
                    // keeps its zeros and does not shorten for a second at each whole minute.
                    val room =
                        widestOf(LocalTextStyle.current, Durations.counting(resources, LONGEST_MINUTES_MS), Durations.counting(resources, LONGEST_HOURS_MS))
                    Text(
                        Durations.counting(resources, lengthMs),
                        color = secondary,
                        modifier = Modifier.widthIn(min = room).semantics { contentDescription = spoken },
                    )
                }
            }
            // Says where a tap leads; the card itself is what is tapped, so it is not heard apart.
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = secondary)
        }
        val (first, lost, spoken) = runningDetails(running, recording, live.dropouts(nowMonoNs), live.snapshot.dropoutGoingOnAt(nowMonoNs), content, tail.bytes)
        // Heard as one, as a row's details are.
        Column(inset.clearAndSetSemantics { contentDescription = spoken }) {
            Text(first, color = secondary, style = MaterialTheme.typography.bodySmall, inlineContent = sensorInlineContent(secondary))
            lost?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Box(contentAlignment = Alignment.Center) {
            // Kept in their place, unseen and unheard, while the recording waits for its sensor, so the
            // card holds still as they come (`docs/spec.md` `running-card`).
            Column(if (content.readingsGiveWay) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier) {
                LiveEcgStrip(tail, frameClock, Modifier.padding(vertical = spacing.medium))
                RunningReadings(content, beats = { live.snapshot.beats }, frameClock, inset)
            }
            if (content.readingsGiveWay) {
                Text(stringResource(content.inPlaceOfReadings), color = MaterialTheme.clinicalColors.warning, textAlign = TextAlign.Center, modifier = inset)
            }
        }
    }
}

/**
 * Main's start while nothing records (`docs/spec.md` `start-button-group`): a connected button group, large,
 * in place of a card. Its wide part starts a recording with the sensor to start with, named by its
 * icon and id ("New recording with ⦿ A1B2C3D4"); its narrow part opens the picker to choose another,
 * drawn as the sensor's mark with a cog, the setting of which sensor to use, at the size of an icon
 * beside text, and named "Use another sensor" when held and to a screen reader. Both take the app's
 * own button shape, rounded as every other button is. New recording is filled as the [main] action;
 * while it is [unavailable], as it is while the offer to resume shows (`offer-answered-first`), it is greyed and
 * its tap explains why. The narrow part is always tonal and available, as choosing a sensor is never
 * the main action and starts nothing. Where they meet, the corners are the theme's extra small, so
 * the two read as one control. With no sensor known there is none to name, so New recording alone
 * opens the picker, tonal unless it is the [main] action.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StartButtons(lastSensor: Sensor?, onStartWith: (Sensor) -> Unit, onScan: () -> Unit, main: Boolean, unavailable: Unavailable? = null) {
    val height = ButtonDefaults.LargeContainerHeight
    // Material's large button height, with the title style and the app's own padding rather than the
    // large button's: its larger type wrapped "New recording with ⦿ A1B2C3D4" past the button's edge.
    val textStyle = MaterialTheme.typography.titleMedium
    val padding = PaddingValues(horizontal = MaterialTheme.spacing.large)
    val colors = if (main) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    val outer = MaterialTheme.shapes.small
    val inner = MaterialTheme.shapes.extraSmall
    if (lastSensor == null) {
        Button(
            onClick = onScan,
            shapes = ButtonShapes(outer, outer),
            modifier = Modifier.fillMaxWidth().height(height),
            colors = colors,
            contentPadding = padding,
        ) { Text(stringResource(R.string.main_start), style = textStyle) }
        return
    }
    val name = SensorName.of(lastSensor.name)
    val start = withSensor(stringResource(R.string.main_start_with, SENSOR_MARK), name, name.spokenKind(stringResource(R.string.sensor_spoken)))
    val leading = outer.copy(topEnd = inner.topEnd, bottomEnd = inner.bottomEnd)
    val trailing = outer.copy(topStart = inner.topStart, bottomStart = inner.bottomStart)
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        Button(
            onClick = unavailable?.explain ?: { onStartWith(lastSensor) },
            shapes = ButtonShapes(leading, leading),
            modifier = Modifier.weight(1f).fillMaxHeight().heardAs(unavailable),
            colors = colors.greyedIf(unavailable),
            contentPadding = padding,
        ) { Text(start, style = textStyle, inlineContent = sensorInlineContent(), textAlign = TextAlign.Center) }
        val another = stringResource(R.string.main_another_sensor)
        // Tonal whatever New recording is: choosing a sensor is never the main action.
        val anotherColors = ButtonDefaults.filledTonalButtonColors()
        Tooltipped(another) {
            Button(
                onClick = onScan,
                shapes = ButtonShapes(trailing, trailing),
                // A square, so the split between its two parts is plainly unequal.
                modifier = Modifier.fillMaxHeight().width(height).semantics { contentDescription = another },
                colors = anotherColors,
                contentPadding = padding,
            ) { ChooseSensorIcon(behind = anotherColors.containerColor, modifier = Modifier.size(ButtonDefaults.MediumIconSize)) }
        }
    }
}

/**
 * The running recording's details, as a row's are but for how it ended (`docs/spec.md`
 * `running-card`): its sensor and its size on one line, which never wraps, so the size growing does not move
 * the card; and, in amber, which streams have been missing for a minute (decision `0078`), what it
 * lost as a row words it ([runningLostParts]), its [dropouts] as the capture service's reader has read
 * them, [dropoutGoingOn] while one is, and a file that cannot be read, on a line of its own under it,
 * or no line while there is nothing to say. With them, how a screen reader says the whole. Its
 * connection is the first of the [Readings]. The size is that of its earlier segments and of the
 * running one as far as [runningBytes], once read, so it grows as the recording does.
 */
@Composable
private fun runningDetails(
    running: CaptureState.Running,
    recording: Recording?,
    dropouts: RecordingDropouts,
    dropoutGoingOn: Boolean,
    content: NotificationContent,
    runningBytes: Long?,
): Triple<AnnotatedString, AnnotatedString?, String> {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clinical = MaterialTheme.clinicalColors
    val size = recording?.let {
        val (runningSegment, earlier) = it.segments.partition { segment -> segment.file == running.file }
        RecordingText.size(context, earlier.sumOf { segment -> segment.bytes } + (runningBytes ?: runningSegment.sumOf { segment -> segment.bytes }))
    }

    // Which streams are missing now (decision `0078`), what it lost, written by [lostOf], a file that
    // cannot be read, a technical fault, and the space left once it runs low (`docs/spec.md`
    // `space-warning`): each in amber, a warning (docs/rules/ui.md, decision `0043`).
    fun lost(lostOf: (Recording) -> List<String>): List<Pair<String, Color>> = buildList {
        content.missingText(context)?.let { add(it to clinical.warning) }
        if (recording != null) addAll(lostOf(recording).map { it to clinical.warning })
        if (content.readFailed) add(resources.getString(R.string.capture_notification_read_error) to clinical.warning)
        content.spaceLeftText(context)?.let { add(it to clinical.warning) }
    }

    val sensor = SensorName.of(running.sensorName)
    val first = buildAnnotatedString {
        appendSensor(sensor, sensor.spokenKind(resources.getString(R.string.sensor_spoken)))
        if (size != null) append(" · $size")
    }
    val second = lost { runningLostParts(resources, it, dropouts, dropoutGoingOn) }.takeIf { it.isNotEmpty() }?.let { parts ->
        buildAnnotatedString {
            parts.forEachIndexed { index, (text, colour) ->
                if (index > 0) append(" · ")
                withStyle(SpanStyle(color = colour)) { append(text) }
            }
        }
    }
    val lostSpoken = lost { lostParts(resources, it, dropouts) { ms -> Durations.spoken(resources, ms) } }.map { it.first }
    val spoken = (listOfNotNull(running.sensorName, size) + lostSpoken).joinToString(", ")
    return Triple(first, second, spoken)
}

/**
 * What the running [recording] lost, as its card writes it: as a row words it ([lostParts]), each
 * length as a length that is over, without the zeros at its end ("15m"), but for the dropouts' while
 * one [dropoutGoingOn]: that one counts up as it is watched, so it keeps them ("15m00s") and does not
 * shorten for a second at each whole minute (`docs/rules/ui.md`). The interruptions are all over.
 */
internal fun runningLostParts(resources: Resources, recording: Recording, dropouts: RecordingDropouts, dropoutGoingOn: Boolean): List<String> =
    lostParts(
        resources,
        recording,
        dropouts,
        dropoutsLength = if (dropoutGoingOn) { ms -> Durations.counting(resources, ms) } else null,
    ) { ms -> Durations.short(resources, ms) }

/**
 * The running recording's card's readings under its strip: the [Readings], then the heart rate and the
 * monitor's heart, lit at each of its [beats] the beep sounds.
 */
@Composable
internal fun RunningReadings(content: NotificationContent, beats: () -> List<Long>, frameClock: State<Long>, modifier: Modifier = Modifier) {
    val spacing = MaterialTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Readings(content, Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.extraSmall)) {
            // As wide as three digits, to the right, so nothing moves from 99 to 100.
            val room = widestOf(LocalTextStyle.current, WIDEST_BPM.toString())
            val spokenRate =
                content.bpm?.let { stringResource(R.string.capture_notification_hr, it) } ?: stringResource(R.string.main_live_hr_unknown)
            // A dash while there is none to show, as while the sensor reports no skin contact
            // (decision `0072`), with OFF beside the contact's icon.
            Text(
                content.bpm?.toString() ?: stringResource(R.string.monitor_no_value),
                color = if (content.bpm == null) secondary else MaterialTheme.signalColors.heartRate,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = room).semantics { contentDescription = spokenRate },
            )
            BeatHeart(
                beats = beats,
                nowMonoNs = frameClock,
                modifier = Modifier.size(MaterialTheme.liveStyle.readingIcon),
                color = MaterialTheme.signalColors.heartRate,
            )
        }
    }
}

/**
 * The connection, with the monitor's Bluetooth icons in its colours: green while connected, amber
 * while connecting and red once lost. The dropouts, amber when there are any; the sensor's
 * battery, amber when low; and skin contact, amber when the sensor reports none and a dash while
 * unknown: each with the monitor's icon, and said in words to a screen reader.
 */
@Composable
private fun Readings(content: NotificationContent, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val warning = MaterialTheme.clinicalColors.warning
    val iconSize = Modifier.size(MaterialTheme.liveStyle.readingIcon)
    val noValue = stringResource(R.string.monitor_no_value)
    // Onto another line where they do not all fit on one: squeezed into one, as in a window 229 dp wide,
    // the battery broke into "90" and "%", and OK was drawn over it (decision `0135`).
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val (linkIcon, linkColour) = when (content.connection) {
            RawEvents.CONNECTED -> R.drawable.ic_link_connected to MaterialTheme.liveStyle.connectedColour
            RawEvents.DISCONNECTED -> R.drawable.ic_link_lost to MaterialTheme.clinicalColors.alarm
            else -> R.drawable.ic_link_searching to warning
        }
        Reading(value = null, content.connectionText(resources), linkColour) {
            Icon(painterResource(linkIcon), contentDescription = null, tint = it, modifier = iconSize)
        }
        val dropoutsColour = if (content.dropouts > 0) warning else secondary
        Reading(content.dropouts.toString(), content.dropoutsText(resources), dropoutsColour, widest = WIDEST_DROPOUTS) {
            Icon(painterResource(R.drawable.ic_gap), contentDescription = null, tint = it, modifier = iconSize)
        }
        val battery = content.batteryPercentage
        val level = battery?.let { resources.getString(R.string.main_live_percentage, it) } ?: noValue
        val batteryColour = if (battery != null && battery <= LOW_BATTERY_PERCENTAGE) warning else secondary
        val cutOut = MaterialTheme.colorScheme.surfaceContainer
        Reading(
            level,
            resources.getString(R.string.tip_sensor_battery, level),
            batteryColour,
            widest = resources.getString(R.string.main_live_percentage, 100),
        ) {
            BatteryGlyph(battery, BatteryMark.SENSOR, it, cutOut)
        }
        val (said, contactColour) = when (content.contact) {
            true -> R.string.monitor_contact_ok to secondary
            false -> R.string.monitor_contact_none to warning
            null -> R.string.monitor_contact_unknown to secondary
        }
        Reading(content.contactText(resources), stringResource(said), contactColour) {
            Icon(painterResource(R.drawable.ic_contact), contentDescription = null, tint = it, modifier = iconSize)
        }
    }
}

/**
 * One reading: [icon], drawn in [colour], then [value] where it has one, in room for [widest] so
 * the readings after it stay put as it changes; heard as [spoken].
 */
@Composable
private fun Reading(value: String?, spoken: String, colour: Color, widest: String? = null, icon: @Composable (Color) -> Unit) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
    ) {
        Box(Modifier.size(MaterialTheme.liveStyle.readingIcon), contentAlignment = Alignment.Center) { icon(colour) }
        if (value != null) {
            val style = MaterialTheme.typography.bodySmall
            val room = widest?.let { widestOf(style, it) } ?: 0.dp
            Text(value, color = colour, style = style, modifier = Modifier.widthIn(min = room))
        }
    }
}

/**
 * The live mark: a red dot that flashes, on and dim, as the monitor's LIVE does on a live stream;
 * heard as [spoken], since the card is read as one.
 */
@Composable
private fun LiveMark(spoken: String) {
    val style = MaterialTheme.liveStyle
    val period = style.markPeriodMs
    val alpha by rememberInfiniteTransition(label = "live mark").animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = period
                1f at 0
                1f at period / 2 - 1
                style.markDimAlpha at period / 2
                style.markDimAlpha at period - 1
            },
        ),
        label = "live mark alpha",
    )
    Box(
        Modifier.size(style.markSize)
            .graphicsLayer { this.alpha = alpha }
            .background(style.markColour, CircleShape)
            .semantics { contentDescription = spoken },
    )
}

/**
 * What the card reads from the running segment's raw file as it grows, as the monitor reads it
 * (`AGENTS.md`, "Live is a reader tailing the raw file"): its ECG for the strip, and where its
 * newest complete line ends, which is the file's size but for a line still being written. Plain
 * fields rather than Compose state, so a line arriving redraws nothing by itself: the strip reads
 * them as it draws each frame, and the details as the card is composed each second.
 */
private class RunningTail {
    val ecg = EcgTail()
    var bytes: Long? = null
    var failed = false
}

/**
 * Reads [file] into a [RunningTail] from near its end, only while the screen is started:
 * `repeatOnLifecycle` cancels the reading when the app goes to the background and starts it again
 * when it comes back, so a card left open behind another app costs nothing overnight.
 */
@Composable
private fun rememberRunningTail(file: File): RunningTail {
    val lifecycleOwner = LocalLifecycleOwner.current
    val tail = remember(file) { RunningTail() }
    LaunchedEffect(tail, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            tail.failed = false
            try {
                RawReader(file).follow(RawReader.Start.NearEnd(TAIL_START_BYTES)).collect { line ->
                    // A raw line ends in a single newline byte.
                    tail.bytes = line.offset + line.text.encodeToByteArray().size + 1
                    if (line.type != RecordType.ECG) return@collect
                    val record = (line.decoded as? RawLine.Record)?.record as? EcgRecord ?: return@collect
                    tail.ecg.add(record)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cannot read the running recording for Main", e)
                tail.failed = true
            }
        }
    }
    return tail
}

/**
 * The last [EcgTail.SPAN_NS] of [tail]'s ECG, drawn about a second behind its newest sample so it
 * moves evenly between the sensor's frames. It never draws what it does not have: where samples are
 * missing the trace breaks rather than being joined, and when frames stop arriving, or the file
 * cannot be read, the strip is left empty, never a flat line that would read as a quiet heart. A
 * screen reader skips it: the heart rate under it is the reading.
 */
@Composable
private fun LiveEcgStrip(tail: RunningTail, frameClock: State<Long>, modifier: Modifier = Modifier) {
    val style = MaterialTheme.liveStyle
    val colour = MaterialTheme.signalColors.ecg
    Canvas(modifier.fillMaxWidth().height(style.stripHeight).clearAndSetSemantics {}) {
        if (tail.failed) return@Canvas
        // Read here, in the drawing alone, so each display frame draws the strip again without
        // composing the card again.
        val runs = tail.ecg.runsAt(frameClock.value) ?: return@Canvas
        val (start, low, high) = runs.frame
        val span = (high - low).coerceAtLeast(EcgTail.LEAST_SPAN_UV.toFloat())
        val middle = (high + low) / 2f
        val stroke = Stroke(width = style.stripStroke.toPx(), join = StrokeJoin.Round)
        for (run in runs.runs) {
            val path = Path()
            run.forEachIndexed { i, (tNs, uV) ->
                val x = (tNs - start).toFloat() / EcgTail.SPAN_NS * size.width
                val y = size.height / 2f - (uV - middle) / span * size.height * HEIGHT_USED
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, colour, style = stroke)
        }
    }
}

/**
 * The running segment's newest ECG samples, as they arrive, for Main's strip: kept for a little
 * more than the [SPAN_NS] it shows, with when the newest frame arrived on the device's monotonic
 * clock, so the strip can be drawn about [DELAY_NS] behind it and move evenly between frames.
 */
internal class EcgTail {

    private val times = ArrayDeque<Long>()
    private val values = ArrayDeque<Int>()

    /** Whether each sample held is the first after a hole in the stream, where the trace breaks. */
    private val afterHole = ArrayDeque<Boolean>()
    private var newestArrivalNs: Long? = null

    /** The stream's sample period as learned so far, and the last stamp of the frame before, to find holes by. */
    private var periodNs: Long? = null
    private var lastTNs: Long? = null

    /** What [runsAt] last drew, which the next drawing moves on from. */
    private var shown: Shown? = null

    private class Shown(val atNs: Long, val endNs: Long, val lowUv: Float, val highUv: Float)

    /**
     * Takes [record]'s samples, and forgets those too old to be drawn. A record that starts no
     * later than the newest sample held is the file read again from further back, as when reading
     * starts again after the app was away, or the sensor's clock gone back: the tail starts again
     * from it, rather than draw a line back in time.
     *
     * A frame after a hole, whole frames the stream lost while connected, is found as the monitor finds
     * it, by the period the stream had before it ([FrameHoles], decision `0126`): its samples are placed
     * as they were taken, contiguous up to its own timestamp ([FrameHoles.retimed]), rather than spread
     * back over the hole as the SDK stamped them, and the trace breaks before it.
     */
    fun add(record: EcgRecord) {
        val first = record.tNs.firstOrNull() ?: return
        if (times.isNotEmpty() && first <= times.last()) {
            times.clear()
            values.clear()
            afterHole.clear()
            shown = null
            lastTNs = null
        }
        val stamps = FrameStamps.of(record.tNs)
        val hole = FrameHoles.holeBefore(stamps, periodNs)
        periodNs = FrameHoles.periodAfter(periodNs, stamps, lastTNs)
        lastTNs = record.tNs.last()
        val tNs = hole?.let { FrameHoles.retimed(record.tNs, it) } ?: record.tNs
        for (i in tNs.indices) {
            times.addLast(tNs[i])
            values.addLast(record.uV[i])
            afterHole.addLast(hole != null && i == 0)
        }
        newestArrivalNs = record.monoNs
        val newest = times.last()
        while (times.first() < newest - KEEP_NS) {
            times.removeFirst()
            values.removeFirst()
            afterHole.removeFirst()
        }
    }

    /**
     * What to draw at [nowNs] on the monotonic clock: the samples of the [SPAN_NS] ending about
     * [DELAY_NS] behind the newest, in runs that break at each hole in the stream (see [add]) and
     * wherever two samples are further apart than [MAX_STEP_NS]; or null if nothing has arrived for
     * [STALE_NS], or there is nothing to draw.
     *
     * The newest sample plus the time since its frame arrived, less the delay, is where the strip's
     * end belongs, but frames arrive unevenly: on the test phone that sum moved by 22 ms from one
     * frame to the next on average and by up to 83 ms (512 frames, 2026-12-01), so drawn there the
     * strip jumped back and forth twice a second. So the end moves on by the time since the last
     * drawing, as a clock does, a little faster or slower to close on where it belongs, by at most
     * [MAX_STEER] of its pace, and never back; it jumps only when it is more than [SNAP_NS] out, as
     * after a gap. The height follows the samples in view the same way: it widens at once for a
     * larger beat, and narrows over about [NARROW_NS] once one has passed.
     */
    fun runsAt(nowNs: Long): Runs? {
        val arrival = newestArrivalNs ?: return null
        val newest = times.lastOrNull() ?: return null
        if (nowNs - arrival > STALE_NS) {
            shown = null
            return null
        }
        val target = minOf(newest, newest + (nowNs - arrival) - DELAY_NS)
        val last = shown?.takeIf { nowNs >= it.atNs && abs(target - it.endNs) <= SNAP_NS }
        val elapsedNs = last?.let { nowNs - it.atNs } ?: 0L
        val end = if (last == null) {
            target
        } else {
            val off = target - (last.endNs + elapsedNs)
            val steer = (off.toDouble() * elapsedNs / STEER_NS).toLong()
            val most = (elapsedNs * MAX_STEER).toLong()
            minOf(newest, last.endNs + elapsedNs + steer.coerceIn(-most, most))
        }
        val start = end - SPAN_NS
        val runs = mutableListOf<List<Pair<Long, Int>>>()
        var run = mutableListOf<Pair<Long, Int>>()
        var low = Int.MAX_VALUE
        var high = Int.MIN_VALUE
        for (i in times.indices) {
            val t = times[i]
            if (t < start || t > end) continue
            if (run.isNotEmpty() && (afterHole[i] || t - run.last().first > MAX_STEP_NS)) {
                runs += run
                run = mutableListOf()
            }
            run += t to values[i]
            low = minOf(low, values[i])
            high = maxOf(high, values[i])
        }
        if (run.isNotEmpty()) runs += run
        if (runs.isEmpty()) return null
        val narrow = if (last == null) 1f else (elapsedNs.toFloat() / NARROW_NS).coerceIn(0f, 1f)
        val shownLow = if (last == null) low.toFloat() else minOf(low.toFloat(), last.lowUv + (low - last.lowUv) * narrow)
        val shownHigh = if (last == null) high.toFloat() else maxOf(high.toFloat(), last.highUv + (high - last.highUv) * narrow)
        shown = Shown(nowNs, end, shownLow, shownHigh)
        return Runs(runs, Frame(start, shownLow, shownHigh))
    }

    /** Where the strip starts in the sensor's time, and the lowest and highest values it is drawn for, in µV. */
    data class Frame(val startNs: Long, val lowUv: Float, val highUv: Float)

    /** The runs of samples to draw, each unbroken, and the strip's [frame]. */
    data class Runs(val runs: List<List<Pair<Long, Int>>>, val frame: Frame)

    companion object {
        const val SPAN_NS = 4_000_000_000L
        const val DELAY_NS = 1_000_000_000L
        const val KEEP_NS = SPAN_NS + DELAY_NS + 1_000_000_000L
        const val STALE_NS = 3_000_000_000L

        /**
         * Well over one ECG sample at the H10's 130 Hz: a longer step is time not recorded that is no hole
         * [FrameHoles] finds, as across a disconnection, after which the SDK stamps the first frame afresh.
         */
        const val MAX_STEP_NS = 50_000_000L

        /** The least height of the strip in µV, so the flat stretch between beats is not blown up into noise. */
        const val LEAST_SPAN_UV = 1_000

        /** How far the strip's end may be from where it belongs before it jumps there. */
        const val SNAP_NS = 1_000_000_000L

        /** The time over which the strip's end closes on where it belongs, at most [MAX_STEER] faster or slower. */
        const val STEER_NS = 2_000_000_000L
        const val MAX_STEER = 0.1

        /** About how long the strip takes to narrow to the samples in view once a larger beat has passed. */
        const val NARROW_NS = 1_000_000_000L
    }
}

/**
 * The width the widest of [samples] takes in [style], measured once: room kept for a value that
 * changes, so nothing beside it moves as it does.
 */
@Composable
private fun widestOf(style: TextStyle, vararg samples: String): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val texts = samples.toList()
    return remember(style, texts, density) {
        with(density) { texts.maxOf { measurer.measure(it, style).size.width }.toDp() }
    }
}

/** The longest a length is written in minutes and in hours, "59m59s" and "23h59m59s": the room the card keeps for it. */
private const val LONGEST_MINUTES_MS = 3_599_000L
private const val LONGEST_HOURS_MS = 86_399_000L

/** A heart rate of three digits, the most the card keeps room for. */
private const val WIDEST_BPM = 888

/** Two digits of dropout count, the room the card keeps for it. */
private const val WIDEST_DROPOUTS = "88"

/** About the last few seconds of a running raw file, where the card starts reading. */
private const val TAIL_START_BYTES = 64L * 1024

/** The share of the strip's height a trace from its lowest to its highest value takes. */
private const val HEIGHT_USED = 0.9f

private const val TAG = "LivePanel"
