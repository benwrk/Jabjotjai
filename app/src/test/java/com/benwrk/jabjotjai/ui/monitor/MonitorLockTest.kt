package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorLockTest {

    private val middle = Offset(1170f, 540f)
    private val radius = 94f

    @Test
    fun theLockUnlocksInTheRing() {
        assertTrue(reachesRing(middle, middle, radius))
        assertTrue(reachesRing(Offset(middle.x + 60f, middle.y - 60f), middle, radius))
    }

    @Test
    fun theRingsEdgeCountsAndJustBeyondItDoesNot() {
        assertTrue(reachesRing(Offset(middle.x + radius, middle.y), middle, radius))
        assertFalse(reachesRing(Offset(middle.x + radius + 1f, middle.y), middle, radius))
    }

    /** The test phone's monitor in landscape: the lock rests right of the middle, slid left. */
    @Test
    fun inLandscapeTheLockRestsRightOfTheMiddle() {
        val rest = lockRest(2340f, 1080f)
        assertEquals(1872f, rest.x, 0.01f)
        assertEquals(540f, rest.y, 0.01f)
        assertFalse(reachesRing(rest, middle, radius))
    }

    /** And in portrait it rests below the middle, slid up, and clear of the bottom edge's gestures. */
    @Test
    fun inPortraitTheLockRestsBelowTheMiddle() {
        val rest = lockRest(1080f, 2214f)
        assertEquals(540f, rest.x, 0.01f)
        assertEquals(1771.2f, rest.y, 0.01f)
        assertFalse(reachesRing(rest, Offset(540f, 1107f), radius))
    }
}
