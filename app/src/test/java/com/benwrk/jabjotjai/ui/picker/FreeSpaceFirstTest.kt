package com.benwrk.jabjotjai.ui.picker

import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.RunningCapture
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Main's card that the last recording could not be checked says to free up space only where space is
 * what failed: the note of how it ended could not be written, on a device too full to resume in
 * (decision `0081`). It said so whenever the device was that full, whatever had failed, as a first line
 * that storage left damaged, and freeing space then brought no offer.
 */
class FreeSpaceFirstTest {

    private val running = RunningCapture("20261127T091530Z-3f9a", File("20261127T091530Z-3f9a.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")

    private val unwritten = Recovery.Failed("No space left on device", running, noteUnwritten = true)
    private val unreadable = Recovery.Failed("the first line is not a header", running)

    @Test
    fun aNoteThatCouldNotBeWrittenOnADeviceTooFullSaysToFreeSpace() {
        assertTrue(freeSpaceFirst(unwritten, tooFull = true))
    }

    @Test
    fun whatCouldNotBeReadSaysNothingOfSpaceHoweverFullTheDevice() {
        assertFalse(freeSpaceFirst(unreadable, tooFull = true))
        assertFalse(freeSpaceFirst(unreadable, tooFull = false))
    }

    /** With an hour of recording left or more, a note that could not be written is not taken for a full device. */
    @Test
    fun aNoteThatCouldNotBeWrittenWithSpaceLeftSaysNothingOfSpace() {
        assertFalse(freeSpaceFirst(unwritten, tooFull = false))
    }
}
