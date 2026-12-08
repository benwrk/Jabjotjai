package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.capture.DiskSpace
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Resume on Main's offer looks at the space left before it resumes, as the notice's Resume does
 * (decisions `0081` and `0099`). The offer greys Resume by its last look at the space, and until the
 * first look answers there is none, so on a device too full to resume in Resume showed as available,
 * and a tap then resumed.
 */
class ResumeIfRoomTest {

    @Test
    fun aTapBeforeTheFirstLookAnswersLooksAndOnADeviceTooFullSaysSoRatherThanResuming() = runBlocking {
        val full = SpaceLeft { DiskSpace.BYTES_PER_HOUR - 1 }
        assertNull("nothing looked at yet", full.freeBytes.value)
        val done = mutableListOf<String>()
        full.resumeIfRoom(resume = { done += "resumed" }, tooFull = { done += "said too full" })
        assertEquals(listOf("said too full"), done)
        // What it found is the offer's to show: Resume unavailable, and why.
        assertEquals(DiskSpace.BYTES_PER_HOUR - 1, full.freeBytes.value)
    }

    /** An hour of recording is room enough; where the space cannot be told, the resume tries, as decided. */
    @Test
    fun withAnHourOfRecordingLeftOrTheSpaceNotKnownItResumes() = runBlocking {
        for (left in listOf(DiskSpace.BYTES_PER_HOUR, null)) {
            val done = mutableListOf<String>()
            SpaceLeft { left }.resumeIfRoom(resume = { done += "resumed" }, tooFull = { done += "said too full" })
            assertEquals("with $left bytes left", listOf("resumed"), done)
        }
    }
}
