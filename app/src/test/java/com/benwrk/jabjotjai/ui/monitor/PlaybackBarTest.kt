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
        assertEquals(VOLUME_SLIDER_WIDTH, volumeSliderWidth(BUTTON_SIZE + VOLUME_SLIDER_WIDTH))
    }

    /** Portrait on the test phone left the speaker and slider about 70 dp, so the slider gives way. */
    @Test
    fun theSliderTakesWhatIsLeftAfterTheSpeaker() {
        assertEquals(34.dp, volumeSliderWidth(70.dp))
        assertEquals(MIN_VOLUME_SLIDER_WIDTH, volumeSliderWidth(BUTTON_SIZE + MIN_VOLUME_SLIDER_WIDTH))
    }

    @Test
    fun belowTheNarrowestUsableWidthThereIsNoSlider() {
        assertNull(volumeSliderWidth(BUTTON_SIZE + MIN_VOLUME_SLIDER_WIDTH - 1.dp))
        assertNull(volumeSliderWidth(BUTTON_SIZE))
        assertNull(volumeSliderWidth(0.dp))
    }
}
