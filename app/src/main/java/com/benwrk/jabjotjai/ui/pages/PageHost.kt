package com.benwrk.jabjotjai.ui.pages

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.benwrk.jabjotjai.ui.theme.backDrawnAway
import com.benwrk.jabjotjai.ui.theme.pageBack
import com.benwrk.jabjotjai.ui.theme.pageBackUnderFinger
import com.benwrk.jabjotjai.ui.theme.pageForward
import kotlinx.coroutines.launch

/**
 * Whether the page being composed is the one the app is on. Two pages are composed while one gives
 * way to another, and while a back gesture previews the page it leads to; whatever only one page may
 * do at a time, such as hiding the status bar or showing a notice, is for the one the app is on.
 */
val LocalPageShown = compositionLocalOf { true }

/**
 * Shows the top page of [stack], drawn by [content], and moves from one page to the next as Material
 * does (decision `0055`): forward as a page opens, and back as it closes. A back gesture draws the
 * page away under the finger and shows the one under it. Let go early, the page comes back; let go
 * later, [onBack] closes it. On Main, with nothing under it, the gesture is the operating system's,
 * which leaves the app.
 *
 * A page that takes Back itself, as Main does while selecting and the monitor while locked, comes
 * before this, being composed later, and then the gesture moves nothing. Where the device is set to
 * remove animations, pages change at once, and a page still follows the finger, as the operating
 * system's own preview of the home screen does there (decision `0055`).
 */
@Composable
fun PageHost(stack: PageStack, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable (Page) -> Unit) {
    val now by rememberUpdatedState(stack)
    val back by rememberUpdatedState(onBack)
    // The stack a back gesture began on, while it lasts, and how far the finger has drawn its page away.
    var gestureOn by remember { mutableStateOf<PageStack?>(null) }
    var drawnAway by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = stack.under != null) { events ->
        val from = now
        try {
            events.collect { event ->
                drawnAway = backDrawnAway(event.progress)
                gestureOn = from
            }
            // Unless the page went meanwhile, as the monitor does when its recording ends.
            if (now == from) back()
        } finally {
            gestureOn = null
        }
    }

    // Moved by the finger during a gesture, and otherwise by time: each branch has an effect of its
    // own, cancelled as the other takes over.
    val state = remember { SeekableTransitionState(stack) }
    val previewed = gestureOn?.takeIf { it == stack }?.under
    if (previewed != null) {
        LaunchedEffect(drawnAway) { state.seekTo(drawnAway, previewed) }
    } else {
        LaunchedEffect(stack) {
            if (state.currentState != stack) {
                state.animateTo(stack)
            } else if (state.targetState != stack) {
                // A gesture let go early, even one back at the edge, where it has drawn nothing away but
                // still holds the page it previewed. animateTo would play a move forward from that page,
                // so the gesture's own move is run back to its start.
                animate(state.fraction, 0f) { fraction, _ -> launch { state.seekTo(fraction.coerceIn(0f, 1f)) } }
                state.snapTo(stack)
            }
        }
    }
    rememberTransition(state, label = "page").AnimatedContent(
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            when {
                gestureOn != null -> pageBackUnderFinger()
                targetState.top in initialState.pages -> pageBack()
                else -> pageForward()
            }
        },
        contentKey = { it.top.key },
    ) { of ->
        val shown = of.top == stack.top
        CompositionLocalProvider(LocalPageShown provides shown) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(if (shown) Modifier else OutOfReach)) {
                content(of.top)
            }
        }
    }
}

/** A page giving way to another, or only previewed, takes no touch and is not there for a screen reader. */
private val OutOfReach = Modifier
    .clearAndSetSemantics {}
    .pointerInput(Unit) {
        awaitPointerEventScope {
            // In the pass that reaches this before what the page holds, which then finds each touch taken.
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
