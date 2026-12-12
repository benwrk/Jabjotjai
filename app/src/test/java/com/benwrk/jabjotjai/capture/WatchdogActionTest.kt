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

    /**
     * A crash, a native crash or an ANR is resumed once (decision `0139`), where it was only said, as the
     * stops below still are: a crash was in this list until then. One straight after another is said, as
     * the start of a loop, and none is resumed where the app may not start it.
     */
    @Test
    fun aCrashIsResumedOnceButNotStraightAfterAnother() {
        for (code in listOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)) {
            assertEquals(WatchdogAction.Resume(stopped(code)), WatchdogAction.of(found(code), mayStart = true))
            assertEquals(WatchdogAction.Notify(stopped(code)), WatchdogAction.of(found(code), mayStart = false))
            val again = stopped(code).copy(continuesCrash = true)
            assertEquals(WatchdogAction.Notify(again), WatchdogAction.of(Recovery.Found(again), mayStart = true))
        }
    }

    /**
     * A crash whose resume never made its segment, as when the resumed start crashed before its file held
     * its first line, is said as not resumed, not resumed again: the segment it would continue is the same
     * one each time, so the rule for a crash straight after another never sees a second, and it looped,
     * resumed and crashed at each start of the service.
     */
    @Test
    fun aCrashWhoseResumeNeverMadeItsSegmentIsNotResumedAgain() {
        val failed = stopped(ApplicationExitInfo.REASON_CRASH).let { it.copy(running = it.running.copy(resumeFailed = true)) }
        assertEquals(WatchdogAction.NotResumed(running.segment), WatchdogAction.of(Recovery.Found(failed), mayStart = true))
    }

    @Test
    fun anyOtherStopIsOnlySaidEvenWhereTheAppMayStartIt() {
        val offered = listOf(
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
        // A crash that does not resume, as straight after another; a first one would be resumed.
        val again = stopped(ApplicationExitInfo.REASON_CRASH).copy(continuesCrash = true)
        val crashedAgain = Recovery.Found(again.copy(running = again.running.copy(stopSaid = true)))
        assertEquals(WatchdogAction.Said, WatchdogAction.of(crashedAgain, mayStart = true))
        assertEquals(WatchdogAction.Said, WatchdogAction.of(said(ApplicationExitInfo.REASON_LOW_MEMORY), mayStart = false))
        assertEquals(WatchdogAction.Said, WatchdogAction.of(Recovery.Failed("the note cannot be read", running.copy(stopSaid = true)), mayStart = true))
    }

    /**
     * A resume that never made its segment is said as not resumed, whether or not the stop it was to resume
     * had been said: said, it was taken for said and nothing was said, as though it had resumed; not said,
     * the earlier stop was said as though new. One the app may resume by itself is resumed again.
     */
    @Test
    fun aResumeThatNeverMadeItsSegmentIsSaidAsNotResumed() {
        fun failed(reasonCode: Int, stopSaid: Boolean) =
            stopped(reasonCode).let { it.copy(running = it.running.copy(stopSaid = stopSaid, resumeFailed = true)) }
        for (stopSaid in listOf(true, false)) {
            val forceStopped = failed(ApplicationExitInfo.REASON_USER_REQUESTED, stopSaid)
            assertEquals(WatchdogAction.NotResumed(running.segment), WatchdogAction.of(Recovery.Found(forceStopped), mayStart = true))
            val freed = failed(ApplicationExitInfo.REASON_LOW_MEMORY, stopSaid)
            assertEquals(WatchdogAction.NotResumed(running.segment), WatchdogAction.of(Recovery.Found(freed), mayStart = false))
            assertEquals(WatchdogAction.Resume(freed), WatchdogAction.of(Recovery.Found(freed), mayStart = true))
            val cannotTell = Recovery.Failed("the note cannot be read", running.copy(stopSaid = stopSaid, resumeFailed = true))
            assertEquals(WatchdogAction.NotResumed(running.segment), WatchdogAction.of(cannotTell, mayStart = true))
        }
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
