package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class BootActionTest {

    private val running = RunningCapture("20261201T200000Z-abcd", File("20261201T200000Z-abcd.jsonl"), "600D732D", "Polar H10 600D732D", "00:11:22:33:44:55")
    private val bootWallMs = 1_796_160_000_000

    private fun stopped(lastWallMs: Long?) = UncleanEnd(
        running,
        EndingNote(segment = running.segment, notedWallMs = bootWallMs + 60_000, lastLine = lastWallMs?.let { Stamp(it, 0) }),
    )

    private fun action(lastWallMs: Long?, mayStart: Boolean = true) = BootAction.of(Recovery.Found(stopped(lastWallMs)), bootWallMs, mayStart)

    @Test
    fun aRecordingTheRestartStoppedIsResumedOrWithoutBluetoothSaid() {
        val last = bootWallMs - 40_000
        assertEquals(BootAction.Resume(stopped(last)), action(last))
        assertEquals(BootAction.Notify(stopped(last)), action(last, mayStart = false))
    }

    @Test
    fun aRecordingStoppedAfterStartingUpIsNotTheRestartsAsAfterAForceStop() {
        // Since Android 15 the broadcast also comes on first opening the app after a force-stop.
        assertEquals(BootAction.None, action(bootWallMs + 3_600_000))
    }

    @Test
    fun aRecordingStoppedLongBeforeOrWithNoLastLineIsLeftToTheOffer() {
        assertEquals(BootAction.None, action(bootWallMs - BootAction.SHUTDOWN_MS - 1))
        assertEquals(BootAction.Resume(stopped(bootWallMs - BootAction.SHUTDOWN_MS)), action(bootWallMs - BootAction.SHUTDOWN_MS))
        assertEquals(BootAction.None, action(null))
        assertEquals(BootAction.None, BootAction.of(Recovery.None, bootWallMs, mayStart = true))
    }
}
