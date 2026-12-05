package com.benwrk.jabjotjai.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith

// How one page gives way to another (decision `0055`).

/**
 * A page opening: Material 3's horizontal shared axis, for "moving forward and backward through a
 * screen hierarchy". The values are those of `HorizontalSharedAxisNavigationTransitions` in Compose's
 * material3 1.6.0-alpha02 (its sources, read 2026-12-05), which the app's 1.5.0 lacks.
 */
internal fun AnimatedContentTransitionScope<*>.pageForward(): ContentTransform = sharedAxis(SlideDirection.Start)

/**
 * A page closing, as [pageForward] the other way. The page it goes back to is drawn on top, where
 * Material's own transition draws it underneath (`BackwardTargetContentZIndex = -10f` in the
 * 1.6.0-alpha02 sources, read 2026-12-05): the one closing has faded out within 140 ms but slides on
 * for longer, and over the other it would take the taps meant for it until then.
 */
internal fun AnimatedContentTransitionScope<*>.pageBack(): ContentTransform = sharedAxis(SlideDirection.End)

/**
 * A page drawn away by a back gesture, as Android's predictive back has a full-screen surface: it
 * shrinks to 90%, fading out over the first 35% of the move, and the page it goes back to fades in
 * over the rest, shrinking from 110%
 * (developer.android.com/design/ui/mobile/guides/patterns/predictive-back, read 2026-12-05). The page
 * drawn away stays on top, unlike in [pageBack], so that let go early, it takes touches again before it
 * has come all the way back; let go later, it takes none for what is left of the move.
 */
internal fun pageBackUnderFinger(): ContentTransform {
    val enter = fadeIn(tween(GESTURE_MS - SWAP_MS, delayMillis = SWAP_MS, easing = LinearEasing)) +
        scaleIn(tween(GESTURE_MS, easing = LinearEasing), initialScale = 1.1f)
    val exit = fadeOut(tween(SWAP_MS, easing = LinearEasing)) + scaleOut(tween(GESTURE_MS, easing = LinearEasing), targetScale = 0.9f)
    return (enter togetherWith exit).apply { targetContentZIndex = UNDER }
}

/**
 * How much of [pageBackUnderFinger] a back gesture has run at [progress], both from 0 to 1: quickly
 * at first, with the interpolator that page gives, "(.1, .1, 0, 1)".
 */
internal fun backDrawnAway(progress: Float): Float = GestureEasing.transform(progress.coerceIn(0f, 1f)).coerceIn(0f, 1f)

private fun AnimatedContentTransitionScope<*>.sharedAxis(towards: SlideDirection): ContentTransform {
    val fade = tween<Float>(FADE_MS, delayMillis = FADE_DELAY_MS, easing = LinearEasing)
    return (slideIntoContainer(towards) { (it * SLIDE).toInt() } + fadeIn(fade)) togetherWith
        (slideOutOfContainer(towards) { (it * SLIDE).toInt() } + fadeOut(fade))
}

/** How much of the screen's width the pages slide by. */
private const val SLIDE = 0.2f
private const val FADE_MS = 90
private const val FADE_DELAY_MS = 50

/** How long a back gesture's whole move would take by itself, and when in it one page has faded out and the other starts in. */
private const val GESTURE_MS = 300
private const val SWAP_MS = GESTURE_MS * 35 / 100
private val GestureEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

private const val UNDER = -1f
