package com.benwrk.jabjotjai.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Runs [pass] again and again until the caller is cancelled: a loop that follows the recording, such
 * as the one that keeps its notification current. Each pass waits as long as it needs before it returns.
 *
 * A pass that fails is passed over, and the next one runs as usual after [AFTER_FAILURE_MS], so that a
 * failure posting the notification once does not leave it as it was for the rest of the segment, as it
 * did. Only the first failure is told to [onFirstFailure], so a pass that fails every time is logged
 * once rather than every second. A cancellation is let out: it is how the loop is ended.
 */
internal suspend fun everyPass(onFirstFailure: (Exception) -> Unit, pass: suspend () -> Unit): Nothing {
    var failed = false
    while (true) {
        try {
            pass()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!failed) {
                failed = true
                onFirstFailure(e)
            }
            // The pass may have failed before its own wait.
            delay(AFTER_FAILURE_MS.milliseconds)
        }
    }
}

/** How long after a failed pass the next one runs. */
internal const val AFTER_FAILURE_MS = 1_000L
