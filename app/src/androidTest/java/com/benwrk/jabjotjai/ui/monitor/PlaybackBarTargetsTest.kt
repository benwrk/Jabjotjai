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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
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
import org.junit.Assert.assertFalse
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
    private var playback by mutableStateOf<Playback>(Playback.Live)
    private val finished get() = (playback as? Playback.Past)?.endNs != null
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
                        playback = playback,
                        startNs = 0L,
                        nowNs = 2 * MINUTE_NS,
                        endNs = 2 * MINUTE_NS,
                        settings = DisplaySettings(),
                        onSettings = {},
                        onTogglePause = {},
                        onScrub = { scrubs++ },
                        onSeek = { seeks++ },
                        onSpeed = {},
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
                val case = "$across at a text size of $scale"
                // The timeline, the three beside the time, the speaker, its volume, the speed and the cog. The
                // playback bar had a LIVE button too until decision 0133, and its time switched at live, where
                // it now shows LIVE and takes no tap.
                playback = Playback.Live
                rule.assertEveryControlTakesAFinger(BAR, "$case, live", count = 8)
                rule.assertTextIsWhole(BAR, "$case, live")
                // In the past the time switches between behind live and from the start.
                playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
                rule.assertEveryControlTakesAFinger(BAR, "$case, in the past", count = 9)
                rule.assertTextIsWhole(BAR, "$case, in the past")
                // A finished recording's time does not switch. It has the speaker and the volume since the beep
                // follows it too (decision 0096), where it had neither.
                playback = Playback.finished(startNs = 0L, endNs = 2 * MINUTE_NS, nowNs = 2 * MINUTE_NS)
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
        // At live the time says so, and how long the recording is, and is no button (decision 0133).
        val atLive = rule.onNodeWithContentDescription("Live, in a recording of 2 minutes").fetchSemanticsNode()
        assertFalse("the time at live takes a tap", atLive.config.contains(SemanticsActions.OnClick))
        assertEquals(null, atLive.config.getOrNull(SemanticsProperties.Role))

        playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
        rule.onNodeWithContentDescription("1 minute behind live, in a recording of 2 minutes").assert(button)

        playback = Playback.finished(startNs = 0L, endNs = 2 * MINUTE_NS, nowNs = 2 * MINUTE_NS)
        rule.waitForIdle()
        timeline.assert(hasStateDescription("0 seconds into 2 minutes"))
    }

    private companion object {
        const val BAR = "bar"
        const val MINUTE_NS = 60_000_000_000L
    }
}
