package com.benwrk.jabjotjai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * A gallery-style fast scroller for the list [state] drives, drawn at the end edge over it: a thumb
 * that shows while the list moves and for [HIDE_AFTER] after, at the same fraction of the track as
 * the list is scrolled through its items. Dragged, it moves the list to the item at that fraction
 * and shows a bubble beside it with [labelAt] for that item, such as the day it belongs to.
 *
 * Material 3 Compose 1.5.0 has only a scrollbar that cannot be dragged (`nonInteractiveScrollbar`,
 * whose documentation says it "cannot be interacted with to scroll the component"; read
 * 2026-11-30), so this is the app's own. Only the thumb takes touches, and only while it shows, so
 * the buttons at the end of each row stay reachable. A screen reader scrolls the list itself, so
 * the thumb is not offered to it.
 */
@Composable
fun FastScroller(state: LazyListState, labelAt: (index: Int) -> String?, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    // While dragging, the thumb follows the finger rather than the list, which moves a whole item
    // at a time and would make it jump.
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val scrollable by remember { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    val moving = state.isScrollInProgress || dragging
    LaunchedEffect(moving) {
        if (moving) {
            shown = true
        } else {
            delay(HIDE_AFTER)
            shown = false
        }
    }
    val listFraction by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            val offsetFraction = if (first == null || first.size == 0) 0f else -first.offset.toFloat() / first.size
            thumbFraction(state.firstVisibleItemIndex, offsetFraction, info.totalItemsCount, info.visibleItemsInfo.size)
        }
    }
    // The item a drag points at: the list's layout is read here, so the bubble is recomposed when the
    // item changes rather than on every frame the list moves.
    val dragTarget by remember {
        derivedStateOf { targetIndex(dragFraction, state.layoutInfo.totalItemsCount, state.layoutInfo.visibleItemsInfo.size) }
    }

    BoxWithConstraints(modifier.fillMaxHeight()) {
        val density = LocalDensity.current
        val trackPx = with(density) { maxHeight.toPx() }
        val thumbPx = with(density) { THUMB_TOUCH.toPx() }
        val travelPx = (trackPx - thumbPx).coerceAtLeast(0f)
        val fraction = if (dragging) dragFraction else listFraction
        val thumbTop = (fraction * travelPx).roundToInt()

        AnimatedVisibility(
            visible = shown && scrollable,
            modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, thumbTop) },
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dragging) {
                    labelAt(dragTarget)?.let { label ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(end = MaterialTheme.spacing.small),
                        ) {
                            // A day, "Sat, 28/11/2026", never broken (decision 0132).
                            UnbrokenText(
                                label,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = MaterialTheme.spacing.large, vertical = MaterialTheme.spacing.medium),
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .size(THUMB_TOUCH)
                        // At the screen's edge, where gesture navigation takes an inward swipe for Back:
                        // the thumb's own drags are kept from it.
                        .systemGestureExclusion()
                        .pointerInput(travelPx) {
                            // The thumb's top while dragged, moved by each step of the drag: the
                            // thumb moves with the finger, so positions within it would not do.
                            var topPx = 0f
                            detectVerticalDragGestures(
                                onDragStart = {
                                    topPx = listFraction * travelPx
                                    dragFraction = listFraction
                                    dragging = true
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            ) { change, dragAmount ->
                                change.consume()
                                topPx = (topPx + dragAmount).coerceIn(0f, travelPx)
                                dragFraction = if (travelPx == 0f) 0f else topPx / travelPx
                                val index = targetIndex(dragFraction, state.layoutInfo.totalItemsCount, state.layoutInfo.visibleItemsInfo.size)
                                scope.launch { state.scrollToItem(index) }
                            }
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.size(width = THUMB_WIDTH, height = THUMB_LENGTH),
                    ) {}
                }
            }
        }
    }
}

/**
 * Where on the track the thumb is, from 0 at the top to 1 at the bottom, when item [firstIndex] is
 * the first in view, [offsetFraction] of it scrolled out of view, with [visible] of [total] items in
 * view: how far the list is through the items it can scroll past.
 */
internal fun thumbFraction(firstIndex: Int, offsetFraction: Float, total: Int, visible: Int): Float {
    val scrollable = total - visible
    if (scrollable <= 0) return 0f
    return ((firstIndex + offsetFraction) / scrollable).coerceIn(0f, 1f)
}

/** The item to bring to the top when the thumb is [fraction] down the track: the inverse of [thumbFraction]. */
internal fun targetIndex(fraction: Float, total: Int, visible: Int): Int {
    val scrollable = (total - visible).coerceAtLeast(0)
    return (fraction.coerceIn(0f, 1f) * scrollable).roundToInt().coerceIn(0, (total - 1).coerceAtLeast(0))
}

/** How long the thumb stays after the list stops moving. */
private val HIDE_AFTER = 1_500.milliseconds

/** The thumb's touch area, Material's minimum touch target. */
private val THUMB_TOUCH = 48.dp

/** The thumb as drawn inside its touch area: a bar along the end edge. */
private val THUMB_WIDTH = 8.dp
private val THUMB_LENGTH = 48.dp
