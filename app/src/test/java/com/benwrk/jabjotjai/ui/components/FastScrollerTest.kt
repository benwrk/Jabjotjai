package com.benwrk.jabjotjai.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Where the fast scroller's thumb sits for the list's position, and which item dragging it brings
 * to the top (`docs/spec.md` `main-fast-scroller`): the two are each other's inverse, so the thumb lands
 * where it was let go.
 */
class FastScrollerTest {

    @Test
    fun theThumbIsAtTheTopAtTheStartAndAtTheBottomAtTheEnd() {
        // 100 items, 10 in view: the list can scroll past 90.
        assertEquals(0f, thumbFraction(firstIndex = 0, offsetFraction = 0f, total = 100, visible = 10), 0f)
        assertEquals(1f, thumbFraction(firstIndex = 90, offsetFraction = 0f, total = 100, visible = 10), 0f)
    }

    @Test
    fun theThumbFollowsPartOfAnItemScrolledOutOfView() {
        assertEquals(0.5f, thumbFraction(firstIndex = 44, offsetFraction = 1f, total = 100, visible = 10), 1e-6f)
        assertEquals(45.5f / 90, thumbFraction(firstIndex = 45, offsetFraction = 0.5f, total = 100, visible = 10), 1e-6f)
    }

    @Test
    fun aListThatFitsKeepsTheThumbAtTheTop() {
        assertEquals(0f, thumbFraction(firstIndex = 0, offsetFraction = 0f, total = 8, visible = 8), 0f)
        assertEquals(0f, thumbFraction(firstIndex = 0, offsetFraction = 0f, total = 0, visible = 0), 0f)
    }

    @Test
    fun draggingToAFractionBringsThatItemToTheTop() {
        assertEquals(0, targetIndex(0f, total = 100, visible = 10))
        assertEquals(45, targetIndex(0.5f, total = 100, visible = 10))
        assertEquals(90, targetIndex(1f, total = 100, visible = 10))
    }

    @Test
    fun aFractionBetweenTwoItemsBringsTheNearerOne() {
        // 44.6 of the 90 items the list can scroll past: nearer 45 than 44.
        assertEquals(45, targetIndex(44.6f / 90, total = 100, visible = 10))
        assertEquals(44, targetIndex(44.4f / 90, total = 100, visible = 10))
    }

    @Test
    fun draggingPastEitherEndStopsThere() {
        assertEquals(0, targetIndex(-0.2f, total = 100, visible = 10))
        assertEquals(90, targetIndex(1.4f, total = 100, visible = 10))
    }

    @Test
    fun theThumbLandsWhereItWasLetGo() {
        for (index in 0..90) {
            assertEquals(index, targetIndex(thumbFraction(index, 0f, total = 100, visible = 10), total = 100, visible = 10))
        }
    }

    @Test
    fun anEmptyListGivesTheFirstItem() {
        assertEquals(0, targetIndex(0.7f, total = 0, visible = 0))
    }
}
