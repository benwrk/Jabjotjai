package com.benwrk.jabjotjai.capture

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Which recordings the app resumes unasked when it is told it was updated, or opened after it was. */
class UpdatedLatelyTest {

    private val running = RunningCapture("20261201T080000Z-abcd", File("20261201T080000Z-abcd.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
    private val stoppedWallMs = 1_796_160_000_000

    private fun stopped(reasonCode: Int, lastLine: Stamp? = Stamp(stoppedWallMs, 0)) =
        UncleanEnd(
            running,
            EndingNote(segment = running.segment, notedWallMs = stoppedWallMs, lastLine = lastLine, exit = ProcessExit("", reasonCode, stoppedWallMs)),
        )

    private val byUpdate = stopped(ApplicationExitInfo.REASON_PACKAGE_UPDATED)

    @Test
    fun oneAnUpdateHasJustStoppedIsResumed() {
        assertTrue(byUpdate.updatedLately(stoppedWallMs + 400))
        assertTrue(byUpdate.updatedLately(stoppedWallMs + RESUME_AFTER_UPDATE_MS))
    }

    /** Until 2026-12-05 it resumed whenever the app was next opened, however long the strap had been off. */
    @Test
    fun oneAnUpdateStoppedYesterdayIsNot() {
        assertFalse(byUpdate.updatedLately(stoppedWallMs + RESUME_AFTER_UPDATE_MS + 1))
        assertFalse(stopped(ApplicationExitInfo.REASON_PACKAGE_UPDATED, lastLine = null).updatedLately(stoppedWallMs))
    }

    /** Until 2026-12-05 the next update resumed one the operating system had stopped, said and left unanswered. */
    @Test
    fun oneStoppedOtherwiseIsNotThisUpdatesToResume() {
        assertFalse(stopped(ApplicationExitInfo.REASON_LOW_MEMORY).updatedLately(stoppedWallMs + 400))
    }
}
