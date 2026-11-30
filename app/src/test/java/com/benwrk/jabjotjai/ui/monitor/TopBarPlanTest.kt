package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whether the monitor's top bar takes one row or two, and what room the start and the vitals are
 * left, from the widths its parts need (see [planTopBar]). Widths are in px; the parts here are
 * the start 300, warnings 24, vitals 150, heart rate 60 and Stop with the lock 96, with gaps of 16.
 */
class TopBarPlanTest {

    private fun plan(width: Int, warnings: Int = 24) =
        planTopBar(width = width, gap = 16, start = 300, warnings = warnings, vitals = 150, heart = 60, controls = 96)

    /** 300 + 24 + 150 + 60 + 96, and four gaps between the five. */
    private val oneRow = 630 + 4 * 16

    @Test
    fun aRowExactlyAsWideAsThePartsAndTheirGapsHoldsThemAll() {
        val plan = plan(oneRow)
        assertTrue(plan.oneRow)
        assertEquals(oneRow, plan.startRoom)
        assertEquals(oneRow, plan.vitalsRoom)
    }

    @Test
    fun onePxLessTakesTwoRows() {
        assertFalse(plan(oneRow - 1).oneRow)
    }

    @Test
    fun withNoWarningShowingItsGapIsNotCountedEither() {
        assertTrue(plan(oneRow - 24 - 16, warnings = 0).oneRow)
        assertFalse(plan(oneRow - 24 - 16 - 1, warnings = 0).oneRow)
    }

    @Test
    fun onTwoRowsTheStartIsLeftWhatTheWarningsAndControlsDoNotTake() {
        // 400 - (24 + 16 + 96) - 16: the warnings and controls with the gap between them, and the
        // gap before them.
        val plan = plan(400)
        assertFalse(plan.oneRow)
        assertEquals(248, plan.startRoom)
        // 400 - 60 - 16, more than the vitals need, so they keep their one line.
        assertEquals(324, plan.vitalsRoom)
    }

    @Test
    fun onTwoRowsWithNoWarningTheStartHasItsRoomToo() {
        // 400 - 96 - 16.
        assertEquals(288, plan(400, warnings = 0).startRoom)
    }

    @Test
    fun aBarNarrowerThanItsControlsLeavesTheStartNothingRatherThanLessThanNothing() {
        val plan = plan(100)
        assertEquals(0, plan.startRoom)
        assertEquals(24, plan.vitalsRoom)
    }
}
