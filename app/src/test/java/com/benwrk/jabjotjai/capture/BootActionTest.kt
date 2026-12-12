package com.benwrk.jabjotjai.capture

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class BootActionTest {

    private val deviceWallMs = 1_796_160_000_000

    /** The start-up after the one the segment was captured in, its broadcast coming two minutes after the device started. */
    private val startUp = StartUp(count = 12, deviceWallMs = deviceWallMs, nowWallMs = deviceWallMs + 2 * 60_000)

    private fun running(capturingWallMs: Long?, startUp: Int = 11, noticedStartUp: Int = 12) = RunningCapture(
        "20261201T200000Z-abcd",
        File("20261201T200000Z-abcd.jsonl"),
        "A1B2C3D4",
        "Polar H10 A1B2C3D4",
        "00:11:22:33:44:55",
        capturingWallMs = capturingWallMs,
        startUp = startUp,
        noticedStartUp = noticedStartUp,
    )

    /** Stopped with its last line at [lastWallMs], with the exit [reasonCode], or no record of it as a restart leaves. */
    private fun stopped(lastWallMs: Long, running: RunningCapture = running(lastWallMs), reasonCode: Int? = null) = UncleanEnd(
        running,
        EndingNote(
            segment = running.segment,
            notedWallMs = startUp.nowWallMs,
            lastLine = Stamp(lastWallMs, 0),
            exit = reasonCode?.let { ProcessExit("", it, wallMs = lastWallMs) },
        ),
    )

    private fun action(unclean: UncleanEnd, startUp: StartUp = this.startUp, mayStart: Boolean = true) =
        BootAction.of(Recovery.Found(unclean), startUp, mayStart)

    @Test
    fun aRecordingTheRestartStoppedIsResumedOrWithoutBluetoothSaid() {
        val byRestart = stopped(deviceWallMs - 40_000)
        assertEquals(BootAction.Resume(byRestart), action(byRestart))
        assertEquals(BootAction.NotifyRestart(byRestart), action(byRestart, mayStart = false))
        val asLongBefore = stopped(deviceWallMs - StartUp.SHUTDOWN_MS)
        assertEquals(BootAction.Resume(asLongBefore), action(asLongBefore))
    }

    /**
     * Only Android's system process restarted, three days after the device itself started, whose
     * clock of its own start runs on. This used to read as a stop after the start-up, as a
     * force-stop's is, and the rest of the night went unrecorded.
     */
    @Test
    fun aRecordingStoppedByTheSystemProcessRestartingIsResumed() {
        val stoppedWallMs = deviceWallMs + 3 * 24 * 3_600_000L
        val systemRestart = startUp.copy(nowWallMs = stoppedWallMs + 60_000)
        val bySystemRestart = stopped(stoppedWallMs)
        assertEquals(BootAction.Resume(bySystemRestart), action(bySystemRestart, systemRestart))
        // One that stopped well before it is said, as before a restart of the device.
        val longBefore = stopped(stoppedWallMs - StartUp.SHUTDOWN_MS)
        assertEquals(BootAction.Notify(longBefore), action(longBefore, systemRestart))
    }

    /** Its file gets no line while it waits, so it used to read as stopped when its sensor went. */
    @Test
    fun aRecordingThatHadWaitedForItsSensorForHoursIsResumed() {
        val waiting = stopped(lastWallMs = deviceWallMs - 3 * 3_600_000L, running = running(capturingWallMs = deviceWallMs - 60_000))
        assertEquals(BootAction.Resume(waiting), action(waiting))
        assertEquals(deviceWallMs - 60_000, waiting.capturedUntilWallMs)
    }

    /**
     * The boot broadcast resumes only what the restart stopped. A crash just before it is said, as it was
     * before a first crash resumed by itself (decision `0139`): that is the watchdog's and the re-created
     * service's to do, and a restart cancels the one and ends the other.
     */
    @Test
    fun aForceStopOrCrashJustBeforeTheRestartIsSaidNotResumed() {
        for (code in listOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_CRASH)) {
            val stoppedByItself = stopped(deviceWallMs - 40_000, reasonCode = code)
            assertEquals(BootAction.Notify(stoppedByItself), action(stoppedByItself))
        }
    }

    @Test
    fun aStopLongBeforeTheRestartIsSaidOnceNotResumed() {
        val longBefore = stopped(deviceWallMs - StartUp.SHUTDOWN_MS - 1)
        assertEquals(BootAction.Notify(longBefore), action(longBefore))
        // Noticed before this start-up: said or offered then, so not again.
        assertEquals(BootAction.None, action(stopped(deviceWallMs - 3_600_000, running(deviceWallMs - 3_600_000, noticedStartUp = 11))))
    }

    @Test
    fun aStopWithNoStartUpSinceIsLeftToTheOfferAsAfterAForceStop() {
        // Since Android 15 the broadcast also comes on first opening the app after a force-stop. Even a
        // stop of unknown cause minutes ago, which a restart would explain, is then not resumed unasked.
        val minutesAgo = startUp.nowWallMs - 60_000
        assertEquals(BootAction.None, action(stopped(minutesAgo, running(minutesAgo, startUp = 12))))
        assertEquals(BootAction.None, action(stopped(minutesAgo, running(minutesAgo, startUp = 12), ApplicationExitInfo.REASON_USER_REQUESTED)))
        assertEquals(BootAction.None, BootAction.of(Recovery.None, startUp, mayStart = true))
    }

    @Test
    fun anEndTheAppWroteItselfWasSaidThenAndIsNeverResumed() {
        val ended = running(deviceWallMs - 40_000).copy(endReason = "error")
        assertEquals(BootAction.None, action(stopped(deviceWallMs - 40_000, ended)))
    }

    /** As when the device is still full after the restart. It used to read as nothing having stopped. */
    @Test
    fun aRecordingThatMayHaveStoppedIsSaidOnce() {
        val cannotTell = Recovery.Failed("No space left on device", running(deviceWallMs - 40_000))
        assertEquals(BootAction.NotifyUnknown("No space left on device"), BootAction.of(cannotTell, startUp, mayStart = true))
        // Neither at the next start-up, nor on opening the app after a force-stop.
        assertEquals(BootAction.None, BootAction.of(cannotTell, startUp.copy(count = 13), mayStart = true))
        assertEquals(BootAction.None, BootAction.of(cannotTell.copy(running = running(null, startUp = 12)), startUp, mayStart = true))
    }

    /**
     * A resume the restart cut short before its segment held its first line, of a stop noticed in the
     * start-up before, which remembered that stop again: said as not resumed, with or without Bluetooth,
     * as the watchdog and the re-created capture service say it. The restart took both, and nothing said
     * it, as though the recording had resumed. With no start-up since the stop was noticed, as when the
     * app is opened after a force-stop, it is left to the offer.
     */
    @Test
    fun aResumeTheRestartCutShortIsSaidNotResumed() {
        val hourBefore = deviceWallMs - 3_600_000
        val failed = running(hourBefore, noticedStartUp = 11).copy(resumeFailed = true)
        assertEquals(BootAction.NotResumed(failed.segment), action(stopped(hourBefore, failed)))
        assertEquals(BootAction.NotResumed(failed.segment), action(stopped(hourBefore, failed), mayStart = false))
        assertEquals(BootAction.NotResumed(failed.segment), BootAction.of(Recovery.Failed("No space left on device", failed), startUp, mayStart = true))
        val noStartUpSince = running(startUp.nowWallMs - 60_000, startUp = 12, noticedStartUp = 12).copy(resumeFailed = true)
        assertEquals(BootAction.None, action(stopped(startUp.nowWallMs - 60_000, noStartUpSince)))
        // Said once: once said, it is no longer a failed resume.
        assertEquals(BootAction.None, action(stopped(hourBefore, failed.copy(resumeFailed = false, stopSaid = true))))
    }

    @Test
    fun whereStartUpsAreNotCountedTheDevicesClockTellsThem() {
        val uncounted = startUp.copy(count = null)
        val byRestart = stopped(deviceWallMs - 40_000)
        assertEquals(BootAction.Resume(byRestart), action(byRestart, uncounted))
        assertEquals(BootAction.None, action(stopped(deviceWallMs + 40_000), uncounted))
    }
}
