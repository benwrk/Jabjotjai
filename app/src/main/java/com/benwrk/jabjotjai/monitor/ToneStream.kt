package com.benwrk.jabjotjai.monitor

import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * What the beep's track plays next, one chunk at a time: silence, or once a beep is asked for, the
 * tone from its start, cutting off a tone still sounding. [BeatBeeper] writes each chunk to a track
 * that keeps playing, so a beep only changes what is written, and nothing starts or stops.
 *
 * [beep] may be called from any thread; [next] only from the one thread that writes the track.
 */
class ToneStream(private val tone: ShortArray, val chunkSize: Int) {

    private val requested = AtomicBoolean(false)

    /** Where in [tone] the next chunk starts, or -1 while silent. Read and written by [next] only. */
    private var position = -1

    private val chunk = ShortArray(chunkSize)

    /** Asks for the tone to start, from its first sample, in the next chunk. */
    fun beep() {
        requested.set(true)
    }

    /**
     * The next [chunkSize] samples: the tone's next stretch, padded with silence after its end, or
     * silence. The same array is returned each time, refilled; the caller writes it before calling
     * again.
     */
    fun next(): ShortArray {
        if (requested.getAndSet(false)) position = 0
        chunk.fill(0)
        if (position >= 0) {
            val count = min(chunkSize, tone.size - position)
            tone.copyInto(chunk, destinationOffset = 0, startIndex = position, endIndex = position + count)
            position += count
            if (position >= tone.size) position = -1
        }
        return chunk
    }
}
