package com.benwrk.jabjotjai.capture

import kotlinx.coroutines.CancellationException

/** What a segment's ending came to: [problem], why it failed, if it did; the first reason given stands. */
internal class EndingOutcome(var problem: String?)

/**
 * Runs the steps of a segment's ending, [end], then [publish]es how it ended, however the steps ended:
 * [CaptureState.Failed] with the first problem, the [failure] that ended it among them, or
 * [CaptureState.Idle] if there was none. A step that throws, after the segment has ended or before, is a
 * problem too, and is let out after the publishing, to be logged as any failure on the capture thread is.
 * Published only after a step that returned, a step that threw anything but an `IOException`, such as a
 * notice the operating system refused, kept the screens seeing the recording running once its service
 * had stopped.
 */
internal inline fun publishEnd(failure: String?, publish: (CaptureState) -> Unit, end: (EndingOutcome) -> Unit) {
    val outcome = EndingOutcome(failure)
    try {
        end(outcome)
    } catch (e: Exception) {
        if (e !is CancellationException) outcome.problem = outcome.problem ?: e.message ?: e.toString()
        throw e
    } finally {
        publish(outcome.problem?.let(CaptureState::Failed) ?: CaptureState.Idle)
    }
}
