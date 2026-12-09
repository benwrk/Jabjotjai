package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class ToneStreamTest {

    private val sampleRateHz = 48_000
    private val hum = ToneStream.hum(sampleRateHz)

    // A tone of 25 samples, 1 to 25, so every sample's place can be checked, in chunks of 10.
    private val tone = ShortArray(25) { (it + 1).toShort() }

    private fun samples(vararg values: Int) = ShortArray(values.size) { values[it].toShort() }
    private fun zeros(count: Int) = ShortArray(count)

    /**
     * Reads [stream] from its start, counting the samples written, so that the hum each should carry is
     * known: the hum's sample at that count, never set back.
     */
    private class Reader(val stream: ToneStream, private val hum: ShortArray) {
        var written = 0
            private set

        /** The next chunk, as written. */
        fun next(): ShortArray = stream.next().copyOf().also { written += it.size }

        /** The next chunk, less the hum it should carry: what the tone added to it. */
        fun toneOnly(): ShortArray {
            val start = written
            val chunk = next()
            return ShortArray(chunk.size) { (chunk[it] - hum[(start + it) % hum.size]).toShort() }
        }
    }

    private fun reader(tone: ShortArray = this.tone, chunkSize: Int = 10) = Reader(ToneStream(tone, chunkSize, sampleRateHz), hum)

    // The hum itself, as decision 0106 sets it, checked against numbers written out here rather than
    // against ToneStream's own constants, which a change would carry along.

    @Test
    fun theHumIsOnePeriodOf50HzAt48kHzFromZeroRising() {
        assertEquals("a period of 50 Hz at 48 kHz", 960, hum.size)
        assertEquals("it starts at zero", 0, hum[0].toInt())
        assertEquals("it peaks a quarter of the way in", hum.max(), hum[240])
        assertEquals("and dips three quarters of the way in", hum.min(), hum[720])
        assertEquals("a period of 50 Hz at 44.1 kHz", 882, ToneStream.hum(44_100).size)
    }

    @Test
    fun theHumPeaksAt33StepsOf16BitFullScaleMinus60Dbfs() {
        assertEquals(33, hum.max().toInt())
        assertEquals(-33, hum.min().toInt())
    }

    @Test
    fun theHumIsASineRoundedToTheNearestStep() {
        val expected = ShortArray(960) { (32.767 * sin(2 * PI * 50 * it / 48_000)).roundToInt().toShort() }
        assertArrayEquals(expected, hum)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aRateAtWhichTheHumsPeriodIsNoWholeNumberOfSamplesIsRefused() {
        ToneStream.hum(44_110)
    }

    // The hum as the stream plays it.

    /**
     * Between beeps the track plays the hum, run on from one chunk to the next wherever a chunk's edge
     * falls in its period: chunks of 7 samples, which do not divide 960, put edges all over the sine. A
     * hum started again at each chunk, or set back by one, would jump there.
     */
    @Test
    fun withoutABeepTheHumRunsOnAcrossEveryChunksEdge() {
        val r = reader(chunkSize = 7)
        val written = (1..300).flatMap { r.next().toList() }
        assertEquals("more than two periods were read", 2_100, written.size)
        assertEquals(List(written.size) { hum[it % hum.size] }, written)
    }

    /**
     * The hum never clicks: the track starts at its zero, and no sample steps from the one before by
     * more than one, the steepest step a sine of 33 steps at 50 Hz takes between samples at 48 kHz. A
     * hum that never swung far, such as one set back at every chunk, would never step further either,
     * so it must also be seen to swing through its whole range.
     */
    @Test
    fun theHumStartsAtZeroSwingsThroughItsRangeAndNeverStepsByMoreThanOne() {
        val r = reader(chunkSize = 7)
        val written = (1..300).flatMap { r.next().toList() }
        assertEquals("it starts at zero", 0, written.first().toInt())
        assertEquals("it swings up to its peak", 33, written.max().toInt())
        assertEquals("and down to its dip", -33, written.min().toInt())
        assertEquals("no sample steps from the last by more than one", 1, written.zipWithNext { a, b -> abs(b - a) }.max())
    }

    /**
     * A beep changes only what is added to the hum. Under a beep, under one cut off by the next, and
     * after it, the hum carries on from where it was, never set back to its start. One beep starts
     * near the hum's peak, where a hum set back would differ from it by about 30 steps.
     */
    @Test
    fun theHumRunsOnUnderBeepsAndAfterThem() {
        val r = reader(chunkSize = 7)
        val added = (0 until 40).flatMap { chunk ->
            if (chunk == 5 || chunk == 7 || chunk == 30) r.stream.beep(1f)
            r.toneOnly().toList()
        }
        val expected = ShortArray(40 * 7)
        tone.copyInto(expected, destinationOffset = 35, endIndex = 14) // from sample 35, cut off at 49
        tone.copyInto(expected, destinationOffset = 49) // from 49 to 73
        tone.copyInto(expected, destinationOffset = 210) // from 210, near the hum's peak at 240
        assertEquals(expected.toList(), added)
    }

    /**
     * The slider lowers the tone and leaves the hum as it is, at every gain: lowered with the beep, the
     * hum would fall below the -60 dBFS that kept a lowered beep even (decision `0106`). The beep starts
     * where the hum stays at its peak, 33, for ten samples, so a hum scaled by the gain shows at once.
     */
    @Test
    fun theSliderLowersTheToneAndNeverTheHum() {
        val loud = samples(0, 1000, 2000, -1000, -2000, 6, 0)
        val expected = mapOf(
            1f to samples(33, 1033, 2033, -967, -1967, 39, 33, 33, 33, 33),
            0.1f to samples(33, 133, 233, -67, -167, 34, 33, 33, 33, 33),
            0.01f to samples(33, 43, 53, 23, 13, 33, 33, 33, 33, 33),
            0f to samples(33, 33, 33, 33, 33, 33, 33, 33, 33, 33),
        )
        for ((gain, chunk) in expected) {
            val r = reader(loud)
            repeat(24) { r.next() }
            assertEquals("read to where the hum peaks", 240, r.written)
            r.stream.beep(gain)
            assertArrayEquals("at a gain of $gain", chunk, r.next())
            assertArrayEquals("after the beep at a gain of $gain, the hum alone", hum.copyOfRange(250, 260), r.next())
        }
    }

    // Where and how the tone is laid over the hum.

    @Test
    fun aBeepPlaysTheWholeToneFromItsStartThenTheHumAlone() {
        val r = reader()
        r.stream.beep(1f)
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), r.toneOnly())
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), r.toneOnly())
        assertArrayEquals(samples(21, 22, 23, 24, 25) + zeros(5), r.toneOnly())
        assertArrayEquals(zeros(10), r.toneOnly())
    }

    /**
     * The tone's own samples are added to the hum as they are, its zeros too, which leave the hum as it
     * is there. The tone begins and ends at zero and crosses it, as the beat beep's does.
     */
    @Test
    fun aBeepAddsTheTonesSamplesUnchanged() {
        val crossing = samples(0, 300, 600, 300, 0, -300, -600, -300, 0, 150, 300, 150, 0)
        val r = reader(crossing)
        r.next()
        r.stream.beep(1f)
        val added = r.toneOnly().toList() + r.toneOnly().toList()
        assertEquals(crossing.toList(), added.take(crossing.size))
        assertEquals(List(20 - crossing.size) { 0.toShort() }, added.drop(crossing.size))
    }

    @Test
    fun aGainAboveOneIsTakenAsOne() {
        val r = reader(samples(1000, -1000), chunkSize = 2)
        r.stream.beep(4f)
        assertArrayEquals(samples(1000, -1000), r.toneOnly())
    }

    /**
     * A tone within 10 steps of full scale, over the hum's peak of 33, is held at full scale, not wrapped
     * round to the far end. Full scale is written only if the hum was there to push it past: without
     * it, the tone would be written as it is, 10 steps short.
     */
    @Test
    fun aSumPastFullScaleIsHeldAtFullScale() {
        val max = Short.MAX_VALUE.toInt()
        val min = Short.MIN_VALUE.toInt()
        val r = reader(samples(max - 10, max - 10), chunkSize = 2)
        repeat(120) { r.next() }
        r.stream.beep(1f)
        assertArrayEquals("over the hum's peak of 33", samples(max, max), r.next())

        val low = reader(samples(min + 10, min + 10), chunkSize = 2)
        repeat(360) { low.next() }
        low.stream.beep(1f)
        assertArrayEquals("over the hum's dip to -33", samples(min, min), low.next())
    }

    @Test
    fun aBeepWhileTheToneSoundsStartsItAgainFromItsStart() {
        // As a restarted track did: the earlier tone is cut off, not finished first.
        val r = reader()
        r.stream.beep(1f)
        r.next()
        r.stream.beep(1f)
        assertArrayEquals(samples(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), r.toneOnly())
    }

    @Test
    fun aBeepWhileTheToneSoundsTakesItsOwnGain() {
        val r = reader()
        r.stream.beep(1f)
        r.next()
        r.stream.beep(0.5f)
        assertArrayEquals(samples(1, 1, 2, 2, 3, 3, 4, 4, 5, 5), r.toneOnly())
    }

    @Test
    fun twoBeepsAskedForBeforeTheNextChunkSoundOnce() {
        val r = reader()
        r.stream.beep(1f)
        r.stream.beep(1f)
        repeat(3) { r.next() }
        assertArrayEquals(zeros(10), r.toneOnly())
    }

    @Test
    fun aToneThatFillsWholeChunksEndsWithoutAChunkOfItsOwn() {
        val r = reader(ShortArray(20) { (it + 1).toShort() })
        r.stream.beep(1f)
        r.next()
        assertArrayEquals(samples(11, 12, 13, 14, 15, 16, 17, 18, 19, 20), r.toneOnly())
        assertArrayEquals(zeros(10), r.toneOnly())
    }
}
