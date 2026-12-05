// `Dp` is a value class, so `assertEquals` compares two boxed `Dp`s; the IDE reads the expected one as
// the `float` it wraps, against a `Dp`.
@file:Suppress("AssertBetweenInconvertibleTypes")

package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackBarTest {

    @Test
    fun theSliderHasItsFullWidthWhereThereIsRoom() {
        assertEquals(VOLUME_SLIDER_WIDTH, volumeSliderWidth(600.dp))
        assertEquals(VOLUME_SLIDER_WIDTH, volumeSliderWidth(TARGET_SIZE + VOLUME_SLIDER_WIDTH))
    }

    /** Widths at which the speaker and the slider share what the other controls leave. */
    @Test
    fun theSliderTakesWhatIsLeftAfterTheSpeaker() {
        assertEquals(72.dp, volumeSliderWidth(120.dp))
        assertEquals(MIN_VOLUME_SLIDER_WIDTH, volumeSliderWidth(TARGET_SIZE + MIN_VOLUME_SLIDER_WIDTH))
    }

    @Test
    fun belowTheNarrowestUsableWidthThereIsNoSlider() {
        assertNull(volumeSliderWidth(TARGET_SIZE + MIN_VOLUME_SLIDER_WIDTH - 1.dp))
        assertNull(volumeSliderWidth(TARGET_SIZE))
        assertNull(volumeSliderWidth(0.dp))
    }

    /** The widths on the test phone at the default text size, in dp: the bar's 403 upright and 847 on its side. */
    @Test
    fun theControlsTakeOneRowWhereTheyAllFitAndOtherwiseTwo() {
        assertEquals(PlaybackRows.ONE, planPlayback(width = 847, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.ONE, planPlayback(width = 500, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 499, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 403, transport = 225, live = 62, sound = 116, end = 97))
    }

    /** At the largest text size on a narrow phone, the time leaves LIVE no room beside it. */
    @Test
    fun liveGoesBelowWhereTheTimeLeavesItNoRoom() {
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 380, transport = 290, live = 90, sound = 116, end = 126))
        assertEquals(PlaybackRows.LIVE_BELOW, planPlayback(width = 379, transport = 290, live = 90, sound = 116, end = 126))
    }

    /** A finished recording has no LIVE and no sound. */
    @Test
    fun aFinishedRecordingsFewerControlsFitOneRowUpright() {
        assertEquals(PlaybackRows.ONE, planPlayback(width = 403, transport = 225, live = 0, sound = 0, end = 97))
    }
}
