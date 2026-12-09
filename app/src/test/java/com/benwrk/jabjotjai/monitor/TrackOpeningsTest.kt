package com.benwrk.jabjotjai.monitor

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When the beep's track is opened, and opened again once the app comes on screen, if it was opened with
 * the app off screen (decision `0110`): each value collected is a track opened in place of the one
 * before, and null a track closed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrackOpeningsTest {

    private val wanted = MutableStateFlow(false)
    private val appVisible = MutableStateFlow(false)
    private val openings = mutableListOf<TrackOpening?>()

    /** Collects [trackOpenings] as the beep does, each change delivered before the next is made. */
    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            trackOpenings(wanted, appVisible).collect { openings += it }
        }
    }

    /**
     * A recording resumed by itself, the app not on screen: its track is opened again once the app comes
     * on screen, and only then. On Google's API 37.0 image after a restart, the first track stayed
     * silenced with the app on screen; the one opened there played.
     */
    @Test
    fun aTrackOpenedOffScreenIsOpenedAgainOnceTheAppComesOnScreen() = runTest {
        collect()
        wanted.value = true
        appVisible.value = true
        assertEquals(listOf(null, TrackOpening(appOnScreen = false), TrackOpening(appOnScreen = true, reopened = 1)), openings)
    }

    /** Opened again once, it stays open as the app is left and opened again: nothing more is gained. */
    @Test
    fun itIsOpenedAgainOnlyOnce() = runTest {
        collect()
        wanted.value = true
        repeat(3) {
            appVisible.value = true
            appVisible.value = false
        }
        assertEquals(listOf(null, TrackOpening(appOnScreen = false), TrackOpening(appOnScreen = true, reopened = 1)), openings)
    }

    /** A recording started from the app: its track already played on screen, and is never opened again. */
    @Test
    fun aTrackOpenedOnScreenIsNotOpenedAgain() = runTest {
        appVisible.value = true
        collect()
        wanted.value = true
        appVisible.value = false
        appVisible.value = true
        assertEquals(listOf(null, TrackOpening(appOnScreen = true)), openings)
    }

    /**
     * Closed when the beep stops being wanted, and opened afresh when it is wanted again, as it was before
     * there was anything to open again; the app coming on screen with nothing wanted opens nothing.
     */
    @Test
    fun itClosesWhenNotWantedAndOpensAfreshWhenWantedAgain() = runTest {
        collect()
        wanted.value = true
        wanted.value = false
        appVisible.value = true
        wanted.value = true
        appVisible.value = false
        wanted.value = false
        wanted.value = true
        assertEquals(
            listOf(null, TrackOpening(appOnScreen = false), null, TrackOpening(appOnScreen = true), null, TrackOpening(appOnScreen = false)),
            openings,
        )
    }
}
