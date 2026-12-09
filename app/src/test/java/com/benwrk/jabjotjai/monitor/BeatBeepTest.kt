package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the beat beep sounds: the past on the screen in front, or the running recording (decision `0096`). */
class BeatBeepTest {

    private val s = 1_000_000_000L
    private val on = DisplaySettings(beep = true)
    private val playing = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 1f, paused = false)
    private val beats = listOf(201 * s, 202 * s)

    private fun shown(playback: Playback) = Shown(playback, MonitorSnapshot.EMPTY.copy(beats = beats))

    /**
     * A screen showing the past in front silences the running recording's beep, playing or paused, at any
     * speed: what it shows is then heard, or nothing. The running recording's past was heard as it is now;
     * the viewer's was not heard at all, the running recording beeping under it.
     */
    @Test
    fun theRunningRecordingIsSilentWhileAScreenShowingThePastIsInFront() {
        for (monitorOnScreen in listOf(true, false)) {
            assertEquals(BeepFollows.PAST, beepFollows(on, recording = true, monitorOnScreen, pastInFront = true))
            assertEquals(BeepFollows.PAST, beepFollows(on.copy(beepInBackground = true), recording = true, monitorOnScreen, pastInFront = true))
        }
        assertEquals("the viewer with nothing recording", BeepFollows.PAST, beepFollows(on, recording = false, monitorOnScreen = false, pastInFront = true))
    }

    /** Once no screen shows the past, the running recording is heard by its own rules again. */
    @Test
    fun theRunningRecordingIsHeardByItsOwnRulesOnceNoPastIsInFront() {
        assertEquals(BeepFollows.LIVE, beepFollows(on, recording = true, monitorOnScreen = true, pastInFront = false))
        assertEquals(BeepFollows.NOTHING, beepFollows(on, recording = true, monitorOnScreen = false, pastInFront = false))
        assertEquals(BeepFollows.LIVE, beepFollows(on.copy(beepInBackground = true), recording = true, monitorOnScreen = false, pastInFront = false))
        assertEquals(BeepFollows.NOTHING, beepFollows(on.copy(beepInBackground = true), recording = false, monitorOnScreen = false, pastInFront = false))
    }

    @Test
    fun withTheBeepOffNothingIsHeard() {
        val off = DisplaySettings(beep = false, beepInBackground = true)
        assertEquals(BeepFollows.NOTHING, beepFollows(off, recording = true, monitorOnScreen = true, pastInFront = false))
        assertEquals(BeepFollows.NOTHING, beepFollows(off, recording = true, monitorOnScreen = true, pastInFront = true))
    }

    /**
     * A screen in front showing the past plays its beats up to 2×, and holds the beep silent paused or
     * faster; at live, or off screen, it has no past to be heard. Off screen, the running recording's past
     * was heard in the background with the beep set to go on there.
     */
    @Test
    fun aScreenShowsItsPastToBeHeardOnlyWhileItIsOnScreen() {
        assertEquals(listOf(301 * s, 302 * s), pastInFront(onScreen = true, pageShown = true, shown(playing)))
        assertEquals(listOf(300_500_000_000L, 301 * s), pastInFront(onScreen = true, pageShown = true, shown(playing.copy(speed = 2f))))
        assertEquals(emptyList<Long>(), pastInFront(onScreen = true, pageShown = true, shown(playing.copy(paused = true))))
        assertEquals(emptyList<Long>(), pastInFront(onScreen = true, pageShown = true, shown(playing.copy(speed = 4f))))
        assertNull(pastInFront(onScreen = true, pageShown = true, shown(Playback.Live)))
        assertNull(pastInFront(onScreen = false, pageShown = true, shown(playing)))
        assertNull(pastInFront(onScreen = false, pageShown = true, shown(playing.copy(paused = true))))
    }

    /**
     * A page that a back gesture previews, or one giving way to another, is composed and on screen, but
     * is not the page the app is on (decision `0055`): its past is not heard, playing or paused, so the
     * page in front, a monitor at live among them, is not silenced by one only glimpsed. Both were heard
     * as the page in front was.
     */
    @Test
    fun aPagePreviewedByABackGestureOrGivingWayHasNoPastToBeHeard() {
        assertNull(pastInFront(onScreen = true, pageShown = false, shown(playing)))
        assertNull(pastInFront(onScreen = true, pageShown = false, shown(playing.copy(paused = true))))
    }
}
