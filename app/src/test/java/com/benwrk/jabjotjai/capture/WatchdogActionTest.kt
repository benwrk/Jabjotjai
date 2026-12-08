package com.benwrk.jabjotjai.capture

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WatchdogActionTest {

    private val running = RunningCapture("20261201T080000Z-abcd", File("20261201T080000Z-abcd.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")

    private fun stopped(reasonCode: Int?) = UncleanEnd(
        running,
        EndingNote(segment = running.segment, notedWallMs = 1000, exit = reasonCode?.let { ProcessExit("", it, wallMs = 900) }),
    )

    private fun found(reasonCode: Int?) = Recovery.Found(stopped(reasonCode))

    @Test
    fun aStopNobodyChoseIsResumedWhereTheAppMayStartItAndOnlySaidWhereItMayNot() {
        for (code in listOf(ApplicationExitInfo.REASON_PACKAGE_UPDATED, ApplicationExitInfo.REASON_LOW_MEMORY)) {
            assertEquals(WatchdogAction.Resume(stopped(code)), WatchdogAction.of(found(code), mayStart = true))
            assertEquals(WatchdogAction.Notify(stopped(code)), WatchdogAction.of(found(code), mayStart = false))
        }
    }

    @Test
    fun anyOtherStopIsOnlySaidEvenWhereTheAppMayStartIt() {
        val offered = listOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_USER_REQUESTED,
            ApplicationExitInfo.REASON_USER_STOPPED,
            ApplicationExitInfo.REASON_PERMISSION_CHANGE,
            null,
        )
        for (code in offered) assertEquals(WatchdogAction.Notify(stopped(code)), WatchdogAction.of(found(code), mayStart = true))
    }

    @Test
    fun nothingStoppedIsLeftAloneAndAnUnreadableEndingIsSaid() {
        assertEquals(WatchdogAction.None, WatchdogAction.of(Recovery.None, mayStart = true))
        assertEquals(
            WatchdogAction.NotifyUnknown("the note cannot be read", running.segment),
            WatchdogAction.of(Recovery.Failed("the note cannot be read", running), mayStart = true),
        )
    }

    /**
     * Said by the watchdog or by the capture service the operating system re-created, whichever found it
     * first, a stop is not said again by the other: both said it, heard twice where they came more than a
     * second apart.
     */
    @Test
    fun aStopSaidAlreadyIsNotSaidAgain() {
        fun said(reasonCode: Int?) = Recovery.Found(stopped(reasonCode).let { it.copy(running = it.running.copy(stopSaid = true)) })
        assertEquals(WatchdogAction.Said, WatchdogAction.of(said(ApplicationExitInfo.REASON_CRASH), mayStart = true))
        assertEquals(WatchdogAction.Said, WatchdogAction.of(said(ApplicationExitInfo.REASON_LOW_MEMORY), mayStart = false))
        assertEquals(WatchdogAction.Said, WatchdogAction.of(Recovery.Failed("the note cannot be read", running.copy(stopSaid = true)), mayStart = true))
    }

    /** A stop said already that the app may resume is resumed all the same, and its resume is to be said. */
    @Test
    fun aStopSaidAlreadyIsResumedAndItsResumeIsToBeSaid() {
        val unsaid = WatchdogAction.of(found(ApplicationExitInfo.REASON_LOW_MEMORY), mayStart = true) as WatchdogAction.Resume
        assertEquals(false, unsaid.stopSaid)
        val stopped = stopped(ApplicationExitInfo.REASON_LOW_MEMORY).let { it.copy(running = it.running.copy(stopSaid = true)) }
        val said = WatchdogAction.of(Recovery.Found(stopped), mayStart = true)
        assertEquals(WatchdogAction.Resume(stopped), said)
        assertEquals(true, (said as WatchdogAction.Resume).stopSaid)
    }
}
