package com.benwrk.jabjotjai.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The loops that follow the recording, the notification's and the notices that nothing is received,
 * carry on past a pass that fails. Each died on its first failure and stayed dead for the rest of the
 * segment: the notification stopped changing, or nothing was said of a sensor gone quiet.
 */
class EveryPassTest {

    @Test
    fun aNotifierThatThrowsOnceIsLoggedAndTheNextUpdateStillPosts() = runTest {
        val posted = mutableListOf<Int>()
        val logged = mutableListOf<Exception>()
        var passes = 0
        val following = launch {
            everyPass(onFirstFailure = { logged += it }) {
                passes++
                // The notifier throws on the first pass and the third, as posting can fail now and then.
                if (passes == 1 || passes == 3) throw IllegalStateException("the notifier failed")
                posted += passes
                delay(1_000)
            }
        }
        delay(10_000)
        following.cancel()

        assertTrue("posted after the failures: $posted", posted.take(2) == listOf(2, 4))
        assertEquals("logged once, not at every failure", listOf("the notifier failed"), logged.map { it.message })
    }

    /** A pass that fails waits before the next, rather than trying again at once, all the time it keeps failing. */
    @Test
    fun aPassThatKeepsFailingIsTriedAboutOnceASecond() = runTest {
        var passes = 0
        val following = launch {
            everyPass(onFirstFailure = {}) {
                passes++
                throw IllegalStateException("failing")
            }
        }
        delay(10_500)
        following.cancel()
        assertEquals(11, passes)
    }

    /** Cancelled, as when the recording is no longer followed, the loop ends: a cancellation is no failure to carry on past. */
    @Test
    fun aCancellationEndsTheLoop() = runTest {
        var passes = 0
        val following = launch {
            everyPass(onFirstFailure = {}) {
                passes++
                throw CancellationException("no longer followed")
            }
        }
        following.join()
        assertEquals(1, passes)
        assertTrue(following.isCompleted)
    }
}
