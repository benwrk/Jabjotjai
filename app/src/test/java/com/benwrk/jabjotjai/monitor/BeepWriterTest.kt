package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

/**
 * Moving the beep onto a new track (decision `0110`): each tone is written whole to one track, the hum
 * runs on unbroken on every track, something plays at every moment, and where the new track starts in
 * step with the old, the stream written and what is heard are, sample for sample, what one track alone
 * gets, but for the new track's hum added in step while both play.
 *
 * Played out sample by sample on a clock of ticks, one chunk long: a track playing from tick `s` plays
 * its `i`th sample at the `(s * CHUNK + i)`th place heard, and holds as many samples ahead of what plays
 * as it takes, as a real track's writes block at its lead. At each tick a beep may be asked for and a
 * track handed over, and then chunks are written while the track being written to has room, as the
 * writing thread does between its blocking writes. The hum is the stream's own, at a rate where its
 * period is two chunks, as 960 samples at 48 kHz are two chunks of 480, so that every chunk starts where
 * it is zero.
 */
class BeepWriterTest {

    private var now = 0

    /** Every blocking write, in order, and the track it went to: the stream's chunks, and any hum written on before one. */
    private val blockingWrites = mutableListOf<Pair<FakeTrack, ShortArray>>()

    /**
     * @param takes how many samples it holds ahead of what plays: what it says it holds, [capacity], unless
     *   a test makes it differ, as a real track may
     * @param startsLate how many ticks after it is started it plays its first sample, as the audio server
     *   may take to start a track
     */
    private inner class FakeTrack(
        override val capacity: Int = HOLDS * CHUNK,
        private val takes: Int = capacity,
        private val startsLate: Int = 0,
    ) : ChunkTrack {
        val samples = mutableListOf<Short>()
        var started = false
        var startsAt: Int? = null
        var stopped = false
        var released = false

        override fun write(samples: ShortArray): Int {
            check(!released) { "written after its release" }
            this.samples += samples.toList()
            blockingWrites += this to samples.copyOf()
            return samples.size
        }

        override fun writeWithoutBlocking(samples: ShortArray): Int {
            check(!released) { "written after its release" }
            val count = min(room().coerceAtLeast(0), samples.size)
            this.samples += samples.take(count)
            return count
        }

        override fun play() {
            started = true
            startsAt = now + startsLate
        }

        override fun stop() {
            stopped = true
        }

        override fun release() {
            // A track released while it holds samples not yet played cuts them off.
            check(startsAt == null || played() >= samples.size) { "released at tick $now with ${samples.size - played()} samples not played" }
            released = true
        }

        /** How many samples have played before the current tick. */
        fun played(): Int = startsAt?.let { ((now - it) * CHUNK).coerceIn(0, samples.size) } ?: 0

        fun room(): Int = takes - (samples.size - played())

        /** What it plays at [place], counted in samples from the start of tick 0, if anything. */
        fun at(place: Int): Short? = startsAt?.let { samples.getOrNull(place - it * CHUNK) }
    }

    /**
     * @property heard at each place, the sum of what the tracks play there, or null where none plays
     * @property chunks each chunk of the stream, in the order written, and the track it was written to
     * @property ranOn how many samples of the hum alone were written on to meet the stream's chunks
     */
    private class Run(val heard: List<Int?>, val tracks: List<FakeTrack>, val chunks: List<Pair<FakeTrack, ShortArray>>, val ranOn: Int)

    private fun play(
        beepsAt: Set<Int> = BEEPS,
        gain: Float = 1f,
        handOverAt: Int? = null,
        newTrack: () -> FakeTrack = { FakeTrack() },
    ): Run {
        now = 0
        blockingWrites.clear()
        val stream = ToneStream(TONE, CHUNK, SAMPLE_RATE_HZ)
        val tracks = mutableListOf(FakeTrack())
        val writer = BeepWriter(stream, tracks[0])
        writer.start()
        val chunks = mutableListOf<Pair<FakeTrack, ShortArray>>()
        var ranOn = 0
        for (tick in 0 until TICKS) {
            now = tick
            if (tick in beepsAt) stream.beep(gain)
            if (tick == handOverAt) {
                newTrack().also {
                    tracks += it
                    writer.replaceWith(it)
                }
            }
            while (tracks.first { it.started && !it.stopped }.room() > 0) {
                writer.writeNext()
                // The stream's chunk is each call's last write; any before it is the hum written on.
                chunks += blockingWrites.last()
                ranOn += writer.ranOn
            }
            for (track in tracks) {
                val start = track.startsAt ?: continue
                check(track.stopped || start > tick || track.samples.size >= (tick - start + 1) * CHUNK) { "a playing track ran out at tick $tick" }
            }
        }
        val heard = List(TICKS * CHUNK) { place -> tracks.mapNotNull { it.at(place) }.takeIf { it.isNotEmpty() }?.sumOf { it.toInt() } }
        return Run(heard, tracks, chunks, ranOn)
    }

    /** New tracks to hand over: one in step with the old, and ones a real track might be instead. */
    private fun newTracks(): Map<String, () -> FakeTrack> = mapOf(
        "in step" to { FakeTrack() },
        "starting a tick late" to { FakeTrack(startsLate = 1) },
        "starting two ticks late" to { FakeTrack(startsLate = 2) },
        "taking a sample less than it says" to { FakeTrack(takes = HOLDS * CHUNK - 1) },
        "taking three samples more than it says" to { FakeTrack(takes = HOLDS * CHUNK + 3) },
        "saying it takes a sample more" to { FakeTrack(capacity = HOLDS * CHUNK + 1, takes = HOLDS * CHUNK) },
    )

    private fun humAt(phase: Int): Int = HUM[Math.floorMod(phase, HUM.size)].toInt()

    @Test
    fun theHumIsAPeriodOfTwoChunksZeroWhereEachStarts() {
        assertEquals(listOf<Short>(0, 23, 33, 23, 0, -23, -33, -23), HUM.toList())
    }

    /**
     * In step, the stream's chunks across both tracks are, sample for sample, the chunks it writes to one
     * track: hum and tones, with the move part-way through a tone, as one ends on a chunk boundary, as one
     * is asked for, and between beeps; and nothing is written on to meet the stream.
     */
    @Test
    fun inStepTheStreamWrittenAcrossTheMoveIsTheStreamWrittenWithoutOne() {
        val alone = play()
        assertTrue("the tones were written", alone.chunks.any { (_, chunk) -> chunk.any { it > HUM.max() } })
        for (handOverAt in 0 until 40) {
            val moved = play(handOverAt = handOverAt)
            assertTrue("handed over at $handOverAt, the stream moved", moved.chunks.any { it.first === moved.tracks[1] })
            assertTrue("handed over at $handOverAt, the old track was released", moved.tracks[0].released)
            assertEquals("handed over at $handOverAt, hum written on", 0, moved.ranOn)
            assertEquals("handed over at $handOverAt", alone.chunks.map { it.second.toList() }, moved.chunks.map { it.second.toList() })
        }
    }

    /**
     * In step, what is heard at every place is what one track alone plays there, but that while both
     * tracks play, the new one's hum is added in step with the old one's: each beep sounds whole when it
     * would have, and the hum doubles for a while.
     */
    @Test
    fun inStepWhatIsHeardIsWhatOneTrackPlaysWithTheNewTracksHumInStepWhileBothPlay() {
        val alone = play()
        for (handOverAt in 0 until 40) {
            val moved = play(handOverAt = handOverAt)
            val added = moved.heard.indices.map { (moved.heard[it] ?: 0) - (alone.heard[it] ?: 0) }
            for (place in added.indices) {
                // The first track's hum starts where, full, it ends on the stream's first chunk.
                val inStep = humAt(place - HOLDS * CHUNK)
                assertTrue("handed over at $handOverAt, at $place: ${added[place]} added", added[place] == 0 || added[place] == inStep)
            }
            assertTrue("handed over at $handOverAt, the new track's hum was heard with the old", added.any { it != 0 })
        }
    }

    /** Wherever the new track is handed over, and however it starts, something plays at every place. */
    @Test
    fun somethingPlaysAtEveryPlaceAcrossTheMove() {
        for ((name, newTrack) in newTracks()) {
            for (handOverAt in 0 until 40) {
                val moved = play(handOverAt = handOverAt, newTrack = newTrack)
                assertTrue("$name, handed over at $handOverAt, the stream moved", moved.chunks.any { it.first === moved.tracks[1] })
                assertTrue("$name, handed over at $handOverAt", moved.heard.none { it == null })
            }
        }
    }

    /**
     * On every track the hum starts where it is zero and runs on unbroken, through what fills the track,
     * the stream's chunks and the move, however the new track starts: a jump anywhere would be a step,
     * which clicks. Tones at a gain of zero add nothing to the hum and still keep the move waiting.
     */
    @Test
    fun onEveryTrackTheHumStartsAtZeroAndRunsOnUnbroken() {
        var ranOn = 0
        for ((name, newTrack) in newTracks()) {
            for (handOverAt in 0 until 40) {
                val moved = play(gain = 0f, handOverAt = handOverAt, newTrack = newTrack)
                ranOn += moved.ranOn
                for ((index, track) in moved.tracks.withIndex()) {
                    val samples = track.samples
                    assertTrue("$name, handed over at $handOverAt, track $index written", samples.size > HUM.size)
                    val unbroken = HUM.indices.any { start -> humAt(start) == 0 && samples.indices.all { samples[it].toInt() == humAt(start + it) } }
                    assertTrue("$name, handed over at $handOverAt, track $index: $samples", unbroken)
                }
            }
        }
        assertTrue("some new tracks needed the hum written on to meet the stream", ranOn > 0)
    }

    /**
     * However the new track starts, each tone is written whole to one track: the move waits for the end
     * of one part-way through, so the old track's last tone ends and the new track's first starts with it.
     */
    @Test
    fun eachToneIsWrittenWholeToOneTrack() {
        for ((name, newTrack) in newTracks()) {
            for (handOverAt in 0 until 40) {
                val moved = play(handOverAt = handOverAt, newTrack = newTrack)
                val (old, new) = moved.tracks
                val oldTones = moved.chunks.filter { it.first === old }.flatMap { tonesIn(it.second) }
                val newTones = moved.chunks.filter { it.first === new }.flatMap { tonesIn(it.second) }
                oldTones.lastOrNull()?.let { assertEquals("$name, handed over at $handOverAt, the old track's last tone ends", TONE.last().toInt(), it) }
                newTones.firstOrNull()?.let { assertEquals("$name, handed over at $handOverAt, the new track's first tone starts", TONE.first().toInt(), it) }
            }
        }
    }

    /**
     * Out of step, the writing thread waits at the move, for the new track to start and for the hum
     * written on to meet the stream: a beep asked for meanwhile sounds later, by no more than the track's
     * late start and a period of the hum, and every other beep when it would have. The beeps are as far
     * apart as beats ever are against that wait, which is tens of milliseconds where beats are hundreds.
     */
    @Test
    fun outOfStepOnlyABeepAskedForAsTheStreamMovesSoundsLater() {
        val beeps = setOf(4, 14, 24, 34)

        // Where each tone starts to be heard: the one place its first sample, 1, is added to the hum.
        fun onsets(handOverAt: Int?, newTrack: () -> FakeTrack): List<Int> {
            val loud = play(beeps, handOverAt = handOverAt, newTrack = newTrack)
            val silent = play(beeps, gain = 0f, handOverAt = handOverAt, newTrack = newTrack)
            return loud.heard.indices.filter { (loud.heard[it] ?: 0) - (silent.heard[it] ?: 0) == 1 }
        }
        val alone = onsets(null) { FakeTrack() }
        assertEquals("each beep heard once", beeps.size, alone.size)
        // Each new track out of step, and how many ticks late it starts.
        val outOfStep = listOf(
            Triple("saying it takes a sample more", 0) { FakeTrack(capacity = HOLDS * CHUNK + 1, takes = HOLDS * CHUNK) },
            Triple("starting a tick late", 1) { FakeTrack(startsLate = 1) },
            Triple("starting two ticks late", 2) { FakeTrack(startsLate = 2) },
        )
        var later = 0
        for ((name, late, newTrack) in outOfStep) {
            for (handOverAt in 0 until 40) {
                val moved = onsets(handOverAt, newTrack)
                val what = "$name, handed over at $handOverAt: $moved, against $alone"
                assertEquals(what, alone.size, moved.size)
                val moves = alone.indices.filter { moved[it] != alone[it] }
                assertTrue(what, moves.size <= 1)
                moves.forEach { assertTrue(what, moved[it] - alone[it] in 1..late * CHUNK + HUM.size) }
                later += moves.size
            }
        }
        assertTrue("some beeps sounded later", later > 0)
    }

    /** Handed over part-way through a tone, the stream moves only once the tone has been written whole. */
    @Test
    fun theStreamMovesOnlyBetweenBeeps() {
        // The beep asked for at tick 4 is written in ticks 4 to 8.
        val moved = play(beepsAt = setOf(4), handOverAt = 5)
        val (old, new) = moved.tracks
        assertEquals(
            "the whole tone went to the old track",
            TONE.toList().map {
                it.toInt()
            },
            moved.chunks.filter { it.first === old }.flatMap { tonesIn(it.second) },
        )
        assertTrue("no tone on the new track", moved.chunks.filter { it.first === new }.none { tonesIn(it.second).isNotEmpty() })
        assertTrue("the old track was released once played out", old.released)
    }

    /** What the tone adds in a chunk of the stream, read off where the chunk starts in the hum, a zero, and leaving out where it adds nothing. */
    private fun tonesIn(chunk: ShortArray): List<Int> {
        // A chunk starts at either zero of the hum, told apart by the hum's next sample, 23 or -23, which
        // no sample of the tone, 1 to 20, can turn from one sign to the other.
        val start = if (chunk[1] > 0) 0 else HUM.size / 2
        return chunk.indices.map { chunk[it] - humAt(start + it) }.filter { it != 0 }
    }

    private companion object {
        const val CHUNK = 4
        const val HOLDS = 3
        const val TICKS = 60

        /** A rate at which a period of the hum is 8 samples, two chunks. */
        const val SAMPLE_RATE_HZ = 400
        val HUM = ToneStream.hum(SAMPLE_RATE_HZ)

        /** A tone of five chunks, rising from 1, so that any sample out of place or lost shows. */
        val TONE = ShortArray(5 * CHUNK) { (it + 1).toShort() }

        /** Beeps apart, two overlapping (20 and 22), and one asked for as the one before ends (13, after 4 to 8). */
        val BEEPS = setOf(4, 13, 20, 22, 31)
    }
}
