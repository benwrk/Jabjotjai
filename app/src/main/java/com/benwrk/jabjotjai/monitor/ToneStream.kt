package com.benwrk.jabjotjai.monitor

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * What the beep's track plays next, one chunk at a time: the keep-alive ([KEEP_ALIVE]), or once a beep
 * is asked for, the tone from its start at the gain asked for, cutting off a tone still sounding.
 * [BeatBeeper] writes each chunk to a track that keeps playing, so a beep only changes what is
 * written, and nothing starts or stops.
 *
 * The gain scales the tone's samples here, as they are written, and not the track: a gain on the track
 * would scale the keep-alive with the beep (decision `0106`).
 *
 * [beep] may be called from any thread; [next] only from the one thread that writes the track.
 */
class ToneStream(private val tone: ShortArray, val chunkSize: Int) {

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
     * The next [chunkSize] samples: the tone's next stretch at its gain, followed by the keep-alive after
     * its end, or the keep-alive alone. The tone's own samples are written as they are, its zeros too.
     * The same array is returned each time, refilled; the caller writes it before calling again.
     */
    fun next(): ShortArray {
        requested.getAndSet(null)?.let {
            position = 0
            gain = it
        }
        chunk.fill(KEEP_ALIVE)
        if (position >= 0) {
            val count = min(chunkSize, tone.size - position)
            for (i in 0 until count) chunk[i] = (tone[position + i] * gain).roundToInt().toShort()
            position += count
            if (position >= tone.size) position = -1
        }
        return chunk
    }

    companion object {
        /**
         * What plays between beeps in place of digital silence: a constant two steps of 16-bit full
         * scale, -84 dBFS, so that an output path that would take exact zeros for nothing playing, and
         * turn its gain or power down and up around each beep, keeps running (decision `0106`).
         *
         * It is inaudible because it is constant: a level that does not change moves no air. All there
         * is to hear is where it meets a beep, a step of two steps to or from the tone's zero at each
         * end, next to the beep itself, and estimated 10 dB or more below the threshold of hearing even
         * if full volume gave a full-scale tone 110 dB SPL in the ear. A faint tone or dither, in 16-bit
         * samples, would come near that threshold or above it there.
         *
         * It is never scaled by the beep's gain: two steps at a gain under a quarter would be under half
         * a step, which any 16-bit stage after the gain rounds to zero.
         */
        const val KEEP_ALIVE: Short = 2
    }
}
