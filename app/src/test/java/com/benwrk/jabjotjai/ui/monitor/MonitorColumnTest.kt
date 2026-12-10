package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How the monitor's column shares a window's height between its bars and the chart (see [MonitorColumn]),
 * in px, the chart keeping at least 48.
 */
class MonitorColumnTest {

    /** A window 400 tall, whose bars but the top bar take 150: the top bar may take 202 and leave the chart 48. */
    @Test
    fun theTopBarMayTakeWhatLeavesTheChartARow() {
        assertEquals(202, topBarBudget(viewport = 400, others = 150, leastChart = 48))
        // The other bars leave the chart less than a row already: the top bar is told it has no room.
        assertEquals(0, topBarBudget(viewport = 400, others = 360, leastChart = 48))
    }

    @Test
    fun theChartTakesWhatTheBarsLeaveInAWindowTallEnough() {
        assertEquals(ColumnHeights(chart = 100, column = 400), columnHeights(viewport = 400, others = 150, topBar = 150, leastChart = 48))
        // Exactly a row left: the column is still the window's height, and nothing scrolls.
        assertEquals(ColumnHeights(chart = 48, column = 400), columnHeights(viewport = 400, others = 202, topBar = 150, leastChart = 48))
    }

    /**
     * Where the bars leave the chart less than a row, as in the smallest window Android allows, the chart
     * keeps its row and the column is taller than the window by what is left over, to be scrolled to.
     */
    @Test
    fun whereTheBarsLeaveLessThanARowTheChartKeepsItAndTheColumnScrolls() {
        assertEquals(ColumnHeights(chart = 48, column = 401), columnHeights(viewport = 400, others = 203, topBar = 150, leastChart = 48))
        assertEquals(ColumnHeights(chart = 48, column = 548), columnHeights(viewport = 400, others = 350, topBar = 150, leastChart = 48))
    }
}
