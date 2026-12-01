package com.benwrk.jabjotjai.capture

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class BootActionTest {

    private val running = RunningCapture("20261201T200000Z-abcd", File("20261201T200000Z-abcd.jsonl"), "600D732D", "Polar H10 600D732D", "00:11:22:33:44:55")
    private val bootWallMs = 1_796_160_000_000

    /** Stopped with its last line at [lastWallMs], noted at [notedWallMs], with the exit [reasonCode], or no record of it as a restart leaves. */
    private fun stopped(lastWallMs: Long?, notedWallMs: Long = bootWallMs + 60_000, reasonCode: Int? = null) = UncleanEnd(
        running,
        EndingNote(
            segment = running.segment,
            notedWallMs = notedWallMs,
            lastLine = lastWallMs?.let { Stamp(it, 0) },
            exit = reasonCode?.let { ProcessExit("", it, wallMs = lastWallMs ?: 0) },
        ),
    )

    private fun action(unclean: UncleanEnd, mayStart: Boolean = true) = BootAction.of(Recovery.Found(unclean), bootWallMs, mayStart)

    @Test
    fun aRecordingTheRestartStoppedIsResumedOrWithoutBluetoothSaid() {
        val byRestart = stopped(bootWallMs - 40_000)
        assertEquals(BootAction.Resume(byRestart), action(byRestart))
        assertEquals(BootAction.NotifyRestart(byRestart), action(byRestart, mayStart = false))
        assertEquals(BootAction.Resume(stopped(bootWallMs - BootAction.SHUTDOWN_MS)), action(stopped(bootWallMs - BootAction.SHUTDOWN_MS)))
    }

    @Test
    fun aForceStopOrCrashJustBeforeTheRestartIsSaidNotResumed() {
        for (code in listOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_CRASH)) {
            val stoppedByItself = stopped(bootWallMs - 40_000, reasonCode = code)
            assertEquals(BootAction.Notify(stoppedByItself), action(stoppedByItself))
        }
    }

    @Test
    fun aStopLongBeforeTheRestartIsSaidOnceNotResumed() {
        val longBefore = stopped(bootWallMs - BootAction.SHUTDOWN_MS - 1)
        assertEquals(BootAction.Notify(longBefore), action(longBefore))
        // Noticed before this start-up: said or offered then, so not again.
        assertEquals(BootAction.None, action(stopped(bootWallMs - 3_600_000, notedWallMs = bootWallMs - 60_000)))
    }

    @Test
    fun aStopAfterStartingUpIsLeftToTheOfferAsAfterAForceStop() {
        // Since Android 15 the broadcast also comes on first opening the app after a force-stop.
        assertEquals(
            BootAction.None,
            action(stopped(bootWallMs + 3_600_000, notedWallMs = bootWallMs + 3_700_000, reasonCode = ApplicationExitInfo.REASON_USER_REQUESTED)),
        )
        assertEquals(BootAction.None, BootAction.of(Recovery.None, bootWallMs, mayStart = true))
    }
}
