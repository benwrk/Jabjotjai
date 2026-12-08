package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.monitor.ToneStream.Companion.KEEP_ALIVE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ToneStreamTest {

    // A tone of 25 samples, 1 to 25, so every sample's place can be checked, in chunks of 10.
    private val tone = ShortArray(25) { (it + 1).toShort() }
    private fun stream() = ToneStream(tone, chunkSize = 10)
    private fun samples(vararg values: Int) = ShortArray(values.size) { values[it].toShort() }
    private fun keepAlive(count: Int) = ShortArray(count) { KEEP_ALIVE }
    private val keepAliveChunk = keepAlive(10)

    @Test
    fun withoutABeepEveryChunkIsTheKeepAlive() {
        val s = stream()
        repeat(3) { assertArrayEquals(keepAliveChunk, s.next().copyOf()) }
    }

    /**
     * Between beeps the output must never receive exact zeros, which an output path may take for
     * nothing playing (decision `0106`); and what it receives must stay far below hearing at full
     * volume, which holds for a constant of a step or two of 16-bit full scale and not for anything
     * that varies or is louder. Digital silence, a faint tone or dither in its place fails here.
     */
    @Test
    fun theKeepAliveIsAConstantOfAStepOrTwoNeverZero() {
        assertNotEquals("the keep-alive is not digital silence", 0, KEEP_ALIVE.toInt())
        assertTrue("the keep-alive is at most two steps, -84 dBFS: $KEEP_ALIVE", abs(KEEP_ALIVE.toInt()) <= 2)
        val s = stream()
        s.beep(1f)
        val written = (1..8).flatMap { s.next().toList() }.drop(tone.size)
        assertEquals("every sample after the beep is the keep-alive", List(written.size) { KEEP_ALIVE }, written)
    }

    @Test
    fun aBeepPlaysTheWholeToneFromItsStartThenTheKeepAlive() {
        val s = stream()
        s.beep(1f)
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), s.next().copyOf())
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), s.next().copyOf())
        assertArrayEquals(samples(21, 22, 23, 24, 25) + keepAlive(5), s.next().copyOf())
        assertArrayEquals(keepAliveChunk, s.next().copyOf())
    }

    /**
     * The keep-alive takes only digital silence's place: the beep's own samples are written as they
     * are, its zeros too, nothing added to them. The tone begins and ends at zero and crosses it, as
     * the beat beep's does.
     */
    @Test
    fun aBeepsSamplesAreTheTonesUnchanged() {
        val crossing = samples(0, 300, 600, 300, 0, -300, -600, -300, 0, 150, 300, 150, 0)
        val s = ToneStream(crossing, chunkSize = 10)
        s.next()
        s.beep(1f)
        val written = s.next().toList() + s.next().toList()
        assertEquals(crossing.toList(), written.take(crossing.size))
        assertEquals(List(20 - crossing.size) { KEEP_ALIVE }, written.drop(crossing.size))
    }

    /**
     * A beep lowered by the slider lowers the tone's samples, rounded to the nearest step, and leaves the
     * keep-alive before and after it as it is: lowered with the tone, it would round to zero again.
     */
    @Test
    fun aLoweredBeepLowersTheToneAndNotTheKeepAlive() {
        val loud = samples(0, 1000, 2000, -1000, -2000, 6, 0)
        val s = ToneStream(loud, chunkSize = 10)
        assertArrayEquals(keepAliveChunk, s.next().copyOf())
        s.beep(0.1f)
        assertArrayEquals(samples(0, 100, 200, -100, -200, 1, 0) + keepAlive(3), s.next().copyOf())
        assertArrayEquals(keepAliveChunk, s.next().copyOf())
    }

    @Test
    fun aGainAboveOneIsTakenAsOneSoTheToneCannotOverflow() {
        val s = ToneStream(samples(Short.MAX_VALUE.toInt(), Short.MIN_VALUE.toInt()), chunkSize = 2)
        s.beep(4f)
        assertArrayEquals(samples(Short.MAX_VALUE.toInt(), Short.MIN_VALUE.toInt()), s.next().copyOf())
    }

    @Test
    fun aBeepWhileTheToneSoundsStartsItAgainFromItsStart() {
        // As a restarted track did: the earlier tone is cut off, not finished first.
        val s = stream()
        s.beep(1f)
        s.next()
        s.beep(1f)
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), s.next().copyOf())
    }

    @Test
    fun aBeepWhileTheToneSoundsTakesItsOwnGain() {
        val s = stream()
        s.beep(1f)
        s.next()
        s.beep(0.5f)
        assertArrayEquals(samples(1, 1, 2, 2, 3, 3, 4, 4, 5, 5), s.next().copyOf())
    }

    @Test
    fun twoBeepsAskedForBeforeTheNextChunkSoundOnce() {
        val s = stream()
        s.beep(1f)
        s.beep(1f)
        repeat(3) { s.next() }
        assertArrayEquals(keepAliveChunk, s.next().copyOf())
    }

    @Test
    fun aToneThatFillsWholeChunksEndsWithoutAChunkOfItsOwnKeepAlive() {
        val s = ToneStream(ShortArray(20) { (it + 1).toShort() }, chunkSize = 10)
        s.beep(1f)
        s.next()
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), s.next().copyOf())
        assertArrayEquals(keepAliveChunk, s.next().copyOf())
    }
}
