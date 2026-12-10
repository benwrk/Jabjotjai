package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.waterfall
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.ViewCompat
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The camera cut-out's areas, in pixels: in the window's coordinates where the chart provides them,
 * and in a band's own coordinates inside the band (see `Band`). Empty while the chart keeps clear of
 * the cut-out, so nothing needs to move.
 */
internal val LocalCutout = compositionLocalOf { emptyList<Rect>() }

/**
 * How far [area] must move right to clear every one of the [cutout]'s areas it overlaps, with [gap]
 * to spare; zero if it overlaps none. For what sits at a band's left edge.
 */
internal fun clearanceRight(area: Rect, cutout: List<Rect>, gap: Float): Float =
    cutout.filter { it.overlaps(area) }.maxOfOrNull { it.right - area.left + gap } ?: 0f

/** As [clearanceRight], but moving left, for what sits at a band's right edge. */
internal fun clearanceLeft(area: Rect, cutout: List<Rect>, gap: Float): Float =
    cutout.filter { it.overlaps(area) }.maxOfOrNull { area.right - it.left + gap } ?: 0f

/**
 * How far a strip at [bounds] must keep in from its left and from its right edge to clear the
 * [cutout], with [gap] to spare: the camera's reach into its left half, and into its right half;
 * zero on a side the camera does not overlap.
 */
internal fun edgeClearance(bounds: Rect, cutout: List<Rect>, gap: Float): Pair<Float, Float> {
    if (bounds.isEmpty) return 0f to 0f
    val left = clearanceRight(Rect(bounds.left, bounds.top, bounds.center.x, bounds.bottom), cutout, gap)
    val right = clearanceLeft(Rect(bounds.center.x, bounds.top, bounds.right, bounds.bottom), cutout, gap)
    return left to right
}

/**
 * [content] reaching the screen's edges, but kept in from a side where the camera cut-out, in the
 * window's coordinates in [LocalCutout], overlaps it (see [edgeClearance]).
 */
@Composable
internal fun ClearOfCutout(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cutout = LocalCutout.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val (left, right) = with(LocalDensity.current) {
        edgeClearance(bounds, cutout, CUTOUT_GAP.toPx()).let { (left, right) -> left.toDp() to right.toDp() }
    }
    Box(modifier.onGloballyPositioned { bounds = it.boundsInWindow() }.absolutePadding(left = left, right = right)) {
        content()
    }
}

/**
 * Where the camera cut-out reaches into a bar from the top of the screen, as the camera in the middle of
 * a phone's top edge reaches into the bar at the top of the monitor held upright: across from [left] to
 * [right], and down to [bottom], in px of the bar's own coordinates.
 */
internal data class CutoutAtTop(val left: Int, val right: Int, val bottom: Int)

/**
 * The areas of [cutout], in the window's coordinates, that lie across the top [reach] px of a bar at
 * [bounds], where its first row is, as one [CutoutAtTop] across them all, in the bar's coordinates; null
 * where none does, as for a bar below the top of the screen or a camera on a side of it. An area need not
 * start at the screen's edge: a phone may give a punch hole's bounding rect from the screen's top edge, as
 * the test phone does, or only around the hole, as an emulated one did (decision `0134`).
 */
internal fun cutoutAtTop(bounds: Rect, cutout: List<Rect>, reach: Float): CutoutAtTop? {
    val atTop = cutout.filter { it.acrossTheTopOf(bounds, reach) }
    if (atTop.isEmpty()) return null
    return CutoutAtTop(
        left = floor(atTop.minOf { it.left } - bounds.left).toInt(),
        right = ceil(atTop.maxOf { it.right } - bounds.left).toInt(),
        bottom = ceil(atTop.maxOf { it.bottom } - bounds.top).toInt(),
    )
}

/** Whether this area of the cut-out lies across the top [reach] px of a bar at [bounds]. */
private fun Rect.acrossTheTopOf(bounds: Rect, reach: Float): Boolean =
    !bounds.isEmpty && top < bounds.top + reach && bottom > bounds.top && left < bounds.right && right > bounds.left

/** One of the parts of a row of a bar laid out beside the cut-out: [width] px wide, [gapBefore] px after the part before it. */
internal data class RowPart(val width: Int, val gapBefore: Int = 0)

/**
 * Where each part of a row of a bar [width] px wide goes, beside a camera cut-out that reaches into the row
 * at [hole], kept [clear] px from it, with [side] px left at either end of the row. The [start] parts go one
 * after another from the row's start, and the [end] parts likewise from its end inwards, and a part that
 * would reach the hole moves on past it: so with the camera in the middle the two go either side of it, and
 * with it in a corner the row starts past it. The two keep [between] px apart, or the hole apart.
 *
 * @return the left edge of each part, the start's then the end's; null where they do not all fit, when the
 *   bar is to start below the cut-out instead
 */
internal fun besideCutout(width: Int, side: Int, hole: CutoutAtTop, clear: Int, start: List<RowPart>, end: List<RowPart>, between: Int): List<Int>? {
    val from = hole.left - clear
    val to = hole.right + clear
    fun overlaps(left: Int, right: Int) = left < to && right > from
    val starts = ArrayList<Int>(start.size)
    var startRight = side
    start.forEachIndexed { index, part ->
        var left = if (index == 0) startRight else startRight + part.gapBefore
        if (overlaps(left, left + part.width)) left = maxOf(left, to)
        starts += left
        startRight = left + part.width
    }
    val ends = IntArray(end.size)
    var endLeft = width - side
    for (index in end.indices.reversed()) {
        if (index < end.lastIndex) endLeft -= end[index + 1].gapBefore
        var left = endLeft - end[index].width
        if (overlaps(left, endLeft)) left = minOf(endLeft, from) - end[index].width
        ends[index] = left
        endLeft = left
    }
    val apart = start.isEmpty() || end.isEmpty() || startRight + between <= endLeft || (startRight <= from && endLeft >= to)
    return if (startRight <= width - side && endLeft >= side && apart) starts + ends.toList() else null
}

/**
 * [content], a bar that lays itself out beside the camera cut-out where the cut-out lies across the top of
 * it, where its first row is, at least [TARGET_SIZE] tall, given as a [CutoutAtTop] in its own coordinates,
 * or null where it does not; and kept in from a side where any other area of the cut-out overlaps it, as
 * [ClearOfCutout] keeps a bar. Its parts are then never under the camera, while what it draws behind them,
 * its background, may be.
 */
@Composable
internal fun BesideCutout(modifier: Modifier = Modifier, content: @Composable (CutoutAtTop?) -> Unit) {
    val cutout = LocalCutout.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val reach = with(density) { TARGET_SIZE.toPx() }
    val atTop = cutout.filter { it.acrossTheTopOf(bounds, reach) }
    val (left, right) = edgeClearance(bounds, cutout - atTop.toSet(), with(density) { CUTOUT_GAP.toPx() })
    Box(
        modifier.onGloballyPositioned {
            bounds = it.boundsInWindow()
        }.absolutePadding(left = with(density) { left.toDp() }, right = with(density) { right.toDp() }),
    ) {
        content(cutoutAtTop(Rect(bounds.left + left, bounds.top, bounds.right - right, bounds.bottom), atTop, reach))
    }
}

/**
 * The curved edges of a waterfall screen, as areas of the window: [sides], a strip down its left and one down
 * its right, each as wide as the curve reaches in; and [top], a strip across its top, as on such a screen held
 * on its side. The bottom's is kept clear of by the padding every screen has there.
 */
internal class WaterfallEdges(val sides: List<Rect>, val top: Rect?)

/**
 * The [WaterfallEdges] of a window [width] by [height] px whose curved edges reach [left], [top] and [right]
 * px in from its sides ([WindowInsets.waterfall]); none on a side whose inset is 0. No bounding rect gives
 * them, the platform documenting that "there is no bounding rectangle for waterfall cutout since it just
 * represents the curved areas of the display but not the non-functional areas", and that apps "should be
 * careful when showing UI and handling touch input in those insets because the curve may impair legibility
 * and can frequently lead to unintended touch inputs" (`DisplayCutout`, developer.android.com/reference/android/view/DisplayCutout,
 * read 2026-12-10). So text and targets keep clear of them as of a camera, and the traces may pass into them
 * (decision `0134`).
 */
internal fun waterfallEdges(width: Float, height: Float, left: Float, top: Float, right: Float): WaterfallEdges = WaterfallEdges(
    sides = listOfNotNull(
        Rect(0f, 0f, left, height).takeIf { left > 0f },
        Rect(width - right, 0f, width, height).takeIf { right > 0f },
    ),
    top = Rect(0f, 0f, width, top).takeIf { top > 0f },
)

/**
 * The window's [WaterfallEdges] as the operating system reports its curved edges now
 * ([WindowInsets.waterfall]), read again as they change, as on rotation; none on a screen without them.
 */
@Composable
internal fun rememberWaterfallInWindow(): WaterfallEdges {
    val density = LocalDensity.current
    val insets = WindowInsets.waterfall
    val window = LocalWindowInfo.current.containerSize
    val left = insets.getLeft(density, LayoutDirection.Ltr)
    val top = insets.getTop(density)
    val right = insets.getRight(density, LayoutDirection.Ltr)
    return remember(window, left, top, right) {
        waterfallEdges(window.width.toFloat(), window.height.toFloat(), left.toFloat(), top.toFloat(), right.toFloat())
    }
}

/**
 * The camera cut-out's areas as the operating system reports them now
 * (`DisplayCutout.getBoundingRects`); empty where there is none. They are documented as areas of
 * the display; the monitor's window fills the display, so they are its window coordinates too.
 */
@Composable
internal fun rememberCutoutInWindow(): List<Rect> {
    val view = LocalView.current
    val density = LocalDensity.current
    // Read so that this runs again when the cut-out's insets change, as they do on rotation.
    val insets = WindowInsets.displayCutout
    val sides = listOf(
        insets.getLeft(density, LayoutDirection.Ltr),
        insets.getTop(density),
        insets.getRight(density, LayoutDirection.Ltr),
        insets.getBottom(density),
    )
    return remember(view, sides) {
        ViewCompat.getRootWindowInsets(view)?.displayCutout?.boundingRects.orEmpty().map { it.toComposeRect() }
    }
}
