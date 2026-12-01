package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class ToneStreamTest {

    // A tone of 25 samples, 1 to 25, so every sample's place can be checked, in chunks of 10.
    private val tone = ShortArray(25) { (it + 1).toShort() }
    private fun stream() = ToneStream(tone, chunkSize = 10)
    private fun samples(vararg values: Int) = ShortArray(values.size) { values[it].toShort() }
    private val silence = ShortArray(10)

    @Test
    fun withoutABeepEveryChunkIsSilent() {
        val s = stream()
        repeat(3) { assertArrayEquals(silence, s.next().copyOf()) }
    }

    @Test
    fun aBeepPlaysTheWholeToneFromItsStartThenSilence() {
        val s = stream()
        s.beep()
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), s.next().copyOf())
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), s.next().copyOf())
        assertArrayEquals(samples(21, 22, 23, 24, 25, 0, 0, 0, 0, 0), s.next().copyOf())
        assertArrayEquals(silence, s.next().copyOf())
    }

    @Test
    fun aBeepWhileTheToneSoundsStartsItAgainFromItsStart() {
        // As a restarted track did: the earlier tone is cut off, not finished first.
        val s = stream()
        s.beep()
        s.next()
        s.beep()
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), s.next().copyOf())
    }

    @Test
    fun twoBeepsAskedForBeforeTheNextChunkSoundOnce() {
        val s = stream()
        s.beep()
        s.beep()
        repeat(3) { s.next() }
        assertArrayEquals(silence, s.next().copyOf())
    }

    @Test
    fun aToneThatFillsWholeChunksEndsWithoutAChunkOfItsOwnSilence() {
        val s = ToneStream(ShortArray(20) { (it + 1).toShort() }, chunkSize = 10)
        s.beep()
        s.next()
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), s.next().copyOf())
        assertArrayEquals(silence, s.next().copyOf())
    }
}
