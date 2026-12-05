package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The timeline shows where the recording has nothing recorded, by sight and in words. */
@RunWith(AndroidJUnit4::class)
class TimelineTest {

    @get:Rule
    val rule = createComposeRule()

    private var playback by mutableStateOf<Playback>(Playback.finished(startNs = 0L, endNs = LENGTH_NS, nowNs = LENGTH_NS))

    /** A finished recording of two minutes with nothing recorded from 1:00 to 1:30, on the monitor's black. */
    private fun show() {
        rule.setContent {
            Box(Modifier.background(MonitorColors.Background).padding(top = 48.dp).requiredWidth(WIDTH).testTag(BAR)) {
                PlaybackBar(
                    playback = playback,
                    startNs = 0L,
                    nowNs = LENGTH_NS,
                    endNs = LENGTH_NS,
                    recordingSeconds = LENGTH_NS / 1_000_000_000L,
                    settings = DisplaySettings(),
                    onSettings = {},
                    onTogglePause = {},
                    onScrub = {},
                    onSeek = {},
                    onSpeed = {},
                    onLive = {},
                    onJump = {},
                    onOpenSettings = {},
                    finished = true,
                    gaps = listOf(TimelineGap(GAP_FROM_NS, GAP_TO_NS)),
                )
            }
        }
    }

    /**
     * Read along the line, which is centred in the timeline's 24 dp at the top of the bar, and runs
     * between the knob's centre at either end: 12 dp in from each side, then half the knob's 10 dp.
     */
    @Test
    fun theLineBreaksWhereNothingWasRecorded() {
        show()
        rule.waitForIdle()
        val image = rule.onNodeWithTag(BAR).captureToImage().toPixelMap()
        val density = rule.density.density
        val lineY = (12.dp.value * density).toInt()
        val lineStart = 17.dp.value * density
        val lineWidth = image.width - 2 * lineStart
        fun brightnessAt(fraction: Float): Float {
            val pixel = image[(lineStart + fraction * lineWidth).toInt(), lineY]
            return maxOf(pixel.red, pixel.green, pixel.blue)
        }
        // The line ahead of the knob is the secondary grey at 30%, about 0.18 on black.
        for (fraction in listOf(0.25f, 0.45f, 0.8f, 0.95f)) assertTrue("line at $fraction: ${brightnessAt(fraction)}", brightnessAt(fraction) > 0.1f)
        for (fraction in listOf(0.52f, 0.625f, 0.73f)) assertTrue("break at $fraction: ${brightnessAt(fraction)}", brightnessAt(fraction) < 0.03f)
    }

    @Test
    fun aScreenReaderHearsWhenTheKnobIsInAGap() {
        show()
        val timeline = rule.onNodeWithContentDescription("Recording timeline")
        timeline.assert(hasStateDescription("0 seconds into 2 minutes"))
        playback = Playback.Past(anchorNs = 75_000_000_000L, anchorNowNs = LENGTH_NS, speed = 1f, paused = true, endNs = LENGTH_NS)
        rule.waitForIdle()
        timeline.assert(hasStateDescription("1 minute 15 seconds into 2 minutes, in a gap"))
        // Recording resumed at the gap's end, so that moment is no longer in it.
        playback = Playback.Past(anchorNs = GAP_TO_NS, anchorNowNs = LENGTH_NS, speed = 1f, paused = true, endNs = LENGTH_NS)
        rule.waitForIdle()
        timeline.assert(hasStateDescription("1 minute 30 seconds into 2 minutes"))
    }

    private companion object {
        const val BAR = "bar"
        const val LENGTH_NS = 120_000_000_000L
        const val GAP_FROM_NS = 60_000_000_000L
        const val GAP_TO_NS = 90_000_000_000L
        val WIDTH = 411.dp
    }
}
