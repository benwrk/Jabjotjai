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
     * The sensor beside Stop and the lock needs 120 + 104 and a gap of 32. Narrower, its id was squeezed
     * until it broke over two lines (`docs/rules/ui.md`); it goes on a row of its own, under them.
     */
    @Test
    fun theSensorGoesOnARowOfItsOwnOnceItHasNoRoomBesideStopAndTheLock() {
        assertEquals(5, rows(256))
        assertEquals(6, rows(255))
        val plan = TOP_BAR_PLANS[rows(255) - 1]
        assertEquals(listOf(TopBarPart.SENSOR), plan.single { TopBarPart.SENSOR in it.parts }.parts)
        assertEquals(listOf(TopBarPart.CONTROLS), plan.first().parts)
    }

    /**
     * A clock 200 wide, as a large text size makes it, beside the battery needs 200 + 32 + 60, and the sensor
     * beside Stop and the lock 120 + 32 + 104. The clock takes a row of its own, the battery under it, where
     * only it has no room, squeezed beside the battery as it was in a window 229 dp wide at a large text size
     * until its date broke (decision `0132`), and the sensor one as well where neither has room.
     */
    @Test
    fun theClockGoesOnARowOfItsOwnOnceItHasNoRoomBesideTheBattery() {
        val wideClock: (TopBarPart) -> Int = { part -> if (part == TopBarPart.CLOCK) 200 else need(part) }

        // The parts shown on the row: no warning shows here.
        fun rowOf(part: TopBarPart, width: Int) = planTopBar(width, gaps, wideClock).single { part in it.parts }.parts.filter { wideClock(it) > 0 }
        assertEquals(listOf(TopBarPart.CLOCK, TopBarPart.BATTERY), rowOf(TopBarPart.CLOCK, 292))
        assertEquals(listOf(TopBarPart.CLOCK), rowOf(TopBarPart.CLOCK, 291))
        assertEquals(listOf(TopBarPart.SENSOR, TopBarPart.CONTROLS), rowOf(TopBarPart.SENSOR, 291))
        assertEquals(7, TOP_BAR_PLANS.indexOf(planTopBar(256, gaps, wideClock)) + 1)
        assertEquals(listOf(TopBarPart.CLOCK), rowOf(TopBarPart.CLOCK, 255))
        assertEquals(listOf(TopBarPart.SENSOR), rowOf(TopBarPart.SENSOR, 255))
        assertEquals(8, TOP_BAR_PLANS.indexOf(planTopBar(255, gaps, wideClock)) + 1)
    }

    /** The last plan, which puts the sensor, the clock and the battery each on a row of its own, needs the least. */
    @Test
    fun aBarTooNarrowForAnyPlanTakesTheOneThatNeedsTheLeast() {
        assertEquals(TOP_BAR_PLANS.size, rows(100))
        assertEquals(TOP_BAR_PLANS.size, rows(0))
    }

    /**
     * Where no plan fits, the sensor and the clock still each have a row wide enough for them whenever a row
     * can be, and only where they need one (decision `0132`): squeezed, the clock breaks its date or its time
     * inside, as it did beside the device's battery in a window 229 dp wide at a large text size. Here heart
     * rate, 400 wide, is too wide for any plan; the clock, 200 wide, beside the battery needs 200 + 32 + 60,
     * and the sensor beside the controls 120 + 32 + 104.
     */
    @Test
    fun whereNoPlanFitsTheClockGoesOnARowOfItsOwnRatherThanBeSqueezed() {
        val wide: (TopBarPart) -> Int = { part ->
            when (part) {
                TopBarPart.CLOCK -> 200
                TopBarPart.HEART -> 400
                else -> need(part)
            }
        }
        fun rowOf(part: TopBarPart, width: Int) = planTopBar(width, gaps, wide).single { part in it.parts }.parts.filter { wide(it) > 0 }
        // The clock squeezed beside the battery and the sensor not: the clock alone, the sensor beside Stop.
        assertEquals(listOf(TopBarPart.CLOCK), rowOf(TopBarPart.CLOCK, 291))
        assertEquals(listOf(TopBarPart.SENSOR, TopBarPart.CONTROLS), rowOf(TopBarPart.SENSOR, 291))
        // Both squeezed: each alone.
        assertEquals(listOf(TopBarPart.CLOCK), rowOf(TopBarPart.CLOCK, 255))
        assertEquals(listOf(TopBarPart.SENSOR), rowOf(TopBarPart.SENSOR, 255))
        // With room for the two beside each other, the plan of four rows, the clock and the battery together:
        // the plans of more rows squeeze heart rate no less.
        assertEquals(listOf(TopBarPart.CLOCK, TopBarPart.BATTERY), rowOf(TopBarPart.CLOCK, 292))
        assertEquals(4, planTopBar(292, gaps, wide).size)
    }

    /**
     * Whichever is chosen, the layout finds a place for everything, in no more than four rows (`docs/spec.md`
     * 0.13 item 23), but for the last three: five where the sensor or the clock has a row of its own, and
     * six where both do (0.14 items 1 and 5, decisions `0132` and `0135`).
     */
    @Test
    fun everyPlanPlacesEveryPartOnceInFourRowsAtMostButTheLastThree() {
        for ((index, plan) in TOP_BAR_PLANS.withIndex()) {
            assertEquals(TopBarPart.entries, plan.flatMap { it.parts }.sorted())
            val most = when (TOP_BAR_PLANS.lastIndex - index) {
                0 -> 6
                1, 2 -> 5
                else -> 4
            }
            assertTrue("plan ${index + 1} takes ${plan.size} rows", plan.size <= most)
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

    /**
     * How tall a plan comes out, for the tests of a short window below: 60 for a row with heart rate, whose
     * digits are the bar's tallest, 50 for any other row with something in it.
     */
    private fun heightOf(rows: List<TopBarRow>, needs: (TopBarPart) -> Int = this.need): Int =
        rows.sumOf { row ->
            if (TopBarPart.HEART in row.parts) {
                60
            } else if (row.parts.any { needs(it) > 0 }) {
                50
            } else {
                0
            }
        }

    /** The parts a plan shows, in the order its rows give them. */
    private fun List<TopBarRow>.shown(needs: (TopBarPart) -> Int = need): List<TopBarPart> = flatMap { it.parts }.filter { needs(it) > 0 }

    /**
     * At 400 the bar takes three rows, 160 tall: the sensor beside the battery, Stop and the lock; the clock;
     * the vitals beside heart rate. Given that much height or more, it keeps every part (decision `0137`).
     */
    @Test
    fun withRoomForItsRowsTheBarKeepsEveryPart() {
        val rows = planTopBar(400, gaps, need, heightBudget = 160) { heightOf(it) }
        assertEquals(TOP_BAR_PLANS[2], rows)
        assertEquals(160, heightOf(rows))
    }

    /**
     * Given less, it keeps the sensor, heart rate, a warning, and Stop and the lock, which then take two rows
     * at 400, 110 tall: the clock, the vitals and the device's battery give way so the chart keeps a row.
     */
    @Test
    fun withLessThanItsRowsNeedTheBarKeepsOnlyWhatAShortWindowNeeds() {
        val rows = planTopBar(400, gaps, need, heightBudget = 159) { heightOf(it) }
        assertEquals(listOf(TopBarPart.SENSOR, TopBarPart.CONTROLS, TopBarPart.HEART), rows.shown())
        assertEquals(2, rows.size)
        assertEquals(110, heightOf(rows))
        // A warning that shows stays with Stop and the lock.
        val warning: (TopBarPart) -> Int = { part -> if (part == TopBarPart.WARNINGS) 48 else need(part) }
        val warned = planTopBar(400, gaps, warning, heightBudget = 159) { heightOf(it, warning) }
        assertEquals(listOf(TopBarPart.SENSOR, TopBarPart.WARNINGS, TopBarPart.CONTROLS, TopBarPart.HEART), warned.shown(warning))
    }

    /** Wide enough, what stays goes on one row: the sensor at its start, heart rate, Stop and the lock at its end. */
    @Test
    fun whatStaysTakesOneRowWhereItFits() {
        // 120 + 140 + 104 and gaps of 16 and 32.
        val rows = planTopBar(412, gaps, need, heightBudget = 100) { heightOf(it) }
        assertEquals(listOf(TopBarRow(listOf(TopBarPart.SENSOR), listOf(TopBarPart.HEART, TopBarPart.WARNINGS, TopBarPart.CONTROLS))), rows)
        assertEquals(2, planTopBar(411, gaps, need, heightBudget = 100) { heightOf(it) }.size)
    }

    /**
     * On one row the bar is as tall as heart rate whatever else is on it, so where it already takes one row,
     * as in a window wide and short, nothing gives way for no height: the chart is no taller for it.
     */
    @Test
    fun onOneRowNothingGivesWaySinceTheBarWouldBeNoLower() {
        val rows = planTopBar(900, gaps, need, heightBudget = 0) { heightOf(it) }
        assertEquals(TOP_BAR_PLANS[0], rows)
    }
}
