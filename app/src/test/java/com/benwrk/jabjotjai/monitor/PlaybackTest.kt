package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlaybackTest {

    private val s = 1_000_000_000L
    private val start = 100 * s

    @Test
    fun liveIsAlwaysNow() {
        assertEquals(500 * s, Playback.Live.positionNs(500 * s))
    }

    @Test
    fun thePastMovesAtItsSpeedAndStandsStillWhilePaused() {
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        assertEquals(210 * s, past.positionNs(305 * s))
        assertEquals(200 * s, past.copy(paused = true).positionNs(305 * s))
        assertEquals(202_500_000_000L, past.copy(speed = 0.5f).positionNs(305 * s))
    }

    @Test
    fun seekingKeepsSpeedAndPauseAndIsClampedToTheStart() {
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 4f, paused = true)
        assertEquals(Playback.Past(150 * s, 310 * s, 4f, true), past.seek(150 * s, start, nowNs = 310 * s))
        assertEquals(Playback.Past(start, 310 * s, 4f, true), past.seek(50 * s, start, nowNs = 310 * s))
        assertEquals(Playback.Past(150 * s, 310 * s, 1f, false), Playback.Live.seek(150 * s, start, nowNs = 310 * s))
    }

    @Test
    fun jumpingBackFromLiveLeavesItPlayingFifteenSecondsBehind() {
        assertEquals(Playback.Past(295 * s, 310 * s, 1f, false), Playback.Live.jump(-JUMP_NS, start, nowNs = 310 * s))
    }

    @Test
    fun jumpingMovesFromWhereThePlayheadIsNowAndKeepsSpeedAndPause() {
        val playing = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        // At 305 s it is at 210 s: 2x for 5 s.
        assertEquals(Playback.Past(225 * s, 305 * s, 2f, false), playing.jump(JUMP_NS, start, nowNs = 305 * s))
        assertEquals(Playback.Past(195 * s, 305 * s, 2f, false), playing.jump(-JUMP_NS, start, nowNs = 305 * s))
        val paused = playing.copy(paused = true)
        assertEquals(Playback.Past(185 * s, 305 * s, 2f, true), paused.jump(-JUMP_NS, start, nowNs = 305 * s))
    }

    @Test
    fun jumpingIsKeptToTheCaptureAndGoesLiveNearNow() {
        val early = Playback.Past(anchorNs = 105 * s, anchorNowNs = 300 * s, speed = 1f, paused = true)
        assertEquals(Playback.Past(start, 300 * s, 1f, true), early.jump(-JUMP_NS, start, nowNs = 300 * s))
        val nearLive = Playback.Past(anchorNs = 290 * s, anchorNowNs = 300 * s, speed = 1f, paused = true)
        assertEquals(Playback.Live, nearLive.jump(JUMP_NS, start, nowNs = 300 * s))
    }

    @Test
    fun seekingToWithinASecondOfNowGoesLive() {
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 1f, paused = false)
        assertEquals(Playback.Live, past.seek(310 * s - Playback.LIVE_WITHIN_NS, start, nowNs = 310 * s))
        assertEquals(Playback.Past(309 * s - 1, 310 * s, 1f, false), past.seek(309 * s - 1, start, nowNs = 310 * s))
    }

    @Test
    fun aSpeedChangeCarriesOnFromWhereItIs() {
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        assertEquals(Playback.Past(210 * s, 305 * s, 8f, false), past.withSpeed(8f, nowNs = 305 * s))
    }

    @Test
    fun atLiveOnlyASlowerSpeedLeavesLive() {
        assertEquals(Playback.Live, Playback.Live.withSpeed(4f, nowNs = 300 * s))
        assertEquals(Playback.Past(300 * s, 300 * s, 0.5f, false), Playback.Live.withSpeed(0.5f, nowNs = 300 * s))
    }

    @Test
    fun pausingLiveHoldsTheMomentAndPlayingOnStartsFromIt() {
        val paused = Playback.Live.togglePause(nowNs = 300 * s)
        assertEquals(Playback.Past(300 * s, 300 * s, 1f, true), paused)
        assertEquals(Playback.Past(300 * s, 320 * s, 1f, false), paused.togglePause(nowNs = 320 * s))
    }

    @Test
    fun fasterPlaybackBecomesLiveOnceItHasCaughtUpAndNotBefore() {
        // 20 s behind at 2×: it gains a second per second, and is within a second of live after 19 s.
        val past = Playback.Past(anchorNs = 280 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        assertEquals(past, past.caughtUp(nowNs = 318 * s))
        assertEquals(Playback.Live, past.caughtUp(nowNs = 319 * s))
        // Paused or at 1×, it never catches up.
        assertEquals(past.copy(paused = true), past.copy(paused = true).caughtUp(nowNs = 1_000 * s))
        val atOne = past.copy(speed = 1f)
        assertEquals(atOne, atOne.caughtUp(nowNs = 1_000 * s))
    }

    @Test
    fun slowerPlaybackChosenAtLiveFallsBehindItInsteadOfReturning() {
        val slow = Playback.Live.withSpeed(0.5f, nowNs = 300 * s)
        assertEquals(Playback.Past(anchorNs = 300 * s, anchorNowNs = 300 * s, speed = 0.5f, paused = false), slow)
        // A fifth of a second on, a tenth behind: within a second of live, and still not live.
        assertEquals(slow, slow.caughtUp(nowNs = 300 * s + 200_000_000L))
        assertEquals(slow, slow.caughtUp(nowNs = 310 * s))
    }

    // A finished recording, from 100 s to 400 s of its clock, viewed after the device restarted, so
    // the real clock reads less than any moment of it: for the running recording, every one of
    // those moments would be at or after now, and so live.
    private val end = 400 * s
    private val real = 50 * s
    private val viewed = Playback.finished(startNs = start, endNs = end, nowNs = real)

    @Test
    fun aFinishedRecordingStartsPausedAtItsStart() {
        assertEquals(Playback.Past(start, real, 1f, paused = true, endNs = end), viewed)
        assertEquals(start, viewed.positionNs(real + 60 * s))
    }

    @Test
    fun aFinishedRecordingOnceReadPlaysFromItsStart() {
        val read = Playback.finished(startNs = start, endNs = end, nowNs = real, paused = false)
        assertEquals(Playback.Past(start, real, 1f, paused = false, endNs = end), read)
        assertEquals(start + 60 * s, read.positionNs(real + 60 * s))
    }

    @Test
    fun aFinishedRecordingIsNeverLiveWhateverTheRealClockSays() {
        assertEquals(Playback.Past(300 * s, real, 1f, true, end), viewed.seek(300 * s, start, nowNs = real))
        val playing = Playback.Past(start, real, 1f, paused = false, endNs = end)
        assertEquals(playing, viewed.togglePause(nowNs = real))
        assertEquals(playing, playing.caughtUp(nowNs = real))
        assertEquals(Playback.Past(start + 2 * s, real + 2 * s, 4f, false, end), playing.withSpeed(4f, nowNs = real + 2 * s))
        // The same moments, for the running recording, are live.
        assertEquals(Playback.Live, Playback.Past(200 * s, real, 1f, paused = true).seek(300 * s, start, nowNs = real))
        assertEquals(Playback.Live, playing.copy(endNs = null).caughtUp(nowNs = real))
    }

    @Test
    fun seekingAndJumpingAreKeptBetweenTheStartAndTheEnd() {
        assertEquals(Playback.Past(start, real, 1f, true, end), viewed.seek(50 * s, start, nowNs = real))
        assertEquals(Playback.Past(end, real, 1f, true, end), viewed.seek(401 * s, start, nowNs = real))
        val nearEnd = viewed.seek(390 * s, start, nowNs = real)
        assertEquals(Playback.Past(end, real, 1f, true, end), nearEnd.jump(JUMP_NS, start, nowNs = real))
        assertEquals(Playback.Past(375 * s, real, 1f, true, end), nearEnd.jump(-JUMP_NS, start, nowNs = real))
        assertEquals(Playback.Past(start, real, 1f, true, end), viewed.jump(-JUMP_NS, start, nowNs = real))
    }

    @Test
    fun playingAFinishedRecordingStopsAtItsEndAndPausesThere() {
        // From 390 s at 2×: at the end, 400 s, after 5 s.
        val playing = Playback.Past(anchorNs = 390 * s, anchorNowNs = real, speed = 2f, paused = false, endNs = end)
        assertEquals(398 * s, playing.positionNs(real + 4 * s))
        assertEquals(playing, playing.caughtUp(nowNs = real + 4 * s))
        // Between two looks it never shows a moment past the end.
        assertEquals(end, playing.positionNs(real + 60 * s))
        assertEquals(Playback.Past(end, real + 6 * s, 2f, paused = true, endNs = end), playing.caughtUp(nowNs = real + 6 * s))
        // Slower than real time it pauses there too.
        val slow = playing.copy(speed = 0.5f)
        assertEquals(Playback.Past(end, real + 20 * s, 0.5f, paused = true, endNs = end), slow.caughtUp(nowNs = real + 20 * s))
    }

    @Test
    fun atItsEndAFinishedRecordingStaysPausedButPlaysFromAnywhereElse() {
        val atEnd = Playback.Past(end, real, 1f, paused = true, endNs = end)
        assertEquals(true, atEnd.atEnd(real))
        assertEquals(atEnd, atEnd.togglePause(nowNs = real + s))
        val before = atEnd.jump(-JUMP_NS, start, nowNs = real)
        assertEquals(false, before.atEnd(real))
        assertEquals(Playback.Past(385 * s, real + s, 1f, paused = false, endNs = end), before.togglePause(nowNs = real + s))
        // The running recording has no end of its own.
        assertEquals(false, Playback.Past(end, real, 1f, paused = true).atEnd(real))
    }

    @Test
    fun aSpeedChangeOrAPauseKeepsTheEnd() {
        val playing = Playback.Past(anchorNs = 200 * s, anchorNowNs = real, speed = 1f, paused = false, endNs = end)
        assertEquals(Playback.Past(205 * s, real + 5 * s, 8f, false, end), playing.withSpeed(8f, nowNs = real + 5 * s))
        assertEquals(Playback.Past(205 * s, real + 5 * s, 1f, true, end), playing.togglePause(nowNs = real + 5 * s))
        assertEquals(Playback.Past(250 * s, real + 5 * s, 1f, true, end), playing.pausedAt(250 * s, nowNs = real + 5 * s))
        assertEquals(Playback.Past(250 * s, real, 1f, true), Playback.Live.pausedAt(250 * s, nowNs = real))
    }

    @Test
    fun replayedBeatsMoveOntoTheRealClockAtTheSpeedAndFallSilentWhenTheyShould() {
        val beats = listOf(201 * s, 202 * s)
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        assertEquals(listOf(300_500_000_000L, 301 * s), replayBeatsOnRealClock(beats, past))
        assertEquals(emptyList<Long>(), replayBeatsOnRealClock(beats, past.copy(paused = true)))
        assertEquals(emptyList<Long>(), replayBeatsOnRealClock(beats, past.copy(speed = 4f)))
        assertNull(replayBeatsOnRealClock(beats, Playback.Live))
    }

    /** The past is read with the monitor off screen only while the beep follows it there. */
    @Test
    fun thePastIsHeardOffScreenOnlyPlayingAtASpeedTheBeepSoundsAtWithTheBeepSetToGoOnThere() {
        val heard = DisplaySettings(beep = true, beepInBackground = true)
        val past = Playback.Past(anchorNs = 200 * s, anchorNowNs = 300 * s, speed = 2f, paused = false)
        assertEquals(true, pastHeardOffScreen(heard, past))
        assertEquals(true, pastHeardOffScreen(heard, past.copy(speed = 0.5f)))
        assertEquals("too fast for the beep", false, pastHeardOffScreen(heard, past.copy(speed = 4f)))
        assertEquals(false, pastHeardOffScreen(heard, past.copy(paused = true)))
        assertEquals("live is the capture service's to beep", false, pastHeardOffScreen(heard, Playback.Live))
        assertEquals(false, pastHeardOffScreen(heard.copy(beepInBackground = false), past))
        assertEquals(false, pastHeardOffScreen(heard.copy(beep = false), past))
    }

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /**
     * A waveform is drawn [Sweep.DISPLAY_LATENCY_NS] behind the playhead, so a finished recording's
     * playhead stopped at its last line left about its last second of ECG and motion never drawn:
     * 0.68 to 0.97 s of the reference recordings that end while they still receive.
     */
    @Test
    fun atTheEndOfAFinishedRecordingsTimelineTheWaveformsHaveDrawnItsLastSamples() {
        var checked = 0
        for (file in reference.walk().filter { it.name.endsWith(".jsonl") }.sorted()) {
            val model = MonitorModel()
            var lastLineNs = Long.MIN_VALUE
            RawReader(file).lines().use { lines ->
                for (line in lines) {
                    val decoded = line.decoded
                    model.accept(decoded)
                    (decoded as? RawLine.Record)?.record?.timeMonoNs()?.let { lastLineNs = maxOf(lastLineNs, it) }
                }
            }
            val snapshot = model.snapshot()
            val endNs = finishedEndNs(lastLineNs)
            for ((name, trace, timing) in listOf(Triple("ECG", snapshot.ecg, snapshot.ecgTiming), Triple("motion", snapshot.accX, snapshot.accTiming))) {
                if (timing == null || trace.size == 0) continue
                checked++
                val cursorNs = Sweep.cursorNs(timing, endNs)
                val missedMs = (trace.tNs.last() - cursorNs) / 1_000_000
                assertTrue("${file.name}: the last $missedMs ms of $name are past the cursor at the end", cursorNs >= trace.tNs.last())
            }
        }
        // Seven of the recordings hold ECG and motion; the earliest holds neither.
        assertEquals(14, checked)
    }
}
