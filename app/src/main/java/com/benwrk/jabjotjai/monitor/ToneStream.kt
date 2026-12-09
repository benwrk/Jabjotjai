package com.benwrk.jabjotjai.monitor

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What the beep's track plays next, one chunk at a time: the hum ([hum]), and over it, once a beep is
 * asked for, the tone from its start at the gain asked for, cutting off a tone still sounding.
 * [BeatBeeper] writes each chunk to a track that keeps playing, so a beep only changes what is
 * written, and nothing starts or stops.
 *
 * The hum starts at zero with the stream and runs on from each sample to the next, across chunks and
 * under and between beeps, so it never jumps: a jump would click. The gain scales the tone's samples
 * here, as they are written, and not the track: a gain on the track would scale the hum with the beep
 * (decision `0106`).
 *
 * [beep] may be called from any thread; [next] only from the one thread that writes the track.
 *
 * @param sampleRateHz the rate the track plays at, which sets how many samples the hum's period takes
 */
class ToneStream(private val tone: ShortArray, val chunkSize: Int, sampleRateHz: Int) {

    /** One period of the hum, played over and over. */
    private val hum = hum(sampleRateHz)

    /** Where in [hum] the next chunk starts. Read and written by [next] only. */
    private var humPosition = 0

    /** The gain of the beep asked for and not yet started, or null. */
    private val requested = AtomicReference<Float?>(null)

    /** Where in [tone] the next chunk starts, or -1 between beeps. Read and written by [next] only. */
    private var position = -1

    /** The gain of the tone sounding. Read and written by [next] only. */
    private var gain = 1f

    private val chunk = ShortArray(chunkSize)

    /**
     * Asks for the tone to start, from its first sample, in the next chunk, at [gain]: linear, from 0 to
     * 1, where 1 leaves the tone's samples as they are.
     */
    fun beep(gain: Float) {
        requested.set(gain.coerceIn(0f, 1f))
    }

    /**
     * Whether no tone is part-way through, so that the next chunk starts on the hum alone or on a tone's
     * first sample. A beep asked for and not yet started counts as between beeps: it starts whole in the
     * next chunk. Only from the thread that calls [next].
     */
    fun betweenBeeps(): Boolean = position < 0

    /** How many samples one period of the hum takes. */
    val humPeriod: Int get() = hum.size

    /** Where in the hum's period the next chunk starts. Only from the thread that calls [next]. */
    val nextHumPhase: Int get() = humPosition

    /** The hum alone at [phase], any whole number, taken round its period: what [next] plays there between beeps. */
    fun humAt(phase: Int): Short = hum[Math.floorMod(phase, hum.size)]

    /**
     * The next [chunkSize] samples: the hum, from where the last chunk left it, with the tone's next
     * stretch at its gain added from the chunk's start while a beep sounds. A sum past 16-bit full scale
     * is held at full scale rather than wrapped round. The same array is returned each time, refilled;
     * the caller writes it before calling again.
     */
    fun next(): ShortArray {
        requested.getAndSet(null)?.let {
            position = 0
            gain = it
        }
        for (i in 0 until chunkSize) {
            chunk[i] = hum[humPosition]
            humPosition = (humPosition + 1) % hum.size
        }
        if (position >= 0) {
            val count = min(chunkSize, tone.size - position)
            for (i in 0 until count) {
                val sum = chunk[i] + (tone[position + i] * gain).roundToInt()
                chunk[i] = sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            position += count
            if (position >= tone.size) position = -1
        }
        return chunk
    }

    companion object {
        /** The hum's frequency. */
        const val HUM_HZ = 50

        /** The hum's peak, as a share of full scale: -60 dBFS, 33 steps of 16-bit full scale once rounded. */
        const val HUM_PEAK = 0.001

        /**
         * One period of the hum at [sampleRateHz]: a sine at [HUM_HZ] peaking at [HUM_PEAK], rounded to
         * 16-bit steps, starting at zero and rising. Played over and over, it is what the beep's track
         * plays under and between beeps in place of digital silence (decision `0106`). On the test
         * phone a beep lowered by 20 or 30 dB was heard even over it, and uneven over digital silence,
         * over a constant of two steps and over this hum 10 dB lower; alone, at full media volume, it
         * was not heard through the one output tried. Why it evens the beep is unconfirmed.
         *
         * It is never scaled by the beep's gain: lowered with the beep, it would fall below the level
         * that kept the beep even.
         *
         * @throws IllegalArgumentException unless a period takes a whole number of samples at
         *   [sampleRateHz]: a period cut short or run over, played over and over, would jump at each turn
         */
        fun hum(sampleRateHz: Int): ShortArray {
            require(sampleRateHz > 0 && sampleRateHz % HUM_HZ == 0) {
                "a period of $HUM_HZ Hz is not a whole number of samples at $sampleRateHz a second"
            }
            val period = sampleRateHz / HUM_HZ
            return ShortArray(period) { (sin(2 * PI * it / period) * HUM_PEAK * Short.MAX_VALUE).roundToInt().toShort() }
        }
    }
}
