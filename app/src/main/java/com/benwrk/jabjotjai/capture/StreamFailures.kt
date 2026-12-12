package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.Stamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The device failing to store what a stream delivered, as opposed to the stream failing: thrown
 * from a stream's collection so that [collectUntilMissing] ends the recording with [cause] instead of
 * recording a `stream_error`.
 */
internal class SegmentWriteFailed(override val cause: Exception) : Exception(cause)

/**
 * A stream's flow in the SDK failing, for [cause], or ending without an error where [cause] is null,
 * reported to the SDK's side at [stamp]. Never a cancellation, as the SDK's own failures are (see
 * [reasonOf]): passed on as they come, they would read as the collector being cancelled.
 */
internal class StreamFailed(override val cause: Exception?, val stamp: Stamp) : Exception(cause)

/** Runs [write], turning any failure of it into a [SegmentWriteFailed]. */
internal inline fun <T> stored(write: () -> T): T = try {
    write()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    throw SegmentWriteFailed(e)
}

/**
 * Collects one stream on one connection through [attempt], until it fails or ends without failing.
 * Then, unless the stream is no longer [wanted], which it is not once capturing stops, the connection
 * changes or the link is disconnecting the sensor itself, [onMissing] is told why, for the link to
 * record it and connect the sensor again, which starts every stream (decision `0080`), and when the SDK
 * reported it, where a [StreamFailed] says; null where it did not, as for a failure to set the stream
 * up. It is never started again on the same connection. A disconnection also ends the caller, which
 * records nothing.
 *
 * A [SegmentWriteFailed] ends it by throwing its cause: the device could not store the recording,
 * and that ends it rather than being recorded as the stream failing.
 */
internal suspend fun collectUntilMissing(attempt: suspend () -> Unit, onMissing: (String, Stamp?) -> Unit, wanted: () -> Boolean) {
    val (error, stamp) = try {
        attempt()
        ENDED_WITHOUT_ERROR to null
    } catch (e: CancellationException) {
        // The SDK can fail a call with one too, as with a time limit of its own.
        currentCoroutineContext().ensureActive()
        reasonOf(e) to null
    } catch (e: SegmentWriteFailed) {
        throw e.cause
    } catch (e: StreamFailed) {
        (e.cause?.let(::reasonOf) ?: ENDED_WITHOUT_ERROR) to e.stamp
    } catch (e: Exception) {
        reasonOf(e) to null
    }
    if (wanted()) onMissing(error, stamp)
}

internal const val ENDED_WITHOUT_ERROR = "the stream ended without an error"

/**
 * The pauses before each disconnection the link makes to get missing streams back (decisions `0080`,
 * `0098`): [FIRST_MS] at first, then twice the last each time, up to [LONGEST_MS], since each
 * disconnection costs every other stream a few seconds. A stream that goes missing [SETTLED_NS] or
 * more into a connection starts them again from the first: that connection kept its streams for a while.
 */
internal class ReconnectPauses {
    private var nextMs = FIRST_MS

    /** The pause before disconnecting for streams that went missing [connectedForNs] into a connection. */
    fun next(connectedForNs: Long): Long {
        if (connectedForNs >= SETTLED_NS) nextMs = FIRST_MS
        return nextMs.also { nextMs = (it * 2).coerceAtMost(LONGEST_MS) }
    }

    companion object {
        /**
         * Time for a disconnection already on its way to be reported first, as ECG and motion failed 23 ms
         * before one in `raw-reference/2.1/20261130T160236Z-f075.jsonl`; and for the second of the SDK's two
         * looks to find streaming available, as it did within 1.5 s of every connection in `raw-reference`.
         */
        const val FIRST_MS = 5_000L

        /** A stream that can come back is back within a minute of when it could (decision `0098`). */
        const val LONGEST_MS = 60_000L
        const val SETTLED_NS = 60_000_000_000L
    }
}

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
