package com.benwrk.jabjotjai.ui.monitor

import com.benwrk.jabjotjai.capture.CaptureState
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The notification's question whether to stop, asked of the recording it was about and no other. */
class StopQuestionTest {

    private fun running(segment: String) = CaptureState.Running(File("raw/$segment.jsonl"), sensorId = "0FA4E001", sensorName = "Polar H10 0FA4E001")

    private fun isFor(state: CaptureState) = StopQuestion.isFor(state, StopQuestion.askedAbout.value)

    @After
    fun answered() = StopQuestion.answered()

    @Test
    fun itIsAskedOfTheRecordingRunningWhenStopWasTapped() {
        StopQuestion.ask(running("first"))
        assertTrue(isFor(running("first")))
    }

    /** Seen on the test phone on 2026-12-01: New recording opened straight onto the last one's question. */
    @Test
    fun leftUnansweredItDoesNotGreetTheNextRecording() {
        StopQuestion.ask(running("first"))
        assertFalse(isFor(CaptureState.Idle))
        assertFalse(isFor(running("second")))
    }

    @Test
    fun answeredOrNeverAskedItIsAskedOfNothing() {
        assertFalse(isFor(running("first")))
        assertFalse(isFor(CaptureState.Idle))
        StopQuestion.ask(running("first"))
        StopQuestion.answered()
        assertFalse(isFor(running("first")))
    }
}
