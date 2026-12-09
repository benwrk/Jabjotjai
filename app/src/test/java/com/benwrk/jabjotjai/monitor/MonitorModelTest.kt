package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class MonitorModelTest {

    private fun MonitorModel.feed(vararg records: com.benwrk.jabjotjai.raw.RawRecord) = records.forEach { accept(RawLine.Record(it)) }

    @Test
    fun keepsOnlyTheLastStretchOfEachWaveformBySensorTime() {
        val model = MonitorModel(keepNs = 100)
        // The second frame's samples are as far apart as the first's, so it follows no hole and is kept as
        // stamped; samples twice as far apart would be placed again, as after frames lost (decision `0126`).
        model.feed(
            EcgRecord(0, 1_000, listOf(10, 20, 30), listOf(1, 2, 3)),
            EcgRecord(0, 2_000, listOf(115, 125), listOf(4, 5)),
        )
        val ecg = model.snapshot().ecg
        // 125 - 100 = 25, so 10 and 20 are older than the window; 30 and later stay.
        assertArrayEquals(longArrayOf(30, 115, 125), ecg.tNs)
        assertArrayEquals(intArrayOf(3, 4, 5), ecg.values)
        // The first frame came through with the least delay, 970, so the newest sample is placed as if
        // it had too (see ArrivalDelay); the timing used to be the newest frame's own arrival.
        assertEquals(FrameTiming(lastSampleTNs = 125, receivedMonoNs = 125 + 970), model.snapshot().ecgTiming)
    }

    @Test
    fun aSensorClockThatGoesBackStartsTheTraceAfresh() {
        val model = MonitorModel(keepNs = 1_000)
        model.feed(
            EcgRecord(0, 1, listOf(500, 510), listOf(1, 2)),
            EcgRecord(0, 2, listOf(20, 30), listOf(3, 4)),
        )
        assertArrayEquals(longArrayOf(20, 30), model.snapshot().ecg.tNs)
    }

    @Test
    fun splitsAccelerometerFramesIntoTheirThreeAxes() {
        val model = MonitorModel()
        model.feed(AccRecord(0, 7, listOf(1, 2), listOf(-1, -2), listOf(998, 999), listOf(40, 41)))
        val snapshot = model.snapshot()
        assertArrayEquals(intArrayOf(-1, -2), snapshot.accX.values)
        assertArrayEquals(intArrayOf(998, 999), snapshot.accY.values)
        assertArrayEquals(intArrayOf(40, 41), snapshot.accZ.values)
        assertEquals(FrameTiming(2, 7), snapshot.accTiming)
    }

    @Test
    fun showsHeartRateAsTheSensorReportedIt() {
        val model = MonitorModel()
        model.feed(
            HrRecord(
                0, 9, bpm = 58,
                rr1024 = listOf(
                    1060,
                ),
                rrMs = listOf(1035), rrAvailable = true, contact = true, contactSupported = true, correctedBpm = 0, ppgQuality = 0,
            ),
        )
        assertEquals(HeartRate(bpm = 58, lastRrMs = 1035, contact = true, receivedMonoNs = 9), model.snapshot().heartRate)
    }

    @Test
    fun contactIsUnknownWhenTheSensorDoesNotReportIt() {
        val model = MonitorModel()
        model.feed(
            HrRecord(0, 9, 58, emptyList(), emptyList(), rrAvailable = false, contact = false, contactSupported = false, correctedBpm = 0, ppgQuality = 0),
        )
        assertNull(model.snapshot().heartRate!!.contact)
        assertNull(model.snapshot().heartRate!!.lastRrMs)
    }

    /**
     * At 48 bpm the beats are 1,250 ms apart, and the sensor sends a record about every 995 ms
     * (decision `0028`), so one record in five carries no interval. The last RR showed a dash for each
     * of them, as if the sensor had lost the beat.
     */
    @Test
    fun theLastRrIntervalIsKeptThroughARecordThatBringsNone() {
        val model = MonitorModel()
        val beatMs = 1_250L
        val recordMs = 995L
        val shown = (1..20).map { k ->
            val now = k * recordMs
            val ended = ((k - 1) * recordMs / beatMs + 1..now / beatMs).map { beatMs.toInt() }
            model.feed(hr(now * 1_000_000L, *ended.map { it * 1024 / 1000 }.toIntArray()))
            model.snapshot().heartRate!!.lastRrMs
        }
        // The first record, at 995 ms, comes before any interval has ended.
        assertNull(shown.first())
        assertTrue("records with no interval showed none: $shown", shown.drop(1).all { it == 1_250 })
    }

    @Test
    fun aHeartRateDropoutOrADisconnectionForgetsTheLastRrInterval() {
        // Heart rate failing alone is a dropout of it, which the next heart rate ends.
        for (lost in listOf(
            EventRecord(0, 1_500_000_000L, RawEvents.STREAM_ERROR, stream = RawStreams.HR, message = "x"),
            EventRecord(0, 1_500_000_000L, RawEvents.DISCONNECTED, reason = "CONNECTION_LOST"),
        )) {
            val model = MonitorModel()
            model.feed(hr(1_000_000_000L, 1024), lost, hr(2_000_000_000L))
            assertNull("an interval from before $lost was shown as the last", model.snapshot().heartRate!!.lastRrMs)
        }
    }

    /** As heart rate itself is shown as no value once it is that old ([HR_STALE_NS]). */
    @Test
    fun anRrIntervalReportedLongerAgoThanAHeartRateStaysCurrentIsNoLongerTheLast() {
        val model = MonitorModel()
        model.feed(hr(1_000_000_000L, 1024), hr(1_000_000_000L + HR_STALE_NS - 1))
        assertEquals(1_000, model.snapshot().heartRate!!.lastRrMs)
        model.feed(hr(1_000_000_000L + HR_STALE_NS))
        assertNull(model.snapshot().heartRate!!.lastRrMs)
    }

    @Test
    fun tracksConnectionBatteryDropoutsAndLinesItCouldNotUse() {
        val model = MonitorModel()
        model.feed(
            EventRecord(0, 1, RawEvents.CONNECTED),
            EventRecord(0, 2, RawEvents.BATTERY, levelPct = 87),
            EcgRecord(0, 2, listOf(10), listOf(1)),
            EventRecord(0, 3, RawEvents.DISCONNECTED, reason = "CONNECTION_LOST"),
        )
        model.accept(RawLine.Unknown("annotation"))
        // An older schema's `dropout` line is passed over, neither counted nor taken for a damaged line.
        model.accept(RawLine.Retired("dropout"))
        model.accept(RawLine.Malformed("{", "bad"))
        val snapshot = model.snapshot()
        assertEquals(RawEvents.DISCONNECTED, snapshot.connection)
        assertEquals(87, snapshot.batteryPercentage)
        assertEquals(1, snapshot.dropouts)
        assertEquals(1, snapshot.malformedLines)
    }

    @Test
    fun notesTheEndOfTheFile() {
        val model = MonitorModel()
        model.feed(EndRecord(0, 1, "user_stop"))
        assertTrue(model.snapshot().ended)
    }

    private fun hr(monoNs: Long, vararg rr1024: Int, rrAvailable: Boolean = true, contact: Boolean = true, contactSupported: Boolean = true) = HrRecord(
        wallMs = 0,
        monoNs = monoNs,
        bpm = 60,
        rr1024 = rr1024.toList(),
        // Rounded as the SDK rounds, so a beat placed from these would land on whole milliseconds.
        rrMs = rr1024.map { (it * 1000.0 / 1024).roundToInt() },
        rrAvailable = rrAvailable,
        contact = contact,
        contactSupported = contactSupported,
        correctedBpm = 0,
        ppgQuality = 0,
    )

    /**
     * Without skin contact what the sensor reports as heart rate is not the heart's: on the test phone on
     * 2026-12-08 it climbed from 81 to 169 bpm within two minutes of the sensor being unclipped (decision
     * `0072`). The readouts used to show it dimmed.
     */
    @Test
    fun aHeartRateWithoutSkinContactHasNoneToShowButOneWhoseSensorDoesNotReportContactDoes() {
        val model = MonitorModel()
        model.feed(hr(1_000_000_000L, 700, contact = false))
        val without = model.snapshot().heartRate!!
        // Kept as the sensor reported it, for what reads the record itself.
        assertEquals(listOf<Any?>(60, 684, false), listOf(without.bpm, without.lastRrMs, without.contact))
        assertEquals(listOf<Int?>(null, null), listOf(without.bpmToShow, without.lastRrMsToShow))

        model.feed(hr(2_000_000_000L, 1024))
        assertEquals(listOf<Int?>(60, 1_000), model.snapshot().heartRate!!.let { listOf(it.bpmToShow, it.lastRrMsToShow) })

        model.feed(hr(3_000_000_000L, 1024, contact = false, contactSupported = false))
        assertEquals(listOf<Int?>(60, 1_000), model.snapshot().heartRate!!.let { listOf(it.bpmToShow, it.lastRrMsToShow) })
    }

    /**
     * The first record with contact again shows only its own interval, never one counted without contact:
     * one that brings none shows none, as after a gap.
     */
    @Test
    fun aRecordWithoutSkinContactForgetsTheLastRrInterval() {
        val model = MonitorModel()
        model.feed(hr(1_000_000_000L, 1024), hr(2_000_000_000L, 700, contact = false), hr(3_000_000_000L))
        val back = model.snapshot().heartRate!!
        assertEquals(true, back.contact)
        assertNull("an interval counted without contact was shown as the last", back.lastRrMsToShow)
    }

    /**
     * No beat is signalled from a record without skin contact, and the first with contact again starts the
     * beats afresh, its newest at its arrival, as after a gap (decision `0072`). Carried on from the beat
     * before, its two half-second intervals would place beats at 7 and 7.5 s.
     */
    @Test
    fun noBeatIsSignalledWithoutSkinContactAndTheFirstWithContactAgainStartsAfresh() {
        val model = MonitorModel()
        model.feed(hr(5_000_000_000L, 1024))
        model.feed(hr(6_000_000_000L, 1024, contact = false), hr(6_500_000_000L, 1024, contact = false))
        assertEquals(listOf(5_000_000_000L), model.snapshot().beats)
        model.feed(hr(7_000_000_000L, 512, 512))
        assertEquals(listOf(5_000_000_000L, 6_500_000_000L, 7_000_000_000L), model.snapshot().beats)
    }

    /**
     * What the notice of no skin contact counts from (decision `0072`): the first heart-rate record in a row
     * without it. Only those records carry contact, so a dropout between two of them does not end it.
     */
    @Test
    fun aStretchWithoutSkinContactRunsFromTheFirstRecordWithoutItToOneWithIt() {
        val model = MonitorModel()
        fun since() = model.snapshot().noContactSinceMonoNs
        model.feed(hr(1_000_000_000L))
        assertNull(since())
        model.feed(
            hr(2_000_000_000L, contact = false),
            EcgRecord(0, 2_500_000_000L, listOf(1), listOf(10)),
            EventRecord(0, 3_000_000_000L, RawEvents.DISCONNECTED, reason = "CONNECTION_LOST"),
            hr(9_000_000_000L, contact = false),
        )
        assertEquals(2_000_000_000L, since())
        model.feed(hr(10_000_000_000L))
        assertNull(since())
        // A sensor that does not report contact is never taken to have none.
        model.feed(hr(11_000_000_000L, contact = false, contactSupported = false))
        assertNull(since())
    }

    @Test
    fun aSensorThatDoesNotReportContactStillHasItsBeatsSignalled() {
        val model = MonitorModel()
        model.feed(hr(5_000_000_000L, 1024, contact = false, contactSupported = false))
        assertEquals(listOf(5_000_000_000L), model.snapshot().beats)
    }

    @Test
    fun beatsArePlacedFromTheIntervalsIn1024thsOfASecondAsSent() {
        val model = MonitorModel()
        model.feed(hr(5_000_000_000L, 1000, 1000))
        // 1000/1024 s is 976.5625 ms; the rounded 977 ms would give 4_023_000_000.
        assertEquals(listOf(4_023_437_500L, 5_000_000_000L), model.snapshot().beats)
    }

    @Test
    fun noBeatsWhenTheSensorSaysItHasNoIntervals() {
        val model = MonitorModel()
        model.feed(hr(5_000_000_000L, 1024, rrAvailable = false))
        assertEquals(emptyList<Long>(), model.snapshot().beats)
    }

    @Test
    fun aDisconnectionOrAHeartRateDropoutRestartsTheBeatsButAnEcgDropoutDoesNot() {
        // Continuing the sequence across the break gives 5, 6 and 7 s; restarting it gives 5 and 6.
        val continued = listOf(5_000_000_000L, 6_000_000_000L, 7_000_000_000L)
        val restarted = listOf(5_000_000_000L, 6_000_000_000L)
        fun failed(stream: String) = EventRecord(0, 5_500_000_000L, RawEvents.STREAM_ERROR, stream = stream, message = "x")
        fun ecg(monoNs: Long) = EcgRecord(0, monoNs, listOf(monoNs), listOf(0))
        val breaks = listOf(
            listOf(EventRecord(0, 5_500_000_000L, RawEvents.DISCONNECTED)) to restarted,
            // Ended by the heart rate after it.
            listOf(failed(RawStreams.HR)) to restarted,
            listOf(ecg(5_100_000_000L), failed(RawStreams.ECG), ecg(5_900_000_000L)) to continued,
        )
        for ((brk, expected) in breaks) {
            val model = MonitorModel()
            model.feed(hr(5_000_000_000L, 1024), *brk.toTypedArray(), hr(6_000_000_000L, 1024, 1024))
            assertEquals("after $brk", expected, model.snapshot().beats)
        }
    }

    @Test
    fun aHeartRateIsShownForFiveSecondsAfterItArrives() {
        val model = MonitorModel()
        model.feed(hr(9, 1024))
        val snapshot = model.snapshot()
        assertEquals(60, snapshot.currentHeartRate(nowMonoNs = 9 + HR_STALE_NS - 1)?.bpm)
        assertNull(snapshot.currentHeartRate(nowMonoNs = 9 + HR_STALE_NS))
    }

    @Test
    fun aSnapshotDoesNotChangeWhenMoreSamplesArrive() {
        val model = MonitorModel()
        model.feed(EcgRecord(0, 1, listOf(1, 2), listOf(1, 2)))
        val before = model.snapshot()
        model.feed(EcgRecord(0, 2, (3L..3_000L).toList(), (3..3_000).toList()))
        assertArrayEquals(longArrayOf(1, 2), before.ecg.tNs)
        assertEquals(3_000, model.snapshot().ecg.size)
    }

    @Test
    fun keepsTheHeartRateAndEachRrIntervalAtTheTimeItEnded() {
        val s = 1_000_000_000L
        val model = MonitorModel()
        // One frame at 10 s with two intervals: 1000 ms, then 500 ms.
        model.feed(hr(10 * s, 1024, 512))
        val snapshot = model.snapshot()
        assertEquals(listOf(10 * s), snapshot.heartRateTrend.tNs.take(snapshot.heartRateTrend.size))
        assertEquals(listOf(60), snapshot.heartRateTrend.values.take(snapshot.heartRateTrend.size))
        // The last interval ended when the frame arrived, the one before it 500 ms earlier.
        assertEquals(listOf(10 * s - 500_000_000L, 10 * s), snapshot.rrTrend.tNs.take(snapshot.rrTrend.size))
        assertEquals(listOf(1000, 500), snapshot.rrTrend.values.take(snapshot.rrTrend.size))
    }

    @Test
    fun aHeartRateDropoutBreaksTheTrendsOnceAndAnEcgDropoutDoesNot() {
        val s = 1_000_000_000L
        fun failed(atNs: Long, stream: String) = EventRecord(0, atNs, RawEvents.STREAM_ERROR, stream = stream, message = "x")
        fun ecg(monoNs: Long) = EcgRecord(0, monoNs, listOf(monoNs), listOf(0))
        val model = MonitorModel()
        model.feed(hr(1 * s, 1024), ecg(s + s / 2), failed(2 * s, RawStreams.ECG), ecg(2 * s + s / 2), hr(3 * s, 1024))
        // A second failure while heart rate is out is the same dropout, which the heart rate at 6 s ends.
        model.feed(failed(4 * s, RawStreams.HR), failed(5 * s, RawStreams.HR), hr(6 * s, 1024))
        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(60, 60, TrendSnapshot.BREAK, 60), trend.values.take(trend.size))
        // At heart rate's last frame before it, as a dropout's start is placed.
        assertEquals(3 * s, trend.tNs[2])
    }

    @Test
    fun theSweepFollowsTheLeastArrivalDelayAndStartsOverWhenTheSensorClockGoesBack() {
        val model = MonitorModel()
        // Samples 100 apart, frames arriving 1_000, 1_050 and 1_020 after their last sample.
        model.feed(
            EcgRecord(0, 1_100, listOf(100), listOf(1)),
            EcgRecord(0, 1_250, listOf(200), listOf(2)),
            EcgRecord(0, 1_320, listOf(300), listOf(3)),
        )
        assertEquals(FrameTiming(300, 300 + 1_000), model.snapshot().ecgTiming)
        // After the sensor's clock goes back, only the delays measured since count.
        model.feed(EcgRecord(0, 5_000, listOf(10), listOf(4)))
        assertEquals(FrameTiming(10, 5_000), model.snapshot().ecgTiming)
    }

    /**
     * A sensor whose clock started again during a dropout, having been on for less time than it then
     * took to send again: its times run on across the dropout, by less than the device's clocks do, so
     * only the dropout tells the new run. Its frames are placed by their own delays, about 4 s here,
     * not by the old run's 100 ns, which put the sweep's cursor 4 s ahead of the newest sample; the old
     * run's samples stay, with the gap between (decision `0130`).
     */
    @Test
    fun aDropoutStartsTheLeastDelayAfreshSoANewRunOfTheSensorsClockIsPlacedByItsOwnFrames() {
        val model = MonitorModel()
        model.feed(
            EcgRecord(0, 1_100, listOf(1_000), listOf(1)),
            AccRecord(0, 1_100, listOf(1_000), listOf(1), listOf(1), listOf(1)),
            EcgRecord(0, 1_250, listOf(1_100), listOf(2)),
            AccRecord(0, 1_250, listOf(1_100), listOf(2), listOf(2), listOf(2)),
            lostAt(1_300),
            EcgRecord(0, 7_000, listOf(3_000), listOf(3)),
            AccRecord(0, 7_010, listOf(3_000), listOf(3), listOf(3), listOf(3)),
            EcgRecord(0, 7_120, listOf(3_100), listOf(4)),
            AccRecord(0, 7_120, listOf(3_100), listOf(4), listOf(4), listOf(4)),
        )
        val snapshot = model.snapshot()
        assertEquals(FrameTiming(3_100, 3_100 + 4_000), snapshot.ecgTiming)
        assertEquals(FrameTiming(3_100, 3_100 + 4_010), snapshot.accTiming)
        assertArrayEquals(longArrayOf(1_000, 1_100, 3_000, 3_100), snapshot.ecg.tNs)
        assertArrayEquals(longArrayOf(1_000, 1_100, 3_000, 3_100), snapshot.accZ.tNs)
        assertEquals(listOf(SensorGap(1_100, 3_000)), snapshot.ecgGaps)
        assertEquals(listOf(SensorGap(1_100, 3_000)), snapshot.accGaps)
    }

    /**
     * A stream that fails alone while the others go on: its own delays start afresh as it comes back,
     * and the others' are left as they were.
     */
    @Test
    fun aDropoutOfOneWaveformStartsOnlyItsOwnDelaysAfresh() {
        val model = MonitorModel()
        model.feed(
            EcgRecord(0, 1_010, listOf(1_000), listOf(1)),
            AccRecord(0, 1_010, listOf(1_000), listOf(1), listOf(1), listOf(1)),
            EventRecord(0, 1_100, RawEvents.STREAM_ERROR, stream = RawStreams.ECG, message = "x"),
            AccRecord(0, 2_200, listOf(2_000), listOf(2), listOf(2), listOf(2)),
            EcgRecord(0, 3_300, listOf(3_000), listOf(3)),
        )
        val snapshot = model.snapshot()
        // ECG's least delay before its dropout was 10; after, its one frame since took 300.
        assertEquals(FrameTiming(3_000, 3_000 + 300), snapshot.ecgTiming)
        // The accelerometer's 10 still holds over its 200.
        assertEquals(FrameTiming(2_000, 2_000 + 10), snapshot.accTiming)
    }

    /**
     * Frames lost while the sensor stayed connected leave its clock running on, so the delays measured
     * before them still place the frames after: a quick frame before the hole keeps the least delay.
     */
    @Test
    fun framesLostWhileConnectedLeaveTheLeastDelayAsItWas() {
        val model = MonitorModel()
        model.feed(
            EcgRecord(0, 35, listOf(0, 10, 20, 30), listOf(1, 1, 1, 1)),
            EcgRecord(0, 120, listOf(40, 50, 60, 70), listOf(2, 2, 2, 2)),
            // Two frames of four lost: the SDK spread this one back over them, to the 70 before.
            EcgRecord(0, 240, listOf(100, 130, 160, 190), listOf(3, 3, 3, 3)),
        )
        val snapshot = model.snapshot()
        assertEquals("the hole is found", listOf(SensorGap(70, 160)), snapshot.ecgGaps)
        assertEquals(1, snapshot.dropouts)
        assertEquals(FrameTiming(190, 190 + 5), snapshot.ecgTiming)
    }

    /**
     * A frame that came through quickly sets the least delay for 30 s after it arrived, and no longer,
     * so the sweep follows the sensor's clock drifting against the device's.
     */
    @Test
    fun theLeastDelayCountsForThirtySecondsAfterItsFrameArrivedAndThenNoLonger() {
        val second = 1_000_000_000L
        val quick = 10_000_000L
        val usual = 50_000_000L
        val delay = ArrivalDelay()
        var timing = delay.timing(null, lastSampleTNs = 0, receivedMonoNs = quick)
        timing = delay.timing(timing, lastSampleTNs = 20 * second, receivedMonoNs = 20 * second + usual)
        assertEquals(FrameTiming(20 * second, 20 * second + quick), timing)

        // Exactly 30 s after the quick frame arrived, it still counts.
        val atThirty = 30 * second + quick
        timing = delay.timing(timing, lastSampleTNs = atThirty - usual, receivedMonoNs = atThirty)
        assertEquals(FrameTiming(atThirty - usual, atThirty - usual + quick), timing)

        // A nanosecond later it has gone, and the frames since, each 50 ms on the way, are all there is.
        val after = atThirty + 1
        timing = delay.timing(timing, lastSampleTNs = after - usual, receivedMonoNs = after)
        assertEquals(FrameTiming(after - usual, after), timing)
    }

    /**
     * Trimming moves the series' start along its arrays rather than copying, so growing after a trim
     * has to copy only what is kept, from where it now starts.
     */
    @Test
    fun aSeriesThatGrowsAfterATrimKeepsWhatItHeldInOrder() {
        val series = SampleSeries(initialCapacity = 4)
        series.append(listOf(10, 20, 30), listOf(1, 2, 3), keepNs = 15)
        // 30 - 15 = 15, so 10 is dropped: 20 and 30 are held from the second place on, with room for one.
        assertArrayEquals(longArrayOf(20, 30), series.snapshot().tNs)
        series.append(listOf(40, 50, 60), listOf(4, 5, 6), keepNs = 100)
        val grown = series.snapshot()
        assertArrayEquals(longArrayOf(20, 30, 40, 50, 60), grown.tNs)
        assertArrayEquals(intArrayOf(2, 3, 4, 5, 6), grown.values)
    }

    /** The connection lost: every stream that has delivered goes out, until its next frame (decision `0127`). */
    private fun lostAt(monoNs: Long) = EventRecord(0, monoNs, RawEvents.DISCONNECTED)

    /** Each waveform's gap runs from its last sample before the dropout to its first after, as its own frames say. */
    @Test
    fun keepsEachWaveformsGapsOnTheSensorsClock() {
        val model = MonitorModel()
        model.feed(
            EcgRecord(0, 1, listOf(10, 20), listOf(1, 2)),
            AccRecord(0, 1, listOf(10, 20), listOf(0, 0), listOf(0, 0), listOf(0, 0)),
            lostAt(1),
            EcgRecord(0, 2, listOf(50, 60), listOf(3, 4)),
            AccRecord(0, 2, listOf(70, 80), listOf(0, 0), listOf(0, 0), listOf(0, 0)),
        )
        val snapshot = model.snapshot()
        assertEquals(listOf(SensorGap(20, 50)), snapshot.ecgGaps)
        assertEquals(listOf(SensorGap(20, 70)), snapshot.accGaps)
    }

    @Test
    fun aGapIsKeptAsLongAsTheSamplesAroundIt() {
        val model = MonitorModel(keepNs = 100)
        model.feed(EcgRecord(0, 1, listOf(10, 20), listOf(1, 2)), lostAt(1), EcgRecord(0, 2, listOf(50, 60), listOf(3, 4)))
        assertEquals(listOf(SensorGap(20, 50)), model.snapshot().ecgGaps)
        // 210 - 100 = 110: the gap ended before anything still kept.
        model.feed(EcgRecord(0, 3, listOf(200, 210), listOf(5, 6)))
        assertEquals(emptyList<SensorGap>(), model.snapshot().ecgGaps)
    }

    @Test
    fun aSensorClockGoingBackLeavesNoGapToMisplace() {
        val model = MonitorModel(keepNs = 1_000)
        model.feed(EcgRecord(0, 1, listOf(500, 510), listOf(1, 2)), lostAt(1), EcgRecord(0, 2, listOf(600, 610), listOf(3, 4)))
        assertEquals(listOf(SensorGap(510, 600)), model.snapshot().ecgGaps)
        // Reconnected on a new run of the clock: this gap ends before it starts, and the one before is
        // on the old run, where the new run's times would reach it later and read a gap that is not there.
        model.feed(lostAt(2), EcgRecord(0, 3, listOf(20, 30), listOf(5, 6)))
        assertEquals(emptyList<SensorGap>(), model.snapshot().ecgGaps)
    }

    /**
     * Read on into the segment that continues it, as the past is, a segment's header starts the
     * waveforms, their gaps and their timing afresh, as the live reading of that segment starts: the
     * sensor's clock runs on across a short interruption, so nothing else would drop them.
     */
    @Test
    fun aSegmentsHeaderStartsItsWaveformsAfresh() {
        val model = MonitorModel()
        model.feed(
            EcgRecord(0, 100, listOf(10, 20), listOf(1, 2)),
            AccRecord(0, 100, listOf(10, 20), listOf(1, 2), listOf(1, 2), listOf(1, 2)),
            lostAt(105),
            EcgRecord(0, 110, listOf(50, 60), listOf(3, 4)),
            AccRecord(0, 110, listOf(50, 60), listOf(3, 4), listOf(3, 4), listOf(3, 4)),
        )
        model.feed(Samples.header.copy(continues = "a"))
        val atHeader = model.snapshot()
        assertEquals(0, atHeader.ecg.size + atHeader.accX.size + atHeader.accY.size + atHeader.accZ.size)
        assertEquals(emptyList<SensorGap>(), atHeader.ecgGaps + atHeader.accGaps)
        assertNull(atHeader.ecgTiming)
        assertNull(atHeader.accTiming)

        // Its first frames are timed by their own arrival, 200 after their last sample, not by the
        // earlier segment's 40.
        model.feed(EcgRecord(0, 280, listOf(70, 80), listOf(5, 6)), AccRecord(0, 280, listOf(70, 80), listOf(5, 6), listOf(5, 6), listOf(5, 6)))
        val after = model.snapshot()
        assertArrayEquals(longArrayOf(70, 80), after.ecg.tNs)
        assertArrayEquals(intArrayOf(5, 6), after.accZ.values)
        assertEquals(FrameTiming(80, 280), after.ecgTiming)
        assertEquals(FrameTiming(80, 280), after.accTiming)
    }
}
