package com.benwrk.jabjotjai.ui.pages

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Moving between pages, and the back gesture that previews the page it leads to, driven as the
 * operating system drives it. Which pages are composed is read from the pages themselves, since the
 * one previewed is kept from a screen reader. Run on a device or an emulator, as CI's emulator job
 * does.
 */
@RunWith(AndroidJUnit4::class)
class PageHostTest {

    /** The scale the device's settings give animations; 0 removes them. */
    private val motion = object : MotionDurationScale {
        override var scaleFactor = 1f
    }

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>(ComposeUiTestConfig(effectContext = motion))

    private var stack by mutableStateOf(PageStack().opened(Page.Bin))
    private val composed = mutableSetOf<Page>()
    private var backs = 0
    private val tapped = mutableListOf<Page>()
    private var binTakesBack by mutableStateOf(false)

    private fun show() {
        rule.setContent {
            PageHost(
                stack,
                onBack = {
                    backs++
                    stack = stack.closed(stack.top)
                },
            ) { page ->
                DisposableEffect(page) {
                    composed += page
                    onDispose { composed -= page }
                }
                if (page == Page.Bin) BackHandler(enabled = binTakesBack) { binTakesBack = false }
                // Main's button is at the top and any other page's at the bottom, so each tap is meant for one page.
                Box(Modifier.fillMaxSize(), contentAlignment = if (page == Page.Main) Alignment.TopCenter else Alignment.BottomCenter) {
                    Button(
                        onClick = {
                            tapped += page
                            stack = if (page == Page.Main) stack.opened(Page.Bin) else stack.closed(page)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(page.key) }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun gesture(progress: Float?, end: () -> Unit = {}) {
        rule.runOnUiThread {
            val dispatcher = rule.activity.onBackPressedDispatcher
            if (progress != null) {
                dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 500f, 0f, BackEventCompat.EDGE_LEFT))
                dispatcher.dispatchOnBackProgressed(BackEventCompat(200f, 500f, progress, BackEventCompat.EDGE_LEFT))
            }
            end()
        }
        rule.waitForIdle()
    }

    private val letGo = { rule.activity.onBackPressedDispatcher.onBackPressed() }
    private val letGoEarly = { rule.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }

    @Test
    fun theGestureShowsThePageUnderAndLetGoEarlyPutsItBack() {
        show()
        assertEquals(setOf<Page>(Page.Bin), composed)

        gesture(0.5f)
        assertEquals(setOf(Page.Bin, Page.Main), composed)

        gesture(null, letGoEarly)
        assertEquals(setOf<Page>(Page.Bin), composed)
        assertEquals(0, backs)
    }

    @Test
    fun theGestureLetGoBackAtTheEdgeLeavesNothingOfItsPreview() {
        show()
        gesture(0f)
        assertEquals(setOf(Page.Bin, Page.Main), composed)

        gesture(null, letGoEarly)
        assertEquals(setOf<Page>(Page.Bin), composed)
    }

    @Test
    fun theGestureLetGoLaterClosesThePage() {
        show()
        gesture(0.5f)
        gesture(null, letGo)
        assertEquals(1, backs)
        assertEquals(PageStack(), stack)
        assertEquals(setOf<Page>(Page.Main), composed)
    }

    @Test
    fun aPageThatTakesBackItselfIsNotDrawnAway() {
        binTakesBack = true
        show()
        gesture(0.5f)
        assertEquals(setOf<Page>(Page.Bin), composed)
        gesture(null, letGo)
        assertEquals(0, backs)
        assertEquals(false, binTakesBack)
    }

    @Test
    fun withAnimationsRemovedThePageChangesAtOnceAndStillFollowsTheFinger() {
        motion.scaleFactor = 0f
        show()
        gesture(0.5f)
        assertEquals(setOf(Page.Bin, Page.Main), composed)

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { letGo() }
        // A frame to compose the change, one to end the move, and one to let the page left go.
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, backs)
        assertEquals(setOf<Page>(Page.Main), composed)
    }

    @Test
    fun aGestureOutlivingItsPageClosesNothing() {
        stack = PageStack().opened(Page.Recording("a")).opened(Page.View("a"))
        show()
        gesture(0.5f)
        // As when the recording ends while its monitor is being drawn away.
        stack = PageStack().opened(Page.Recording("a"))
        rule.waitForIdle()
        gesture(null, letGo)
        assertEquals(0, backs)
        assertEquals(setOf<Page>(Page.Recording("a")), composed)
    }

    @Test
    fun aGestureOutlivingItsPageOnMainLeavesTheAppOpen() {
        stack = PageStack().opened(Page.Monitor)
        show()
        gesture(0.5f)
        stack = PageStack()
        rule.waitForIdle()
        gesture(null, letGo)
        assertEquals(0, backs)
        assertEquals(setOf<Page>(Page.Main), composed)
        assertEquals(false, rule.activity.isFinishing)

        // The next recording's monitor opens whole, not drawn away as the last one was left.
        stack = PageStack().opened(Page.Monitor)
        rule.waitForIdle()
        assertEquals(setOf<Page>(Page.Monitor), composed)
    }

    @Test
    fun onlyThePageTheAppIsOnTakesTouches() {
        stack = PageStack()
        show()
        rule.mainClock.autoAdvance = false
        tapMainsButton()
        assertEquals(listOf<Page>(Page.Main), tapped)
        assertEquals(setOf(Page.Main, Page.Bin), composed)
        // Main is on its way out, under the bin, which holds nothing where Main's button is.
        tapMainsButton()
        assertEquals(listOf<Page>(Page.Main), tapped)

        // Once the bin has opened and Back closes it, Main takes a tap though the bin has not gone yet.
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals(setOf<Page>(Page.Bin), composed)
        rule.runOnUiThread { stack = PageStack() }
        rule.mainClock.advanceTimeBy(150)
        assertEquals(setOf(Page.Main, Page.Bin), composed)
        tapMainsButton()
        assertEquals(listOf<Page>(Page.Main, Page.Main), tapped)
    }

    /** As the monitor's lock and a selection are kept as the device is turned. */
    @Test
    fun whatAPageKeepsIsKeptAcrossTheActivityBeingRecreated() {
        val restoration = StateRestorationTester(rule)
        val kept = mutableMapOf<Page, MutableIntState>()
        restoration.setContent {
            PageHost(stack, onBack = {}) { page -> kept[page] = rememberSaveable { mutableIntStateOf(0) } }
        }
        rule.runOnIdle { kept.getValue(Page.Bin).intValue = 3 }
        kept.clear()
        restoration.emulateSavedInstanceStateRestore()
        rule.runOnIdle { assertEquals(3, kept.getValue(Page.Bin).intValue) }
    }

    private fun tapMainsButton() {
        rule.onRoot().performTouchInput { click(topCenter + Offset(0f, 20.dp.toPx())) }
        rule.mainClock.advanceTimeBy(50)
    }
}
