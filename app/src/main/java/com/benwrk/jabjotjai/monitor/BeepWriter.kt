package com.benwrk.jabjotjai.monitor

import java.util.concurrent.atomic.AtomicReference

/** A track the beep's samples are written to: the `AudioTrack` [BeatBeeper] opens, or a fake in tests. */
interface ChunkTrack {
    /** How many samples it holds ahead of what plays, once full. */
    val capacity: Int

    /** Writes [samples] whole, blocking while the track holds as much as it takes ahead; a negative count is an error. */
    fun write(samples: ShortArray): Int

    /** Writes as much of [samples] as the track takes without blocking; the count written, short once it is full. */
    fun writeWithoutBlocking(samples: ShortArray): Int

    fun play()

    /** Stops once what was written has played. */
    fun stop()

    fun release()
}

/**
 * Writes the beep's [stream] to a track, one chunk per [writeNext], from the one thread that writes, and
 * moves it onto another track handed to [replaceWith] from any thread (decision `0110`):
 *
 * - **Already playing.** The new track is filled with the hum alone and started as soon as it is handed
 *   over, and kept full of it after each chunk written, so it is playing by the time the stream moves
 *   onto it. A track is filled "until the write() method returns a short transfer count. This allows
 *   play() to start immediately" (`AudioTrack.play`, developer.android.com/reference/android/media/AudioTrack,
 *   read 2026-12-09).
 * - **Between two beeps.** The stream moves at a chunk boundary where no tone is part-way through, so
 *   every tone is written whole to one track.
 * - **With each track's hum unbroken.** A track's hum starts where the hum is zero, so the track starts
 *   without a step, and runs on from each sample written to it to the next: through what fills it, into
 *   the stream's chunks and across the move. Before the stream's first chunk on a track, the hum alone is
 *   written on from where the track's last sample left it to where that chunk starts in the hum ([ranOn]).
 *   A jump in the hum would be a step, which clicks.
 * - **In step with the old track, where the new one allows.** A new track's hum starts where, once the
 *   track holds its [ChunkTrack.capacity], its last sample is the hum of the stream's last sample written.
 *   A track that takes exactly that and starts playing at once then plays its hum in step with the old
 *   one's, and the stream's next chunk follows it with nothing written on: each beep sounds when it would
 *   have on the old track. A track that starts playing later, or takes other than its capacity, keeps the
 *   writing thread waiting at the move: for the track to start, and for the hum written on to meet the
 *   stream, up to one period of it, 20 ms. A beep asked for meanwhile sounds once it can, later by up to
 *   that wait, and the beeps after it when they would have; and while both tracks play, their hums add
 *   out of step, anywhere between doubling and cancelling.
 * - **With nothing cut off.** The old track is stopped, which in streaming mode stops "after the last
 *   buffer that was written has been played" (`AudioTrack.stop`, same page), and released only once one
 *   chunk more than the new track took in filling has been written to it, each write waiting for a chunk
 *   to play, so what the old one held has played.
 */
class BeepWriter(private val stream: ToneStream, first: ChunkTrack) {

    /** A track, and where in the hum's period its next sample falls, so that what is written to it runs on unbroken. */
    private class Held(val track: ChunkTrack, var humPhase: Int)

    private val handedOver = AtomicReference<ChunkTrack?>(null)

    private var current = hold(first)

    /** A track handed over, playing the hum until the stream moves onto it, and how many writes it took in filling. */
    private var standby: Held? = null
    private var standbyHolds = 0

    /** The track moved off, playing out what it holds; released after [retireAfter] more writes. */
    private var retiring: ChunkTrack? = null
    private var retireAfter = 0

    /** The hum alone, refilled for each write that fills a track. */
    private val humAlone = ShortArray(stream.chunkSize)

    /** How many times the stream has moved onto another track. Read on the writing thread. */
    var moves = 0
        private set

    /**
     * How many samples of the hum alone the last [writeNext] wrote on to meet the stream's chunk: none but
     * where the stream had just moved onto a track whose hum was not in step with it. Read on the writing thread.
     */
    var ranOn = 0
        private set

    /** Fills the first track with the hum and starts it. On the writing thread. */
    fun start() {
        fill(current)
        current.track.play()
    }

    /**
     * Moves the stream onto [track], not yet playing, at the next boundary between beeps. A track handed
     * over earlier and not yet moved onto is released in its place. Any thread.
     */
    fun replaceWith(track: ChunkTrack) {
        handedOver.getAndSet(track)?.release()
    }

    /**
     * Writes the stream's next chunk, blocking as the track's write does: to the track handed over, if it
     * is playing and no tone is part-way through, and otherwise to the track it has been writing to. On
     * the writing thread.
     *
     * @throws IllegalStateException if a track refuses a write
     */
    fun writeNext() {
        standby?.let { if (stream.betweenBeeps()) moveTo(it) }
        // Before the chunk is made, so that a beep asked for while the hum is written on still starts in it.
        ranOn = runOn(current)
        written(current.track.write(stream.next()))
        current.humPhase = stream.nextHumPhase
        retiring?.let {
            if (--retireAfter <= 0) {
                it.release()
                retiring = null
            }
        }
        handedOver.getAndSet(null)?.let { track ->
            standby?.track?.release()
            val held = hold(track)
            standbyHolds = fill(held)
            track.play()
            standby = held
        }
        // Kept full after the chunk written, so that the stream's next chunk, written to it after a move,
        // finds as much room as it would have found on the track before.
        standby?.let(::fill)
    }

    /** Stops and releases every track it holds. On the writing thread, or once it has stopped writing. */
    fun close() {
        current.track.stop()
        current.track.release()
        retiring?.release()
        retiring = null
        standby?.track?.release()
        standby = null
        handedOver.getAndSet(null)?.release()
    }

    private fun moveTo(held: Held) {
        retiring?.release()
        current.track.stop()
        retiring = current.track
        retireAfter = standbyHolds + 1
        current = held
        standby = null
        moves++
    }

    /**
     * [track], with its hum to start where, once it holds its capacity, its last sample is the hum of the
     * stream's last sample written; or the nearest place before that where the hum is zero, so that the
     * track starts without a step.
     */
    private fun hold(track: ChunkTrack): Held {
        val inStep = stream.nextHumPhase - track.capacity
        val back = (0 until stream.humPeriod).firstOrNull { stream.humAt(inStep - it) == ZERO } ?: 0
        return Held(track, Math.floorMod(inStep - back, stream.humPeriod))
    }

    /** Writes the hum alone to [held], on from its last sample, until it takes no more; how many writes it took any of. */
    private fun fill(held: Held): Int {
        var writes = 0
        // Bounded, in case a track takes every write offered.
        while (writes < MAX_FILL_WRITES) {
            for (i in humAlone.indices) humAlone[i] = stream.humAt(held.humPhase + i)
            val count = written(held.track.writeWithoutBlocking(humAlone))
            held.humPhase = Math.floorMod(held.humPhase + count, stream.humPeriod)
            if (count > 0) writes++
            if (count < humAlone.size) break
        }
        return writes
    }

    /**
     * Writes the hum alone to [held], blocking, from its last sample on to where the stream's next chunk
     * starts in the hum, so that the chunk runs on from it unbroken; how many samples that took.
     */
    private fun runOn(held: Held): Int {
        val gap = Math.floorMod(stream.nextHumPhase - held.humPhase, stream.humPeriod)
        if (gap == 0) return 0
        val count = written(held.track.write(ShortArray(gap) { stream.humAt(held.humPhase + it) }))
        held.humPhase = Math.floorMod(held.humPhase + count, stream.humPeriod)
        return count
    }

    private fun written(count: Int): Int {
        check(count >= 0) { "writing the beep's track failed with $count" }
        return count
    }

    private companion object {
        /** More than any lead a track is asked to hold: 1 s of 10 ms chunks. */
        const val MAX_FILL_WRITES = 100

        const val ZERO: Short = 0
    }
}
