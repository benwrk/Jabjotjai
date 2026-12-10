package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * The bar across the very top of the monitor while it plays back a finished recording, naming it by
 * the day and time it started in the device's formats ("Viewing Sat, 28/11/2026 22:11"), so it is
 * never taken for live (`docs/spec.md` 0.8 item 11): one of the two steel-blue bars that say the past
 * is shown (see [StateBar]). Back, Android's back arrow, returns to the recording's page. If part of
 * the recording could not be read, it says so here too, whichever rows the chart shows, so the time
 * that part would have filled never passes for a quiet one: [unreadable] segments, and
 * [unreadableLines] lines in those read, which leave a blank where nothing says a gap. What does not
 * fit beside Back on one line takes another. [cutout] is where the camera reaches into it.
 */
@Composable
internal fun ViewingBar(
    startWallMs: Long,
    unreadable: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    unreadableLines: Int = 0,
    cutout: CutoutAtTop? = null,
) {
    val context = LocalContext.current
    val timeSettings = rememberTimeSettings()
    val started = remember(context, startWallMs, timeSettings) {
        // Without the marks that would turn the date round in the monitor's left-to-right line (see MonitorText).
        RecordingText.weekdayDateAndTime(context, startWallMs).withoutDirectionMarks()
    }
    val title = stringResource(R.string.monitor_viewing, started)
    StateBar(
        cutout,
        modifier,
        // As big as every other target on the monitor's bars: Material keeps 48 dp clear around an icon
        // button, but the button itself is 40 dp.
        start = { IconActionButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick = onBack, modifier = Modifier.size(TARGET_SIZE)) },
        middle = {
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.padding(end = STATE_BAR_GAP), verticalAlignment = Alignment.CenterVertically) {
                    PastIcon()
                    Text(title, color = MonitorColors.Text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = PAST_ICON_GAP))
                }
                if (unreadable > 0) {
                    Text(
                        pluralStringResource(R.plurals.monitor_trend_unreadable, unreadable, unreadable),
                        color = MonitorColors.Warning,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(end = STATE_BAR_GAP),
                    )
                }
                if (unreadableLines > 0) {
                    Text(
                        pluralStringResource(R.plurals.monitor_lines_unreadable, unreadableLines, unreadableLines),
                        color = MonitorColors.Warning,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(end = STATE_BAR_GAP),
                    )
                }
            }
        },
    )
}

/**
 * Across the very top of the running recording's monitor while it shows the past, so the past is never
 * taken for live (decisions `0062` and `0133`): REPLAY, and a button that goes live, [onLive], as a tap
 * anywhere on the banner does too. The button shows the playback bar's red dot and LIVE, where it goes,
 * and the skip-to-end icon. It says nothing of the moment shown, which the top bar's clock gives, nor of
 * how far behind live it is, which the playback bar's time gives (decision `0076`). A screen reader hears
 * the whole banner as one button, "Replay", that goes to live. [cutout] is where the camera reaches into it.
 */
@Composable
internal fun ReplayBanner(onLive: () -> Unit, modifier: Modifier = Modifier, cutout: CutoutAtTop? = null) {
    val spoken = stringResource(R.string.spoken_replay)
    StateBar(
        cutout,
        modifier
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.playback_go_live), onClick = onLive)
            .semantics { contentDescription = spoken },
        // Said by the description, so a screen reader hears "Replay" rather than the capitals, and what a tap
        // does by its label. Cleared around the words, not on each, so a test still finds them where they are
        // drawn.
        start = {
            Row(Modifier.padding(start = STATE_BAR_GAP - STATE_BAR_SIDE).clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
                PastIcon()
                Text(
                    stringResource(R.string.monitor_replay),
                    color = MonitorColors.Text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = PAST_ICON_GAP),
                )
            }
        },
        end = {
            // A tonal button, by its emphasis (`docs/rules/ui.md`): the banner's one action, but not the screen's
            // main one. Its own tap goes live as the banner's does; a screen reader has the banner's.
            FilledTonalButton(
                onClick = onLive,
                modifier = Modifier.clearAndSetSemantics { },
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(start = 12.dp, end = 8.dp),
            ) {
                Box(Modifier.size(LIVE_DOT).background(MonitorColors.Alarm, CircleShape))
                Text(stringResource(R.string.playback_live), modifier = Modifier.padding(start = 6.dp))
                Icon(painterResource(R.drawable.ic_go_live), contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(20.dp))
            }
        },
    )
}

/** Material's history icon, which on the monitor marks what shows the past, as the top bar's clock in the past does (decision `0062`). */
@Composable
private fun PastIcon() {
    Icon(painterResource(R.drawable.ic_history), contentDescription = null, tint = MonitorColors.Text, modifier = Modifier.size(20.dp))
}

/**
 * A steel-blue bar across the very top of the monitor, which says the past is shown (decision `0133`): the
 * viewer's, or the running recording's banner while it shows its past. [start] goes at its start and [end]
 * against its end, and [middle], where given, takes the room between them, in as many lines as it needs.
 * At least [TARGET_SIZE] tall, as every target on the monitor is.
 *
 * Where the camera cut-out reaches into it, at [cutout], the start and the end go beside the camera as
 * [besideCutout] places them, and the middle in the wider of the stretches either side of it, so long as
 * that leaves the bar no taller than it would be below the camera (decision `0134`). Otherwise they all go
 * below the camera, and the bar's blue reaches up behind it all the same, so the bar still starts at the
 * screen's top edge.
 */
@Composable
private fun StateBar(
    cutout: CutoutAtTop?,
    modifier: Modifier,
    start: @Composable () -> Unit,
    middle: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    Layout(
        contents = listOf(start, middle ?: {}, end ?: {}),
        modifier = modifier.fillMaxWidth().background(MonitorColors.Viewing),
    ) { (startMeasurables, middleMeasurables, endMeasurables), constraints ->
        val startPart = startMeasurables.firstOrNull()
        val middlePart = middleMeasurables.firstOrNull()
        val endPart = endMeasurables.firstOrNull()
        val side = STATE_BAR_SIDE.roundToPx()
        val gap = STATE_BAR_GAP.roundToPx()
        val tall = TARGET_SIZE.roundToPx()
        val startWidth = startPart?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val endWidth = endPart?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            2 * side + startWidth + endWidth + 2 * gap + (middlePart?.maxIntrinsicWidth(Constraints.Infinity) ?: 0)
        }

        // How tall the parts are with the middle [middleWidth] wide.
        fun contentHeight(middleWidth: Int): Int = maxOf(
            tall,
            startPart?.minIntrinsicHeight(startWidth) ?: 0,
            endPart?.minIntrinsicHeight(endWidth) ?: 0,
            middlePart?.minIntrinsicHeight(middleWidth) ?: 0,
        )

        // Below the camera, or with none: the start, then the middle across to the end.
        val below = cutout?.bottom ?: 0
        val acrossStart = side + startWidth + if (startWidth > 0) gap else 0
        val acrossEnd = width - side - endWidth - if (endWidth > 0) gap else 0
        val acrossWidth = (acrossEnd - acrossStart).coerceAtLeast(0)
        val plain = StateBarPlan(side, width - side - endWidth, acrossStart, acrossWidth, below, contentHeight(acrossWidth))
        val beside = cutout?.let { hole ->
            val clear = CUTOUT_GAP.roundToPx()
            val lefts = besideCutout(width, side, hole, clear, listOf(RowPart(startWidth)), listOfNotNull(RowPart(endWidth).takeIf { endWidth > 0 }), gap)
                ?: return@let null
            val endLeft = if (endWidth > 0) lefts[1] else width - side
            val from = lefts[0] + startWidth + if (startWidth > 0) gap else 0
            val to = endLeft - if (endWidth > 0) gap else 0
            // The camera splits the room between the start and the end in two, unless it is outside it.
            val stretches = if (hole.right + clear <= from || hole.left - clear >= to) {
                listOf(from to to)
            } else {
                listOf(from to hole.left - clear, hole.right + clear to to)
            }
            val (middleLeft, middleRight) = stretches.maxBy { it.second - it.first }
            val middleWidth = (middleRight - middleLeft).coerceAtLeast(0)
            if (middlePart != null && middleWidth < middlePart.minIntrinsicWidth(Constraints.Infinity)) return@let null
            StateBarPlan(lefts[0], endLeft, middleLeft, middleWidth, 0, maxOf(contentHeight(middleWidth), hole.bottom))
        }
        val plan = if (beside != null && beside.height <= plain.top + plain.height) beside else plain

        val startPlaced = startPart?.measure(Constraints(maxWidth = startWidth))
        // As wide as its room, so what it holds can stand at either end of it.
        val middlePlaced = middlePart?.measure(Constraints.fixedWidth(plan.middleWidth))
        val endPlaced = endPart?.measure(Constraints(maxWidth = endWidth))
        layout(width, plan.top + plan.height) {
            // From the left whatever the language: the monitor's bars run left to right (decision 0054).
            fun centred(height: Int) = plan.top + (plan.height - height) / 2
            startPlaced?.place(plan.startLeft, centred(startPlaced.height))
            middlePlaced?.place(plan.middleLeft, centred(middlePlaced.height))
            endPlaced?.place(plan.endLeft, centred(endPlaced.height))
        }
    }
}

/** Where a [StateBar]'s parts go across it, in px, and from how far down it is laid out, over how much height. */
private class StateBarPlan(val startLeft: Int, val endLeft: Int, val middleLeft: Int, val middleWidth: Int, val top: Int, val height: Int)

/** Between the screen's sides and a state bar's start and end, which are icon buttons or a button with room of its own. */
private val STATE_BAR_SIDE = 4.dp

/** Between a state bar's parts. */
private val STATE_BAR_GAP = 12.dp

/** Between the history icon and the words it marks. */
private val PAST_ICON_GAP = 8.dp

/** The live mark, as the playback bar draws it beside LIVE. */
private val LIVE_DOT = 6.dp

/**
 * How far reading a finished recording's segments has got, before it can be shown: a bar and a
 * percentage, on a backing of its own, since it is drawn over the chart and may fall on a row's label.
 */
@Composable
internal fun ViewingProgress(fraction: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.background(MonitorColors.Background, RoundedCornerShape(8.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.monitor_viewing_reading, (fraction * 100).toInt()),
            color = MonitorColors.Secondary,
            style = MaterialTheme.typography.labelMedium,
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.padding(top = 6.dp).width(240.dp),
            color = MonitorColors.Text,
            trackColor = MonitorColors.Divider,
        )
    }
}
