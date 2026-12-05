package com.benwrk.jabjotjai.ui.monitor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * Lock, beside Stop on the top bar. A tap locks the monitor (see [LockLayer]). While it is locked
 * the layer draws the closed lock in its place, so this leaves the place empty but keeps it, and
 * says where it is in the window through [onPlaced].
 */
@Composable
internal fun LockButton(locked: Boolean, onLock: () -> Unit, onPlaced: (Rect) -> Unit) {
    WithTip(stringResource(R.string.monitor_lock_tip), tint = MonitorColors.Secondary, onClick = onLock) {
        LockCircle(
            locked = false,
            modifier = Modifier.onGloballyPositioned { onPlaced(it.boundsInWindow()) }.alpha(if (locked) 0f else 1f),
        )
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
 * gesture, so a bump or a brush during exercise does nothing. Nothing of it shows but the closed
 * lock in the top bar's place, [slot] in the window's coordinates, until the screen is touched, and
 * once on locking: then the monitor darkens and the way out shows, a track from the lock straight
 * down the right side to a ring [SLIDE] below it, with a hint, until [REVEAL_MS] after the last
 * touch. Sliding the lock down into the ring unlocks; letting go short puts it back.
 *
 * The slide goes straight down. On the test phone a slide from the top-right corner towards the
 * middle opened the app as a pop-up window instead, a device maker's corner gesture that excluding
 * the spot from the back gesture did not stop, while slides straight down did not, in either
 * orientation (One UI 9, 2026-11-28). A slide that starts in the top edge's gesture area, which in
 * portrait there covers the lock's top quarter, was taken to show the status bar, so a finger may
 * take the lock by a grip reaching [GRIP_BELOW] below it. A screen reader is offered Unlock
 * directly, since the slide guards against bumps, which a screen reader's deliberate actions are not.
 */
@Composable
internal fun LockLayer(slot: Rect, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler {}
    var origin by remember { mutableStateOf(Offset.Zero) }
    var drag by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    // Each touch counts here, which starts the reveal's time again; the first is the locking itself.
    var touches by remember { mutableIntStateOf(1) }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(touches, held) {
        revealed = true
        if (!held) {
            delay(REVEAL_MS.milliseconds)
            revealed = false
        }
    }
    val shown by animateFloatAsState(if (revealed) 1f else 0f, label = "lock reveal")
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slide = with(density) { SLIDE.toPx() }
    val ringRadius = with(density) { RING_RADIUS.toPx() }
    val margin = with(density) { GRIP_MARGIN.toPx() }
    val below = with(density) { GRIP_BELOW.toPx() }
    val hintGap = with(density) { HINT_GAP.toPx() }
    // The lock at rest, in this layer's coordinates, the ring it is slid into, and the area a finger
    // may take it by.
    val rest = slot.translate(-origin)
    val target = rest.center + Offset(0f, slide)
    val grip = Rect(rest.left - margin, rest.top, rest.right + margin, rest.bottom + below)
    val description = stringResource(R.string.monitor_locked)
    val unlockLabel = stringResource(R.string.monitor_unlock)
    val hint = stringResource(R.string.monitor_unlock_hint)
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            .semantics {
                contentDescription = description
                onClick(label = unlockLabel) {
                    onUnlock()
                    true
                }
            }
            .pointerInput(grip, slide) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (!grip.contains(down.position)) {
                        // Anywhere but the lock: the whole touch is taken, and only shows the way out.
                        touches++
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
                    held = true
                    drag(down.id) { change ->
                        drag = slideOffset(drag + change.positionChange().y, slide)
                        change.consume()
                    }
                    held = false
                    touches++
                    if (reachesRing(rest.center + Offset(0f, drag), target, ringRadius)) {
                        drag = 0f
                        onUnlock()
                    } else {
                        scope.launch { animate(drag, 0f) { value, _ -> drag = value } }
                    }
                }
            },
    ) {
        if (shown > 0f) {
            Canvas(Modifier.fillMaxSize().alpha(shown)) {
                drawRect(Color.Black.copy(alpha = SCRIM_ALPHA))
                drawLine(
                    color = MonitorColors.Secondary.copy(alpha = TRACK_ALPHA),
                    start = rest.center,
                    end = target,
                    strokeWidth = TRACK_WIDTH.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(TRACK_DASH.toPx(), TRACK_DASH.toPx())),
                )
                drawCircle(MonitorColors.Secondary, radius = ringRadius, center = target, style = Stroke(RING_WIDTH.toPx()))
            }
            // The hint, to the left of the ring, in the room there is there.
            Text(
                hint,
                color = MonitorColors.Text,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .alpha(shown)
                    .layout { measurable, constraints ->
                        val end = (target.x - ringRadius - hintGap).coerceAtLeast(0f)
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = minOf(constraints.maxWidth, end.toInt())))
                        layout(placeable.width, placeable.height) {
                            placeable.place(
                                (end - placeable.width).roundToInt(),
                                (target.y - placeable.height / 2f).roundToInt(),
                            )
                        }
                    },
            )
        }
        LockCircle(
            locked = true,
            modifier = Modifier.offset { IntOffset(rest.left.roundToInt(), (rest.top + drag).roundToInt()) },
        )
    }
}

/**
 * How far down the lock is for a finger [dragY] below where it took the lock: no higher than its
 * place, and no lower than [slide].
 */
internal fun slideOffset(dragY: Float, slide: Float): Float = dragY.coerceIn(0f, slide)

/** Whether the lock, its middle at [centre], has reached the ring of [radius] around [target]. */
internal fun reachesRing(centre: Offset, target: Offset, radius: Float): Boolean = (centre - target).getDistance() <= radius

/**
 * While [dim] is on, the screen is turned down to [DIM_BRIGHTNESS] of full brightness, for this
 * window only; the device's own brightness comes back when it goes off or the monitor closes.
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
 * While [hide] is on, the operating system's navigation is hidden, as a game or a full-screen video
 * hides it, so a slide in from the bottom edge first brings it back for a moment rather than going
 * home. It comes back when [hide] goes off or the monitor closes.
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

/**
 * While [hold] is on, the screen keeps the orientation it has, however the device is turned, by
 * asking for the orientation the manifest calls `locked`. When [hold] goes off or the monitor closes,
 * the activity asks for no orientation again, as it does everywhere else (its manifest sets none),
 * and the screen turns with the device once more. For an app targeting Android 16 or later, the
 * operating system ignores `setRequestedOrientation` on displays whose smallest width is 600 dp or
 * more (developer.android.com/about/versions/16/behavior-changes-16, read 2026-11-30), so there the
 * screen may still turn: the page does not say whether `locked` is among what it ignores.
 */
@Composable
internal fun HoldOrientationWhile(hold: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, hold) {
        val activity = view.context.activity()
        if (hold) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose { if (hold) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

private fun Context.activity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** The lock's circle, as wide as Stop's. */
private val LOCK_SIZE = 40.dp

/** How far beyond the lock's sides, and below it, a finger may take it by. */
private val GRIP_MARGIN = 8.dp
private val GRIP_BELOW = 24.dp

/** How far down the lock is slid to unlock, to the middle of the ring. */
private val SLIDE = 160.dp

/** The ring the lock is slid into, small enough to stay on screen around a lock in the corner. */
private val RING_RADIUS = 30.dp
private val RING_WIDTH = 2.dp

/** The dashed track from the lock to the ring. */
private val TRACK_WIDTH = 2.dp
private val TRACK_DASH = 8.dp
private const val TRACK_ALPHA = 0.6f

/** The gap between the hint and the ring. */
private val HINT_GAP = 12.dp

/** How dark the monitor goes while the way out shows, and for how long after the last touch. */
private const val SCRIM_ALPHA = 0.6f
private const val REVEAL_MS = 3_000L

/** The window's brightness while locked and set to dim, from 0 for darkest to 1 for full. */
private const val DIM_BRIGHTNESS = 0.1f
