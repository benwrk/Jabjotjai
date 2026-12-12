package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3's breakpoints for a window's width (decision `0136`): compact under 600 dp, medium to
 * 839, expanded to 1199, large to 1599, extra-large from 1600 (m3.material.io/foundations/layout/breakpoints,
 * and developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes, read 2026-12-10).
 */
internal enum class WidthClass { Compact, Medium, Expanded, Large, ExtraLarge }

/** Android's breakpoints for a window's height: compact under 480 dp, medium to 899, expanded from 900. */
internal enum class HeightClass { Compact, Medium, Expanded }

/**
 * The room a window gives the app, by its width and height classes, never by what device it is on or
 * which way up it is held (decision `0136`). Every phone is a compact width upright and a compact height
 * on its side, so on a phone either way up nothing here differs from a window without these rules.
 */
@Immutable
internal data class WindowClass(val width: WidthClass, val height: HeightClass) {

    /**
     * Room for two panes: Main's list with a recording's page beside it. An expanded width or wider, as
     * Material 3 recommends two panes from, and not a compact height, where Android finds two panes
     * impractical: a phone on its side is as wide as an expanded window but too low.
     */
    val twoPanes: Boolean get() = width >= WidthClass.Expanded && height >= HeightClass.Medium

    /**
     * Room for the monitor's text to be larger than the device's setting makes it: a large width or wider
     * and an expanded height, as a tablet has either way up and a large desktop window has; a foldable's
     * inner screen and a smaller window do not.
     */
    val largeMonitorText: Boolean get() = width >= WidthClass.Large && height == HeightClass.Expanded

    companion object {
        /** A window [width] by [height]. */
        fun of(width: Dp, height: Dp): WindowClass = WindowClass(
            width = when {
                width < 600.dp -> WidthClass.Compact
                width < 840.dp -> WidthClass.Medium
                width < 1200.dp -> WidthClass.Expanded
                width < 1600.dp -> WidthClass.Large
                else -> WidthClass.ExtraLarge
            },
            height = when {
                height < 480.dp -> HeightClass.Compact
                height < 900.dp -> HeightClass.Medium
                else -> HeightClass.Expanded
            },
        )
    }
}

/**
 * The window's class as it is now. The size is the whole window's, its system bars and camera included,
 * as Compose reports it, which "is generally the correct signal to drive the overall layout structure
 * displaying in the window" (`WindowInfo.containerDpSize`, developer.android.com/reference/kotlin/androidx/compose/ui/platform/WindowInfo,
 * read 2026-12-10). It changes as the window is resized, the device turned, or a foldable opened.
 */
@Composable
internal fun currentWindowClass(): WindowClass = LocalWindowInfo.current.containerDpSize.let { WindowClass.of(it.width, it.height) }

/**
 * The widest a page of lists, facts or text is drawn, in any window (decision `0143`): Material's own limit
 * for a bottom sheet on a larger screen, which the monitor's cog menu already keeps to, 640 dp in material3
 * 1.5.0. Narrower, a page fills its window.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal val READABLE_WIDTH: Dp = BottomSheetDefaults.SheetMaxWidth

/**
 * How wide Main's list is beside a recording's page: as wide as a phone held upright, the width Main's
 * rows are laid out for.
 */
internal val LIST_PANE_WIDTH = 412.dp

/**
 * A page that covers the window kept to [READABLE_WIDTH], in the middle, in any window wider than that, as a
 * phone on its side, a foldable's inner screen or a tablet, where its rows and lines would otherwise run across
 * the whole window; as wide as the window otherwise (decision `0143`). Where two panes show, a page beside
 * Main's list keeps to it within its pane ([MainWithPage]). The page is centred across the whole width it is
 * given first: a page host gives a page no least width, within which alone `wrapContentWidth` centres, and the
 * page stood at the window's start (a tablet's bin, an emulator, 2026-12-12).
 */
internal fun Modifier.readableWidth(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = READABLE_WIDTH).fillMaxWidth()
