package com.benwrk.jabjotjai.ui.recordings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpaceWarningTest {

    @Test
    fun mainWarnsUnderTwoGigabytesWithWhatTheBinHolds() {
        val warning = SpaceWarning.of(freeBytes = 1_999_999_999, binBytes = 310_000_000)
        assertEquals(1_999_999_999L, warning?.freeBytes)
        assertEquals(310_000_000L, warning?.binBytes)
    }

    @Test
    fun itSaysWholeHoursOfRecordingAndNoneUnderAnHour() {
        val hourMs = 3_600_000L
        assertEquals(54 * hourMs, SpaceWarning(freeBytes = 1_999_999_999, binBytes = 0).holdsMs)
        assertEquals(hourMs, SpaceWarning(freeBytes = 37_000_000, binBytes = 0).holdsMs)
        // 30 MB holds about 48 minutes, which whole hours wrote as "about 0s of recording".
        assertNull(SpaceWarning(freeBytes = 30_000_000, binBytes = 0).holdsMs)
        assertNull(SpaceWarning(freeBytes = 0, binBytes = 0).holdsMs)
    }

    @Test
    fun noWarningWithTwoGigabytesLeftOrWhenTheSpaceCannotBeTold() {
        assertNull(SpaceWarning.of(freeBytes = 2_000_000_000, binBytes = 0))
        assertNull(SpaceWarning.of(freeBytes = null, binBytes = 0))
    }
}
