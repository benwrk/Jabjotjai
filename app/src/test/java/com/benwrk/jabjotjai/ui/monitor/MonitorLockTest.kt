package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorLockTest {

    private val ring = Offset(2255f, 486f)
    private val radius = 94f
    private val slide = 420f

    @Test
    fun theLockUnlocksInTheRing() {
        assertTrue(reachesRing(ring, ring, radius))
        assertTrue(reachesRing(Offset(ring.x, ring.y - 60f), ring, radius))
    }

    @Test
    fun theRingsEdgeCountsAndJustBeyondItDoesNot() {
        assertTrue(reachesRing(Offset(ring.x, ring.y - radius), ring, radius))
        assertFalse(reachesRing(Offset(ring.x, ring.y - radius - 1f), ring, radius))
    }

    @Test
    fun theLockFollowsTheFingerDownTheTrack() {
        assertEquals(0f, slideOffset(0f, slide), 0f)
        assertEquals(200f, slideOffset(200f, slide), 0f)
    }

    /** A finger going up, or past the ring, takes the lock no further than either end of its track. */
    @Test
    fun theLockStaysOnItsTrack() {
        assertEquals(0f, slideOffset(-150f, slide), 0f)
        assertEquals(slide, slideOffset(900f, slide), 0f)
    }
}
