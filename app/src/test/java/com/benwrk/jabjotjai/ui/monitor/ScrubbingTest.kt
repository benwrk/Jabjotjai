package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A drag along the timeline, made finer as the finger moves up from it (decision `0063`). */
class ScrubbingTest {

    private val within = 1e-6f

    /** A drag that started on the timeline's line, with the knob put under the finger at [at]. */
    private fun grabbedAt(at: Float): FineScrub = FineScrub().apply {
        start(aboveDp = 10f)
        along(at)
    }

    @Test
    fun eachBandOf50DpUpFromTheLineIsASpeed() {
        assertEquals(ScrubSpeed.FULL, ScrubSpeed.at(-20f))
        assertEquals(ScrubSpeed.FULL, ScrubSpeed.at(0f))
        assertEquals(ScrubSpeed.FULL, ScrubSpeed.at(49.9f))
        assertEquals(ScrubSpeed.HALF, ScrubSpeed.at(50f))
        assertEquals(ScrubSpeed.HALF, ScrubSpeed.at(99.9f))
        assertEquals(ScrubSpeed.QUARTER, ScrubSpeed.at(100f))
        assertEquals(ScrubSpeed.FINE, ScrubSpeed.at(150f))
        assertEquals(ScrubSpeed.FINE, ScrubSpeed.at(600f))
    }

    /** The timeline's target reaches 36 dp above its line, all of it in the first band. */
    @Test
    fun aDragStartsAtFullSpeedWhereverOnTheTimelineItStarts() {
        assertEquals(ScrubSpeed.FULL, FineScrub().apply { start(aboveDp = 36f) }.speed)
        assertEquals(ScrubSpeed.FULL, FineScrub().apply { start(aboveDp = -12f) }.speed)
    }

    @Test
    fun atFullSpeedTheKnobIsUnderTheFinger() {
        val scrub = FineScrub()
        scrub.start(aboveDp = 10f)
        assertEquals(0.3f, scrub.along(0.3f), within)
        assertEquals(0.7f, scrub.along(0.7f), within)
        // Moved up within the first band, it is still under the finger.
        scrub.moveTo(40f)
        assertEquals(0.2f, scrub.along(0.2f), within)
    }

    @Test
    fun higherUpTheKnobMovesTheSpeedsShareOfTheFingersMovement() {
        for ((aboveDp, rate) in listOf(75f to 0.5f, 125f to 0.25f, 200f to 0.125f)) {
            val scrub = grabbedAt(0.5f)
            scrub.moveTo(aboveDp)
            assertEquals(0.5f + 0.1f * rate, scrub.along(0.6f), within)
            assertEquals(0.5f - 0.1f * rate, scrub.along(0.4f), within)
        }
    }

    /** Coming down draws the knob back toward the finger in step with the height lost, so it is under it again on reaching the first band. */
    @Test
    fun comingDownDrawsTheKnobBackUnderTheFingerWithNoJump() {
        val scrub = grabbedAt(0.5f)
        scrub.moveTo(200f)
        assertEquals(0.55f, scrub.along(0.9f), within)

        var last = scrub.knob
        for (aboveDp in 199 downTo 0) {
            scrub.moveTo(aboveDp.toFloat())
            assertTrue("never back or past the finger, at $aboveDp dp: ${scrub.knob}", scrub.knob >= last - within && scrub.knob <= 0.9f + within)
            // Each dp down closes at most a share of what is left, never the rest at once.
            assertTrue("no jump at $aboveDp dp: from $last to ${scrub.knob}", scrub.knob - last <= 0.35f / 100)
            last = scrub.knob
        }
        assertEquals(0.9f, scrub.knob, within)
        assertEquals(ScrubSpeed.FULL, scrub.speed)
    }

    /** With the finger at the screen's edge and the knob drawn back under it, a drag can still reach the end, which is live. */
    @Test
    fun afterScrubbingFinelyADragStillReachesTheEnd() {
        val scrub = grabbedAt(0.5f)
        scrub.moveTo(200f)
        assertEquals(0.475f, scrub.along(0.3f), within)
        scrub.moveTo(0f)
        assertEquals(1f, scrub.along(1f), within)
    }

    /** A finger sliding sideways wobbles up and down; that neither draws the knob back nor changes the speed. */
    @Test
    fun aWobbleDoesNotDrawTheKnobBack() {
        val scrub = grabbedAt(0.5f)
        scrub.moveTo(200f)
        scrub.along(0.9f)
        for (aboveDp in listOf(195f, 205f, 193f, 200f, 194f, 207f, 191f)) {
            assertFalse("moved at $aboveDp dp", scrub.moveTo(aboveDp))
            assertEquals(0.55f, scrub.knob, within)
            assertEquals(ScrubSpeed.FINE, scrub.speed)
        }
    }

    @Test
    fun aWobbleOnABandsEdgeDoesNotFlickerBetweenSpeeds() {
        val scrub = grabbedAt(0.5f)
        val speeds = listOf(60f, 48f, 55f, 45f, 52f).map { aboveDp ->
            scrub.moveTo(aboveDp)
            scrub.speed
        }
        assertEquals(List(5) { ScrubSpeed.HALF }, speeds)
        // Well into the first band, it changes.
        scrub.moveTo(40f)
        assertEquals(ScrubSpeed.FULL, scrub.speed)
    }

    /**
     * A drag moved straight up first is told of only once it also moves sideways, by the place the
     * finger first pressed and how far it has moved since: that is where the knob goes, as on a tap.
     */
    @Test
    fun theFirstPlaceToldOfIsWhereTheKnobGoesAtAnyHeight() {
        val scrub = FineScrub()
        scrub.start(aboveDp = 10f)
        assertFalse(scrub.moveTo(200f))
        assertEquals(0.4f, scrub.along(0.4f), within)
        assertEquals(0.41f, scrub.along(0.48f), within)
    }

    /**
     * A drag let go of high up leaves no height behind it: a key or a screen reader then moving the
     * knob to a place puts it there, rather than an eighth of the way from where the finger was.
     */
    @Test
    fun afterADragEndsTheKnobGoesWhereItIsNextTold() {
        val scrub = grabbedAt(0.5f)
        scrub.moveTo(200f)
        scrub.along(0.9f)
        scrub.end()
        assertEquals(ScrubSpeed.FULL, scrub.speed)
        assertEquals(0.25f, scrub.along(0.25f), within)
        assertEquals(0.26f, scrub.along(0.26f), within)
    }

    @Test
    fun aNewTouchStartsAgainUnderTheFinger() {
        val scrub = grabbedAt(0.5f)
        scrub.moveTo(200f)
        scrub.along(0.9f)
        scrub.start(aboveDp = 10f)
        assertEquals(ScrubSpeed.FULL, scrub.speed)
        assertEquals(0.7f, scrub.along(0.7f), within)
    }
}
