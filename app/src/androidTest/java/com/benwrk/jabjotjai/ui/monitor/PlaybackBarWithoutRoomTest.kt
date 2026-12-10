package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.Playback
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The playback bar given less height than the part of the timeline's target that reaches over the chart,
 * as the monitor gives it in a window 220 dp tall, the smallest the operating system lets a window be
 * resized to: there the bar threw `IllegalStateException: Size(578 x -63) is out of range` (an emulator,
 * resized with `wm size`), since the reach was taken off a height smaller than itself.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackBarWithoutRoomTest {

    @get:Rule
    val rule = createComposeRule()

    private var height by mutableStateOf(TARGET_SIZE)

    @Test
    fun givenLessHeightThanTheTimelineReachesUpItIsLaidOutWithinThatHeight() {
        rule.setContent {
            // Room above for the part of the timeline's target that is over the chart.
            Box(Modifier.padding(top = 48.dp).requiredWidth(411.dp).height(height)) {
                PlaybackBar(
                    playback = Playback.Live,
                    startNs = 0L,
                    nowNs = 2 * MINUTE_NS,
                    endNs = 2 * MINUTE_NS,
                    settings = DisplaySettings(),
                    onSettings = {},
                    onTogglePause = {},
                    onScrub = {},
                    onSeek = {},
                    onSpeed = {},
                    onJump = {},
                    onOpenSettings = {},
                    modifier = Modifier.fillMaxWidth().testTag(BAR),
                )
            }
        }
        for (given in listOf<Dp>(TARGET_SIZE, 23.dp, 12.dp, 1.dp, 0.dp)) {
            height = given
            rule.waitForIdle()
            val bar = rule.onNodeWithTag(BAR).getUnclippedBoundsInRoot()
            assertTrue("given $given, the bar is ${bar.bottom - bar.top} tall", bar.bottom - bar.top in 0.dp..given + 0.5.dp)
            rule.onNodeWithContentDescription("Recording timeline").assertExists()
        }
    }

    private companion object {
        const val BAR = "bar"
        const val MINUTE_NS = 60_000_000_000L
    }
}
