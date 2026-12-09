package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EndingNote
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** What the capture service says of a recording it ended for a reason other than Stop. */
class EndedNoticeTest {

    private val earlier = RunningCapture("20261201T080000Z-abcd", File("20261201T080000Z-abcd.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
    private val unclean = UncleanEnd(earlier.copy(endReason = "error"), EndingNote(segment = earlier.segment, notedWallMs = 1_000))
    private val found = Recovery.Found(unclean)
    private val failed = Recovery.Failed("the note cannot be read", earlier)

    /** A segment that ended once captured, as one an error ended: what recovery finds is that recording. */
    @Test
    fun aSegmentThatEndedIsSaidAsRecoveryFindsIt() {
        assertEquals(EndedNotice.Stopped(unclean), EndedNotice.of(found, startFailed = false, continues = null))
        assertEquals(EndedNotice.Ended(resume = earlier.segment), EndedNotice.of(failed, startFailed = false, continues = null))
        assertEquals(EndedNotice.Ended(resume = null), EndedNotice.of(Recovery.None, startFailed = false, continues = null))
    }

    /**
     * A resume that could not make its file: that the recording it was to continue, which is offered again,
     * could not be resumed, with Resume. It used to be said as that recording's earlier stop, its why and
     * when, as though no resume had been tried; where recovery could not tell how it ended, as ended.
     */
    @Test
    fun aResumeThatNeverStartedIsSaidAsNotResumed() {
        assertEquals(EndedNotice.NotResumed(earlier.segment), EndedNotice.of(found, startFailed = true, continues = earlier.segment))
        assertEquals(EndedNotice.NotResumed(earlier.segment), EndedNotice.of(failed, startFailed = true, continues = earlier.segment))
    }

    /**
     * New recording that could not make its file, with an earlier recording remembered: the notice is the
     * new recording's, which has nothing to resume. It gave the earlier one's stop, with Resume naming it.
     */
    @Test
    fun aNewRecordingThatNeverStartedIsSaidAsEndedWithNothingToResume() {
        assertEquals(EndedNotice.Ended(resume = null), EndedNotice.of(found, startFailed = true, continues = null))
        assertEquals(EndedNotice.Ended(resume = null), EndedNotice.of(failed, startFailed = true, continues = null))
        assertEquals(EndedNotice.Ended(resume = null), EndedNotice.of(Recovery.None, startFailed = true, continues = null))
        assertEquals(EndedNotice.Ended(resume = null), EndedNotice.of(found, startFailed = true, continues = "20261130T220000Z-ef01"))
    }
}
