package com.benwrk.jabjotjai.capture

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How a segment ended is published however its ending's steps end, so that the screens cannot go on
 * seeing a recording running once its service has stopped. A step that threw anything but an
 * `IOException`, such as a notice the operating system refused, skipped the publishing, and
 * `Capture.state` stayed `Running`.
 */
class PublishEndTest {

    @Test
    fun theEndIsPublishedWhenAStepAfterTheSegmentsEndThrows() {
        val published = mutableListOf<CaptureState>()
        val thrown = runCatching {
            publishEnd(failure = null, publish = { published += it }) { throw IllegalStateException("the notice could not be posted") }
        }.exceptionOrNull()

        assertEquals(listOf<CaptureState>(CaptureState.Failed("the notice could not be posted")), published)
        assertEquals("let out, to be logged as a failure", "the notice could not be posted", thrown?.message)
    }

    @Test
    fun anEndWithoutAProblemIsIdleAndTheFirstProblemIsTheOneSaid() {
        val published = mutableListOf<CaptureState>()
        publishEnd(failure = null, publish = { published += it }) {}
        publishEnd(failure = "the write failed", publish = { published += it }) { it.problem = it.problem ?: "the end could not be written" }
        publishEnd(failure = null, publish = { published += it }) { it.problem = it.problem ?: "the end could not be written" }

        assertEquals(
            listOf(CaptureState.Idle, CaptureState.Failed("the write failed"), CaptureState.Failed("the end could not be written")),
            published,
        )
    }
}
