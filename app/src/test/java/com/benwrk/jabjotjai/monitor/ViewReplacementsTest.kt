package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

/** When the view's content counts as replaced all at once, at which every automatic scale fits the screen (decision `0118`). */
class ViewReplacementsTest {

    private fun content() = MonitorSnapshot.EMPTY.copy(dropouts = 0)

    @Test
    fun openingTheMonitorReplacesTheViewWithTheFirstContentItShows() {
        val replacements = ViewReplacements()
        val empty = MonitorSnapshot.EMPTY
        assertEquals(0, replacements.at(empty, replaced = 0))
        replacements.started(empty)
        assertEquals("the same content", 0, replacements.at(empty, replaced = 0))
        val tail = content()
        assertEquals("the sweep read from the file's end", 1, replacements.at(tail, replaced = 0))
        assertEquals("asked again", 1, replacements.at(tail, replaced = 0))
        assertEquals("the next frame follows on", 1, replacements.at(content(), replaced = 0))
    }

    @Test
    fun comingBackToTheFrontReplacesTheViewOnceTheContentIsNew() {
        val replacements = ViewReplacements()
        val left = content()
        assertEquals(0, replacements.at(left, replaced = 0))
        // Back at the front, the content it had when it went is still on the screen until it is read again.
        replacements.started(left)
        assertEquals(0, replacements.at(left, replaced = 0))
        assertEquals(1, replacements.at(content(), replaced = 0))
        assertEquals(1, replacements.at(content(), replaced = 0))
    }

    /** A drag let go, a jump, a tap and going back to live, which the player counts. */
    @Test
    fun eachLandingOfThePlayheadReplacesTheView() {
        val replacements = ViewReplacements()
        val shown = content()
        assertEquals(0, replacements.at(shown, replaced = 3))
        assertEquals(1, replacements.at(content(), replaced = 4))
        assertEquals(1, replacements.at(content(), replaced = 4))
        assertEquals(2, replacements.at(content(), replaced = 5))
        // Started and moved at once count once.
        replacements.started(shown)
        assertEquals(3, replacements.at(content(), replaced = 6))
        assertEquals(3, replacements.at(content(), replaced = 6))
    }

    /**
     * Playing on from a pause moves nothing; nor does a recording resumed at live, whose new segment's
     * trace starts empty and grows, with the screen started long before.
     */
    @Test
    fun contentThatFollowsOnDoesNotReplaceTheView() {
        val replacements = ViewReplacements()
        replacements.started(content())
        assertEquals(1, replacements.at(content(), replaced = 0))
        assertEquals(1, replacements.at(MonitorSnapshot.EMPTY, replaced = 0))
        repeat(10) { assertEquals(1, replacements.at(content(), replaced = 0)) }
    }
}
