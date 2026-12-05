package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How many rows the monitor's top bar takes, from the widths its parts need (see [planTopBar]), in px:
 * the sensor 120, the device 100, a warning 48, the vitals 110, heart rate 140, and Stop with the lock
 * 104, with gaps of 16.
 */
class TopBarPlanTest {

    private fun rows(width: Int, warnings: Int = 48, controls: Int = 104): Int = TOP_BAR_PLANS.indexOf(
        planTopBar(width, gap = 16) { part ->
            when (part) {
                TopBarPart.SENSOR -> 120
                TopBarPart.DEVICE -> 100
                TopBarPart.WARNINGS -> warnings
                TopBarPart.VITALS -> 110
                TopBarPart.HEART -> 140
                TopBarPart.CONTROLS -> controls
            }
        },
    ) + 1

    /** 120 + 100 + 48 + 110 + 140 + 104, and five gaps between the six. */
    private val oneRow = 622 + 5 * 16

    @Test
    fun aRowExactlyAsWideAsThePartsAndTheirGapsHoldsThemAll() {
        assertEquals(1, rows(oneRow))
        assertEquals(2, rows(oneRow - 1))
    }

    @Test
    fun withNoWarningShowingItsGapIsNotCountedEither() {
        assertEquals(1, rows(oneRow - 48 - 16, warnings = 0))
        assertEquals(2, rows(oneRow - 48 - 16 - 1, warnings = 0))
    }

    /** The upper row needs 120 + 100 + 104 and two gaps; the lower, 110 + 48 + 140 and two. */
    @Test
    fun theDeviceGoesOnARowOfItsOwnOnceEitherOfTwoRowsIsTooLong() {
        assertEquals(2, rows(356))
        assertEquals(3, rows(355))
        assertEquals(2, rows(330, controls = 70))
        assertEquals(3, rows(329, controls = 70))
    }

    /** The vitals beside heart rate need 110 + 140 and a gap. */
    @Test
    fun heartRateGoesOnARowOfItsOwnOnceTheVitalsLeaveItTooLittle() {
        assertEquals(3, rows(266))
        assertEquals(4, rows(265))
    }

    @Test
    fun aBarTooNarrowForAnyPlanTakesTheOneThatNeedsTheLeast() {
        assertEquals(4, rows(100))
        assertEquals(4, rows(0))
    }

    /** Whichever is chosen, the layout finds a place for everything. */
    @Test
    fun everyPlanPlacesEveryPartOnce() {
        for (plan in TOP_BAR_PLANS) assertEquals(TopBarPart.entries, plan.flatMap { it.start + it.end }.sorted())
    }
}
