package com.benwrk.jabjotjai.ui.monitor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Lock, beside Stop on the top bar: open, a tap locks the monitor (see [LockLayer]); closed while it
 * is locked, when the layer over it takes the touch.
 */
@Composable
internal fun LockButton(locked: Boolean, onLock: () -> Unit) {
    WithTip(stringResource(R.string.monitor_lock_tip), tint = MonitorColors.Secondary, onClick = onLock) {
        LockCircle(locked)
    }
}

/** The lock's outlined circle, with the padlock open or closed. */
@Composable
private fun LockCircle(locked: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(LOCK_SIZE).border(BorderStroke(1.dp, MonitorColors.Secondary), CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open),
            contentDescription = null,
            tint = MonitorColors.Secondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The locked monitor: a layer over all of it that takes every touch, Stop's included, and the back
 * gesture, so a bump or a brush during exercise does nothing. A lock to slide rests well inside
 * the screen (see [lockRest]); sliding it into the ring in the middle unlocks, and letting go short
 * puts it back. Touching it shows the track and the ring. It does not start from the top bar's
 * lock, in a top corner: on the test phone a slide from the top-right corner towards the middle
 * opened the app as a pop-up window instead, a phone-maker's corner gesture that excluding the spot
 * from the back gesture did not stop (One UI 9, 2026-11-28). A screen reader is offered Unlock
 * directly, since the slide is a guard against bumps, which a screen reader's deliberate actions
 * are not.
 */
@Composable
internal fun LockLayer(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler {}
    var size by remember { mutableStateOf(Size.Zero) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val ringRadius = with(density) { RING_RADIUS.toPx() }
    val lockRadius = with(density) { (LOCK_SIZE / 2).toPx() }
    // The lock at rest, and the area a finger may take it by, a little larger than the lock.
    val restCentre = lockRest(size.width, size.height)
    val rest = Rect(restCentre, lockRadius)
    val grip = Rect(restCentre, lockRadius + with(density) { GRIP_MARGIN.toPx() })
    val target = size.center
    val description = stringResource(R.string.monitor_locked)
    val unlockLabel = stringResource(R.string.monitor_unlock)
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { size = it.toSize() }
            .pointerInput(grip, target, ringRadius) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (!grip.contains(down.position)) {
                        // Anywhere but the lock: the whole touch is taken and nothing happens.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
                    held = true
                    drag(down.id) { change ->
                        drag += change.positionChange()
                        change.consume()
                    }
                    held = false
                    if (reachesRing(rest.center + drag, target, ringRadius)) {
                        drag = Offset.Zero
                        onUnlock()
                    } else {
                        scope.launch {
                            val back = Animatable(drag, Offset.VectorConverter)
                            back.animateTo(Offset.Zero) { drag = value }
                        }
                    }
                }
            },
    ) {
        if (held || drag != Offset.Zero) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(
                    color = MonitorColors.Secondary.copy(alpha = TRACK_ALPHA),
                    start = rest.center,
                    end = target,
                    strokeWidth = TRACK_WIDTH.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(TRACK_DASH.toPx(), TRACK_DASH.toPx())),
                )
                drawCircle(MonitorColors.Secondary, radius = ringRadius, center = target, style = Stroke(RING_WIDTH.toPx()))
            }
        }
        LockCircle(
            locked = true,
            modifier = Modifier
                .offset { IntOffset((rest.left + drag.x).roundToInt(), (rest.top + drag.y).roundToInt()) }
                .semantics {
                    contentDescription = description
                    onClick(label = unlockLabel) {
                        onUnlock()
                        true
                    }
                },
        )
    }
}

/**
 * Where the lock to slide rests in a layer [width] by [height]: well inside every edge, where no
 * system gesture starts, and far enough from the ring in the middle that only a deliberate slide
 * reaches it. In landscape it is most of the way to the right edge at mid-height, slid left; in
 * portrait it is at mid-width most of the way down, slid up.
 */
internal fun lockRest(width: Float, height: Float): Offset =
    if (width >= height) Offset(width * REST_ALONG, height / 2) else Offset(width / 2, height * REST_ALONG)

/** Whether the lock, its middle at [centre], has reached the ring of [radius] around [target]. */
internal fun reachesRing(centre: Offset, target: Offset, radius: Float): Boolean = (centre - target).getDistance() <= radius

/**
 * While [dim] is on, the screen is turned down to [DIM_BRIGHTNESS] of full brightness, for this
 * window only; the phone's own brightness comes back when it goes off or the monitor closes.
 */
@Composable
internal fun DimWhile(dim: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, dim) {
        val window = view.context.activity()?.window
        if (dim && window != null) {
            window.attributes = window.attributes.apply { screenBrightness = DIM_BRIGHTNESS }
        }
        onDispose {
            if (dim && window != null) {
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }
}

/**
 * While [hide] is on, Android's navigation is hidden, as a game or a full-screen video hides it, so
 * a slide in from the bottom edge first brings it back for a moment rather than going home. It comes
 * back when [hide] goes off or the monitor closes.
 */
@Composable
internal fun HideNavigationWhile(hide: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, hide) {
        val window = view.context.activity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (hide) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.navigationBars())
        }
        onDispose { if (hide) controller?.show(WindowInsetsCompat.Type.navigationBars()) }
    }
}

private fun Context.activity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** The lock's circle, as wide as Stop's. */
private val LOCK_SIZE = 40.dp

/** How far beyond the lock to slide a finger may take it by. */
private val GRIP_MARGIN = 8.dp

/** Where the lock to slide rests along the screen's longer side, as a share of it. */
private const val REST_ALONG = 0.8f

/** The ring in the middle of the screen that the lock is slid into. */
private val RING_RADIUS = 36.dp
private val RING_WIDTH = 2.dp

/** The dashed track from the lock to the ring. */
private val TRACK_WIDTH = 2.dp
private val TRACK_DASH = 8.dp
private const val TRACK_ALPHA = 0.6f

/** The window's brightness while locked and set to dim, from 0 for darkest to 1 for full. */
private const val DIM_BRIGHTNESS = 0.1f
