package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.ui.settings.SettingsScreen
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A page that covers the window keeps to 640 dp in its middle in any window wider than that, not only where there
 * is room for two panes (decision `0143`): a phone on its side, 891 dp wide, had Main's rows and the bin's run
 * across the whole of it. Narrower, the page fills the window.
 */
@RunWith(AndroidJUnit4::class)
class ReadableWidthTest {

    @get:Rule
    val rule = createComposeRule()

    private var window by mutableStateOf(891.dp)

    /** The settings page as the activity lays out a page, in a window [window] wide that gives it no least width, as the page host does. */
    private fun show() {
        rule.setContent {
            JabjotjaiTheme {
                Box(Modifier.requiredSize(window, 400.dp).testTag(WINDOW)) {
                    SettingsScreen(onBack = {}, onOpenLicences = {}, modifier = Modifier.readableWidth().testTag(PAGE))
                }
            }
        }
    }

    private fun widthOf(tag: String): Dp = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { it.right - it.left }

    @Test
    fun inAWindowWiderThan640DpAPageKeepsTo640InItsMiddle() {
        show()
        for (across in listOf(891.dp, 734.dp, 641.dp)) {
            window = across
            rule.waitForIdle()
            assertEquals("at $across", 640f, widthOf(PAGE).value, NEAR)
            val page = rule.onNodeWithTag(PAGE).getUnclippedBoundsInRoot()
            val whole = rule.onNodeWithTag(WINDOW).getUnclippedBoundsInRoot()
            assertEquals("in the middle at $across", (page.left - whole.left).value, (whole.right - page.right).value, NEAR)
        }
        // The top bar with it.
        rule.onNodeWithText("Settings").assertExists()
    }

    @Test
    fun narrowerThan640DpAPageFillsTheWindow() {
        show()
        for (across in listOf(411.dp, 600.dp, 640.dp)) {
            window = across
            rule.waitForIdle()
            assertEquals("at $across", across.value, widthOf(PAGE).value, NEAR)
        }
    }

    private companion object {
        const val WINDOW = "window"
        const val PAGE = "page"

        // A pixel either way: a window an odd number of pixels wider than the page leaves one more on one side, and at
        // a density of 1.5, as a tablet's, a pixel is two thirds of a dp.
        const val NEAR = 1f
    }
}
