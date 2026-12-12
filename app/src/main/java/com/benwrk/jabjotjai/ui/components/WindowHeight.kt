package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/**
 * Below this a window's height is compact: Android's height size class, "Compact height | height < 480dp |
 * 99.78% of phones in landscape" (developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes,
 * read 2026-12-11). Material 3 gives the same breakpoints for height: "On Android, compact, medium, and
 * expanded breakpoints are also available for height" (m3.material.io/foundations/layout/applying-layout/window-size-classes,
 * read 2026-12-11).
 */
val COMPACT_HEIGHT = 480.dp

/** Whether the app's window, whatever the device, is of compact height ([COMPACT_HEIGHT]). */
@Composable
fun windowHeightIsCompact(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < COMPACT_HEIGHT

/**
 * How a page's small top app bar answers the scrolling of what is under it (decision `0137`): where the
 * window's height is compact, it scrolls away with the content and comes back as soon as the content is
 * pulled down, wherever it is, Material's enter-always behaviour, which gives the content the bar's 64 dp;
 * otherwise it stays, as it always has, and this is null. Material 3: "The app bar can remain on a page at
 * all times, or can hide and reappear when scrolling" (m3.material.io/components/app-bars/guidelines,
 * Behavior, read 2026-12-11).
 *
 * @param canScroll whether it may scroll away now; while selecting, it stays, since it holds the actions
 *   on what is chosen
 */
@Composable
fun rememberPageTopBarScroll(canScroll: () -> Boolean = { true }): TopAppBarScrollBehavior? =
    if (windowHeightIsCompact()) TopAppBarDefaults.enterAlwaysScrollBehavior(canScroll = canScroll) else null

/**
 * How a page's medium top app bar, [HeadlineTopBar], answers the scrolling of what is under it (decision
 * `0143`): where the window's height is compact, it collapses to its first row as the content is pulled up,
 * its title there on one line, and opens out again once the content is back at its top, Material's
 * exit-until-collapsed behaviour, which Material pairs with its medium and large flexible bars; otherwise it
 * keeps its height, as it always has, and this is null. Unlike a small bar it never scrolls away whole: its
 * first row holds Back and the page's actions.
 */
@Composable
fun rememberHeadlineTopBarScroll(): TopAppBarScrollBehavior? =
    if (windowHeightIsCompact()) TopAppBarDefaults.exitUntilCollapsedScrollBehavior() else null

/** Lets [behavior], where there is one, follow the scrolling of what this holds. */
fun Modifier.topBarScroll(behavior: TopAppBarScrollBehavior?): Modifier = if (behavior == null) this else nestedScroll(behavior.nestedScrollConnection)

/**
 * Brings the top bar that [behavior] scrolled away back as selecting starts, so its actions on what is
 * chosen show, and scrolls [list] on by as much, so that nothing under the finger moves as selecting starts
 * (decision `0037`), but where the list has nothing further to scroll to.
 */
@Composable
fun ShowTopBarWhileSelecting(selecting: Boolean, behavior: TopAppBarScrollBehavior?, list: LazyListState) {
    LaunchedEffect(selecting, behavior) {
        val state = behavior?.state ?: return@LaunchedEffect
        val hidden = -state.heightOffset
        if (!selecting || hidden <= 0f) return@LaunchedEffect
        state.heightOffset = 0f
        list.scrollBy(hidden)
    }
}
