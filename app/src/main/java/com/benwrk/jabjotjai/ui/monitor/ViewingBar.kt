package com.benwrk.jabjotjai.ui.monitor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.NavigationIconButton
import com.benwrk.jabjotjai.ui.components.UnbrokenText
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.appBarSpacing
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The bar across the very top of the monitor while it plays back a finished recording, which has no
 * live: one of the two steel-blue bars that say the past is shown (decision `0133`, see [StateBar]), so
 * it is never taken for live (`docs/spec.md` `replay-banner`). Back, Android's back arrow, returns to the
 * recording's page. Then the page icon and PLAYBACK, and the day and time the recording started in the
 * device's formats, "Sat, 28/11/2026 22:11", which break between the day and the time where they do not
 * fit on one line, and nowhere else. If part of the recording could not be read, it says so here too,
 * whichever rows the chart shows, so the time that part would have filled never passes for a quiet one:
 * [unreadable] segments, and [unreadableLines] lines in those read, which leave a blank where nothing
 * says a gap. [cutout] is where the camera reaches into it.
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
        Started(
            day = RecordingText.weekdayDate(context, startWallMs).withoutDirectionMarks(),
            time = RecordingText.time(context, startWallMs).withoutDirectionMarks(),
            spoken = RecordingText.spokenWeekdayDateAndTime(context, startWallMs).withoutDirectionMarks(),
        )
    }
    val spoken = stringResource(R.string.spoken_playback, started.spoken)
    val unreadableNote = if (unreadable > 0) pluralStringResource(R.plurals.monitor_trend_unreadable, unreadable, unreadable) else null
    val unreadableLinesNote = if (unreadableLines > 0) pluralStringResource(R.plurals.monitor_lines_unreadable, unreadableLines, unreadableLines) else null
    StateBar(
        cutout,
        modifier,
        // Back as Material's top app bar draws its navigation icon, in its colour, and the bar's words as far
        // after it as that bar's title is. As big as every other target on the monitor's bars: Material keeps
        // 48 dp clear around an icon button, but the button itself is 40 dp.
        start = { NavigationIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick = onBack, modifier = Modifier.size(TARGET_SIZE)) },
        startGap = MaterialTheme.appBarSpacing.afterNavigation,
        middle = listOfNotNull(
            // A screen reader hears the word and the day and time in words, rather than the capitals and the
            // digits one by one, so the day and time say nothing of their own. Cleared around the words, not
            // on each, so a test still finds them where they are drawn.
            { BarTitle(R.drawable.ic_playback, R.string.monitor_playback, Modifier.clearAndSetSemantics { contentDescription = spoken }) },
            { DayAndTime(started.day, started.time, Modifier.clearAndSetSemantics { }) },
            unreadableNote?.let { note -> { BarWarning(note) } },
            unreadableLinesNote?.let { note -> { BarWarning(note) } },
        ),
    )
}

/** When a viewed recording started: its [day] and [time] as they are written, and the two as a screen reader says them. */
private class Started(val day: String, val time: String, val spoken: String)

/** Something on a steel-blue bar that could not be read, in the warning colour. */
@Composable
private fun BarWarning(note: String) {
    Text(note, color = MonitorColors.Warning, style = MaterialTheme.typography.labelSmall)
}

/**
 * Across the very top of the running recording's monitor while it shows the past, so the past is never
 * taken for live (decisions `0062` and `0133`): REPLAY, and a button that goes live, [onLive], as a tap
 * anywhere on the banner does too, the one way back to live but dragging the timeline to its end. The
 * button shows the live mark and LIVE, where it goes, and the skip-to-end icon. It says nothing of the
 * moment shown, which the top bar's clock gives, nor of how far behind live it is, which the playback
 * bar's time gives (decision `0076`). A screen reader hears the whole banner as one button, "Replay",
 * that goes to live. [cutout] is where the camera reaches into it.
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
        // drawn. Where Material's top app bar starts a title that has no navigation icon before it.
        start = {
            val spacing = MaterialTheme.appBarSpacing
            BarTitle(R.drawable.ic_history, R.string.monitor_replay, Modifier.padding(start = spacing.titleStart - spacing.edge).clearAndSetSemantics { })
        },
        end = {
            // A tonal button, by its emphasis (`docs/rules/ui.md`): the banner's one action, but not the screen's
            // main one. Its own tap goes live as the banner's does; a screen reader has the banner's. Its padding,
            // its icon's size and the space after the live mark and LIVE are Material's for a button of its
            // height with something at either end.
            FilledTonalButton(
                onClick = onLive,
                modifier = Modifier.clearAndSetSemantics { },
                shape = MaterialTheme.shapes.small,
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight, hasStartIcon = true, hasEndIcon = true),
            ) {
                val between = ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)
                LiveDot()
                Text(stringResource(R.string.playback_live), modifier = Modifier.padding(start = between))
                Icon(
                    painterResource(R.drawable.ic_go_live),
                    contentDescription = null,
                    modifier = Modifier.padding(start = between).size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight)),
                )
            }
        },
    )
}

/**
 * What a steel-blue bar says it shows, [word] in capitals after its [icon]: REPLAY after the history icon,
 * which on the monitor marks what shows the past, as the top bar's clock in the past does (decision
 * `0062`), and PLAYBACK after the page icon (decision `0133`). The icon is as big, and as far before the
 * word, as Material puts an icon before a word of the same 14 sp in a button of the bar's height, as the
 * REPLAY banner's own button does.
 */
@Composable
private fun BarTitle(@DrawableRes icon: Int, @StringRes word: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MonitorColors.Text,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight)),
        )
        Text(
            stringResource(word),
            color = MonitorColors.Text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)),
        )
    }
}

/**
 * A recording's [day] and [time] on one line, a space apart, where they fit; and otherwise the day above the
 * time, both from the same left edge, so the line breaks between them and never inside the day. Where even
 * one of them alone is wider than the room, as the day in a window 229 dp wide at the largest text size, it
 * is drawn smaller, just enough to fit whole, rather than broken (decision `0132`).
 */
@Composable
private fun DayAndTime(day: String, time: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleSmall
    // A space's width, as what two characters with one between them take beyond the two alone. A new
    // measurer comes with a new density, so it is measured again when the text size changes.
    val measurer = rememberTextMeasurer()
    val space = remember(measurer, style) { measurer.measure("0 0", style).size.width - measurer.measure("00", style).size.width }
    Layout(
        content = {
            UnbrokenText(day, style = style, color = MonitorColors.Text)
            UnbrokenText(time, style = style, color = MonitorColors.Text)
        },
        modifier = modifier,
        measurePolicy = remember(space) { DayAndTimePolicy(space) },
    )
}

/**
 * Lays out a day and a time on one line, [space] px apart, where the room is as wide as that line, and
 * otherwise the one above the other. A bar asks how narrow it can be: as wide as the wider of the two.
 */
private class DayAndTimePolicy(private val space: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val oneLine = oneLineWidth(measurables) <= constraints.maxWidth
        // Each within the room, so a room narrower than either, which a bar gives only where the window has
        // no more, draws it smaller rather than past the edge.
        val within = Constraints(maxWidth = constraints.maxWidth)
        val (day, time) = measurables.map { it.measure(within) }
        return if (oneLine) {
            val height = maxOf(day.height, time.height)
            layout(constraints.constrainWidth(day.width + space + time.width), constraints.constrainHeight(height)) {
                day.place(0, (height - day.height) / 2)
                time.place(day.width + space, (height - time.height) / 2)
            }
        } else {
            layout(constraints.constrainWidth(maxOf(day.width, time.width)), constraints.constrainHeight(day.height + time.height)) {
                day.place(0, 0)
                time.place(0, day.height)
            }
        }
    }

    private fun oneLineWidth(measurables: List<IntrinsicMeasurable>): Int =
        measurables[0].maxIntrinsicWidth(Constraints.Infinity) + space + measurables[1].maxIntrinsicWidth(Constraints.Infinity)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = oneLineWidth(measurables)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = heightAt(measurables, width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = heightAt(measurables, width)

    private fun heightAt(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        // Each as tall as one line of it at its full size: each is one word, which a room narrower than it draws
        // smaller on one line rather than breaks, where a text's own intrinsic height is that of the word broken.
        val heights = measurables.map { it.minIntrinsicHeight(Constraints.Infinity) }
        return if (oneLineWidth(measurables) <= width) heights.max() else heights.sum()
    }
}

/** The live mark: a small red dot, as on a live video stream, on the replay banner's button and in the playback bar's time at live. */
@Composable
internal fun LiveDot() {
    Box(Modifier.size(LIVE_DOT).background(MonitorColors.Alarm, CircleShape))
}

/** How big the live mark is. */
private val LIVE_DOT = 6.dp

/**
 * A steel-blue bar across the very top of the monitor, which says the past is shown (decision `0133`): the
 * viewer's, or the running recording's banner while it shows its past. [start] goes at its start and [end]
 * against its end, and the [middle]'s parts one after another between them, as [planStateBar] places them,
 * [startGap] after the start and the design system's medium step apart otherwise. Its start and its end are
 * as far in from its sides as Material's top app bar puts its navigation icon and its actions. At least
 * [TARGET_SIZE] tall, as every target on the monitor is.
 *
 * Where the camera cut-out reaches into it, at [cutout], the parts go beside the camera where they fit, so
 * long as that leaves the bar no taller than it would be below the camera (decision `0134`). Otherwise they
 * all go below the camera, and the bar's blue reaches up behind it all the same, so the bar still starts at
 * the screen's top edge.
 */
@Composable
private fun StateBar(
    cutout: CutoutAtTop?,
    modifier: Modifier,
    start: @Composable () -> Unit,
    middle: List<@Composable () -> Unit> = emptyList(),
    end: (@Composable () -> Unit)? = null,
    startGap: Dp = MaterialTheme.spacing.medium,
) {
    val edge = MaterialTheme.appBarSpacing.edge
    val between = MaterialTheme.spacing.medium
    // In the order they are read in, each its own node, though the end holds nothing.
    Layout(
        contents = listOf(start) + middle + listOf(end ?: {}),
        modifier = modifier.fillMaxWidth().background(MonitorColors.Viewing),
    ) { measurables, constraints ->
        val startPart = measurables.first().firstOrNull()
        val endPart = measurables.last().firstOrNull()
        val middleParts = measurables.subList(1, measurables.size - 1).mapNotNull { it.firstOrNull() }
        val side = edge.roundToPx()
        val gap = between.roundToPx()
        val afterStart = startGap.roundToPx()
        fun Measurable.size(): IntSize = maxIntrinsicWidth(Constraints.Infinity).let { width -> IntSize(width, minIntrinsicHeight(width)) }
        val startSize = startPart?.size() ?: IntSize.Zero
        val endSize = endPart?.size()
        val items = middleParts.map { part ->
            BarItem(part.minIntrinsicWidth(Constraints.Infinity), part.maxIntrinsicWidth(Constraints.Infinity)) { width -> part.minIntrinsicHeight(width) }
        }
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            2 * side + startSize.width + (endSize?.width?.plus(gap) ?: 0) + if (items.isEmpty()) 0 else items.sumOf { it.maxWidth + gap } - gap + afterStart
        }
        val plan = planStateBar(width, side, gap, TARGET_SIZE.roundToPx(), startSize, endSize, items, cutout, CUTOUT_GAP.roundToPx(), afterStart)

        val startPlaced = startPart?.measure(Constraints(maxWidth = startSize.width))
        val endPlaced = endPart?.measure(Constraints(maxWidth = endSize?.width ?: 0))
        val middlePlaced = middleParts.zip(plan.middle) { part, at -> part.measure(Constraints(maxWidth = at.width)) to at }
        layout(width, plan.top + plan.height) {
            // From the left whatever the language: the monitor's bars run left to right (decision 0054).
            fun centred(height: Int) = plan.top + (plan.height - height) / 2
            startPlaced?.place(plan.startLeft, centred(startPlaced.height))
            endPlaced?.place(plan.endLeft, centred(endPlaced.height))
            for ((placed, at) in middlePlaced) placed.place(at.left, at.top + (at.height - placed.height) / 2)
        }
    }
}

/**
 * A part of the middle of a [StateBar], as its plan sees it: no narrower than [minWidth] and no wider than
 * [maxWidth] px, and [heightAt] a width as tall as it is laid out that wide.
 */
internal class BarItem(val minWidth: Int, val maxWidth: Int, val heightAt: (Int) -> Int)

/** Where a [BarItem] goes: its left edge, the top of the room it is centred in and that room's height, and its width, in px. */
internal data class ItemPlace(val left: Int, val top: Int, val width: Int, val height: Int)

/** Parts laid out one after another, from the top of the stretch they are in: where each goes, and how tall they are together. */
internal class ItemFlow(val places: List<ItemPlace>, val height: Int)

/**
 * [items] one after another across a stretch from [from] to [to] px, [gap] apart: each as wide as it is at
 * most, or as the line has left, and on a line of its own, below, where the line has less left than it needs
 * at least. Each is centred in the height of its line. Null where an item needs more than a whole line, but
 * where it may be [squeezed] into one: the bar's last resort, where the window has no more room.
 */
internal fun flowItems(items: List<BarItem>, from: Int, to: Int, gap: Int, squeezed: Boolean = false): ItemFlow? {
    class Laid(val left: Int, val width: Int, val height: Int, val line: Int)
    val laid = ArrayList<Laid>(items.size)
    var line = 0
    var left = from
    for (item in items) {
        if (left > from && left + item.minWidth > to) {
            line++
            left = from
        }
        if (left + item.minWidth > to && !squeezed) return null
        val width = minOf(item.maxWidth, to - left).coerceAtLeast(0)
        laid += Laid(left, width, item.heightAt(width), line)
        left += width + gap
    }
    val lineHeights = IntArray(line + 1)
    for (part in laid) lineHeights[part.line] = maxOf(lineHeights[part.line], part.height)
    val lineTops = lineHeights.toList().runningFold(0, Int::plus)
    return ItemFlow(laid.map { ItemPlace(it.left, lineTops[it.line], it.width, lineHeights[it.line]) }, lineTops.last())
}

/** Where a [StateBar]'s parts go across it, in px, and from how far down it is laid out, over how much height. */
internal class StateBarPlan(val startLeft: Int, val endLeft: Int, val middle: List<ItemPlace>, val top: Int, val height: Int)

/**
 * Where a [StateBar]'s parts go in a bar [width] px wide: its start, of [start]'s size, [side] px in from its
 * left, its end, of [end]'s size where it has one, as far in from its right, and the [middle]'s items one
 * after another between them, [gap] px apart from each other and from the end, and [startGap] px after the
 * start. The bar is at least [least] px tall, and as tall as its parts.
 *
 * Below a camera cut-out reaching into the bar at [cutout], or with none, the middle's items follow the start
 * across to the end, on as many lines as they need.
 *
 * Beside the camera, the start and the end go where [besideCutout] puts them, kept [clear] px from it: so the
 * start moves past a camera in the left corner, and the end comes in from one in the right. Where the camera
 * splits the room between them in two, the middle's items fill the stretch left of it in their order, as many
 * as fit there, and the rest go in the stretch right of it, whichever split leaves the bar lowest, and of
 * those the one with the most on the left: so with the camera in the middle of a phone's top edge, the
 * viewer's PLAYBACK stands left of it and the day and time right of it, on two lines if need be. The bar goes
 * beside the camera only where every item fits there whole and it is then no taller than it would be below
 * the camera.
 */
internal fun planStateBar(
    width: Int,
    side: Int,
    gap: Int,
    least: Int,
    start: IntSize,
    end: IntSize?,
    middle: List<BarItem>,
    cutout: CutoutAtTop?,
    clear: Int,
    startGap: Int = gap,
): StateBarPlan {
    val partsHeight = maxOf(least, start.height, end?.height ?: 0)
    fun ItemFlow.centredIn(top: Int, height: Int) = places.map { it.copy(top = top + (height - this.height) / 2 + it.top) }

    // Below the camera, or with none: the start, then the middle across to the end, squeezed if need be.
    val below = cutout?.bottom ?: 0
    val acrossStart = side + start.width + if (start.width > 0) startGap else 0
    val acrossEnd = width - side - if (end != null) end.width + gap else 0
    val across = flowItems(middle, acrossStart, maxOf(acrossStart, acrossEnd), gap, squeezed = true)!!
    val plainHeight = maxOf(partsHeight, across.height)
    val plain = StateBarPlan(side, width - side - (end?.width ?: 0), across.centredIn(below, plainHeight), below, plainHeight)

    val beside = cutout?.let { hole ->
        val lefts = besideCutout(width, side, hole, clear, listOf(RowPart(start.width)), listOfNotNull(end?.let { RowPart(it.width) }), gap)
            ?: return@let null
        val endLeft = if (end != null) lefts[1] else width - side
        val from = lefts[0] + start.width + startGap
        val to = if (end != null) endLeft - gap else endLeft
        val flows = if (hole.right + clear <= from || hole.left - clear >= to) {
            // The camera is outside the room between the start and the end, as one in a corner is once the start has moved past it.
            listOf(flowItems(middle, from, to, gap) ?: return@let null)
        } else {
            (middle.size downTo 0).mapNotNull { leftOfIt ->
                val left = flowItems(middle.subList(0, leftOfIt), from, hole.left - clear, gap) ?: return@mapNotNull null
                val right = flowItems(middle.subList(leftOfIt, middle.size), hole.right + clear, to, gap) ?: return@mapNotNull null
                listOf(left, right)
            }.minByOrNull { split -> split.maxOf { it.height } } ?: return@let null
        }
        val height = maxOf(partsHeight, flows.maxOf { it.height }, hole.bottom)
        StateBarPlan(lefts[0], endLeft, flows.flatMap { it.centredIn(0, height) }, 0, height)
    }
    return if (beside != null && beside.height <= plain.top + plain.height) beside else plain
}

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
