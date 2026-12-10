package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How many rows the monitor's top bar takes, from the widths its parts need (see [planTopBar]), in px:
 * the sensor 120, the clock 100, a warning 48, the vitals 110, heart rate 140, the device's battery 60,
 * and Stop with the lock 104, with gaps of 16, and of 32 between what is about now (the warning, the
 * battery, Stop and the lock) and the rest.
 */
class TopBarPlanTest {

    private val gaps = TopBarGaps(usual = 16, apart = 32)

    private fun rows(width: Int, warnings: Int = 48, gaps: TopBarGaps = this.gaps): Int = TOP_BAR_PLANS.indexOf(
        planTopBar(width, gaps) { part ->
            when (part) {
                TopBarPart.SENSOR -> 120
                TopBarPart.CLOCK -> 100
                TopBarPart.WARNINGS -> warnings
                TopBarPart.VITALS -> 110
                TopBarPart.HEART -> 140
                TopBarPart.BATTERY -> 60
                TopBarPart.CONTROLS -> 104
            }
        },
    ) + 1

    /** 682 for the parts, five gaps of 16 and one of 32, between heart rate and the warning. */
    private val oneRow = 682 + 5 * 16 + 32

    @Test
    fun aRowExactlyAsWideAsThePartsAndTheirGapsHoldsThemAll() {
        assertEquals(1, rows(oneRow))
        assertEquals(2, rows(oneRow - 1))
    }

    @Test
    fun withNoWarningShowingItsGapIsNotCountedEither() {
        // The wider gap is between heart rate and the battery then.
        assertEquals(1, rows(oneRow - 48 - 16, warnings = 0))
        assertEquals(2, rows(oneRow - 48 - 16 - 1, warnings = 0))
    }

    /** What is about now is set apart by the wider gap, which a row has to have room for. */
    @Test
    fun theWiderGapBetweenNowAndTheMomentShownIsCounted() {
        assertEquals(2, rows(oneRow - 1))
        assertEquals(1, rows(oneRow - 1, gaps = TopBarGaps(usual = 16, apart = 16)))
    }

    /** The upper row needs 120 + 100 + 48 + 60 + 104, three gaps of 16 and one of 32. */
    @Test
    fun theClockGoesOnARowOfItsOwnOnceTheUpperRowIsTooLong() {
        assertEquals(2, rows(512))
        assertEquals(3, rows(511))
    }

    /** The sensor beside the battery and the controls needs 120 + 60 + 104, a gap of 32 and one of 16. */
    @Test
    fun theBatteryGoesUnderStopOnceItHasNoRoomBesideIt() {
        assertEquals(3, rows(332))
        assertEquals(4, rows(331))
    }

    /** The vitals beside heart rate need 110 + 140 and a gap. */
    @Test
    fun heartRateGoesOnARowOfItsOwnOnceTheVitalsLeaveItTooLittle() {
        assertEquals(4, rows(266))
        assertEquals(5, rows(265))
    }

    /**
     * The last plan, which puts the clock and the battery on rows of their own, needs the least. It was the
     * fifth, with the clock beside the battery, until a window too narrow for the two squeezed the clock and
     * broke its date (decision `0132`).
     */
    @Test
    fun aBarTooNarrowForAnyPlanTakesTheOneThatNeedsTheLeast() {
        assertEquals(TOP_BAR_PLANS.size, rows(100))
        assertEquals(TOP_BAR_PLANS.size, rows(0))
    }

    /**
     * Where no plan fits, the clock still has a row wide enough for it whenever a row can be (decision `0132`):
     * squeezed, the clock breaks its date or its time inside, as it did beside the device's battery in a window
     * 229 dp wide at a large text size. Here the sensor beside the controls, 120 + 32 + 104, is too long for
     * any plan, and the clock beside the battery needs 100 + 32 + 60.
     */
    @Test
    fun whereNoPlanFitsTheClockGoesOnARowOfItsOwnRatherThanBeSqueezed() {
        fun clockRow(width: Int) = planTopBar(width, gaps, need).single { TopBarPart.CLOCK in it.parts }
        assertEquals(listOf(TopBarPart.CLOCK), clockRow(191).parts)
        assertEquals(listOf(TopBarPart.CLOCK), clockRow(100).parts)
        // With room for the two beside each other, the plan of four rows, the clock and the battery together.
        assertEquals(listOf(TopBarPart.CLOCK, TopBarPart.BATTERY), clockRow(192).parts)
        assertEquals(4, planTopBar(192, gaps, need).size)
    }

    /**
     * Whichever is chosen, the layout finds a place for everything, in no more than four rows (`docs/spec.md`
     * 0.13 item 23), and five only in the last plan, where the clock and the battery take a row each.
     */
    @Test
    fun everyPlanPlacesEveryPartOnceInFourRowsAtMostButTheLast() {
        for (plan in TOP_BAR_PLANS) {
            assertEquals(TopBarPart.entries, plan.flatMap { it.parts }.sorted())
            assertTrue(plan.size <= if (plan == TOP_BAR_PLANS.last()) 5 else 4)
        }
    }

    private val need: (TopBarPart) -> Int = { part ->
        when (part) {
            TopBarPart.SENSOR -> 120
            TopBarPart.CLOCK -> 100
            TopBarPart.WARNINGS -> 0
            TopBarPart.VITALS -> 110
            TopBarPart.HEART -> 140
            TopBarPart.BATTERY -> 60
            TopBarPart.CONTROLS -> 104
        }
    }

    /**
     * The first row of three, the sensor at the start and the battery, Stop and the lock at the end, beside a
     * camera in the middle of a bar 420 px wide (decision `0134`): the sensor left of it, and the end's parts
     * right of it, the usual gap between the battery and Stop.
     */
    @Test
    fun theFirstRowGoesEitherSideOfACameraInTheMiddle() {
        val beside = topBarRowBesideCutout(TOP_BAR_PLANS[2].first(), 420, side = 12, CutoutAtTop(200, 220, 40), clear = 4, gaps, need)
        assertEquals(mapOf(TopBarPart.SENSOR to 12, TopBarPart.BATTERY to 228, TopBarPart.CONTROLS to 304), beside?.lefts)
        assertEquals(40, beside?.bottom)
    }

    /** A wider camera leaves the battery no room right of it, and the row moves below it. */
    @Test
    fun aFirstRowThatDoesNotFitBesideTheCameraHasNoPlaceThere() {
        assertNull(topBarRowBesideCutout(TOP_BAR_PLANS[2].first(), 420, side = 12, CutoutAtTop(190, 230, 40), clear = 4, gaps, need))
    }

    /** In every plan what is about now is at the end of its row, after the moment shown (decision `0062`). */
    @Test
    fun whatIsAboutNowIsAtTheEndOfItsRow() {
        for (plan in TOP_BAR_PLANS) {
            for (row in plan) {
                assertTrue("$row", row.start.none { it.now })
                assertTrue("$row", row.end.dropWhile { !it.now }.all { it.now })
            }
        }
    }
}
