package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.system.Os
import android.system.OsConstants
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.BuildConfig
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.ChartHistory
import com.benwrk.jabjotjai.monitor.DEFAULT_CHART_TRACES
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import com.benwrk.jabjotjai.monitor.FrameTiming
import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.SensorGap
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.onTimeline
import com.benwrk.jabjotjai.monitor.readRecordingTrends
import com.benwrk.jabjotjai.monitor.timelineGaps
import com.benwrk.jabjotjai.monitor.waitingForSensor
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.AppBuild
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.SILENCE_NS
import com.benwrk.jabjotjai.raw.StreamDropout
import com.benwrk.jabjotjai.raw.StreamDropouts
import com.benwrk.jabjotjai.raw.streamDropoutsIn
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.recordings.UnwrittenEnds
import com.benwrk.jabjotjai.recordings.dropoutsIn
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.polar.sdk.api.model.EcgSample
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A recording fed by the fake sensor, checked by reading back the raw file the app wrote: what is
 * stored, not what is shown (decision `0021`).
 */
@RunWith(AndroidJUnit4::class)
class RecordingWithFakeSensorTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor

    @Before
    fun grantPermissions() {
        // The connected-device foreground service needs Bluetooth permission even though no radio is used.
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
    }

    @After
    fun stopAnyRecording() {
        // A stream a test held quiet, or a disconnect it drew out, must not be left so for the next, nor
        // the screen off, nor the frames it kept to compare.
        for (stream in STREAMS) sensor.release(stream)
        sensor.disconnectMs = 0L
        sensor.dropSentFrames()
        DisplaySettingsStore.update { it.copy(hideHeartRateOnLockScreen = false) }
        wakeAndUnlock()
        val running = Capture.state.value as? CaptureState.Running ?: return
        stopAndWait(running.file)
    }

    @Test
    fun everyFrameTheSensorSendsIsWrittenExactlyAsItArrived() {
        sensor.keepSentFrames()
        val file = startRecording()
        await("frames of every stream") {
            records(file).takeIf { written ->
                written.count { it is EcgRecord } >= 3 && written.count { it is AccRecord } >= 3 &&
                    written.count { it is HrRecord } >= 2
            }
        }
        stopAndWait(file)

        val written = records(file)
        val header = written.first() as HeaderRecord
        assertEquals(sensor.deviceId, header.sensor.id)
        assertEquals(sensor.address, header.sensor.address)

        // A frame sent while the recording was stopping may not have been written; every one
        // written must be the one sent, in order and unchanged.
        val ecg = written.filterIsInstance<EcgRecord>()
        val sentEcg = sensor.sentEcg.take(ecg.size)
        assertEquals(sentEcg.map { frame -> frame.samples.map { it.timeStamp } }, ecg.map { it.tNs })
        assertEquals(sentEcg.map { frame -> frame.samples.map { (it as EcgSample).voltage } }, ecg.map { it.uV })

        val acc = written.filterIsInstance<AccRecord>()
        val sentAcc = sensor.sentAcc.take(acc.size)
        assertEquals(sentAcc.map { frame -> frame.samples.map { it.timeStamp } }, acc.map { it.tNs })
        assertEquals(
            sentAcc.map { frame ->
                frame.samples.map { listOf(it.x, it.y, it.z) }
            },
            acc.map { record -> record.tNs.indices.map { listOf(record.xMg[it], record.yMg[it], record.zMg[it]) } },
        )

        val hr = written.filterIsInstance<HrRecord>()
        val sentHr = sensor.sentHr.take(hr.size)
        assertEquals(
            sentHr.map { it.samples.single() }
                .map { listOf(it.hr, it.rrs, it.rrsMs, it.rrAvailable, it.contactStatus, it.contactStatusSupported, it.correctedHr, it.ppgQuality) },
            hr.map { listOf(it.bpm, it.rr1024, it.rrMs, it.rrAvailable, it.contact, it.contactSupported, it.correctedBpm, it.ppgQuality) },
        )

        // Each stream was started with the settings the file says were selected, the accelerometer's
        // the highest of the several it offers (`docs/spec.md` `capture-streams`).
        val selected = written.filterIsInstance<EventRecord>().filter { it.event == RawEvents.SETTINGS }.associate { it.stream to it.selected }
        assertEquals(sensor.startedWith.toMap(), selected)
        assertEquals(mapOf("rate_hz" to 200, "bits" to 16, "range_g" to 8), selected[RawStreams.ACC])

        assertTrue("at least three ECG frames", ecg.size >= 3)
        assertEquals("no dropout while the sensor stayed connected", StreamDropouts(emptyList(), emptyList()), found(written))
        assertEquals(CaptureService.STOP_BY_USER, (written.last() as EndRecord).reason)
    }

    /**
     * Storage that fails during a recording, as when it is full, ends the recording and the app says
     * so, rather than going on saying it records while nothing is written. Its `end` record cannot be
     * written either, so the app keeps its reason beside what it remembers, and the recording's row says
     * what the notice says, not a cause unknown (decision `0081`).
     */
    @Test
    fun aRecordingThatCanNoLongerBeWrittenEndsAndSaysSoTheSameWayEverywhere() {
        val file = startRecording()
        await("a frame before storage fails") { records(file).firstOrNull { it is EcgRecord } }
        try {
            failEveryWriteTo(file)
            val failed = await("the recording to end as failed") { Capture.state.value as? CaptureState.Failed }
            assertTrue("why it ended: ${failed.message}", "EBADF" in failed.message)
            val notice = await("the notice that it stopped") {
                appNotifications(StoppedNotification.CHANNEL_ID).firstOrNull()
            }
            assertEquals(context.getString(R.string.stopped_title), notice.notification.extras.getString(Notification.EXTRA_TITLE))
            await("the running recording's notification to go") {
                appNotifications(CaptureService.CHANNEL_ID).isEmpty().takeIf { it }
            }

            assertTrue("the end record was written", records(file).none { it is EndRecord })
            // Why, beside the segment, where a reader of the files alone finds it, and not held in the app's
            // preferences, which a transfer to another device leaves behind (decision `0140`).
            val beside = RawFiles.unwrittenEnd(file).takeIf { it.isFile }?.readText()?.trim()?.let(RawCodec::decodeUnwrittenEnd)
            assertEquals(CaptureService.STOP_ON_ERROR, beside?.reason)
            assertFalse("held in the preferences", file.nameWithoutExtension in UnwrittenEnds.held(context))
            val listed = RecordingIndex.read(RecordingStorage.rawDirectory(context), UnwrittenEnds.held(context))
            val ending = listed.recordings.single { it.holds(file) }.ending
            assertEquals(SegmentEnding.Ended(CaptureService.STOP_ON_ERROR), ending)
            val said = RecordingText.ending(context, ending)
            val noticeText = notice.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
            assertTrue("the notice \"$noticeText\" does not say what the row says, \"$said\"", noticeText.startsWith(said))
        } finally {
            // Its `end` could not be written, so it is still remembered, as one the app did not end.
            RunningCaptureStore.clear(context)
        }
    }

    /**
     * A dropout is found in each stream from the file's events and frames, as a 3.0 build wrote it as a
     * `dropout` record, and the file holds no record of it (decision `0127`).
     */
    @Test
    fun aDropoutIsFoundInEachStreamSpanningTheTimeLost() {
        val file = startRecording()
        await("frames before the dropout") {
            records(file).takeIf { written ->
                written.count { it is EcgRecord } >= 2 && written.count { it is AccRecord } >= 2 && written.any { it is HrRecord }
            }
        }
        sensor.dropOut()
        Thread.sleep(DROPOUT_MS)
        sensor.comeBack()
        await("every stream back") {
            found(records(file)).ended.map { it.stream }.toSet().takeIf { it == STREAMS }
        }
        stopAndWait(file)

        val written = records(file)
        assertNoDropoutRecords(file)
        val dropouts = found(written).ended
        assertEquals(asA3BuildWroteThem(written), StreamDropouts(dropouts, emptyList()))
        assertEquals(STREAMS, dropouts.map { it.stream }.toSet())
        assertEquals("one dropout per stream", STREAMS.size, dropouts.size)
        assertTrue(dropouts.all { it.reason == RawEvents.DISCONNECTED })
        assertTrue(written.any { it is EventRecord && it.event == RawEvents.DISCONNECTED && it.reason == "CONNECTION_LOST" })

        // The ECG dropout runs from the last sample written before the frame that brought ECG back to that frame's first.
        val (before, ecgDropout, after) = aroundTheDropout(written, RawStreams.ECG)
        val lastBefore = before.last().tNs.last()
        val frameAfter = after.first()
        assertEquals(lastBefore, ecgDropout.fromTNs)
        assertEquals(frameAfter.tNs.first(), ecgDropout.toTNs)

        // The sensor's clock ran on while it was away, so the dropout spans the time lost, less at most
        // the first frame back, whose samples were measured before it arrived. A clock that had
        // stopped would leave a dropout of about one sample.
        val dropoutNs = ecgDropout.toTNs!! - ecgDropout.fromTNs!!
        val frameAfterSpanNs = frameAfter.tNs.last() - frameAfter.tNs.first()
        assertTrue(
            "the ECG dropout spans ${dropoutNs / 1_000_000} ms; the sensor was away $DROPOUT_MS ms and the first frame back spans ${frameAfterSpanNs / 1_000_000} ms",
            dropoutNs >= DROPOUT_MS * 1_000_000 - frameAfterSpanNs,
        )
    }

    /**
     * The sensor's clock starting again from its default during a dropout, as an H10's does when the
     * strap is taken off long enough for the sensor to shut down and put back on (`docs/raw-format.md`,
     * "Three clocks"; decision `0021`). The file holds the samples timed as the sensor sent them, going
     * back across each stream's dropout, whose ends both device clocks place; the dropout is counted
     * once and marked on the timeline where the device's clock has it; and the monitor draws the new
     * run of the sensor's clock alone, placed by its own frames, since nothing places one run against
     * the other.
     */
    @Test
    fun aSensorClockThatStartsAgainDuringADropoutIsWrittenAsSentAndTheMonitorDrawsItsNewRunAlone() {
        sensor.keepSentFrames()
        val file = startRecording()
        val restartedNs = restartTheClockDuringADropout(file, DROPOUT_MS)
        val written = checkTheDropoutCountedAndMarked(file)
        // Every frame as the sensor sent it, its samples timed on whichever run of its clock they were taken.
        assertWrittenAsSent(written)

        for (stream in WAVEFORMS) {
            val (before, dropout, after) = aroundTheDropout(written, stream)
            // The old run had been counting for longer than the sensor was away: for hours, as the
            // reference's sensor had, unless an earlier test started it again. The new run's first sample
            // is no further on from the default than the time since the restart.
            assertTrue("$stream: from ${dropout.fromTNs} back to ${dropout.toTNs}", checkNotNull(dropout.toTNs) < checkNotNull(dropout.fromTNs))
            val sinceRestartNs = after.first().monoNs - restartedNs
            val fromDefaultNs = after.first().tNs.first() - FakeSensor.CLOCK_DEFAULT_NS
            assertTrue(
                "$stream: the new run's first sample is $fromDefaultNs ns on from the default, $sinceRestartNs ns after the restart",
                fromDefaultNs in 0..sinceRestartNs,
            )
            // And that is the only place the sensor's times go back.
            val times = (before + after).flatMap { it.tNs }
            assertEquals("$stream's times go back other than at its dropout", 1, times.zipWithNext().count { (earlier, later) -> later < earlier })
        }
        assertTheMonitorDrawsTheNewRunAlone(written)
    }

    /**
     * A sensor whose clock started again just before the recording did, as one put on just before
     * Start, and again during a dropout soon after: its new run starts later than the old one had got
     * to, so its times run on across each stream's dropout, by less than the device's clocks do, and
     * nothing the sensor sends says that it started again. The file holds what it sent, and the dropout
     * is counted once and marked where the device's clock has it, as when the times go back.
     *
     * The monitor places the new run by its own frames all the same, since every dropout starts the
     * least delay afresh (decision `0130`), so the sweep's cursor runs behind the newest sample, where
     * placed by the old run's delays it stood over a second ahead; the old run's samples stay, drawn
     * where the new run's times put them, too near it by about as long as the sensor had been on.
     */
    @Test
    fun aSensorClockThatStartsAgainAndRunsOnPastWhereItHadGotIsWrittenAsSentAndItsDropoutCountedOnce() {
        sensor.keepSentFrames()
        val putOnNs = SystemClock.elapsedRealtimeNanos()
        sensor.restartClock()
        // Long enough that the first frame sent holds nothing taken before the clock started.
        Thread.sleep(FIRST_FRAME_AFTER_RESTART_MS)
        val file = startRecording()
        await("frames of every stream before the dropout") {
            records(file).takeIf { written ->
                written.count { it is EcgRecord } >= 2 && written.count { it is AccRecord } >= 2 && written.any { it is HrRecord }
            }
        }
        // Away for longer than the sensor had been on, so its new run starts later than the old one ended.
        val onNs = SystemClock.elapsedRealtimeNanos() - putOnNs
        restartTheClockDuringADropout(file, onNs / 1_000_000 + DROPOUT_MS)
        val written = checkTheDropoutCountedAndMarked(file)
        assertWrittenAsSent(written)

        for (stream in WAVEFORMS) {
            val (before, dropout, after) = aroundTheDropout(written, stream)
            // The sensor's times run on across it, short of the device's by about as long as the sensor had
            // been on, which a frame's delay on the way, under a second, cannot account for.
            val sensorNs = checkNotNull(dropout.toTNs) - checkNotNull(dropout.fromTNs)
            val receivedNs = checkNotNull(dropout.toMonoNs) - dropout.fromMonoNs
            assertTrue(
                "$stream: the sensor's times run on by $sensorNs ns across a dropout of $receivedNs ns",
                sensorNs > 0 && receivedNs - sensorNs > onNs / 2,
            )
            val times = (before + after).flatMap { it.tNs }
            assertEquals("$stream's times go back", times.sorted(), times)
        }
        assertTheMonitorKeepsTheOldRunAndPlacesTheNewRunByItsOwnFrames(written)
    }

    /**
     * Checks that every ECG and accelerometer frame in [written] is the one the sensor sent, in order, its
     * samples timed as they were sent, counting from the first frame sent since the test called
     * [FakeSensor.keepSentFrames].
     */
    private fun assertWrittenAsSent(written: List<RawRecord>) {
        val ecg = written.filterIsInstance<EcgRecord>()
        assertEquals(sensor.sentEcg.take(ecg.size).map { frame -> frame.samples.map { it.timeStamp } }, ecg.map { it.tNs })
        val acc = written.filterIsInstance<AccRecord>()
        assertEquals(sensor.sentAcc.take(acc.size).map { frame -> frame.samples.map { it.timeStamp } }, acc.map { it.tNs })
    }

    /**
     * Once [file]'s recording has frames of every stream: drops the sensor out, starts its clock again,
     * and brings it back [awayMs] later, then waits for frames of each stream after its dropout. Returns
     * when the clock started again, on the device's monotonic clock.
     */
    private fun restartTheClockDuringADropout(file: File, awayMs: Long): Long {
        await("frames of every stream before the dropout") {
            records(file).takeIf { written ->
                written.count { it is EcgRecord } >= 2 && written.count { it is AccRecord } >= 2 && written.any { it is HrRecord }
            }
        }
        sensor.dropOut()
        val restartedNs = SystemClock.elapsedRealtimeNanos()
        sensor.restartClock()
        Thread.sleep(awayMs)
        sensor.comeBack()
        await("frames of every stream after the dropout") {
            records(file).takeIf { written ->
                val back = found(written).ended.map { it.stream }.toSet()
                back == STREAMS && WAVEFORMS.all { stream -> aroundTheDropout(written, stream).third.size >= 3 }
            }
        }
        return restartedNs
    }

    /**
     * Checks that the dropout of [file]'s recording, under way, is counted once and marked on its
     * timeline by the capture service's reader, and once it has stopped, by a count of the file and on
     * the finished recording's timeline: each from the first stream's last frame before it to the last
     * stream's first frame after, on the device's monotonic clock. Each stream's dropout spans its own
     * frames either side, on both device clocks, as a 3.0 build wrote it as a `dropout` record, and the
     * file holds no record of it. Stops the recording; returns what the file holds.
     */
    private fun checkTheDropoutCountedAndMarked(file: File): List<RawRecord> {
        val dropouts = found(records(file)).ended
        assertEquals("one dropout per stream", STREAMS, dropouts.map { it.stream }.toSet())
        assertEquals(STREAMS.size, dropouts.size)
        val lost = TimelineGap(dropouts.minOf { it.fromMonoNs }, dropouts.maxOf { checkNotNull(it.toMonoNs) })

        val live = await("the capture service's reader to count the dropout over") {
            Capture.live.value.takeIf { it.snapshot.dropouts == 1 && it.snapshot.dropoutSinceNs == null }
        }
        assertEquals(listOf(lost), checkNotNull(live.timeline).dropouts(openUntilNs = SystemClock.elapsedRealtimeNanos()))
        stopAndWait(file)

        val written = records(file)
        assertNoDropoutRecords(file)
        assertEquals(StreamDropouts(dropouts, emptyList()), found(written))
        assertEquals(asA3BuildWroteThem(written), found(written))
        assertEquals(Dropouts(count = 1, lostNs = lost.toNs - lost.fromNs), dropoutsIn(file))
        val recording = RecordingIndex.read(RecordingStorage.rawDirectory(context), UnwrittenEnds.held(context)).recordings.single { it.holds(file) }
        val segments = readRecordingTrends(MonitorModel(keepNs = 0), recording).read
        val header = written.first() as HeaderRecord
        assertEquals(listOf(lost), timelineGaps(header.start.monoNs, checkNotNull(recording.segments.single().last).monoNs, segments.map { it.onTimeline() }))

        val heartRate = dropouts.single { it.stream == RawStreams.HR }
        assertEquals(listOf(null, null), listOf(heartRate.fromTNs, heartRate.toTNs))
        for (stream in WAVEFORMS) {
            val (before, dropout, after) = aroundTheDropout(written, stream)
            val last = before.last()
            val back = after.first()
            assertEquals(
                listOf(last.monoNs, back.monoNs, last.tNs.last(), back.tNs.first()),
                listOf(dropout.fromMonoNs, dropout.toMonoNs, dropout.fromTNs, dropout.toTNs),
            )
            // Both device clocks ran on across it, together.
            val receivedNs = back.monoNs - last.monoNs
            assertTrue("$stream: away for $receivedNs ns", receivedNs >= DROPOUT_MS * 1_000_000)
            assertEquals("$stream: the wall clock across the dropout", receivedNs / 1e6, (back.wallMs - last.wallMs).toDouble(), CLOCKS_AGREE_MS)
        }
        return written
    }

    /**
     * Checks what the monitor draws of [written], read whole, as at live with the file shorter than the
     * stretch the monitor reads: for each waveform, the samples after its dropout alone, every one of
     * them, with no gap reaching back to the run before, placed as [assertTheMonitorPlacesTheNewRunByItsOwnFrames]
     * checks.
     */
    private fun assertTheMonitorDrawsTheNewRunAlone(written: List<RawRecord>) {
        val (_, shown) = readByTheMonitor(written)
        for (stream in WAVEFORMS) {
            val (_, _, after) = aroundTheDropout(written, stream)
            val drawn = Drawn.of(shown, stream)
            for (trace in drawn.traces) assertEquals("$stream's samples drawn", after.flatMap { it.tNs }, trace.tNs.toList())
            assertEquals("$stream's gaps drawn", emptyList<SensorGap>(), drawn.gaps)
        }
        assertTheMonitorPlacesTheNewRunByItsOwnFrames(written, shown)
    }

    /**
     * Checks what the monitor draws of [written], read whole, where the sensor's times run on across its
     * dropout: for each waveform, every sample before and after it, with the dropout's gap between, placed
     * as [assertTheMonitorPlacesTheNewRunByItsOwnFrames] checks.
     */
    private fun assertTheMonitorKeepsTheOldRunAndPlacesTheNewRunByItsOwnFrames(written: List<RawRecord>) {
        val (keepNs, shown) = readByTheMonitor(written)
        for (stream in WAVEFORMS) {
            val (before, dropout, after) = aroundTheDropout(written, stream)
            val drawn = Drawn.of(shown, stream)
            for (trace in drawn.traces) assertEquals("$stream's samples drawn", (before + after).flatMap { it.tNs }.within(keepNs), trace.tNs.toList())
            assertEquals("$stream's gaps drawn", listOf(SensorGap(checkNotNull(dropout.fromTNs), checkNotNull(dropout.toTNs))), drawn.gaps)
        }
        assertTheMonitorPlacesTheNewRunByItsOwnFrames(written, shown)
    }

    /**
     * Checks that [shown], the monitor's reading of [written], places each waveform's samples on the
     * device's clock by the frames after its dropout alone, so the sweep's cursor runs a second behind
     * the newest sample, as it does on one run of the sensor's clock.
     */
    private fun assertTheMonitorPlacesTheNewRunByItsOwnFrames(written: List<RawRecord>, shown: MonitorSnapshot) {
        for (stream in WAVEFORMS) {
            val (_, _, after) = aroundTheDropout(written, stream)
            val timing = Drawn.of(shown, stream).timing
            // The frames after it are all within the 30 s over which the least delay is taken.
            val newest = after.last()
            assertEquals("$stream's timing", FrameTiming(newest.tNs.last(), newest.tNs.last() + after.minOf { it.monoNs - it.tNs.last() }), timing)
            val cursorNs = Sweep.cursorNs(checkNotNull(timing), newest.monoNs)
            val behindNs = newest.tNs.last() - cursorNs
            assertTrue("$stream's cursor $behindNs ns behind the newest sample as it arrived", behindNs in 0..Sweep.DISPLAY_LATENCY_NS)
        }
    }

    /** [written] read whole by the monitor, as at live with the file shorter than it reads, and how much waveform it keeps. */
    private fun readByTheMonitor(written: List<RawRecord>): Pair<Long, MonitorSnapshot> {
        val keepNs = ChartHistory.of(DEFAULT_CHART_TRACES).keepNs
        val model = MonitorModel(keepNs)
        for (record in written) model.accept(RawLine.Record(record))
        return keepNs to model.snapshot()
    }

    /**
     * These sample times less those more than [keepNs] older than the newest, which the monitor no longer
     * keeps: on a slow emulator the old run and the new can lie further apart than that.
     */
    private fun List<Long>.within(keepNs: Long): List<Long> = filter { it >= last() - keepNs }

    /** What the monitor draws of one waveform stream: its traces, its gaps and the timing that places them. */
    private class Drawn(val traces: List<TraceSnapshot>, val gaps: List<SensorGap>, val timing: FrameTiming?) {
        companion object {
            fun of(shown: MonitorSnapshot, stream: String): Drawn = when (stream) {
                RawStreams.ECG -> Drawn(listOf(shown.ecg), shown.ecgGaps, shown.ecgTiming)
                else -> Drawn(listOf(shown.accX, shown.accY, shown.accZ), shown.accGaps, shown.accTiming)
            }
        }
    }

    /** A waveform frame's times: when it was received, on both device clocks, and when each of its samples was taken, on the sensor's. */
    private class FrameTimes(val wallMs: Long, val monoNs: Long, val tNs: List<Long>)

    /** The frames of [stream], ECG or the accelerometer, among [records]. */
    private fun framesOf(stream: String, records: List<RawRecord>): List<FrameTimes> = records.mapNotNull { record ->
        when {
            stream == RawStreams.ECG && record is EcgRecord -> FrameTimes(record.wallMs, record.monoNs, record.tNs)
            stream == RawStreams.ACC && record is AccRecord -> FrameTimes(record.wallMs, record.monoNs, record.tNs)
            else -> null
        }
    }

    /**
     * [stream]'s one dropout found in [written], with its frames before the one that brought it back, and
     * from that one on; no frames after it while it is still out.
     */
    private fun aroundTheDropout(written: List<RawRecord>, stream: String): Triple<List<FrameTimes>, StreamDropout, List<FrameTimes>> {
        val found = found(written)
        val dropout = (found.ended + found.open).single { it.stream == stream }
        val frames = framesOf(stream, written)
        val at = frames.indexOfFirst { it.monoNs == dropout.toMonoNs }.takeIf { it >= 0 } ?: frames.size
        return Triple(frames.subList(0, at), dropout, frames.subList(at, frames.size))
    }

    /** The dropouts found in [written], as every reader finds them (decision `0127`). */
    private fun found(written: List<RawRecord>): StreamDropouts = streamDropoutsIn(written.asSequence())

    /**
     * The `dropout` records a 3.0 build wrote in [written]'s segment, and those its `end` listed as open,
     * worked out here by the rule `SegmentCapture` wrote them by, apart from the app's: a `disconnected`
     * event opened one for every stream that had delivered a frame in the segment, in the order they first
     * did, and a `stream_error` one for its stream if that had; the stream's next frame closed it, from the
     * receive time and last sample of its frame before to the receive time and first sample of that frame.
     */
    private fun asA3BuildWroteThem(written: List<RawRecord>): StreamDropouts {
        val lastFrames = LinkedHashMap<String, Pair<Long, Long?>>()
        val open = LinkedHashMap<String, StreamDropout>()
        val closed = mutableListOf<StreamDropout>()
        fun open(stream: String, reason: String) {
            if (stream in open) return
            val (monoNs, tNs) = lastFrames[stream] ?: return
            open[stream] = StreamDropout(stream, reason, fromMonoNs = monoNs, fromTNs = tNs)
        }
        fun frame(stream: String, monoNs: Long, tNs: List<Long>?) {
            open.remove(stream)?.let { closed += it.copy(toMonoNs = monoNs, toTNs = tNs?.firstOrNull()) }
            lastFrames[stream] = monoNs to tNs?.lastOrNull()
        }
        for (record in written) {
            when (record) {
                is EventRecord -> when (record.event) {
                    RawEvents.DISCONNECTED -> lastFrames.keys.toList().forEach { open(it, RawEvents.DISCONNECTED) }
                    RawEvents.STREAM_ERROR -> record.stream?.let { open(it, RawEvents.STREAM_ERROR) }
                }
                is EcgRecord -> frame(RawStreams.ECG, record.monoNs, record.tNs)
                is AccRecord -> frame(RawStreams.ACC, record.monoNs, record.tNs)
                is HrRecord -> frame(RawStreams.HR, record.monoNs, null)
                else -> Unit
            }
        }
        return StreamDropouts(closed, open.values.toList())
    }

    /** That [file] holds no `dropout` record and its `end`, if it has one, lists none (decision `0127`). */
    private fun assertNoDropoutRecords(file: File) {
        val lines = file.readLines()
        assertTrue(lines.filter { it.startsWith("""{"type":"dropout"""") }.toString(), lines.none { it.startsWith("""{"type":"dropout"""") })
        assertTrue(lines.last(), "open_dropouts" !in lines.last())
    }

    /**
     * A segment's header names the device's time zone and the build that wrote it (decisions `0079` and
     * `0103`), and the device's Bluetooth switched off is a dropout of each stream until it is back on,
     * and leaves each stream out at the end when it is off at Stop: found from the events and frames, as a
     * 3.0 build wrote them as `dropout` records and in the `end`'s `open_dropouts`, which a 4.0 file does
     * not hold (decision `0127`). The reference recordings of schemas 3.0 and 4.0 were left by this test
     * (`raw-reference/README.md`).
     */
    @Test
    fun theHeaderNamesTheZoneAndTheBuildAndBluetoothOffIsFoundAsDropoutsWithNoRecordOfThem() {
        val file = startRecording()
        await("frames of every stream") {
            records(file).takeIf { written -> written.any { it is EcgRecord } && written.any { it is AccRecord } && written.any { it is HrRecord } }
        }
        sensor.bluetoothOff()
        Thread.sleep(DROPOUT_MS)
        sensor.bluetoothOn()
        await("every stream back") {
            found(records(file)).ended.map { it.stream }.toSet().takeIf { it == STREAMS }
        }
        Thread.sleep(DROPOUT_MS)
        fun disconnections() = records(file).count { it is EventRecord && it.event == RawEvents.DISCONNECTED }
        val disconnectionsBefore = disconnections()
        sensor.bluetoothOff()
        await("the second disconnection written") { disconnections().takeIf { it > disconnectionsBefore } }
        stopAndWait(file)

        val written = records(file)
        val header = written.first() as HeaderRecord
        assertEquals(RAW_SCHEMA, header.schema)
        assertEquals(ZoneId.systemDefault().id, header.timeZone)
        assertEquals(AppBuild.of(BuildConfig.COMMIT, BuildConfig.UNCOMMITTED_CHANGES), header.build)
        val found = found(written)
        assertEquals(asA3BuildWroteThem(written), found)
        assertEquals("one dropout per stream", STREAMS, found.ended.map { it.stream }.toSet())
        assertEquals(STREAMS.size, found.ended.size)
        assertEquals(STREAMS, found.open.map { it.stream }.toSet())
        assertTrue("${found.open}", found.open.all { it.reason == RawEvents.DISCONNECTED && it.toMonoNs == null })
        // As the file holds them: the zone in the header, and no record of a dropout, open or not.
        val lines = file.readLines()
        assertTrue(lines.first(), lines.first().contains(""""schema":"4.1""""))
        assertTrue(lines.first(), lines.first().contains(""""time_zone":"${ZoneId.systemDefault().id}""""))
        assertNoDropoutRecords(file)
        assertEquals(EndRecord::class, written.last()::class)
    }

    /**
     * A stream that fails while the sensor stays connected is not started again on that connection: the
     * sensor is disconnected and connected again, and every stream starts again after a dropout, the
     * failed one's for its failure and the others' for the disconnection (decision `0080`). One that
     * fails just before the sensor disconnects, as ECG and the accelerometer did in a real dropout (see
     * `FakeSensor.fail`), has one dropout for the two. Each is found as a 3.0 build wrote it as a
     * `dropout` record, and the file holds none (decision `0127`).
     */
    @Test
    fun aStreamThatFailsHasTheSensorConnectedAgainAndOneDropoutWhetherOrNotADisconnectionFollows() {
        val file = startRecording()
        await("frames of every stream") {
            records(file).takeIf { written -> written.any { it is EcgRecord } && written.any { it is AccRecord } && written.any { it is HrRecord } }
        }
        fun dropouts() = found(records(file)).ended.map { it.stream to it.reason }
        sensor.fail(RawStreams.ECG)
        await("every stream to start again on the next connection") { dropouts().takeIf { first -> first.map { it.first }.toSet() == STREAMS } }
        assertEquals(
            setOf(RawStreams.ECG to RawEvents.STREAM_ERROR, RawStreams.ACC to RawEvents.DISCONNECTED, RawStreams.HR to RawEvents.DISCONNECTED),
            dropouts().toSet(),
        )
        val events = records(file).filterIsInstance<EventRecord>()
        val disconnection = events.indexOfFirst { it.event == RawEvents.DISCONNECTED }
        assertTrue(
            "the failure is not written before the disconnection: $events",
            events.indexOfFirst { it.event == RawEvents.STREAM_ERROR } in 0 until disconnection,
        )
        assertEquals(
            "ECG started again on the connection it failed on",
            1,
            events.subList(0, disconnection).count { it.event == RawEvents.STREAM_STARTED && it.stream == RawStreams.ECG },
        )
        val firstDropouts = dropouts().size

        // Held as well, so that the two cannot deliver again between failing and the dropout: in the
        // real one the disconnection came 23 ms after the failures, too soon for either to start again.
        for (stream in listOf(RawStreams.ECG, RawStreams.ACC)) {
            sensor.hold(stream)
            sensor.fail(stream)
        }
        await("ECG and the accelerometer to fail") {
            records(file).count { it is EventRecord && it.event == RawEvents.STREAM_ERROR }.takeIf { it == 3 }
        }
        sensor.dropOut()
        Thread.sleep(DROPOUT_MS)
        for (stream in listOf(RawStreams.ECG, RawStreams.ACC)) sensor.release(stream)
        sensor.comeBack()
        await("every stream back") { dropouts().drop(firstDropouts).takeIf { later -> later.map { it.first }.toSet() == STREAMS } }
        stopAndWait(file)
        assertEquals(
            setOf(RawStreams.ECG to RawEvents.STREAM_ERROR, RawStreams.ACC to RawEvents.STREAM_ERROR, RawStreams.HR to RawEvents.DISCONNECTED),
            dropouts().drop(firstDropouts).toSet(),
        )
        assertEquals("one dropout per stream", STREAMS.size, dropouts().drop(firstDropouts).size)
        val written = records(file)
        assertEquals(asA3BuildWroteThem(written), found(written))
        assertNoDropoutRecords(file)
    }

    /**
     * A stream that stays silent while the others deliver, as Polar's issue 912 describes for motion, is
     * taken for missing once 20 s have run out, and the sensor is disconnected and connected again, which
     * brings every stream back (decision `0080`).
     */
    @Test
    fun aStreamSilentWhileTheOthersDeliverHasTheSensorConnectedAgain() {
        val file = startRecording()
        await("motion before the silence") { records(file).takeIf { written -> written.any { it is AccRecord } } }
        sensor.hold(RawStreams.ACC)
        // Silent for 10 s, missing 10 s after that, then the pause before disconnecting.
        await("the sensor disconnected for the silent motion", waitMs = 2 * WAIT_MS) {
            records(file).filterIsInstance<EventRecord>().firstOrNull { it.event == RawEvents.DISCONNECTED }
        }
        sensor.release(RawStreams.ACC)
        await("motion back after the dropout") { found(records(file)).ended.firstOrNull { it.stream == RawStreams.ACC } }
        stopAndWait(file)

        val written = records(file)
        assertEquals(
            listOf(RawEvents.SETTINGS, RawEvents.STREAM_STARTED, RawEvents.STREAM_SILENT, RawEvents.STREAM_ERROR, RawEvents.SETTINGS, RawEvents.STREAM_STARTED),
            written.filterIsInstance<EventRecord>().filter { it.stream == RawStreams.ACC }.map { it.event },
        )
        val silent = written.filterIsInstance<EventRecord>().single { it.event == RawEvents.STREAM_SILENT }
        val missing = written.filterIsInstance<EventRecord>().single { it.event == RawEvents.STREAM_ERROR }
        val missingAfterNs = missing.monoNs - checkNotNull(silent.sinceMonoNs)
        assertTrue("taken for missing after ${missingAfterNs / 1_000_000} ms of silence", missingAfterNs in MISSING_NS..MISSING_NS + CHECK_SLACK_NS)
        assertEquals(RawEvents.STREAM_ERROR, found(written).ended.single { it.stream == RawStreams.ACC }.reason)
    }

    /**
     * A stream that stops delivering while the sensor stays connected is written as silent once
     * 10 s run out, and as heard again just before its next frame; it is not a dropout (decision `0028`).
     */
    @Test
    fun aStreamThatFallsSilentWhileConnectedIsWrittenSilentThenHeardAgain() {
        val file = startRecording()
        await("heart rate before the silence") { records(file).takeIf { written -> written.any { it is HrRecord } } }
        sensor.hold(RawStreams.HR)
        await("the heart rate written as silent") { records(file).filterIsInstance<EventRecord>().firstOrNull { it.event == RawEvents.STREAM_SILENT } }
        sensor.release(RawStreams.HR)
        await("the heart rate heard again") { records(file).filterIsInstance<EventRecord>().firstOrNull { it.event == RawEvents.STREAM_HEARD } }
        stopAndWait(file)

        val written = records(file)
        val silent = written.filterIsInstance<EventRecord>().filter { it.event == RawEvents.STREAM_SILENT }
        assertEquals("only the heart rate fell silent", listOf(RawStreams.HR), silent.map { it.stream })
        val silence = silent.single()
        // Since the last heart rate written before it, and written once 10 s had run out, within
        // the second the check comes round in.
        val lastBefore = written.subList(0, written.indexOf(silence)).filterIsInstance<HrRecord>().last()
        assertEquals(lastBefore.monoNs, silence.sinceMonoNs)
        val silentForNs = silence.monoNs - lastBefore.monoNs
        assertTrue("written after ${silentForNs / 1_000_000} ms of silence", silentForNs in SILENCE_NS..SILENCE_NS + CHECK_SLACK_NS)

        // Heard again just before the next heart rate, at the moment it arrived.
        val heard = written.filterIsInstance<EventRecord>().single { it.event == RawEvents.STREAM_HEARD }
        val next = written[written.indexOf(heard) + 1]
        assertTrue("the record after stream_heard is $next", next is HrRecord)
        assertEquals((next as HrRecord).monoNs, heard.monoNs)
        assertEquals(RawStreams.HR, heard.stream)

        assertEquals("no dropout while the sensor stayed connected", StreamDropouts(emptyList(), emptyList()), found(written))
    }

    /**
     * A sensor that is connected and sends nothing is waited for, and the notification says so until its
     * first frame, whichever stream that comes on (decision `0052`).
     */
    @Test
    fun aConnectedSensorThatSendsNothingIsWaitedForUntilItsFirstFrame() {
        STREAMS.forEach(sensor::hold)
        val file = startRecording()
        await("the sensor connected") { Capture.live.value.snapshot.takeIf { it.connection == RawEvents.CONNECTED } }
        // Long enough for the notification, posted at most once a second, to have followed the connection.
        Thread.sleep(NOTIFICATION_WAIT_MS)
        assertTrue("no frame was written", records(file).none { it is EcgRecord || it is AccRecord || it is HrRecord })
        assertTrue(Capture.live.value.snapshot.waitingForSensor)
        assertEquals("Waiting for the sensor", notificationTitle())

        sensor.release(RawStreams.ECG)
        await("the first frame read") { Capture.live.value.snapshot.takeUnless { it.waitingForSensor } }
        assertTrue("no heart rate was written", records(file).none { it is HrRecord })
        await("the notification of a recording that receives") { notificationTitle().takeIf { it == "— bpm · Connected" } }
        stopAndWait(file)
    }

    /**
     * The device's Bluetooth switched off during a recording that has been receiving is said in place of
     * the readings, read from the file as the rest is, until it is on again; the recording goes on
     * (decision `0061`).
     */
    @Test
    fun withTheDevicesBluetoothOffTheNotificationSaysToTurnItOnUntilItIs() {
        val file = startRecording()
        await("the first frame read") { Capture.live.value.snapshot.takeUnless { it.waitingForSensor } }
        sensor.bluetoothOff()
        await("Bluetooth off read from the file") { Capture.live.value.snapshot.takeIf { it.bluetoothOff } }
        // In the words Main's card and the monitor use while a recording waits (`docs/spec.md` `notification-waiting`).
        await("the notification to say so") { notificationText()?.takeIf { it == "Bluetooth is off on this device, turn it on" } }
        assertEquals("Waiting for the sensor", notificationTitle())

        sensor.bluetoothOn()
        await("the notification of a recording that receives") { notificationTitle()?.takeIf { it.endsWith("· Connected") } }
        assertTrue("still recording", Capture.state.value is CaptureState.Running)
        stopAndWait(file)
        val power = records(file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.BLE_POWER }.map { it.value }
        assertEquals(listOf(RawEvents.BLE_POWER_OFF, RawEvents.BLE_POWER_ON), power)
    }

    /**
     * A notice that a recording receives nothing outlives its process being killed, and would say that the
     * recording still runs, so it goes when the app next looks for a recording to resume.
     */
    @Test
    fun aNoticeThatNothingIsReceivedGoesOnceTheAppFindsNothingRecording() {
        fun notice() = notificationTitle(StoppedNotification.CHANNEL_ID)
        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = false)
        await("the notice") { notice()?.takeIf { it.startsWith("Nothing recorded since ") } }
        CaptureRecovery.find(context)
        await("the notice to go") { Unit.takeIf { notice() == null } }
    }

    /**
     * The notice of no skin contact takes the place of the one that nothing is received, as one notice, and
     * goes as that one goes (decision `0072`).
     */
    @Test
    fun aNoticeOfNoSkinContactTakesThePlaceOfTheNoticeThatNothingIsReceivedAndGoesAsItDoes() {
        fun notice() = notificationTitle(StoppedNotification.CHANNEL_ID)
        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = false)
        await("the notice that nothing is received") { notice()?.takeIf { it.startsWith("Nothing recorded since ") } }
        StoppedNotification.noSkinContact(context, System.currentTimeMillis())
        await("the notice of no skin contact in its place") { notice()?.takeIf { it.startsWith("No skin contact since ") } }
        assertEquals("one notice, not one beside the other", 1, appNotifications(StoppedNotification.CHANNEL_ID).size)
        StoppedNotification.cancelNothingReceived(context)
        await("the notice to go") { Unit.takeIf { notice() == null } }
    }

    /**
     * The notice that a stream is missing names it and the streams still recorded, and takes the place of
     * the notice that nothing is received, as one notice with it (decision `0078`).
     */
    @Test
    fun aNoticeThatAStreamIsMissingNamesItAndTakesThePlaceOfTheOthers() {
        fun notice() = notificationTitle(StoppedNotification.CHANNEL_ID)
        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = false)
        await("the notice that nothing is received") { notice()?.takeIf { it.startsWith("Nothing recorded since ") } }
        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG), System.currentTimeMillis())
        await("the notice that ECG is missing in its place") { notice()?.takeIf { it.startsWith("No ECG since ") } }
        assertEquals(
            "Still recording motion and heart rate. Check the sensor, or stop the recording.",
            notificationText(StoppedNotification.CHANNEL_ID),
        )
        assertEquals("one notice, not one beside the other", 1, appNotifications(StoppedNotification.CHANNEL_ID).size)
        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG, RawStreams.ACC), System.currentTimeMillis())
        await("two streams named") { notice()?.takeIf { it.startsWith("No ECG or motion since ") } }
        assertEquals("Still recording heart rate. Check the sensor, or stop the recording.", notificationText(StoppedNotification.CHANNEL_ID))
        StoppedNotification.cancelNothingReceived(context)
        await("the notice to go") { Unit.takeIf { notice() == null } }
    }

    /**
     * Said again for fewer streams missing, the notice is posted to alert only once, so it is silent while
     * it shows, and is not brought back once it no longer does; said for a stream more, it is posted to be
     * heard, and comes back (decision `0095`). Cancelled here as the user's swipe takes it away: either way
     * it is no longer among the app's active notifications.
     */
    @Test
    fun aNoticeSaidAgainForFewerStreamsIsSilentAndOnlyWhileItShows() {
        fun posted() = appNotifications(StoppedNotification.CHANNEL_ID).firstOrNull()?.notification
        fun Notification.title() = extras.getString(Notification.EXTRA_TITLE).orEmpty()
        fun Notification.alertsOnlyOnce() = flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
        val sinceWallMs = System.currentTimeMillis()

        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG, RawStreams.HR), sinceWallMs)
        val heard = await("the notice of two streams") { posted()?.takeIf { it.title().startsWith("No ECG or heart rate since ") } }
        assertEquals(false, heard.alertsOnlyOnce())
        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG), sinceWallMs, heard = false)
        val reworded = await("the notice of one, in its place") { posted()?.takeIf { it.title().startsWith("No ECG since ") } }
        assertEquals(true, reworded.alertsOnlyOnce())

        StoppedNotification.cancelNothingReceived(context)
        await("the notice to go") { Unit.takeIf { posted() == null } }
        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG), sinceWallMs, heard = false)
        Thread.sleep(NOTIFICATION_WAIT_MS)
        assertNull("brought back for less missing", posted())
        StoppedNotification.streamsMissing(context, setOf(RawStreams.ECG, RawStreams.ACC), sinceWallMs)
        val back = await("the notice back, for a stream more") { posted()?.takeIf { it.title().startsWith("No ECG or motion since ") } }
        assertEquals(false, back.alertsOnlyOnce())
        StoppedNotification.cancelNothingReceived(context)
        await("the notice to go") { Unit.takeIf { posted() == null } }
    }

    /**
     * With the heart rate hidden on the lock screen, the notification says only that a recording runs from
     * when the screen goes off until the device is unlocked.
     */
    @Test
    fun aHeartRateHiddenOnTheLockScreenComesBackOnceUnlocked() {
        wakeAndUnlock()
        DisplaySettingsStore.init(context)
        DisplaySettingsStore.update { it.copy(hideHeartRateOnLockScreen = true) }
        val file = startRecording()
        val heartRate = Regex("""\d+ bpm · .*""")
        await("the heart rate while unlocked") { notificationTitle()?.takeIf(heartRate::matches) }

        shell("input keyevent KEYCODE_SLEEP")
        await("the heart rate hidden with the screen off") { notificationTitle()?.takeIf { it.startsWith("Recording") } }
        shell("input keyevent KEYCODE_WAKEUP")
        Thread.sleep(NOTIFICATION_WAIT_MS)
        // A device set to have no lock screen is unlocked by waking.
        if (context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            assertTrue("on the lock screen: ${notificationTitle()}", notificationTitle()?.startsWith("Recording") == true)
        }

        wakeAndUnlock()
        await("the heart rate once unlocked") { notificationTitle()?.takeIf(heartRate::matches) }
        stopAndWait(file)
    }

    /**
     * The notification's second line counts how long the recording has run, before its readings: to the
     * second while the screen is on, and in whole minutes while it is off, so nothing in the first minute
     * (decision `0085`). It used to say nothing of it but on a lock screen that hides the heart rate.
     */
    @Test
    fun theNotificationCountsHowLongTheRecordingHasRunToTheSecondWhileTheScreenIsOn() {
        wakeAndUnlock()
        val file = startRecording()
        val counted = Regex("""(\d+)s · Dropouts .*""")
        fun seconds() = notificationText()?.let(counted::matchEntire)?.groupValues?.get(1)?.toInt()
        val first = await("the length in the notification") { seconds() }
        await("the length a second later") { seconds()?.takeIf { it > first } }

        shell("input keyevent KEYCODE_SLEEP")
        val inWholeMinutes = Regex("""(\d+m · )?Dropouts .*""")
        await("the length in whole minutes with the screen off") { notificationText()?.takeIf(inWholeMinutes::matches) }
        stopAndWait(file)
    }

    /**
     * The recording's notification is posted on a channel that is not a silent one, so that its status-bar
     * icon stays where silent notifications' icons are hidden, but that has no sound and does not vibrate
     * (decision `0105`); and the low-importance channel it was posted on before is gone. On every
     * version: unlike the Live Update below, nothing here waits for Android 16 QPR2. It used to check for
     * low importance (decision `0066`), which the new channel replaced.
     */
    @Test
    fun theNotificationIsPostedOnAChannelThatMakesNoSound() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CaptureService.RETIRED_CHANNEL_ID, "Retired", NotificationManager.IMPORTANCE_LOW))
        val file = startRecording()
        await("the notification") { notificationTitle() }
        val channel = manager.getNotificationChannel(CaptureService.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertNull("a sound", channel.sound)
        assertEquals("vibrates", false, channel.shouldVibrate())
        assertNull("the retired channel", manager.getNotificationChannel(CaptureService.RETIRED_CHANNEL_ID))
        val posted = appNotifications(CaptureService.CHANNEL_ID).single().notification
        assertTrue("alerts each time it is posted", posted.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        // A recording that holds no frame goes to the bin when it stops (`docs/spec.md`
        // `nothing-recorded-to-bin`), where stopAndWait does not look.
        await("a frame") { records(file).firstOrNull { it is EcgRecord } }
        stopAndWait(file)
    }

    /**
     * A notice posted while the recording's notification shows is not made silent (decision `0105`). On
     * Android 16's first release, with the notification on a channel of default importance, the system
     * grouped the notice with it and set the notice's flag `SILENT`, which the app never sets, and the notice
     * was not heard; that flag is what is read here, as the posting app is given it back. Seen on the API 36
     * emulator image `BE2A.250530.026.D1`, which CI's emulator job runs; on API 37 it passes either way.
     */
    @Test
    fun aNoticePostedWhileTheNotificationShowsIsNotMadeSilent() {
        val file = startRecording()
        await("the notification") { notificationTitle() }
        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = true)
        await("the notice") { notificationTitle(StoppedNotification.CHANNEL_ID) }
        // Past the 3 s after which Android 16 groups again what an app left in groups without a summary
        // (`NotificationManagerService.DELAY_FORCE_REGROUP_TIME`, AOSP android16-release, read 2026-12-09).
        Thread.sleep(NOTIFICATION_WAIT_MS + 1_000)
        val notice = appNotifications(StoppedNotification.CHANNEL_ID).single().notification
        assertEquals("made silent: $notice", 0, notice.flags and FLAG_SILENT)
        StoppedNotification.cancelNothingReceived(context)
        await("a frame") { records(file).firstOrNull { it is EcgRecord } }
        stopAndWait(file)
    }

    /**
     * A notice posted while the recording's notification shows is not grouped with it under a summary the
     * system posts, so that the status bar keeps the heart (decision `0131`). The status bar shows a group's
     * summary's icon in place of its notifications', and the summary Android 14 and 15 posted carried the
     * notices' icon: on API 34 and 35 emulators the heart went while a notice showed, and on API 33 it
     * stopped changing. So no summary of the app's may show; with the groups taken out it failed so on API 33
     * to 35. Skipped from Android 16 QPR2 (API 36.1), where the app leaves the grouping to the system, as the
     * notification is a Live Update there, and CI's emulator job allows the skip only there; on Android 16's
     * first release the colorized notification is never grouped (decision `0105`), so there it passes either
     * way.
     */
    @Test
    fun aNoticePostedWhileTheNotificationShowsIsNotGroupedWithIt() {
        assumeTrue(
            "the app leaves the grouping to the system from Android 16 QPR2 (API 36.1)",
            Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || Build.VERSION.SDK_INT_FULL < Build.VERSION_CODES_FULL.BAKLAVA_1,
        )
        val file = startRecording()
        await("the notification with the heart rate") { notificationTitle()?.takeIf { Regex("""\d+ bpm · .*""").matches(it) } }
        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = true)
        await("the notice") { notificationTitle(StoppedNotification.CHANNEL_ID) }
        // The system groups on a thread of its own once the notice is posted, and Android 16 regroups after 3 s
        // (`NotificationManagerService.DELAY_FORCE_REGROUP_TIME`, AOSP android16-release, read 2026-12-09).
        Thread.sleep(NOTIFICATION_WAIT_MS + 1_000)
        val summaries = context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
        assertEquals("grouped under a summary", emptyList<String>(), summaries.map { it.key })
        StoppedNotification.cancelNothingReceived(context)
        await("a frame") { records(file).firstOrNull { it is EcgRecord } }
        stopAndWait(file)
    }

    /**
     * The notification as posted has what a Live Update needs, so it has no custom view (decision `0065`).
     * Whether it is then promoted is the operating system's and the user's choice, so only the
     * characteristics are asked for.
     *
     * Skipped before Android 16 QPR2 (API 36.1), where it cannot pass. An app can ask for promotion only
     * from there (`Notification.Builder.setRequestPromotedOngoing`, since 36.1 in the android-37.2
     * platform's `api-versions.xml`), so the app asks only there. And Android 16's first release judged
     * the characteristics by an earlier rule, which wanted the notification colorized, where SDK 37's
     * wants it not colorized and promotion asked for (`Notification.hasPromotableCharacteristics`, AOSP
     * `android-16.0.0_r1` and SDK 37.0 sources, read 2026-12-08). Run without the assumption on CI's
     * API 36.0 image, it failed "not promotable" (2026-12-08). CI's emulator job allows the skip only
     * on an emulator before 36.1.
     */
    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.BAKLAVA)
    fun theNotificationCanBeALiveUpdate() {
        assumeTrue(
            "Live Updates are asked for from Android 16 QPR2 (API 36.1)",
            Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1,
        )
        wakeAndUnlock()
        val file = startRecording()
        // Its readings, rather than the notification posted at the start, which says it waits.
        await("the notification with the heart rate") { notificationTitle()?.takeIf { Regex("""\d+ bpm · .*""").matches(it) } }
        val posted = appNotifications(CaptureService.CHANNEL_ID).single().notification
        assertTrue("not promotable: $posted", posted.hasPromotableCharacteristics())
        // Promoted, with both its actions (decision `0097`): the flag is the system's, which "the posting
        // app" can read (`Notification.FLAG_PROMOTED_ONGOING`, SDK 37 source, read 2026-12-08).
        assertEquals(2, posted.actions.orEmpty().size)
        assertTrue("not promoted: $posted", posted.flags and Notification.FLAG_PROMOTED_ONGOING != 0)
        stopAndWait(file)
    }

    /**
     * Beside Stop, the notification has Unmute beep while the beep is off and Mute beep while it is on, each
     * setting the beep as its label says, as the monitor's speaker does, and the label follows within a
     * moment (decision `0097`).
     */
    @Test
    fun theNotificationsBeepActionSetsTheBeepAndItsLabelFollows() {
        DisplaySettingsStore.init(context)
        val before = DisplaySettingsStore.settings.value
        fun posted() = appNotifications(CaptureService.CHANNEL_ID).single().notification
        fun labels() = posted().actions.orEmpty().map { it.title.toString() }
        fun tap(label: String) = posted().actions.orEmpty().single { it.title.toString() == label }.actionIntent.send()
        val stop = context.getString(R.string.stop)
        val mute = context.getString(R.string.capture_notification_mute)
        val unmute = context.getString(R.string.capture_notification_unmute)
        try {
            DisplaySettingsStore.update { it.copy(beep = false, beepVolume = 0.05f) }
            val file = startRecording()
            await("Unmute beep beside Stop") { labels().takeIf { it == listOf(stop, unmute) } }
            tap(unmute)
            val unmuted = await("the beep on") { DisplaySettingsStore.settings.value.takeIf { it.beep } }
            assertEquals("unmuted near nothing, at full", 1f, unmuted.beepVolume)
            await("Mute beep in its place") { labels().takeIf { it == listOf(stop, mute) } }
            tap(mute)
            await("the beep off") { DisplaySettingsStore.settings.value.takeIf { !it.beep } }
            await("Unmute beep again") { labels().takeIf { it == listOf(stop, unmute) } }
            // From the monitor's speaker, as the screen sets it.
            DisplaySettingsStore.update { it.copy(beep = true) }
            await("Mute beep, set from elsewhere") { labels().takeIf { it == listOf(stop, mute) } }
            await("a frame") { records(file).firstOrNull { it is EcgRecord } }
            stopAndWait(file)
        } finally {
            DisplaySettingsStore.update { before }
        }
    }

    private fun wakeAndUnlock() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
    }

    /** Runs [command] as the shell, until it has finished. */
    private fun shell(command: String) {
        val _ = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** The title of the notification on [channel], the running recording's by default, as it was posted, or null if none is. */
    private fun notificationTitle(channel: String = CaptureService.CHANNEL_ID): String? =
        appNotifications(channel).firstOrNull()?.notification?.extras?.getString(Notification.EXTRA_TITLE)

    private fun notificationText(channel: String = CaptureService.CHANNEL_ID): String? =
        appNotifications(channel).firstOrNull()?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /**
     * The notifications the app has posted on [channel], leaving out the summaries the system posts for the
     * groups it makes of them. From Android 16 the system groups the notices with the recording's
     * notification, which shares their section since decision `0105`, under a summary on a notice's channel
     * that stays until the recording's notification goes (seen on the API 37 emulator image, 2026-12-09).
     * The app posts no summary of its own.
     */
    private fun appNotifications(channel: String): List<StatusBarNotification> =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.notification.channelId == channel && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }

    /**
     * The app coming on screen starts the capture service again for the beep's sake (decision
     * `0056`), which the recording must not notice: not while it runs, and not while it ends. That
     * the beep is then heard in the background cannot be tested here: Android lets a process under
     * instrumentation play in the background whatever its services may
     * (`ActivityManager.PROCESS_CAPABILITY_INSTRUMENTATION_DEFAULTS`, SDK 37 source, read 2026-12-05).
     */
    @Test
    fun theAppComingOnScreenStartsTheServiceAgainAndLeavesTheRecordingAlone() {
        val file = startRecording()
        await("frames before") { records(file).takeIf { written -> written.count { it is EcgRecord } >= 2 } }
        val startedAt = checkNotNull(lastStartOfTheService()) { "the capture service is not running" }
        ActivityScenario.launch(MainActivity::class.java).use {
            await("the service to be started again") { lastStartOfTheService()?.takeIf { it > startedAt } }
            val before = records(file).count { it is EcgRecord }
            await("more frames in the same file") { records(file).takeIf { written -> written.count { it is EcgRecord } >= before + 3 } }
            assertEquals(file, (Capture.state.value as? CaptureState.Running)?.file)
        }

        // An ending long enough for the service to be looked at several times during it.
        sensor.disconnectMs = ENDING_MS
        Capture.stop(context)
        Capture.appOnScreen(context)
        await("the segment to end") {
            // Read in this order: the service stops itself only once its segment's end record is written.
            // It publishes the ending only after stopping, so that published could not stand for "ended"
            // here: a service found stopped would always be read as stopped while still ending.
            val service = lastStartOfTheService()
            val endWritten = records(file).lastOrNull() is EndRecord
            assertTrue("the service was stopped while its segment was ending", endWritten || service != null)
            true.takeIf { Capture.state.value !is CaptureState.Running }
        }

        val written = records(file)
        assertEquals(listOf(CaptureService.STOP_BY_USER), written.filterIsInstance<EndRecord>().map { it.reason })
        assertEquals("no dropout while the sensor stayed connected", StreamDropouts(emptyList(), emptyList()), found(written))
    }

    /**
     * A recording started the moment the last one is seen to have ended starts, and ends, as any other.
     * The ending used to be published before the capture service stopped itself, so such a start reached
     * the service as it stopped. Its stopping then took that start down with it, and the operating system
     * crashed the app for a service started in the foreground that never got there
     * (ForegroundServiceDidNotStartInTimeException, on CI's API 36 emulator on 2026-12-09, where a test
     * started a recording as the one before it was seen to end); or the start ran first, and the stopping
     * cut the new segment off after its first lines, never ended, while the app said it recorded (this
     * test, on API 36 and 37 emulators, every run). The start is made here on the main thread the moment
     * the ending is published, as a screen showing Start would be first to see it.
     */
    @Test
    fun aRecordingStartedAsTheLastIsSeenToEndStartsAndEndsAsAnyOther() {
        val first = startRecording()
        await("a frame in the first") { records(first).firstOrNull { it is EcgRecord } }
        startAsTheEndingIsPublished { Capture.start(context, sensor.deviceId, sensor.name, sensor.address) }
        val second = await("the recording started as the first was seen to end") {
            (Capture.state.value as? CaptureState.Running)?.file?.takeIf { it != first }
        }
        await("a frame in the second") { records(second).firstOrNull { it is EcgRecord } }
        // Ended by Stop, which a service kept on from the first recording must still do.
        stopAndWait(second)
        assertEquals(listOf(CaptureService.STOP_BY_USER), records(first).filterIsInstance<EndRecord>().map { it.reason })
        assertEquals(listOf(CaptureService.STOP_BY_USER), records(second).filterIsInstance<EndRecord>().map { it.reason })
        await("no capture service running") { true.takeIf { lastStartOfTheService() == null } }
    }

    /**
     * The start the app sends on coming on screen, reaching a capture service that is not running,
     * resumes a recording the operating system stopped, as Android's own re-creating of the service
     * does. It reaches one when the app's process is killed before taking it, and Android then
     * delivers it in place of the null intent the resume relies on (decision `0056`): ignored there,
     * the rest of the recording would be lost.
     */
    @Test
    fun theStartForTheAppComingOnScreenResumesARecordingTheOperatingSystemStopped() {
        await("no capture service running") { true.takeIf { lastStartOfTheService() == null && Capture.state.value !is CaptureState.Running } }
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_LOW_MEMORY)
        try {
            Capture.appOnScreen(context)
            val file = await("the recording to resume") { (Capture.state.value as? CaptureState.Running)?.file }
            assertEquals(stopped, (records(file).first() as HeaderRecord).continues)
            await("frames in the new segment") { records(file).takeIf { written -> written.count { it is EcgRecord } >= 2 } }
        } finally {
            // Left remembered only if it was not resumed, which would offer it to every later test.
            if (RunningCaptureStore.load(context)?.segment == stopped) RunningCaptureStore.clear(context)
        }
    }

    /**
     * A stop the watchdog has said, which the service the operating system re-creates then resumes, is said
     * to have resumed, as the watchdog's own resumes are. Its notice that the recording stopped used to go
     * without a word.
     */
    @Test
    fun theResumeOfAStopTheWatchdogSaidIsSaid() {
        await("no capture service running") { true.takeIf { lastStartOfTheService() == null && Capture.state.value !is CaptureState.Running } }
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_LOW_MEMORY)
        RunningCaptureStore.save(context, checkNotNull(RunningCaptureStore.load(context)).copy(stopSaid = true))
        try {
            // With no action, as the operating system re-creating the service sends it.
            context.startService(Intent(context, CaptureService::class.java))
            val file = await("the recording to resume") { (Capture.state.value as? CaptureState.Running)?.file }
            assertEquals(stopped, (records(file).first() as HeaderRecord).continues)
            await("the notice that it resumed") {
                notificationTitle(StoppedNotification.CHANNEL_ID)?.takeIf { it == context.getString(R.string.stopped_resumed_title) }
            }
            // A recording that holds no frame goes to the bin when it stops, where stopAndWait does not look.
            await("frames in the new segment") { records(file).takeIf { written -> written.count { it is EcgRecord } >= 2 } }
        } finally {
            if (RunningCaptureStore.load(context)?.segment == stopped) RunningCaptureStore.clear(context)
            StoppedNotification.cancel(context)
        }
    }

    /**
     * The same for a stop an update made, said already, which the app's being told of a later update
     * resumes: the watchdog says such a stop where the app may not start the capture service from the
     * background. The notice that the recording stopped used to go without a word.
     *
     * The watchdog's notice is not posted first here. The notice that it resumed would then replace one
     * posted moments before, and the operating system rate-limits such an update, dropping it while the
     * app posts faster than it allows, but not a new notice ("Rate limit updates",
     * `NotificationManagerService`, AOSP android17-release, read 2026-12-09). Posted first in a run of
     * this whole class, the notice that it stopped stayed and the one that it resumed never showed;
     * nothing in the log said why, so the rate limit as the cause is unconfirmed.
     */
    @Test
    fun theResumeAfterAnUpdateOfAStopAlreadySaidIsSaid() {
        await("no capture service running") { true.takeIf { lastStartOfTheService() == null && Capture.state.value !is CaptureState.Running } }
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_PACKAGE_UPDATED)
        RunningCaptureStore.save(context, checkNotNull(RunningCaptureStore.load(context)).copy(stopSaid = true))
        try {
            val unclean = (CaptureRecovery.find(context) as Recovery.Found).unclean
            assertEquals(StopCause.UPDATED, unclean.cause)
            // Any notice an earlier test left on the channel, which would pass for one this resume left.
            StoppedNotification.cancel(context)
            await("no notice on the channel") { Unit.takeIf { notificationTitle(StoppedNotification.CHANNEL_ID) == null } }
            // On the main thread, as the operating system delivers it to the updated app.
            instrumentation.runOnMainSync { UpdateReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED)) }
            val file = await("the recording to resume") { (Capture.state.value as? CaptureState.Running)?.file }
            assertEquals(stopped, (records(file).first() as HeaderRecord).continues)
            await("the notice that it resumed") {
                notificationTitle(StoppedNotification.CHANNEL_ID)?.takeIf { it == context.getString(R.string.stopped_resumed_title) }
            }
            assertEquals(StoppedNotification.resumedText(context, unclean), notificationText(StoppedNotification.CHANNEL_ID))
            // A recording that holds no frame goes to the bin when it stops, where stopAndWait does not look.
            await("frames in the new segment") { records(file).takeIf { written -> written.count { it is EcgRecord } >= 2 } }
        } finally {
            if (RunningCaptureStore.load(context)?.segment == stopped) RunningCaptureStore.clear(context)
            StoppedNotification.cancel(context)
        }
    }

    /**
     * When the capture service was last asked to start, on the uptime clock, as the operating system
     * has it; null if the service is not running. Binding would count too, but nothing binds to it.
     * `getRunningServices` is deprecated, but "will still return the caller's own services"
     * (`ActivityManager`, SDK 37 source, read 2026-12-05).
     */
    @Suppress("DEPRECATION")
    private fun lastStartOfTheService(): Long? = context.getSystemService(ActivityManager::class.java).getRunningServices(Int.MAX_VALUE)
        .singleOrNull { it.service.className == CaptureService::class.java.name }?.lastActivityTime

    /**
     * Stops the running recording, and calls [start] on the main thread the moment its ending is published,
     * in the same turn of the main thread that sees it, with nothing else let in between.
     */
    private fun startAsTheEndingIsPublished(start: () -> Unit) {
        val subscribed = CountDownLatch(1)
        val started = CompletableDeferred<Unit>()
        val waiting = CoroutineScope(Dispatchers.Main).launch {
            Capture.state.onSubscription { subscribed.countDown() }.first { it !is CaptureState.Running }
            start()
            started.complete(Unit)
        }
        try {
            assertTrue("waiting for the ending", subscribed.await(WAIT_MS, TimeUnit.MILLISECONDS))
            Capture.stop(context)
            runBlocking { withTimeout(WAIT_MS) { started.await() } }
        } finally {
            waiting.cancel()
        }
    }

    private fun startRecording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        return await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
    }

    private fun stopAndWait(file: File) {
        Capture.stop(context)
        await("the end record") { records(file).lastOrNull() as? EndRecord }
        await("the service to finish") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertEquals("what the sensor was asked for by", setOf(sensor.address), synchronized(sensor.askedFor) { sensor.askedFor.toSet() })
    }

    /**
     * Makes every write the app makes to [file] from now on fail, by putting a descriptor that can only
     * read in place of the one the app writes it through. The test runs in the app's process, so it
     * reaches that descriptor without any switch in the app.
     */
    private fun failEveryWriteTo(file: File) {
        val writing = File("/proc/self/fd").list().orEmpty().filter { descriptor ->
            // One closed meanwhile cannot be looked at, and is not it.
            runCatching {
                // The flags are octal; O_WRONLY makes the last digit 1 (open(2)).
                val flags = File("/proc/self/fdinfo/$descriptor").readLines().first { it.startsWith("flags:") }
                File(Os.readlink("/proc/self/fd/$descriptor")).name == file.name && flags.endsWith('1')
            }.getOrDefault(false)
        }
        assertEquals("descriptors writing ${file.name}", 1, writing.size)
        val readOnly = Os.open(file.path, OsConstants.O_RDONLY, 0)
        Os.dup2(readOnly, writing.single().toInt())
        Os.close(readOnly)
    }

    /** The file's records as written so far; a last line still being written is left out. */
    private fun records(file: File): List<RawRecord> {
        if (!file.isFile) return emptyList()
        val lines = file.readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val decode = RawDecoders.forHeaderLine(lines.first(), file)
        return lines.mapNotNull { (decode(it) as? RawLine.Record)?.record }
    }

    /** Waits for [check] to give something, failing after [waitMs] with what was awaited. */
    private fun <T : Any> await(what: String, waitMs: Long = WAIT_MS, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + waitMs
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) fail("waited $waitMs ms for $what")
            Thread.sleep(POLL_MS)
        }
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
        const val DROPOUT_MS = 3_000L
        const val NOTIFICATION_WAIT_MS = 3_000L

        /**
         * `Notification.FLAG_SILENT`, hidden from apps: "set by the system if this notification is silent"
         * (SDK 37 source, read 2026-12-09).
         */
        const val FLAG_SILENT = 1 shl 17
        const val ENDING_MS = 2_000L

        /** How far the two device clocks may disagree over a dropout: by nothing, unless the wall clock is set meanwhile. */
        const val CLOCKS_AGREE_MS = 250.0

        /** How long after its clock starts again the fake sensor first sends: a second, as [FakeSensor.restartClock] asks. */
        const val FIRST_FRAME_AFTER_RESTART_MS = 1_000L

        /** How long after the 10 s a silence may be written: the check runs about once a second. */
        const val CHECK_SLACK_NS = 2_000_000_000L

        /** How long a stream is silent while the others deliver before it is taken for missing: 10 s past its 10 s silence (`PolarH10Link`). */
        const val MISSING_NS = 2 * SILENCE_NS
        val STREAMS = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)

        /** The streams whose samples carry the sensor's own time. */
        val WAVEFORMS = listOf(RawStreams.ECG, RawStreams.ACC)
    }
}
