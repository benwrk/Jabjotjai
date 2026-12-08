package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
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
 * shared with another, on a phone held either way, at the default text size and the largest; and a
 * screen reader can name each.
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
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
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

    @Test
    fun everyControlTakesAFingerAndItsTextIsWholeOnAPhoneAtEveryTextSize() {
        show()
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                finished = false
                val case = "$across at a text size of $scale"
                // The timeline, the three beside the time, the time, LIVE, the speaker, its volume, the speed and the cog.
                rule.assertEveryControlTakesAFinger(BAR, case, count = 10)
                rule.assertTextIsWhole(BAR, case)
                finished = true
                // A finished recording has no LIVE, and its time does not switch. It has the speaker and the
                // volume since the beep follows it too (decision 0096), where it had neither.
                rule.assertEveryControlTakesAFinger(BAR, "$case, finished", count = 8)
                rule.assertTextIsWhole(BAR, "$case, finished")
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

    @Test
    fun aScreenReaderHearsWhereTheTimelineIsAndThatWhatTakesATapIsAButton() {
        show()
        val timeline = rule.onNodeWithContentDescription("Recording timeline")
        timeline.assert(hasStateDescription("Live"))
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        rule.onNodeWithContentDescription("Speed 1×").assert(button)
        rule.onNodeWithContentDescription("0 seconds behind live, in a recording of 2 minutes").assert(button)
        rule.onNode(hasText("LIVE")).assert(button)

        finished = true
        rule.waitForIdle()
        timeline.assert(hasStateDescription("0 seconds into 2 minutes"))
    }

    private companion object {
        const val BAR = "bar"
        const val MINUTE_NS = 60_000_000_000L
    }
}
