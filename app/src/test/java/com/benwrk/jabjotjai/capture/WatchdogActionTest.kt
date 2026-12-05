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
            WatchdogAction.NotifyUnknown("the note cannot be read"),
            WatchdogAction.of(Recovery.Failed("the note cannot be read", running), mayStart = true),
        )
    }
}
