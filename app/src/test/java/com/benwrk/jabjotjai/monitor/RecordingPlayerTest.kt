package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.clockShiftNs
import com.benwrk.jabjotjai.recordings.RecordingIndex
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The past played from real raw files, on a clock of the test's own: the player's real time is the
 * test scheduler's, so a [delay] here is that long of watching, and takes no time.
 *
 * Each recording has a heart rate every second, whose value says when it was received ([bpmAt]), so
 * what is read off the screen tells exactly which moment it is.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordingPlayerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private val readErrors = mutableListOf<Exception>()
    private val passedOver = mutableListOf<String>()

    private val history = MutableStateFlow(ChartHistory.of(listOf(ChartTrace(TraceSignal.ECG))))

    /** What the real clock read when the player started. */
    private var startedNs = 0L

    private fun TestScope.nowNs(): Long = startedNs + testScheduler.currentTime * 1_000_000

    /**
     * A segment starting [startS] seconds into the device's monotonic clock and [wallS] into the wall
     * clock: the same, within one run of the device, where both clocks move together.
     */
    private fun header(segment: String, startS: Long, continues: String? = null, wallS: Long = startS) = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = segment,
        app = "0.12.0 (12000)",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "17", api = 37),
        start = Stamp(wallMs = 1_000_000_000 + wallS * 1_000, monoNs = startS * s),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
        continues = continues,
    )

    /** The heart rate received [atS] seconds in, or at the last whole second before it. */
    private fun bpmAt(atS: Long): Int = 40 + (atS % 200).toInt()

    /** A heart rate and an ECG sample received at each of [seconds], the sample taken as it arrived. */
    private fun received(seconds: LongRange): List<RawRecord> = seconds.flatMap { second ->
        listOf(EcgRecord(0, second * s, tNs = listOf(second * s), uV = listOf(0)), Samples.hr.copy(monoNs = second * s, bpm = bpmAt(second)))
    }

    /**
     * As [received], with motion too, for a test that counts dropouts: a stream that sends nothing for a
     * minute from a segment's start is a dropout (decision `0078`).
     */
    private fun receivedOfEveryStream(seconds: LongRange): List<RawRecord> = seconds.flatMap { second ->
        received(second..second) + AccRecord(0, second * s, tNs = listOf(second * s), xMg = listOf(0), yMg = listOf(0), zMg = listOf(0))
    }

    private fun write(header: HeaderRecord, records: List<RawRecord>): File =
        File(folder.root, "${header.segment}.jsonl").apply { writeText((listOf(header) + records).joinToString("") { RawCodec.encode(it) + "\n" }) }

    /** The one recording in the folder, read as the viewer reads a finished one, on its last segment's clock. */
    private fun finishedRecording(): PlayedRecording {
        val recording = RecordingIndex.read(folder.root).recordings.single()
        val read = readRecordingTrends(MonitorModel(keepNs = 0), recording).read
        val first = recording.segments.first().header
        val last = recording.segments.last().header
        return PlayedRecording(last, first.start.monoNs + clockShiftNs(first, last), read.played())
    }

    /** A segment still being written, mapped as it grows by the index the capture service's reader uses. */
    private inner class Growing(private val header: HeaderRecord, records: List<RawRecord>) {
        private val file = write(header, records)
        private val index = SegmentIndex()
        private var mappedTo = 0L

        init {
            map()
        }

        fun append(records: List<RawRecord>) {
            file.appendText(records.joinToString("") { RawCodec.encode(it) + "\n" })
            map()
        }

        private fun map() = RawReader(file).lines(mappedTo).use { lines ->
            for (line in lines) {
                index.accept(line, line.decoded)
                mappedTo = line.offset + line.text.toByteArray().size + 1
            }
        }

        /** The running recording, with the segments this one continues, read as the capture service reads them. */
        fun recording(): PlayedRecording {
            val earlier = readEarlierTrends(MonitorModel(keepNs = 0), folder.root, header).read.played()
            val segments = earlier + PlayedSegment(file, shiftNs = 0, header.start.monoNs, index.timeline, endNs = null)
            return PlayedRecording(header, segments.first().startNs, segments)
        }
    }

    /** The last [player] running. */
    private lateinit var playing: Job

    /** A player of [recording], playing from when the real clock reads [nowS] seconds. */
    private fun TestScope.player(nowS: Long, recording: () -> PlayedRecording?): RecordingPlayer {
        startedNs = nowS * s
        val player = RecordingPlayer(
            recording = recording,
            history = history,
            nowNs = { nowNs() },
            dispatcher = StandardTestDispatcher(testScheduler),
            onReadError = { readErrors += it },
            onPassedOver = { file, _ -> passedOver += file.name },
        )
        playing = backgroundScope.launch { player.run() }
        return player
    }

    /** Everything received by the moment shown; fails if the live readings are on the screen. */
    private val RecordingPlayer.past: MonitorSnapshot get() = checkNotNull(shown.value.past) { "the live readings are shown" }

    /** Long enough for what a control asked for to be read and shown, short of the next heart rate. */
    private suspend fun settle() = delay(100.milliseconds)

    // Two segments, 100 to 160 s and 200 to 260 s, with 40 s between them when nothing was recorded.
    private fun writeTwoSegments() {
        write(header("a", startS = 100), received(101L..160))
        write(header("b", startS = 200, continues = "a"), received(201L..260))
    }

    @Test
    fun aFinishedRecordingPlaysAcrossTheInterruptionBetweenItsSegments() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        assertEquals(listOf("a.jsonl", "b.jsonl"), recording.segments.map { it.file.name })
        val player = player(nowS = 5_000) { recording }
        fun playheadNs() = player.playback.value.positionNs(nowNs())

        player.open(Playback.Past(155 * s, 5_000 * s, speed = 1f, paused = false, endNs = 260 * s))
        settle()
        assertEquals(bpmAt(155), player.past.heartRate?.bpm)
        delay(3.seconds)
        assertEquals(bpmAt(158), player.past.heartRate?.bpm)

        // 10 s into the interruption nothing has arrived since the first segment's last line.
        delay(12.seconds)
        assertEquals(170.1, playheadNs() / 1e9, 1e-3)
        assertEquals(160 * s, player.past.heartRate?.receivedMonoNs)
        assertNull(player.past.currentHeartRate(playheadNs()))

        // 5 s into the second segment its own heart rates are there.
        delay(35.seconds)
        assertEquals(205.1, playheadNs() / 1e9, 1e-3)
        assertEquals(bpmAt(205), player.past.currentHeartRate(playheadNs())?.bpm)
        assertEquals(emptyList<Exception>(), readErrors)
    }

    /**
     * In the past the monitor follows the skin contact of the moment shown, as the rest of its top bar
     * does (decision `0062`): no heart rate, RR interval or beat where the sensor reported none then, and
     * all of them again once it reported contact (decision `0072`).
     */
    @Test
    fun thePastShowsNoHeartRateOrBeatWhereTheSensorReportedNoSkinContactThen() = runTest {
        val noContactS = 130L..139
        write(
            header("a", startS = 100),
            received(101L..160).map { if (it is HrRecord && it.monoNs / s in noContactS) it.copy(contact = false) else it },
        )
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        fun playheadNs() = player.playback.value.positionNs(nowNs())

        player.open(Playback.Past(125 * s, 5_000 * s, speed = 1f, paused = false, endNs = 160 * s))
        settle()
        assertEquals(bpmAt(125), player.past.currentHeartRate(playheadNs())?.bpmToShow)

        delay(10.seconds)
        val without = player.past.currentHeartRate(playheadNs())
        assertEquals("the sensor's own, kept", bpmAt(135), without?.bpm)
        assertEquals(listOf(null, null), listOf(without?.bpmToShow, without?.lastRrMsToShow))
        // The records before place their beats at most 2 s after they arrived (BeatSchedule.MAX_LEAD_NS),
        // and those without contact place none.
        assertTrue("beats: ${player.past.beats}", player.past.beats.none { it > 131 * s })

        delay(10.seconds)
        assertEquals(bpmAt(145), player.past.currentHeartRate(playheadNs())?.bpmToShow)
        assertTrue("beats: ${player.past.beats}", player.past.beats.any { it >= 140 * s })
        assertEquals(emptyList<Exception>(), readErrors)
    }

    /**
     * The device restarted between the segments, so its monotonic clock began again from zero. Each
     * segment is played on the last one's clock, an earlier one moved onto it by the wall clock
     * ([clockShiftNs]); left on its own, its times would fall in the wrong place on the timeline.
     */
    @Test
    fun aSegmentRecordedBeforeTheDeviceRestartedIsPlayedOnTheLastSegmentsClock() = runTest {
        // a from 100 to 160 s; b, after the restart, from 20 s on the new clock, 40 s after a ended.
        write(header("a", startS = 100), received(101L..160))
        write(header("b", startS = 20, continues = "a", wallS = 200), received(21L..80))
        val recording = finishedRecording()
        assertEquals("a moved back by the 180 s the clocks differ by", listOf(-80 * s, 20 * s), recording.segments.map { it.startNs })
        val player = player(nowS = 5_000) { recording }
        fun playheadNs() = player.playback.value.positionNs(nowNs())

        player.open(Playback.Past(-25 * s, 5_000 * s, speed = 1f, paused = false, endNs = 80 * s))
        settle()
        assertEquals("a's 155th second", bpmAt(155), player.past.heartRate?.bpm)
        // Into the 40 s between them, and on into b.
        delay(25.seconds)
        assertEquals(0.1, playheadNs() / 1e9, 1e-3)
        assertNull(player.past.currentHeartRate(playheadNs()))
        delay(25.seconds)
        assertEquals(bpmAt(25), player.past.currentHeartRate(playheadNs())?.bpm)

        // Dragged back into a, and let go there.
        player.scrub(-50 * s)
        settle()
        assertEquals("a's 130th second", bpmAt(130), player.past.heartRate?.bpm)
        player.endScrub(-50 * s)
        settle()
        delay(2.seconds)
        assertEquals(bpmAt(132), player.past.heartRate?.bpm)
        assertEquals(emptyList<Exception>(), readErrors)
    }

    @Test
    fun aFinishedRecordingPlaysToItsEndAndPausesThere() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }

        player.open(Playback.Past(250 * s, 5_000 * s, speed = 4f, paused = false, endNs = 260 * s))
        delay(2.seconds)
        settle()
        assertEquals(false, player.playback.value.paused)
        assertEquals(bpmAt(258), player.past.heartRate?.bpm)

        delay(2.seconds)
        assertEquals(true, player.playback.value.paused)
        assertEquals(260 * s, player.playback.value.positionNs(nowNs()))
        assertEquals(bpmAt(260), player.past.heartRate?.bpm)

        // There is nothing after it to play, and no live to go to.
        player.togglePause()
        player.goLive()
        delay(2.seconds)
        assertEquals(260 * s, player.playback.value.positionNs(nowNs()))
        assertEquals(true, player.playback.value.paused)

        // From 15 s before the end it plays again, still at 4x.
        player.jump(-JUMP_NS)
        player.togglePause()
        delay(1.seconds)
        settle()
        assertEquals(bpmAt(249), player.past.heartRate?.bpm)
        assertEquals(false, player.playback.value.paused)
    }

    @Test
    fun draggingTheTimelineShowsEachMomentPausedAndLettingGoPlaysOnFromIt() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.Past(110 * s, 5_000 * s, speed = 1f, paused = false, endNs = 260 * s))
        settle()

        player.scrub(130 * s)
        settle()
        assertEquals(bpmAt(130), player.past.heartRate?.bpm)
        assertEquals(130 * s, player.playback.value.positionNs(nowNs()))
        delay(5.seconds)
        assertEquals("held still under the finger", 130 * s, player.playback.value.positionNs(nowNs()))

        // Into the other segment, within one drag.
        player.scrub(240 * s)
        settle()
        assertEquals(bpmAt(240), player.past.heartRate?.bpm)
        assertEquals(240 * s, player.playback.value.positionNs(nowNs()))

        player.endScrub(220 * s)
        settle()
        assertEquals(bpmAt(220), player.past.heartRate?.bpm)
        delay(3.seconds)
        assertEquals(bpmAt(223), player.past.heartRate?.bpm)

        // Paused before the drag, it stays paused after it.
        player.togglePause()
        player.scrub(150 * s)
        settle()
        player.endScrub(150 * s)
        delay(3.seconds)
        assertEquals(bpmAt(150), player.past.heartRate?.bpm)
        assertEquals(150 * s, player.playback.value.positionNs(nowNs()))
    }

    @Test
    fun theRunningRecordingIsRewoundIntoTheSegmentItContinuesAndPlaysBackIntoItsOwn() = runTest {
        write(header("a", startS = 100), received(101L..160))
        val running = Growing(header("b", startS = 200, continues = "a"), received(201L..260))
        val player = player(nowS = 260, running::recording)
        assertEquals(Playback.Live, player.playback.value)

        player.scrub(158 * s)
        settle()
        player.endScrub(158 * s)
        settle()
        assertEquals(bpmAt(158), player.past.heartRate?.bpm)

        // Through the 40 s between the segments, into the one still being written.
        player.setSpeed(4f)
        delay(11.seconds)
        val playheadNs = player.playback.value.positionNs(nowNs())
        assertEquals(bpmAt(playheadNs / s), player.past.currentHeartRate(playheadNs)?.bpm)
        assertTrue("past the second segment's start: ${playheadNs / s} s", playheadNs > 202 * s)
    }

    @Test
    fun fasterThanLiveItCatchesUpAndGoesLive() = runTest {
        val running = Growing(header("a", startS = 100), received(101L..160))
        val player = player(nowS = 160, running::recording)
        backgroundScope.launch {
            for (second in 161L..200) {
                delay(1.seconds)
                running.append(received(second..second))
            }
        }
        player.jump(-JUMP_NS)
        delay(3.seconds)
        settle()
        // Fifteen seconds behind, it reads what was written since it began, as far as the playhead.
        assertEquals(bpmAt(148), player.past.heartRate?.bpm)
        // At 4x it gains 3 s a second: 15 s behind, it is within a second of live after 5 s.
        player.setSpeed(4f)
        delay(4.seconds)
        assertTrue(player.playback.value is Playback.Past)
        delay(1.seconds)
        assertEquals(Playback.Live, player.playback.value)
    }

    /**
     * With the sensor out of reach nothing more is written, so waiting for the line after a moment
     * near now froze the screen until the finger lifted (the test phone, 2026-12-01).
     */
    @Test
    fun withNothingArrivingEachMomentIsStillShownAsSoonAsItIsReached() = runTest {
        val running = Growing(header("a", startS = 100), received(101L..160))
        val player = player(nowS = 170, running::recording)

        player.scrub(168 * s)
        settle()
        assertEquals(168 * s, player.shown.value.playback.positionNs(nowNs()))
        assertEquals(bpmAt(160), player.past.heartRate?.bpm)
        player.scrub(130 * s)
        settle()
        assertEquals(130 * s, player.shown.value.playback.positionNs(nowNs()))
        assertEquals(bpmAt(130), player.past.heartRate?.bpm)

        player.endScrub(158 * s)
        settle()
        assertEquals(bpmAt(158), player.past.heartRate?.bpm)
        // Past the last line it plays on, showing that line and then nothing current.
        delay(3.seconds)
        assertEquals(bpmAt(160), player.past.heartRate?.bpm)
        delay(5.seconds)
        assertNull(player.past.currentHeartRate(player.playback.value.positionNs(nowNs())))
    }

    /**
     * Letting go of the timeline, or jumping, into a dropout still going on read on to the end of what
     * was written and waited there for a line after the playhead, which never came: the screen kept
     * the moment it showed before, minutes earlier (found by reading, 2026-12-05).
     */
    @Test
    fun aMomentInADropoutStillGoingOnIsShownWhenLetGoOfOrJumpedTo() = runTest {
        // Written up to 160 s, and nothing since: the sensor has been out of reach for 4 minutes.
        val running = Growing(header("a", startS = 100), received(101L..160))
        val player = player(nowS = 400, running::recording)
        fun ecgToS() = player.past.ecg.tNs.last() / s

        player.endScrub(120 * s)
        settle()
        assertEquals(bpmAt(120), player.past.heartRate?.bpm)
        assertEquals(120, ecgToS())

        player.endScrub(300 * s)
        settle()
        assertEquals(300, player.shown.value.playback.positionNs(nowNs()) / s)
        assertEquals("the last line before the dropout", bpmAt(160), player.past.heartRate?.bpm)
        assertEquals(160, ecgToS())
        assertNull(player.past.currentHeartRate(player.playback.value.positionNs(nowNs())))

        // The same from a few seconds before the dropout, by the forward jump.
        player.endScrub(150 * s)
        settle()
        assertEquals(150, ecgToS())
        player.jump(JUMP_NS)
        settle()
        assertEquals(165, player.shown.value.playback.positionNs(nowNs()) / s)
        assertEquals(160, ecgToS())
        assertEquals(emptyList<Exception>(), readErrors)
    }

    /**
     * A quick drag from live ended before any moment had been read, and the screen showed the live
     * readings beside empty traces until it had (the test phone, 2026-12-01).
     */
    @Test
    fun theScreenNeverShowsOneMomentsReadingsAtAnother() = runTest {
        val running = Growing(header("a", startS = 100), received(101L..300))
        val player = player(nowS = 300, running::recording)
        val wrong = mutableListOf<String>()
        val seen = mutableListOf<Shown>()
        backgroundScope.launch {
            player.shown.collect { shown ->
                seen += shown
                val position = shown.playback.positionNs(nowNs())
                val past = shown.past
                if (past == null) {
                    // The live readings are right only at live, or paused there a moment ago.
                    if (nowNs() - position > s) wrong += "live at ${position / s} s"
                } else if (past.heartRate?.bpm != bpmAt(position / s)) {
                    wrong += "${past.heartRate} at ${position / s} s"
                }
            }
        }
        settle()

        // An earlier visit to the past, which must not be what a later one starts with.
        player.jump(-JUMP_NS)
        settle()
        player.jump(-JUMP_NS)
        settle()
        player.goLive()
        settle()
        // A drag from live, over before anything could be read.
        player.scrub(150 * s)
        player.endScrub(150 * s)
        assertEquals("live stays until the moment has been read", Playback.Live to null, player.shown.value.let { it.playback to it.past })
        settle()
        assertEquals(bpmAt(150), player.past.heartRate?.bpm)
        // From one moment in the past to another, the same way.
        player.scrub(200 * s)
        player.endScrub(200 * s)
        assertEquals(bpmAt(150), player.past.heartRate?.bpm)
        settle()
        assertEquals(bpmAt(200), player.past.heartRate?.bpm)
        player.goLive()
        settle()
        player.togglePause()
        settle()

        assertEquals(emptyList<String>(), wrong)
        assertTrue("each visit was seen: ${seen.size}", seen.size >= 8)
    }

    /**
     * The dropouts are the whole recording's up to the playhead (decision `0064`): in the second
     * segment, the first one's two and its own. Each segment used to count only its own, so this read
     * 2 and then 1.
     */
    @Test
    fun theDropoutCountIsTheSameWhetherPlayedIntoASegmentOrJumpedTo() = runTest {
        // ECG fails half a second after its frame of [second], and its next frame, a second after, brings it back.
        fun ecgFailsAfter(second: Long): RawRecord =
            EventRecord(0, second * s + s / 2, RawEvents.STREAM_ERROR, stream = RawStreams.ECG, message = "x")
        write(
            header("a", startS = 100),
            receivedOfEveryStream(101L..119) + ecgFailsAfter(119) + receivedOfEveryStream(120L..139) + ecgFailsAfter(139) + receivedOfEveryStream(140L..160),
        )
        write(header("b", startS = 200, continues = "a"), receivedOfEveryStream(201L..209) + ecgFailsAfter(209) + receivedOfEveryStream(210L..260))
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }

        player.open(Playback.Past(158 * s, 5_000 * s, speed = 1f, paused = false, endNs = 260 * s))
        settle()
        assertEquals(2, player.past.dropouts)
        // Played on into the second segment, which has one of its own, 57 s later.
        delay(57.seconds)
        assertEquals(3, player.past.dropouts)
        // Jumped to from outside it, and from inside.
        player.endScrub(255 * s)
        settle()
        assertEquals(3, player.past.dropouts)
        player.endScrub(215 * s)
        settle()
        assertEquals(3, player.past.dropouts)
    }

    /**
     * Over the interruption after a segment, the count is what it was at the segment's last line: a wait
     * for a stream's first frame that the segment ended within a minute of is not a dropout (decision
     * `0078`), however far past a minute from the segment's start the playhead is. It read one more from
     * then until the next segment, where Main's row and the timeline said none.
     */
    @Test
    fun aWaitThatItsSegmentEndedWithinAMinuteIsNoDropoutOverTheInterruptionAfterIt() = runTest {
        // ECG and heart rate from the start, motion never, and the segment ended 40 s in.
        write(header("a", startS = 100), received(101L..140))
        write(header("b", startS = 300, continues = "a"), receivedOfEveryStream(301L..360))
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        fun playheadNs() = player.playback.value.positionNs(nowNs())

        player.open(Playback.Past(130 * s, 5_000 * s, speed = 1f, paused = false, endNs = 360 * s))
        settle()
        assertEquals(0, player.past.dropoutsAt(playheadNs()))
        // 80 s past the first segment's start, in the interruption, and then paused further into it.
        delay(50.seconds)
        assertEquals(180.1, playheadNs() / 1e9, 1e-3)
        assertEquals(0, player.past.dropoutsAt(playheadNs()))
        player.togglePause()
        player.endScrub(250 * s)
        settle()
        assertEquals(0, player.past.dropoutsAt(playheadNs()))
        // In the second segment, which has every stream from its start.
        player.endScrub(330 * s)
        settle()
        assertEquals(0, player.past.dropoutsAt(playheadNs()))
    }

    /** As when the app is left with the past playing, and come back to. */
    @Test
    fun whileItIsNotRunThePlayheadMovesOnAndTheScreenStandsStillUntilItsMomentHasBeenRead() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.Past(110 * s, 5_000 * s, speed = 1f, paused = false, endNs = 260 * s))
        settle()

        playing.cancel()
        delay(30.seconds)
        assertEquals(110, player.shown.value.playback.positionNs(nowNs()) / s)
        assertEquals(bpmAt(110), player.past.heartRate?.bpm)

        playing = backgroundScope.launch { player.run() }
        settle()
        assertEquals(140, player.shown.value.playback.positionNs(nowNs()) / s)
        assertEquals(bpmAt(140), player.past.heartRate?.bpm)
        delay(3.seconds)
        assertEquals(bpmAt(143), player.past.heartRate?.bpm)

        // Past the end meanwhile, it is paused there.
        playing.cancel()
        delay(200.seconds)
        playing = backgroundScope.launch { player.run() }
        settle()
        assertEquals(bpmAt(260), player.past.heartRate?.bpm)
        assertEquals(260 * s, player.shown.value.playback.positionNs(nowNs()))
        assertEquals(true, player.playback.value.paused)
    }

    /** How far back the ECG shown reaches, in seconds. */
    private fun RecordingPlayer.ecgFromS(): Long = past.ecg.tNs.first() / s

    @Test
    fun aDragReadsAWholeSweepHoweverSlowAndATraceOfMoreRowsIsReadFromFurtherBack() = runTest {
        write(header("a", startS = 100), received(101L..400))
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.Past(350 * s, 5_000 * s, speed = 1f, paused = true, endNs = 400 * s))
        settle()
        assertEquals("a sweep at the slowest speed", 310, player.ecgFromS())

        // At 25 mm/s a drag reads the 10 s a sweep shows, and at 6.25 mm/s the 40 s it shows: the gain
        // stays as it is while the finger is down, so needs no more (decision 0118).
        player.scrub(300 * s)
        settle()
        assertEquals(290, player.ecgFromS())
        player.endScrub(300 * s)
        history.value = ChartHistory.of(listOf(ChartTrace(TraceSignal.ECG, speed = SweepSpeed.MM_6_25)))
        player.scrub(301 * s)
        settle()
        assertEquals(261, player.ecgFromS())
        player.endScrub(301 * s)
        settle()

        history.value = ChartHistory.of(listOf(ChartTrace(TraceSignal.ECG, rows = 3)))
        settle()
        assertEquals("three sweeps", 181, player.ecgFromS())
        assertEquals(bpmAt(301), player.past.heartRate?.bpm)
    }

    @Test
    fun aSegmentThatCannotBeReadIsPassedOverSaidAndLeftAsAGap() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        // Gone since the recording was read.
        assertTrue(File(folder.root, "a.jsonl").delete())
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.Past(210 * s, 5_000 * s, speed = 1f, paused = false, endNs = 260 * s))
        settle()
        assertEquals(bpmAt(210), player.past.heartRate?.bpm)
        assertEquals(listOf("a.jsonl"), passedOver)
        assertEquals(emptyList<Exception>(), readErrors)
    }

    @Test
    fun nothingMovesBeforeAFinishedRecordingHasBeenRead() = runTest {
        val waiting = Playback.finished(startNs = 100 * s, endNs = 260 * s, nowNs = 5_000 * s)
        val player = player(nowS = 5_000) { null }
        player.open(waiting)
        player.togglePause()
        player.setSpeed(4f)
        player.jump(JUMP_NS)
        player.scrub(200 * s)
        player.endScrub(200 * s)
        settle()
        assertEquals(waiting, player.playback.value)
        assertEquals(MonitorSnapshot.EMPTY, player.past)
    }

    /**
     * A moment just after a short interruption is drawn at the same automatic gain at live and played
     * back (decision `0107`). Live, the monitor reads only the running segment's file; played back, the
     * past reads on from the segment it continues, and the sensor's clock runs on across a short
     * interruption, so the earlier segment's last samples stayed, and the gain was judged from them too:
     * 5 mm/mV played back where live drew 10.
     */
    @Test
    fun aMomentJustAfterAShortInterruptionIsDrawnAtTheSameGainLiveAndPlayedBack() = runTest {
        // A frame a second of 100 samples, taken in that second and received at its end, with one beat's
        // R and S waves of [peakUv] each.
        fun ecg(seconds: LongRange, peakUv: Int): List<RawRecord> = seconds.map { second ->
            val tNs = List(100) { second * s + it * (s / 100) }
            val uV = List(100) {
                when (it) {
                    30 -> peakUv
                    33 -> -peakUv
                    else -> 0
                }
            }
            EcgRecord(0, (second + 1) * s, tNs = tNs, uV = uV)
        }
        // Loud from 100 s to 160 s; resumed after 5 s of interruption, quiet.
        write(header("a", startS = 100), ecg(100L..159, peakUv = 1_750))
        val resumed = header("b", startS = 165, continues = "a")
        val records = ecg(165L..198, peakUv = 400)
        val running = Growing(resumed, records)
        val rowMm = 25f

        // Live at 168 s: the running segment's own lines, as the monitor reads its file.
        val live = MonitorModel()
        (listOf(resumed) + records.filter { (it as EcgRecord).monoNs <= 168 * s }).forEach { live.accept(RawLine.Record(it)) }
        val liveStep = AutoScale(ScaleLadder.ECG).update(listOf(live.snapshot().ecg), rowMm).index

        // The same moment dragged to in the running recording's past.
        val player = player(nowS = 200, running::recording)
        player.scrub(168 * s)
        settle()
        player.endScrub(168 * s)
        settle()
        val pastStep = AutoScale(ScaleLadder.ECG).update(listOf(player.past.ecg), rowMm).index
        val mmPerMv = "${ScaleLadder.ECG.mmPerUnit(liveStep)} mm/mV live, ${ScaleLadder.ECG.mmPerUnit(pastStep)} played back"
        assertEquals(mmPerMv, liveStep, pastStep)
        assertEquals("only the resumed segment's samples", 165L, player.ecgFromS())
    }

    /**
     * Whenever the playhead lands somewhere else the screen's content is replaced all at once, and the
     * scales fit what it shows (decision `0118`). The player counts each landing as its moment is shown:
     * a jump, a drag let go, going back to live; not pausing, playing on or another speed.
     */
    @Test
    fun eachLandingOfThePlayheadIsCountedAsItsMomentIsShown() = runTest {
        val running = Growing(header("a", startS = 100), received(101L..300))
        val player = player(nowS = 300, running::recording)
        settle()
        fun replaced() = player.shown.value.replaced
        assertEquals(0, replaced())

        player.jump(-JUMP_NS)
        assertEquals("not before the moment jumped to is shown", 0, replaced())
        settle()
        assertEquals(bpmAt(285), player.past.heartRate?.bpm)
        assertEquals(1, replaced())

        player.togglePause()
        settle()
        player.togglePause()
        settle()
        player.setSpeed(2f)
        settle()
        assertEquals("paused, played on and faster", 1, replaced())

        // The moments under the finger are shown as it drags, and none is counted.
        player.scrub(200 * s)
        settle()
        assertEquals(true, player.shown.value.scrubbing)
        player.scrub(210 * s)
        settle()
        assertEquals(bpmAt(210), player.past.heartRate?.bpm)
        assertEquals(true, player.shown.value.scrubbing)
        assertEquals(1, replaced())
        // Let go, the screen holds the moment under the finger, still dragged, until the one let go at is shown.
        player.endScrub(210 * s)
        assertEquals(true to 1, player.shown.value.let { it.scrubbing to it.replaced })
        settle()
        assertEquals(false to 2, player.shown.value.let { it.scrubbing to it.replaced })

        // Live is shown at once, and counted with it.
        player.goLive()
        assertEquals(Playback.Live to 3, player.shown.value.let { it.playback to it.replaced })
    }

    /** Played faster than live, the playhead goes live once within a second of it: the screen goes on, not replaced. */
    @Test
    fun catchingUpWithLiveIsNotCounted() = runTest {
        val running = Growing(header("a", startS = 100), received(101L..400))
        val player = player(nowS = 300, running::recording)
        settle()
        player.jump(-JUMP_NS)
        settle()
        assertEquals(1, player.shown.value.replaced)
        player.setSpeed(4f)
        delay(6.seconds)
        assertEquals(Playback.Live, player.shown.value.playback)
        assertEquals(1, player.shown.value.replaced)
    }

    /** A finished recording opened replaces the screen's content as its start is shown. */
    @Test
    fun aFinishedRecordingOpenedIsCountedAsItIsShown() = runTest {
        writeTwoSegments()
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.finished(startNs = 100 * s, endNs = 260 * s, nowNs = nowNs(), paused = false))
        assertEquals(0, player.shown.value.replaced)
        settle()
        assertEquals(1, player.shown.value.replaced)
    }

    /**
     * Played fast, a past whose lines come close together was copied out for the screen at every line,
     * hundreds of times a second where the screen draws 60, each copy all of a sweep that is kept. It is
     * copied at most once a frame, and what is shown is never more than a frame behind the playhead.
     */
    @Test
    fun aPastPlayedFastIsCopiedForTheScreenAtMostOnceAFrame() = runTest {
        // A heart rate every 10 ms from 100 to 160 s, which at 8x comes every 1.25 ms.
        val lineNs = 10_000_000L
        write(header("a", startS = 100), (10_001L..16_000L).map { Samples.hr.copy(monoNs = it * lineNs) })
        val recording = finishedRecording()
        val player = player(nowS = 5_000) { recording }
        player.open(Playback.Past(110 * s, 5_000 * s, speed = 8f, paused = false, endNs = 160 * s))
        settle()

        var shown = 0
        val watching = backgroundScope.launch { player.shown.collect { shown++ } }
        delay(1.seconds)
        watching.cancel()
        assertTrue("$shown moments shown in a second", shown in 30..61)
        val playheadNs = player.playback.value.positionNs(nowNs())
        val behindNs = playheadNs - checkNotNull(player.past.heartRate).receivedMonoNs
        assertTrue("${behindNs / 1e6} ms behind the playhead", behindNs in 0..8 * FRAME_NS + lineNs)
    }

    private companion object {
        /** A frame at 60 Hz, the most often the player copies a moment for the screen. */
        const val FRAME_NS = 16_666_667L
    }
}
