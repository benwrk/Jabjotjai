package com.benwrk.jabjotjai.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.time.Duration.Companion.milliseconds

/**
 * The device failing to store what a stream delivered, as opposed to the stream failing: thrown
 * from a stream's collection so that [keepStreaming] ends the recording with [cause] instead of
 * recording a `stream_error` and trying again.
 */
internal class SegmentWriteFailed(override val cause: Exception) : Exception(cause)

/**
 * A stream's flow in the SDK failing, for [cause]. Never a cancellation, as the SDK's own failures
 * are (see [reasonOf]): passed on as they come, they would read as the collector being cancelled.
 */
internal class StreamFailed(override val cause: Exception) : Exception(cause)

/** The app ending a stream that has stayed silent, for [keepStreaming] to start it again. */
internal class StreamSilent : Exception() {
    override fun toString() = "silent while another stream delivered, so started again"
}

/** Runs [write], turning any failure of it into a [SegmentWriteFailed]. */
internal inline fun <T> stored(write: () -> T): T = try {
    write()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    throw SegmentWriteFailed(e)
}

/**
 * Keeps one stream going on one connection. [attempt] collects the stream once; whenever it fails,
 * or ends without failing, [onError] records why, and after a pause it is tried again. The pause
 * doubles from [FIRST_PAUSE_MS] to [LONGEST_PAUSE_MS], and goes back to the first after a
 * collection that lasted [SETTLED_MS], so a stream that fails now and then is retried at once and
 * one that keeps failing is not retried every second all night. Returns as soon as [wanted] says
 * no, which it does once capturing stops or the connection changes; a disconnection also cancels
 * the caller.
 *
 * A [SegmentWriteFailed] ends it by throwing its cause: the device could not store the recording,
 * and that ends it rather than being recorded as the stream failing.
 *
 * @param nowMs a clock in milliseconds, used only to tell how long a collection lasted
 */
internal suspend fun keepStreaming(
    attempt: suspend () -> Unit,
    onError: (String) -> Unit,
    wanted: () -> Boolean,
    nowMs: () -> Long,
    pause: suspend (Long) -> Unit = { delay(it.milliseconds) },
) {
    var pauseMs = FIRST_PAUSE_MS
    while (true) {
        val startedMs = nowMs()
        val error = try {
            attempt()
            ENDED_WITHOUT_ERROR
        } catch (e: CancellationException) {
            // The SDK can fail a call with one too, as with a time limit of its own.
            currentCoroutineContext().ensureActive()
            reasonOf(e)
        } catch (e: SegmentWriteFailed) {
            throw e.cause
        } catch (e: Exception) {
            reasonOf(e)
        }
        if (!wanted()) return
        onError(error)
        if (nowMs() - startedMs >= SETTLED_MS) pauseMs = FIRST_PAUSE_MS
        pause(pauseMs)
        if (!wanted()) return
        pauseMs = (pauseMs * 2).coerceAtMost(LONGEST_PAUSE_MS)
    }
}

internal const val ENDED_WITHOUT_ERROR = "the stream ended without an error"
internal const val FIRST_PAUSE_MS = 1_000L
internal const val LONGEST_PAUSE_MS = 60_000L
internal const val SETTLED_MS = 60_000L

/**
 * Why a stream failed, as the raw file says it: [error] and what caused it, down to the first cause.
 * The SDK fails every stream with the same `CancellationException`, "Channel closed due to error",
 * and keeps the reason as its cause (`ChannelUtils.postError`, SDK 9.0.0, read from its bytecode on
 * 2026-12-05). An exception that only wraps its cause, with no words of its own, is left out.
 */
internal fun reasonOf(error: Throwable): String = generateSequence(error) { it.cause }
    .take(MOST_CAUSES)
    .filter { it.cause == null || it.message != it.cause.toString() }
    .map { it.toString() }
    .distinct()
    .joinToString(", caused by ")

/** A chain of causes can lead back to itself, so only this many are followed. */
private const val MOST_CAUSES = 10
