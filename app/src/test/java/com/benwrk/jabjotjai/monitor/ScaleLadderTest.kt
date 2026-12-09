package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleLadderTest {

    private fun ScaleLadder.steps(): List<Float> = (0 until size).map { mmPerUnit(it) }

    /**
     * A row of a chart held sideways is short, and with steps that only doubled, a trace one step too
     * big for it dropped to half and filled about a third of the row (decision `0117`). Steps of about
     * √2 halve that drop, with the same range and the same standard step as before.
     */
    @Test
    fun eachLadderGoesUpInStepsOfAboutTheSquareRootOfTwoOverTheSameRange() {
        assertEquals(listOf(2.5f, 3.5f, 5f, 7.1f, 10f, 14f, 20f, 28f, 40f), ScaleLadder.ECG.steps())
        assertEquals(listOf(1.25f, 1.8f, 2.5f, 3.5f, 5f, 7.1f, 10f, 14f, 20f, 28f, 40f), ScaleLadder.ACC.steps())
        for (ladder in listOf(ScaleLadder.ECG, ScaleLadder.ACC)) {
            val steps = ladder.steps()
            // √2 is 1.414; a step between two doublings is rounded to two figures, as 1.77 to 1.8.
            for ((below, above) in steps.zipWithNext()) {
                assertTrue("$below to $above", above / below in 1.38f..1.45f)
            }
            // From the first, every other step doubles exactly, so a gain kept on the ladders of 0.12 and
            // earlier is one of these.
            for (i in 0 until steps.size - ScaleLadder.STEPS_PER_DOUBLING step ScaleLadder.STEPS_PER_DOUBLING) {
                assertEquals(2 * steps[i], steps[i + ScaleLadder.STEPS_PER_DOUBLING])
            }
        }
        // The standard step is as it was: 10 mm/mV and 5 mm/g.
        assertEquals(10f, ScaleLadder.ECG.mmPerUnit(ScaleLadder.ECG.standardIndex))
        assertEquals(5f, ScaleLadder.ACC.mmPerUnit(ScaleLadder.ACC.standardIndex))
    }

    /** The ladders of 0.12 and earlier, 2.5 to 40 mm/mV and 1.25 to 40 mm/g, doubling at each step. */
    @Test
    fun aStepOnTheDoublingLaddersIsTheStepOfTodaysAtTheSameGain() {
        val ecgBefore = listOf(2.5f, 5f, 10f, 20f, 40f)
        val accBefore = listOf(1.25f, 2.5f, 5f, 10f, 20f, 40f)
        assertEquals(ecgBefore, ecgBefore.indices.map { ScaleLadder.ECG.mmPerUnit(stepOnDoublingLadder(it)) })
        assertEquals(accBefore, accBefore.indices.map { ScaleLadder.ACC.mmPerUnit(stepOnDoublingLadder(it)) })
    }
}
