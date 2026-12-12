package com.benwrk.jabjotjai.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class StreamFailuresTest {

    /** Collects a stream once through [attempt], wanted or not, and returns what the link was told. */
    private fun missingAfter(wanted: Boolean = true, attempt: suspend () -> Unit): Pair<Int, List<String>> {
        var attempts = 0
        val told = mutableListOf<String>()
        runBlocking {
            collectUntilMissing(
                attempt = {
                    attempts++
                    attempt()
                },
                onMissing = { message, _ -> told += message },
                wanted = { wanted },
            )
        }
        return attempts to told
    }

    /** It is never tried again on the same connection: the link connects the sensor again for it (decision `0080`). */
    @Test
    fun aFailedStreamIsSaidMissingWithWhyAndNotTriedAgain() {
        assertEquals(1 to listOf(IllegalStateException("boom").toString()), missingAfter { throw IllegalStateException("boom") })
    }

    @Test
    fun aStreamThatEndsWithoutAnErrorIsSaidMissingAsEnding() {
        assertEquals(1 to listOf(ENDED_WITHOUT_ERROR), missingAfter { })
    }

    /** As when capturing has stopped, or the link is disconnecting the sensor itself: the disconnection opens its dropout. */
    @Test
    fun aStreamNoLongerWantedIsNotSaidMissing() {
        assertEquals(1 to emptyList<String>(), missingAfter(wanted = false) { throw IllegalStateException("boom") })
    }

    @Test
    fun aFailureToStoreEndsStreamingWithItsCauseInsteadOfBeingSaidMissing() {
        val told = mutableListOf<String>()
        val thrown = assertThrows(IOException::class.java) {
            runBlocking {
                collectUntilMissing(
                    attempt = { stored { throw IOException("no space left") } },
                    onMissing = { message, _ -> told += message },
                    wanted = { true },
                )
            }
        }
        assertEquals("no space left", thrown.message)
        assertEquals(emptyList<String>(), told)
    }

    /**
     * The SDK can fail a call with a cancellation of its own, as with a time limit, while nothing
     * cancelled the stream: that is a failure, said with why, not the end of the stream for the rest of
     * the connection without a word.
     */
    @Test
    fun aCancellationFromTheSdkIsSaidMissing() {
        val (attempts, told) = missingAfter {
            throw CancellationException("Channel closed due to error").apply { initCause(IOException("Attribute error 133")) }
        }
        assertEquals(1, attempts)
        assertEquals(
            listOf("java.util.concurrent.CancellationException: Channel closed due to error, caused by java.io.IOException: Attribute error 133"),
            told,
        )
    }

    /** A stream cancelled from outside, as on Stop or a disconnection, ends there, saying nothing. */
    @Test
    fun aCancelledStreamEndsWithoutSayingAnything() {
        val told = mutableListOf<String>()
        runBlocking {
            val streaming = launch {
                collectUntilMissing(attempt = { awaitCancellation() }, onMissing = { message, _ -> told += message }, wanted = { true })
            }
            yield()
            streaming.cancelAndJoin()
        }
        assertEquals(emptyList<String>(), told)
    }

    /** Up to a minute, where decision `0080` had them grow to 10 minutes, as decision `0098` changed it. */
    @Test
    fun thePausesBeforeConnectingAgainDoubleUpToTheLongest() {
        val pauses = ReconnectPauses()
        assertEquals(
            listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L, 60_000L),
            List(6) { pauses.next(connectedForNs = 2_000_000_000L) },
        )
    }

    /** A connection that kept its streams for a minute starts the pauses again, where one that lost a stream sooner does not. */
    @Test
    fun aStreamMissingAMinuteIntoAConnectionStartsThePausesAgainFromTheFirst() {
        val pauses = ReconnectPauses()
        val justUnder = ReconnectPauses.SETTLED_NS - 1
        assertEquals(
            listOf(5_000L, 10_000L, 20_000L, 5_000L, 10_000L),
            listOf(
                pauses.next(connectedForNs = 0),
                pauses.next(connectedForNs = justUnder),
                pauses.next(connectedForNs = 0),
                pauses.next(connectedForNs = ReconnectPauses.SETTLED_NS),
                pauses.next(connectedForNs = 0),
            ),
        )
    }

    @Test
    fun theReasonLeavesOutAWrapperThatAddsNoWordsOfItsOwn() {
        val failure = Exception(IllegalStateException("Stop command from device"))
        assertEquals("java.lang.IllegalStateException: Stop command from device", reasonOf(failure))
    }

    @Test
    fun theReasonOfACauseThatLeadsBackToItselfEnds() {
        val first = Exception("first")
        val second = Exception("second", first)
        first.initCause(second)
        assertEquals("java.lang.Exception: first, caused by java.lang.Exception: second", reasonOf(first))
    }
}
