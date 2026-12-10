package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * The two steel-blue bars across the top of the monitor that say the past is shown (decision `0133`):
 * the viewer's, whose Back takes a finger and whose title is shown whole, and the running recording's
 * replay banner; both on a phone held either way, at the default text size and the largest, and both
 * beside a camera in the middle of the screen's top edge, as the test phone's is (decision `0134`).
 */
@RunWith(AndroidJUnit4::class)
class ViewingBarTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /** On the test phone at 2.0 on 2026-12-01 its title was cut to "Back Viewing Dec 1,". */
    @Test
    fun backTakesAFingerAndTheTitleIsWholeOnAPhoneAtEveryTextSize() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    // A day and time as long as any: Monday the 28th of December, at 23:59.
                    ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 2, onBack = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                // The title and the note of what could not be read may take more lines.
                rule.assertTextIsWhole(BAR, case, mayWrap = { true })
            }
        }
    }

    /**
     * The running recording's banner while it shows the past: it takes a finger, and its two words are
     * whole, each on one line. It says only REPLAY and, on its button, LIVE (decisions `0076` and `0133`):
     * it used to give the moment shown and how far behind live it was too, which the top bar's clock and
     * the playback bar already give.
     */
    @Test
    fun theReplayBannerSaysOnlyReplayAndLive() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    ReplayBanner(onLive = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                rule.assertTextIsWhole(BAR, case)
            }
        }
        val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
        assertEquals(listOf("REPLAY", "LIVE"), shown)
    }

    /** The viewer's Back is Android's back arrow, an icon button a screen reader hears as "Back", which goes back. */
    @Test
    fun backIsAnIconButtonNamedBack() {
        var wentBack = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = { wentBack++ }) } }
        val back = rule.onNodeWithContentDescription("Back").fetchSemanticsNode()
        assertEquals(Role.Button, back.config.getOrNull(SemanticsProperties.Role))
        assertTrue("Back takes no click", back.config.contains(SemanticsActions.OnClick))
        // Drawn as an icon: no word of its own.
        assertEquals(null, back.config.getOrNull(SemanticsProperties.Text))
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, wentBack)
    }

    /**
     * The banner is one button to a screen reader, "Replay", that goes to live (decision `0076`), its own
     * button no second stop; and a finger goes live on that button and anywhere else on the banner.
     */
    @Test
    fun theBannerIsOneButtonThatGoesLiveWhereverItIsTapped() {
        var wentLive = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ReplayBanner(onLive = { wentLive++ }) } }
        val buttons = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals(1, buttons.size)
        val banner = buttons.single()
        assertEquals(listOf("Replay"), banner.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(Role.Button, banner.config.getOrNull(SemanticsProperties.Role))
        assertEquals("Go to live", banner.config[SemanticsActions.OnClick].label)
        // The button drawn on it, by its word.
        rule.onNodeWithText("LIVE", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(1, wentLive)
        // Left of REPLAY, on the banner itself.
        rule.onNodeWithContentDescription("Replay").performTouchInput { click(Offset(4f, centerY)) }
        assertEquals(2, wentLive)
    }

    /**
     * With the camera in the middle of the screen's top edge, as on the test phone held upright, each bar
     * lays its parts either side of it where they fit, in the strip the hidden status bar leaves, and
     * otherwise below it; either way no word and no button is under it, and nothing is squeezed onto more
     * lines than below the camera. Only the banner's own surface, which a tap anywhere on goes live, reaches
     * behind it. The camera's bounding rect as the test phone gives it, from the screen's top edge, and as an
     * emulator gave a punch hole's, around the hole alone: taken for one on the bar's sides, that kept the
     * viewer's title to one letter a line.
     */
    @Test
    fun theBarsGoBesideACameraInTheMiddleWithNothingUnderIt() {
        var banner by mutableStateOf(true)
        var cameraTop by mutableStateOf(0.dp)
        var windowOffset = Offset.Zero
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                // The camera in the window's coordinates, where the bars look for it, from where this sits in the window.
                var offset by remember { mutableStateOf<Offset?>(null) }
                val camera = with(density) { Rect(CAMERA_LEFT.toPx(), cameraTop.toPx(), CAMERA_RIGHT.toPx(), CAMERA_BOTTOM.toPx()) }
                Column(Modifier.requiredWidth(TEST_PHONE_WIDTH).testTag(BAR).onGloballyPositioned { offset = it.boundsInWindow().topLeft }) {
                    offset?.let { at ->
                        windowOffset = at
                        CompositionLocalProvider(LocalCutout provides listOf(camera.translate(at))) {
                            BesideCutout(Modifier.testTag(TOP)) { cutout ->
                                if (banner) {
                                    ReplayBanner(onLive = {}, cutout = cutout)
                                } else {
                                    ViewingBar(LONGEST_DAY_MS, unreadable = 0, onBack = {}, cutout = cutout)
                                }
                            }
                        }
                    }
                }
            }
        }
        for (shown in listOf(true, false)) {
            for ((scale, top) in listOf(1f, 2f).flatMap { scale -> listOf(0.dp, HOLE_TOP).map { scale to it } }) {
                banner = shown
                fontScale = scale
                cameraTop = top
                rule.waitForIdle()
                val case = "${if (shown) "the banner" else "the viewer's bar"} at a text size of $scale, the camera's rect from $top"
                val camera = with(rule.density) { Rect(CAMERA_LEFT.toPx(), top.toPx(), CAMERA_RIGHT.toPx(), CAMERA_BOTTOM.toPx()) }
                val bar = rule.onNodeWithTag(TOP).fetchSemanticsNode().boundsInWindow(windowOffset)
                assertTrue("$case: the bar at $bar does not start at the top", bar.top <= windowOffset.y + 1)
                // At most the camera's height and two rows of the bar's, as below it with its title on two lines.
                val tallest = with(rule.density) { CAMERA_BOTTOM.toPx() + 2 * TARGET_SIZE.toPx() * scale }
                assertTrue("$case: the bar is ${bar.height} px tall", bar.height <= tallest)
                val words = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                val controls = rule.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
                    .filterNot { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Replay") }
                assertTrue("$case: nothing to check", words.isNotEmpty() && (shown || controls.isNotEmpty()))
                for (node in words + controls) {
                    val at = node.boundsInWindow(windowOffset).translate(-windowOffset)
                    assertFalse("$case: ${node.config} at $at is under the camera at $camera", at.overlaps(camera))
                }
                // The banner's words fit beside the camera at either size; the viewer's title only at the default,
                // and at the largest the bar starts below the camera.
                val firstWord = words.minOf { it.boundsInWindow(windowOffset).top } - windowOffset.y
                val beside = shown || scale == 1f
                assertEquals("$case: its words start at $firstWord px, the camera's bottom at ${camera.bottom}", beside, firstWord < camera.bottom)
            }
        }
    }

    /** Where [this] node is in the window, from where the test's content sits in it. */
    private fun SemanticsNode.boundsInWindow(windowOffset: Offset): Rect = boundsInRoot.translate(windowOffset)

    private companion object {
        const val BAR = "bar"
        const val TOP = "top"

        /** 2026-12-28, a Monday, at 23:59 in the device's time zone. */
        val LONGEST_DAY_MS = Calendar.getInstance().apply { set(2026, 11, 28, 23, 59, 0) }.timeInMillis

        /** The test phone upright, 1080 px across at 420 dpi, and its camera's bounding rect, x 511 to 569 and y 0 to 103 px. */
        val TEST_PHONE_WIDTH = (1080 / 2.625).dp
        val CAMERA_LEFT = (511 / 2.625).dp
        val CAMERA_RIGHT = (569 / 2.625).dp
        val CAMERA_BOTTOM = (103 / 2.625).dp

        /** Where an emulated punch hole's own bounding rect started, y 45 px. */
        val HOLE_TOP = (45 / 2.625).dp
    }
}
