package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.DisplaySettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the app says that a resumed recording's beep waits for the app to be opened (decision `0067`). */
class ResumedBeepTest {

    private val inBackground = DisplaySettings(beep = true, beepInBackground = true)

    @Test
    fun aResumedRecordingsBeepWaitsForTheAppFromAndroid17() {
        assertFalse(ResumedBeep.waitsForTheApp(36))
        assertTrue(ResumedBeep.waitsForTheApp(37))
        assertTrue(ResumedBeep.waitsForTheApp(38))
    }

    @Test
    fun theNoticeSaysSoOnlyWhileTheBeepIsWantedInTheBackground() {
        assertTrue(ResumedBeep.saidInNotice(37, inBackground))
        // Heard only with the monitor on screen, which takes opening the app anyway.
        assertFalse(ResumedBeep.saidInNotice(37, inBackground.copy(beepInBackground = false)))
        // The background setting is kept while the beep is muted, but nothing sounds.
        assertFalse(ResumedBeep.saidInNotice(37, inBackground.copy(beep = false)))
        assertFalse(ResumedBeep.saidInNotice(36, inBackground))
    }
}
