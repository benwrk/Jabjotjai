package com.benwrk.jabjotjai.monitor

import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The beep's attributes follow the music stream, which the volume keys set while the monitor shows
 * (`MediaVolumeKeys`), so they turn the beep up and down. Which stream attributes follow is the device's
 * audio policy's to say before the usage's own mapping (`AudioAttributes.toVolumeStreamType`, SDK 37
 * source, read 2026-12-09), so this is a fact of the device it runs on. That is only ever an emulator,
 * CI's or `api37DebugAndroidTest`'s, since the build runs no instrumented test on the test phone: what
 * its One UI does is not checked here.
 */
@RunWith(AndroidJUnit4::class)
class BeepAttributesTest {

    @Test
    fun theBeepFollowsTheMusicStreamTheVolumeKeysAreSetTo() {
        assertEquals(AudioManager.STREAM_MUSIC, BEEP_ATTRIBUTES.volumeControlStream)
    }
}
