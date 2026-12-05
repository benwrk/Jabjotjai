package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every control on the playback bar takes a finger: at least 48 by 48 dp of its own, whole, and not
 * shared with another, on a phone held either way, at the default text size and the largest. Run on a
 * device or an emulator; CI runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackBarTargetsTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)
    private var finished by mutableStateOf(false)
    private var scrubs = 0
    private var seeks = 0

    private fun show() {
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                // Room above for the part of the timeline's target that is over the chart.
                Box(Modifier.padding(top = 48.dp).requiredWidth(width).testTag(BAR)) {
                    PlaybackBar(
                        playback = if (finished) Playback.finished(startNs = 0L, endNs = 2 * MINUTE_NS, nowNs = 2 * MINUTE_NS) else Playback.Live,
                        startNs = 0L,
                        nowNs = 2 * MINUTE_NS,
                        endNs = 2 * MINUTE_NS,
                        recordingSeconds = 120,
                        settings = DisplaySettings(),
                        onSettings = {},
                        onTogglePause = {},
                        onScrub = { scrubs++ },
                        onSeek = { seeks++ },
                        onSpeed = {},
                        onLive = {},
                        onJump = {},
                        onOpenSettings = {},
                        finished = finished,
                    )
                }
            }
        }
    }

    private fun controls(): List<Pair<String, Rect>> {
        val adjustable = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        return rule.onAllNodes(hasClickAction() or adjustable).fetchSemanticsNodes().map { node ->
            val at = node.positionInRoot
            node.config.toString() to Rect(at.x, at.y, at.x + node.size.width, at.y + node.size.height)
        }
    }

    private fun assertEveryControlTakesAFinger(count: Int) {
        rule.waitForIdle()
        val case = "$width at a text size of $fontScale, finished: $finished"
        val target = with(rule.density) { 48.dp.toPx() }
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode().let { Rect(it.positionInRoot.x, 0f, it.positionInRoot.x + it.size.width, Float.MAX_VALUE) }
        val controls = controls()
        assertEquals("$case: ${controls.joinToString("\n") { it.first }}", count, controls.size)
        for ((name, at) in controls) {
            assertTrue("$case: $name takes $at, less than $target px", at.width >= target - 1 && at.height >= target - 1)
            assertTrue("$case: $name at $at is cut by the bar at $bar", at.left >= bar.left - 1 && at.right <= bar.right + 1)
        }
        for ((i, one) in controls.withIndex()) {
            for (other in controls.drop(i + 1)) {
                assertTrue(
                    "$case: ${one.first} at ${one.second} overlaps ${other.first} at ${other.second}",
                    !one.second.deflate(1f).overlaps(other.second.deflate(1f)),
                )
            }
        }
    }

    @Test
    fun everyControlTakesAFingerOnAPhoneAtTheDefaultAndTheLargestTextSize() {
        show()
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                finished = false
                // The timeline, the three beside the time, the time, LIVE, the speaker, its volume, the speed and the cog.
                assertEveryControlTakesAFinger(count = 10)
                finished = true
                // A finished recording has no LIVE, speaker or volume, and its time does not switch.
                assertEveryControlTakesAFinger(count = 7)
            }
        }
    }

    /** The part of the timeline's target over the chart takes a touch, though it is outside the bar. */
    @Test
    fun aTouchJustAboveTheTimelineMovesIt() {
        show()
        rule.waitForIdle()
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode().positionInRoot
        rule.onRoot().performTouchInput {
            down(Offset(bar.x + 100.dp.toPx(), bar.y - 12.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(1, seeks)
        assertTrue(scrubs >= 1)
    }

    private companion object {
        const val BAR = "bar"
        const val MINUTE_NS = 60_000_000_000L

        /** A narrow phone upright, the test phone upright, and the test phone on its side. */
        val PHONE_WIDTHS: List<Dp> = listOf(360.dp, 411.dp, 891.dp)
    }
}
