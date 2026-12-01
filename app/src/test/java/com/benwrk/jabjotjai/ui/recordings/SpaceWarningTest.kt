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
    fun noWarningWithTwoGigabytesLeftOrWhenTheSpaceCannotBeTold() {
        assertNull(SpaceWarning.of(freeBytes = 2_000_000_000, binBytes = 0))
        assertNull(SpaceWarning.of(freeBytes = null, binBytes = 0))
    }
}
