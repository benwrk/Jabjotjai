// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a window gets by its width and height classes (decision `0136`). The windows are whole screens
 * in dp, pixels over density over 160, as Compose reports a window's size: the test phone's, and the
 * foldables' inner screens and the tablet from their makers' figures, with the density taken as the
 * screen's pixels per inch.
 */
class WindowClassTest {

    private fun window(widthPx: Int, heightPx: Int, density: Int): WindowClass {
        fun dp(px: Int): Dp = (px * 160f / density).dp
        return WindowClass.of(dp(widthPx), dp(heightPx))
    }

    private val phoneUpright = window(1080, 2340, 420)
    private val phoneOnItsSide = window(2340, 1080, 420)
    private val foldUpright = window(1848, 2448, 403)
    private val foldOnItsSide = window(2448, 1848, 403)
    private val foldUltraUpright = window(2256, 2504, 422)
    private val foldUltraOnItsSide = window(2504, 2256, 422)
    private val tabletUpright = window(1848, 2960, 240)
    private val tabletOnItsSide = window(2960, 1848, 240)
    private val desktopWindow = window(1920, 1200, 160)

    @Test
    fun eachBreakpointStartsAClass() {
        assertEquals(WidthClass.Compact, WindowClass.of(599.9.dp, 1000.dp).width)
        assertEquals(WidthClass.Medium, WindowClass.of(600.dp, 1000.dp).width)
        assertEquals(WidthClass.Medium, WindowClass.of(839.9.dp, 1000.dp).width)
        assertEquals(WidthClass.Expanded, WindowClass.of(840.dp, 1000.dp).width)
        assertEquals(WidthClass.Expanded, WindowClass.of(1199.9.dp, 1000.dp).width)
        assertEquals(WidthClass.Large, WindowClass.of(1200.dp, 1000.dp).width)
        assertEquals(WidthClass.Large, WindowClass.of(1599.9.dp, 1000.dp).width)
        assertEquals(WidthClass.ExtraLarge, WindowClass.of(1600.dp, 1000.dp).width)
        assertEquals(HeightClass.Compact, WindowClass.of(1000.dp, 479.9.dp).height)
        assertEquals(HeightClass.Medium, WindowClass.of(1000.dp, 480.dp).height)
        assertEquals(HeightClass.Medium, WindowClass.of(1000.dp, 899.9.dp).height)
        assertEquals(HeightClass.Expanded, WindowClass.of(1000.dp, 900.dp).height)
    }

    /** Compact width upright, and on its side as wide as an expanded window but a compact height. */
    @Test
    fun aPhoneEitherWayUpGetsOnePaneAndTheDevicesTextSize() {
        assertEquals(WindowClass(WidthClass.Compact, HeightClass.Medium), phoneUpright)
        assertEquals(WindowClass(WidthClass.Expanded, HeightClass.Compact), phoneOnItsSide)
        for (phone in listOf(phoneUpright, phoneOnItsSide)) {
            assertFalse("$phone", phone.twoPanes)
            assertFalse("$phone", phone.largeMonitorText)
        }
    }

    @Test
    fun twoPanesFromAnExpandedWidthThatIsNotLow() {
        assertFalse("a medium width, as a foldable's inner screen upright", foldUpright.twoPanes)
        assertTrue(foldOnItsSide.twoPanes)
        assertTrue(foldUltraUpright.twoPanes)
        assertTrue(foldUltraOnItsSide.twoPanes)
        assertTrue(tabletUpright.twoPanes)
        assertTrue(tabletOnItsSide.twoPanes)
        assertTrue(desktopWindow.twoPanes)
        // Either side of each edge.
        assertTrue(WindowClass.of(840.dp, 480.dp).twoPanes)
        assertFalse(WindowClass.of(839.dp, 480.dp).twoPanes)
        assertFalse(WindowClass.of(840.dp, 479.dp).twoPanes)
    }

    @Test
    fun largerMonitorTextFromALargeWidthAndAnExpandedHeight() {
        assertTrue(tabletUpright.largeMonitorText)
        assertTrue(tabletOnItsSide.largeMonitorText)
        assertTrue(desktopWindow.largeMonitorText)
        for (foldable in listOf(foldUpright, foldOnItsSide, foldUltraUpright, foldUltraOnItsSide)) {
            assertFalse("$foldable", foldable.largeMonitorText)
        }
        // Either side of each edge: wide but not tall enough, as a short desktop window, and tall but not wide enough.
        assertTrue(WindowClass.of(1200.dp, 900.dp).largeMonitorText)
        assertFalse(WindowClass.of(1920.dp, 899.dp).largeMonitorText)
        assertFalse(WindowClass.of(1199.dp, 1920.dp).largeMonitorText)
    }
}
