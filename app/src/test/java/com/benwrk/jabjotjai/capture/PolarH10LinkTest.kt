package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.streamDropoutsIn
import com.polar.sdk.api.PolarBleApi.PolarBleSdkFeature
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.PolarBleDisconnectInfo
import com.polar.sdk.api.PolarBleDisconnectReason
import com.polar.sdk.api.PolarBleRecoveryAction
import com.polar.sdk.api.model.EcgSample
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import com.polar.sdk.api.model.PolarSensorSetting.SettingType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * These drive [PolarH10Link] on real threads, as the capture service does, with a sensor that hands
 * frames on the way the SDK does, and read back the file it wrote.
 */
class PolarH10LinkTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val captureExecutor = Executors.newSingleThreadExecutor { Thread(it, "test-capture") }
    private val captureDispatcher = captureExecutor.asCoroutineDispatcher()

    @Volatile
    private var intakeThread: Thread? = null
    private val intakeExecutor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "test-intake").also { intakeThread = it } }
    private val clock = TestClock()
    private val failures: MutableList<Throwable> = Collections.synchronizedList(mutableListOf())
    private val scope = CoroutineScope(SupervisorJob() + captureDispatcher + CoroutineExceptionHandler { _, e -> failures += e })

    @After
    fun shutDown() {
        scope.cancel()
        captureExecutor.shutdownNow()
        intakeExecutor.shutdownNow()
    }

    @Test
    fun framesThatArriveWhileAWriteWaitsAreAllWrittenAndStampedWhenTheyArrived() {
        val file = File(temp.root, "segment.jsonl")
        val waiting = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holdNextEcg = AtomicBoolean(true)
        val writer = RawWriter.createWithSync(
            file,
            monoNs = clock::monoNs,
            syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS,
            // The first frame's write waits until released, as a slow write or sync to storage would.
            writeBytes = { out, bytes ->
                if (bytes.decodeToString().startsWith(ECG_LINE) && holdNextEcg.getAndSet(false)) {
                    waiting.countDown()
                    release.await()
                }
                out.write(bytes)
            },
            sync = {},
        )
        val sensor = SdkLikeSensor()
        val link = PolarH10Link(sensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), clock, scope, intakeExecutor.asCoroutineDispatcher())
        scope.launch { link.connect() }
        assertTrue("the ECG stream was never collected", sensor.collected.await(5, TimeUnit.SECONDS))

        sensor.deliver(ecgFrame(0))
        assertTrue("the first frame's write never started", waiting.await(5, TimeUnit.SECONDS))
        val sent = (0..BATCHES * BATCH).map { listOf(it.toLong()) }
        var taking = true
        for (batch in 0 until BATCHES) {
            // Fewer than the SDK's 64 at a time, as at the sensor's own pace, so that only a
            // collector that has stopped taking frames can fill its buffer.
            for (i in 1..BATCH) sensor.deliver(ecgFrame(batch * BATCH + i))
            if (taking) taking = sensor.awaitTaken(timeoutMs = 2_000)
        }
        // A frame taken from the SDK's buffer can still wait in the stream's own buffer before the
        // intake stamps it, longer on a slow machine, so the write is held until the intake has
        // stamped every frame sent, or 2 s have passed.
        if (taking) clock.awaitIntakeStamps(sent.size, timeoutMs = 2_000)
        val waitEndedNs = clock.monoNs()
        release.countDown()

        awaitEcgLines(file, sent.size)
        runBlocking { withContext(captureDispatcher) { link.stop("test") } }

        val ecg = written(file).filterIsInstance<EcgRecord>()
        assertEquals("frames dropped by the SDK's buffer: ${sensor.dropped.get()}", sent, ecg.map { it.tNs })
        val stampedLate = ecg.filter { it.monoNs >= waitEndedNs }.map { it.tNs }
        assertEquals("frames stamped after the write stopped waiting", emptyList<List<Long>>(), stampedLate)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    @Test
    fun framesTakenBeforeAStopAreWrittenBeforeTheEnd() {
        val file = File(temp.root, "segment.jsonl")
        val writer = RawWriter.createWithSync(file, monoNs = clock::monoNs, syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {})
        val sensor = SdkLikeSensor()
        val link = PolarH10Link(sensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), clock, scope, intakeExecutor.asCoroutineDispatcher())
        scope.launch { link.connect() }
        assertTrue("the ECG stream was never collected", sensor.collected.await(5, TimeUnit.SECONDS))
        assertTrue("the accelerometer stream was never collected", sensor.accCollected.await(5, TimeUnit.SECONDS))

        // The capture thread is held, as by a slow write, and Stop comes while it is: the frames
        // that arrive after it are taken and stamped, and wait behind the stop to be written. Both
        // streams deliver, so whichever a stop ends first has frames waiting: the one ended later
        // could write its own while the stop waits for the first.
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        captureExecutor.execute {
            holding.countDown()
            release.await()
        }
        assertTrue("the capture thread was never held", holding.await(5, TimeUnit.SECONDS))
        val stopping = scope.launch { link.stop("test") }
        val sent = (0 until 20).map { listOf(it.toLong()) }
        sent.indices.forEach {
            sensor.deliver(ecgFrame(it))
            sensor.deliver(accFrame(it))
        }
        assertTrue("the intake did not take every frame", clock.awaitIntakeStamps(2 * sent.size, timeoutMs = 5_000))
        release.countDown()
        runBlocking { stopping.join() }

        val records = written(file)
        assertEquals("frames dropped by the SDK's buffer: ${sensor.dropped.get()}", sent, records.filterIsInstance<EcgRecord>().map { it.tNs })
        assertEquals(sent, records.filterIsInstance<AccRecord>().map { it.tNs })
        assertTrue("the end is not last: ${records.last()}", records.last() is EndRecord)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** A setting's name is stored text, so it is written as `docs/raw-format.md` defines it. */
    @Test
    fun settingsAreWrittenUnderTheNamesTheFormatDefines() {
        val file = File(temp.root, "segment.jsonl")
        val writer = RawWriter.createWithSync(file, monoNs = clock::monoNs, syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {})
        val sensor = SdkLikeSensor()
        val link = PolarH10Link(sensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), clock, scope, intakeExecutor.asCoroutineDispatcher())
        scope.launch { link.connect() }
        assertTrue("the ECG stream was never collected", sensor.collected.await(5, TimeUnit.SECONDS))
        assertTrue("the accelerometer stream was never collected", sensor.accCollected.await(5, TimeUnit.SECONDS))
        runBlocking { withContext(captureDispatcher) { link.stop("test") } }

        val settings = written(file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.SETTINGS }
        assertEquals(
            mapOf(
                RawStreams.ECG to mapOf("rate_hz" to 130, "bits" to 14),
                RawStreams.ACC to mapOf("rate_hz" to 200, "bits" to 16, "range_g" to 8),
            ),
            settings.associate { it.stream to it.selected },
        )
        assertEquals(settings.map { it.selected?.keys }, settings.map { it.available?.keys })
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * The SDK reports a feature ready more than once on one connection, and starting heart rate again
     * on each report once lost it for a whole recording (see `PolarH10Link.startStream`), so a stream
     * is started once per connection.
     */
    @Test
    fun aFeatureReportedAgainOnTheSameConnectionLeavesItsStreamAsItIs() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val first = sensor.awaitEcgCollection(1)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        // Each report is handled in turn on the capture thread, and a stream it starts is queued there
        // behind it. Heart rate is reported last, so by the time its stream has been asked for, a
        // second ECG stream would have been asked for too.
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        assertTrue("heart rate was never asked for", sensor.heartRateStarted.await(5, TimeUnit.SECONDS))
        assertEquals(1, sensor.ecgStarts.get())
        assertEquals("the first ECG stream was ended", 1L, first.ended.count)
        linked.stop()
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A disconnection ends the streams at once, while nothing is connected, and the next connection
     * starts them again. Ending a collection can switch the sensor's notifications off, so one ended
     * after the next connection's stream had started could switch that one off (see
     * `PolarH10Link.startStream`).
     */
    @Test
    fun aDisconnectionEndsTheStreamsAndTheNextConnectionStartsThemAgain() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val first = sensor.awaitEcgCollection(1)
        sensor.disconnect()
        assertTrue("the ECG stream was still open after the disconnection", first.ended.await(5, TimeUnit.SECONDS))
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.awaitEcgCollection(2).send(ecgFrame(7))
        awaitEcgLines(linked.file, 1)
        linked.stop()

        val written = written(linked.file)
        val connectionAndEcg = written.filterIsInstance<EventRecord>()
            .filter { it.stream == RawStreams.ECG || it.event == RawEvents.CONNECTED || it.event == RawEvents.DISCONNECTED }
        assertEquals(
            listOf(
                RawEvents.CONNECTED,
                RawEvents.SETTINGS,
                RawEvents.STREAM_STARTED,
                RawEvents.DISCONNECTED,
                RawEvents.CONNECTED,
                RawEvents.SETTINGS,
                RawEvents.STREAM_STARTED,
            ),
            connectionAndEcg.map { it.event },
        )
        assertEquals(listOf(listOf(7L)), written.filterIsInstance<EcgRecord>().map { it.tNs })
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * Frames a stream has taken from the SDK by the time a disconnection reaches the capture thread are
     * written, and before the disconnection, so that the dropout it opens starts after them. They were
     * stamped and waiting, and the disconnection cancelled the streams' collections with them, so they
     * were lost: here the frames the SDK hands over after it has reported the disconnection, as it can
     * from its own buffer, while a write holds the capture thread up. Written after the disconnection,
     * the first of them would have read as the stream back at once, and the time until the sensor came
     * back as no dropout at all.
     */
    @Test
    fun framesTakenWhenADisconnectionIsReportedAreWrittenBeforeIt() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val ecg = sensor.awaitEcgCollection(1)
        sensor.awaitAccCollection(1)
        ecg.send(ecgFrame(0))
        awaitEcgLines(linked.file, 1)
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        captureExecutor.execute {
            holding.countDown()
            release.await()
        }
        assertTrue("the capture thread was never held", holding.await(5, TimeUnit.SECONDS))
        sensor.disconnect()
        val sent = (1..10).toList()
        sent.forEach { ecg.send(ecgFrame(it)) }
        assertTrue("the intake did not take every frame", clock.awaitIntakeStamps(1 + sent.size, timeoutMs = 5_000))
        release.countDown()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (linked.file.readLines().none { DISCONNECTED_EVENT in it } && System.nanoTime() < deadline) Thread.sleep(10)
        linked.stop()

        val ofEcg = written(linked.file).filter { it is EcgRecord || (it as? EventRecord)?.event == RawEvents.DISCONNECTED }
        assertEquals(
            (0..10).map { "ecg [$it]" } + RawEvents.DISCONNECTED,
            ofEcg.map { if (it is EcgRecord) "ecg ${it.tNs}" else (it as EventRecord).event },
        )
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A stream started on an earlier connection is replaced when the sensor connects again, even with
     * no disconnection reported in between, rather than taken for one already running on this one.
     */
    @Test
    fun aStreamLeftFromAnEarlierConnectionIsReplacedOnTheNext() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val first = sensor.awaitEcgCollection(1)
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.awaitEcgCollection(2)
        assertTrue("the earlier connection's ECG stream was left open", first.ended.await(5, TimeUnit.SECONDS))
        linked.stop()
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A stream fails with frames it delivered still waiting to be written, as when the connection drops
     * while a write keeps the capture thread. They had arrived, so all are written, before the failure.
     */
    @Test
    fun framesDeliveredBeforeAStreamFailsAreAllWritten() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val ecg = sensor.awaitEcgCollection(1)
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        captureExecutor.execute {
            holding.countDown()
            release.await()
        }
        assertTrue("the capture thread was never held", holding.await(5, TimeUnit.SECONDS))
        val sent = (0 until 20).map { listOf(it.toLong()) }
        sent.indices.forEach { ecg.send(ecgFrame(it)) }
        ecg.fail(failureFromTheSdk("the connection dropped"))
        assertTrue("the intake did not take every frame", clock.awaitIntakeStamps(sent.size, timeoutMs = 5_000))
        // The intake deals with the failure behind the frames, each step queued on it in turn.
        repeat(5) { intakeExecutor.submit {}.get(5, TimeUnit.SECONDS) }
        release.countDown()
        awaitStreamError(linked.file)
        linked.stop()

        val ofEcg = written(linked.file).filter { it is EcgRecord || (it as? EventRecord)?.event == RawEvents.STREAM_ERROR }
        assertEquals(sent, ofEcg.filterIsInstance<EcgRecord>().map { it.tNs })
        assertTrue("the failure is not last: $ofEcg", ofEcg.last() is EventRecord)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A stream that fails while the sensor stays connected is recorded, with why, and is not started
     * again on that connection: the sensor is disconnected, before any other stream is ended, and the
     * next connection starts every stream, the failed one's dropout written before its next frame (decision
     * `0080`).
     */
    @Test
    fun aStreamThatFailsWhileConnectedHasTheSensorConnectedAgainForEveryStream() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        val first = sensor.awaitEcgCollection(1)
        val acc = sensor.awaitAccCollection(1)
        val heartRate = sensor.awaitHeartRateCollection(1)
        first.send(ecgFrame(1))
        first.fail(failureFromTheSdk("Stop command from device"))
        assertTrue("the sensor was left connected", sensor.disconnectAsked.await(10, TimeUnit.SECONDS))
        assertEquals("started again on the same connection", 1, sensor.ecgStarts.get())
        assertEquals(
            "a stream was ended before the disconnection: its stop command could hold up the next connection",
            setOf(acc, heartRate),
            sensor.openWhenDisconnected,
        )
        sensor.disconnect()
        assertTrue("the heart rate was left open after the disconnection", heartRate.ended.await(5, TimeUnit.SECONDS))
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.awaitEcgCollection(2).send(ecgFrame(7))
        sensor.awaitHeartRateCollection(2)
        awaitEcgLines(linked.file, 2)
        linked.stop()

        val written = written(linked.file)
        val ofEcg = written.filter {
            it is EcgRecord || (it as? EventRecord)?.stream == RawStreams.ECG || (it as? EventRecord)?.event == RawEvents.DISCONNECTED
        }
        assertEquals(
            listOf("settings", "stream_started", "ecg [1]", "stream_error", "disconnected", "settings", "stream_started", "ecg [7]"),
            ofEcg.map { if (it is EcgRecord) "ecg ${it.tNs}" else (it as EventRecord).event },
        )
        val message = ofEcg.filterIsInstance<EventRecord>().single { it.event == RawEvents.STREAM_ERROR }.message.orEmpty()
        assertTrue("the file does not say why: $message", "Stop command from device" in message)
        // Its dropout, found from those lines, is the stream error's, from its last sample before to its first after.
        val ecgDropout = streamDropoutsIn(written.asSequence()).ended.single { it.stream == RawStreams.ECG }
        assertEquals(Triple(RawEvents.STREAM_ERROR, 1L, 7L), Triple(ecgDropout.reason, ecgDropout.fromTNs, ecgDropout.toTNs))
        assertEquals(
            "the heart rate, ended by the disconnection, is not recorded as failing",
            listOf(RawEvents.STREAM_STARTED, RawEvents.STREAM_STARTED),
            written.filterIsInstance<EventRecord>().filter { it.stream == RawStreams.HR }.map { it.event },
        )
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A stream that fails, or ends without an error, is stamped when the SDK reports it, on the intake,
     * as every frame is and as the format says the SDK's reports are. It was stamped only once the capture
     * thread came to write it, after the frames before it, so a write that held that thread up made its
     * time late by as much.
     */
    @Test
    fun aStreamsFailureAndItsEndAreStampedWhenTheSdkReportsThemNotWhenTheyAreWritten() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val ecg = sensor.awaitEcgCollection(1)
        val acc = sensor.awaitAccCollection(1)
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        captureExecutor.execute {
            holding.countDown()
            release.await()
        }
        assertTrue("the capture thread was never held", holding.await(5, TimeUnit.SECONDS))
        ecg.fail(failureFromTheSdk("Stop command from device"))
        acc.end()
        // The intake deals with each behind anything before it, each step queued on it in turn.
        repeat(5) { intakeExecutor.submit {}.get(5, TimeUnit.SECONDS) }
        val releasedNs = clock.monoNs()
        release.countDown()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (linked.file.readLines().count { STREAM_ERROR_EVENT in it } < 2 && System.nanoTime() < deadline) Thread.sleep(10)
        linked.stop()

        val errors = written(linked.file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.STREAM_ERROR }
        assertEquals(
            mapOf(RawStreams.ECG to true, RawStreams.ACC to true),
            errors.associate { it.stream to (it.monoNs < releasedNs) },
        )
        assertEquals(ENDED_WITHOUT_ERROR, errors.single { it.stream == RawStreams.ACC }.message)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** The SDK passes the heart rate's failures on as the cancellations they come as, which are failures all the same. */
    @Test
    fun aHeartRateFailureThatComesAsACancellationIsAFailure() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.awaitHeartRateCollection(1).fail(CancellationException("Channel closed due to error", Exception("Attribute error 133")))
        awaitStreamError(linked.file)
        linked.stop()
        val message = written(linked.file).filterIsInstance<EventRecord>().single { it.event == RawEvents.STREAM_ERROR }.message.orEmpty()
        assertTrue("the file does not say why: $message", "Attribute error 133" in message)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** As the SDK fails ECG and the accelerometer: the reason is the cause of a cancellation that is always the same (`ChannelUtils.postError`). */
    private fun failureFromTheSdk(reason: String) = Exception(CancellationException("Channel closed due to error", Exception(reason)))

    /**
     * Stop comes while the sensor has not answered a stream's setup, which the SDK waits for for up to
     * 30 s without noticing that nobody wants it any more. The recording ends all the same, and what
     * the SDK answers later is not written after the end.
     */
    @Test
    fun aStopWhileAStreamIsBeingSetUpDoesNotWaitForIt() {
        val linked = linked()
        val sensor = linked.sensor
        val answer = CountDownLatch(1)
        sensor.settingsAnswer = answer
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        assertTrue("the streams' settings were never asked for", sensor.settingsAsked.await(5, TimeUnit.SECONDS))
        val stopping = scope.launch { linked.link.stop("test") }
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!stopping.isCompleted && System.nanoTime() < deadline) Thread.sleep(10)
        val inTime = stopping.isCompleted
        val whenStopped = linked.file.readLines()
        answer.countDown()
        runBlocking { stopping.join() }
        // Both streams' answers come back to the capture thread after this.
        Thread.sleep(200)
        assertTrue("5 s after Stop the recording had not ended", inTime)
        assertTrue("the end is not last: $whenStopped", written(linked.file).last() is EndRecord)
        assertEquals(whenStopped, linked.file.readLines())
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * The SDK looks whether ECG and the accelerometer can stream only as the sensor connects. Where it
     * finds they cannot, heart rate goes on as if nothing were missing, so the file says what is, and
     * the sensor is connected again for the SDK to look again.
     */
    @Test
    fun streamingTheSdkFindsUnavailableIsRecordedAndLookedForOnANewConnection() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.unavailable(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        assertTrue("the sensor was left connected", sensor.disconnectAsked.await(10, TimeUnit.SECONDS))
        sensor.disconnect()
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.awaitEcgCollection(1)
        linked.stop()

        val aboutEcg = written(linked.file).filterIsInstance<EventRecord>().filter { it.stream == RawStreams.ECG || it.event == RawEvents.DISCONNECTED }
        assertEquals(
            listOf(RawEvents.STREAM_ERROR, RawEvents.DISCONNECTED, RawEvents.SETTINGS, RawEvents.STREAM_STARTED),
            aboutEcg.map { it.event },
        )
        assertEquals(1, written(linked.file).count { it is EventRecord && it.event == RawEvents.STREAM_ERROR && it.stream == RawStreams.ACC })
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A collection can wait for a stream that will not come, as heart rate did for a whole recording: the
     * app disconnects the sensor, without ending the silent collection first, and the next connection
     * starts every stream (decision `0080`).
     */
    @Test
    fun aStreamSilentWhileAnotherDeliversHasTheSensorConnectedAgain() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val heartRate = sensor.awaitHeartRateCollection(1)
        val ecg = sensor.awaitEcgCollection(1)
        val acc = sensor.awaitAccCollection(1)
        ecgAndMotionForSeconds(linked, ecg, acc, seconds = 25)
        assertTrue("the sensor was left connected", sensor.disconnectAsked.await(10, TimeUnit.SECONDS))
        assertEquals("a stream was ended before the disconnection", setOf(heartRate, ecg, acc), sensor.openWhenDisconnected)
        sensor.disconnect()
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        sensor.awaitHeartRateCollection(2)
        sensor.awaitEcgCollection(2)
        linked.stop()
        val events = written(linked.file).filterIsInstance<EventRecord>()
        assertEquals(
            listOf(RawEvents.STREAM_STARTED, RawEvents.STREAM_SILENT, RawEvents.STREAM_ERROR, RawEvents.STREAM_STARTED),
            events.filter { it.stream == RawStreams.HR }.map { it.event },
        )
        assertEquals(
            "only the heart rate was taken for missing",
            listOf(RawStreams.HR),
            events.filter { it.event == RawEvents.STREAM_ERROR }.map { it.stream },
        )
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** A silent stream that delivers again during the pause before the disconnection needs none. */
    @Test
    fun aSilentStreamThatDeliversAgainBeforeThePauseEndsKeepsTheConnection() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val heartRate = sensor.awaitHeartRateCollection(1)
        val ecg = sensor.awaitEcgCollection(1)
        val acc = sensor.awaitAccCollection(1)
        ecgAndMotionForSeconds(linked, ecg, acc, seconds = 25)
        assertEquals(
            "only the heart rate was taken for missing",
            listOf(RawStreams.HR),
            written(linked.file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.STREAM_ERROR }.map { it.stream },
        )
        heartRate.send(PolarHrData(listOf(PolarHrData.PolarHrSample(60, 60, 0, emptyList(), emptyList(), false, true, true))))
        assertTrue("the heart rate was never taken", clock.awaitIntakeStamps(2 * 25 + 1, timeoutMs = 5_000))
        assertTrue("the sensor was disconnected", !sensor.disconnectAsked.await(PAST_THE_FIRST_PAUSE_MS, TimeUnit.MILLISECONDS))
        linked.stop()
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A silent stream that comes back by itself is still running, so it is watched again from its frame:
     * silent again while another delivers, it has the sensor connected again (decision `0080`).
     */
    @Test
    fun aSilentStreamThatCameBackIsConnectedAgainWhenItFallsSilentAgain() {
        val (linked, heartRate) = silentHeartRateThatComesBack()
        val sensor = linked.sensor
        // By its end the connection is over a minute old, so the pause is the first again, 5 s.
        ecgAndMotionForSeconds(linked, linked.ecg, linked.acc, seconds = 40, takenBefore = 2 * 25 + 1)
        assertTrue("the sensor was left connected with the heart rate silent again", sensor.disconnectAsked.await(15, TimeUnit.SECONDS))
        linked.stop()
        assertEquals(
            listOf(RawEvents.STREAM_STARTED, RawEvents.STREAM_SILENT, RawEvents.STREAM_ERROR, RawEvents.STREAM_SILENT, RawEvents.STREAM_ERROR),
            written(linked.file).filterIsInstance<EventRecord>().filter { it.stream == RawStreams.HR }.map { it.event },
        )
        assertTrue("its collection was ended before the disconnection", heartRate in sensor.openWhenDisconnected.orEmpty())
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * A silent stream that came back by itself and then fails is missing from when it fails, not from
     * when it first went silent: it has the sensor connected again.
     */
    @Test
    fun aSilentStreamThatCameBackAndThenFailsHasTheSensorConnectedAgain() {
        val (linked, heartRate) = silentHeartRateThatComesBack()
        clock.skip(seconds = 1)
        heartRate.fail(CancellationException("Channel closed due to error", Exception("Attribute error 133")))
        assertTrue("the sensor was left connected with the heart rate failed", linked.sensor.disconnectAsked.await(15, TimeUnit.SECONDS))
        linked.stop()
        assertEquals(
            listOf(RawEvents.STREAM_STARTED, RawEvents.STREAM_SILENT, RawEvents.STREAM_ERROR, RawEvents.STREAM_ERROR),
            written(linked.file).filterIsInstance<EventRecord>().filter { it.stream == RawStreams.HR }.map { it.event },
        )
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * Heart rate silent for 25 s while ECG and motion deliver, written as failed, then delivering again
     * in the pause before the disconnection, which keeps the connection; returned once that pause is over.
     */
    private fun silentHeartRateThatComesBack(): Pair<Linked, ScriptedSensor.StreamCollection<PolarHrData>> {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val heartRate = sensor.awaitHeartRateCollection(1)
        linked.ecg = sensor.awaitEcgCollection(1)
        linked.acc = sensor.awaitAccCollection(1)
        ecgAndMotionForSeconds(linked, linked.ecg, linked.acc, seconds = 25)
        heartRate.send(PolarHrData(listOf(PolarHrData.PolarHrSample(60, 60, 0, emptyList(), emptyList(), false, true, true))))
        assertTrue("the heart rate was never taken", clock.awaitIntakeStamps(2 * 25 + 1, timeoutMs = 5_000))
        assertTrue(
            "the sensor was disconnected though the heart rate came back",
            !sensor.disconnectAsked.await(PAST_THE_FIRST_PAUSE_MS, TimeUnit.MILLISECONDS),
        )
        return linked to heartRate
    }

    /**
     * An ECG and a motion frame a second for [seconds], on the clock the link reads, each second followed by a
     * check for silence; [takenBefore] is how many frames the intake took before.
     */
    private fun ecgAndMotionForSeconds(
        linked: Linked,
        ecg: ScriptedSensor.StreamCollection<PolarEcgData>,
        acc: ScriptedSensor.StreamCollection<PolarAccelerometerData>,
        seconds: Int,
        takenBefore: Int = 0,
    ) {
        repeat(seconds) { second ->
            clock.skip(seconds = 1)
            ecg.send(ecgFrame(second))
            acc.send(accFrame(second))
            assertTrue("the intake did not take the frames", clock.awaitIntakeStamps(takenBefore + 2 * (second + 1), timeoutMs = 5_000))
            linked.checkSilence()
        }
    }

    /** With every stream silent the connection has stalled, and its frames may still arrive, late: starting the streams again would lose them. */
    @Test
    fun streamsThatAreAllSilentAreLeftAsTheyAre() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val heartRate = sensor.awaitHeartRateCollection(1)
        val ecg = sensor.awaitEcgCollection(1)
        ecg.send(ecgFrame(0))
        assertTrue("the intake did not take the frame", clock.awaitIntakeStamps(1, timeoutMs = 5_000))
        repeat(60) {
            clock.skip(seconds = 1)
            linked.checkSilence()
        }
        assertEquals("a stream was ended", listOf(false, false), listOf(heartRate, ecg).map { it.ended.await(200, TimeUnit.MILLISECONDS) })
        linked.stop()
        val silent = written(linked.file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.STREAM_SILENT }
        assertEquals("the check did not find them silent", setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR), silent.map { it.stream }.toSet())
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** The accelerometer runs at the highest rate and range it offers, and the file says what it was started with. */
    @Test
    fun eachStreamIsStartedWithTheSettingsTheFileSaysWereSelected() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        val deadline = System.nanoTime() + 5_000_000_000L
        while (sensor.startedWith.size < 2 && System.nanoTime() < deadline) Thread.sleep(1)
        linked.stop()
        assertEquals(
            mapOf(
                RawStreams.ECG to mapOf(SettingType.SAMPLE_RATE to setOf(130), SettingType.RESOLUTION to setOf(14)),
                RawStreams.ACC to mapOf(SettingType.SAMPLE_RATE to setOf(200), SettingType.RESOLUTION to setOf(16), SettingType.RANGE to setOf(8)),
            ),
            sensor.startedWith.toMap(),
        )
        assertEquals(
            mapOf(
                RawStreams.ECG to mapOf("rate_hz" to 130, "bits" to 14),
                RawStreams.ACC to mapOf("rate_hz" to 200, "bits" to 16, "range_g" to 8),
            ),
            written(linked.file).filterIsInstance<EventRecord>().filter { it.event == RawEvents.SETTINGS }.associate { it.stream to it.selected },
        )
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /**
     * The numbers all differ, and between the three samples each flag differs from the other two, so no
     * two of the eight fields can be crossed.
     */
    @Test
    fun everyHeartRateFieldIsStoredUnderItsOwnName() {
        val linked = linked()
        val sensor = linked.sensor
        sensor.connect()
        sensor.ready(PolarBleSdkFeature.FEATURE_HR)
        fun sample(hr: Int, rrAvailable: Boolean, contactStatus: Boolean, contactStatusSupported: Boolean) = PolarHrData.PolarHrSample(
            hr = hr,
            correctedHr = hr + 100,
            ppgQuality = hr + 200,
            rrs = listOf(hr + 1000),
            rrsMs = listOf(hr + 2000),
            rrAvailable = rrAvailable,
            contactStatus = contactStatus,
            contactStatusSupported = contactStatusSupported,
        )
        sensor.awaitHeartRateCollection(1)
            .send(PolarHrData(listOf(sample(1, true, false, false), sample(2, false, true, false), sample(3, false, false, true))))
        val deadline = System.nanoTime() + 5_000_000_000L
        while (linked.file.readLines().count { it.startsWith(HR_LINE) } < 3 && System.nanoTime() < deadline) Thread.sleep(10)
        linked.stop()

        val stored = written(linked.file).filterIsInstance<HrRecord>()
        fun expected(hr: Int, rrAvailable: Boolean, contact: Boolean, contactSupported: Boolean) = HrRecord(
            wallMs = stored.first().wallMs,
            monoNs = stored.first().monoNs,
            bpm = hr,
            rr1024 = listOf(hr + 1000),
            rrMs = listOf(hr + 2000),
            rrAvailable = rrAvailable,
            contact = contact,
            contactSupported = contactSupported,
            correctedBpm = hr + 100,
            ppgQuality = hr + 200,
        )
        assertEquals(listOf(expected(1, true, false, false), expected(2, false, true, false), expected(3, false, false, true)), stored)
        assertEquals(emptyList<Throwable>(), failures.toList())
    }

    /** A [ScriptedSensor], a link to it, and the file the link writes. */
    private inner class Linked {
        val file = File(temp.root, "segment.jsonl")
        val sensor = ScriptedSensor()
        val link = PolarH10Link(
            sensor,
            DEVICE_ID,
            ADDRESS,
            SegmentCapture(RawWriter.createWithSync(file, clock::monoNs, RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {})),
            clock,
            scope,
            intakeExecutor.asCoroutineDispatcher(),
        )

        /** Stops the link, and checks that it named the sensor only by its address throughout. */
        fun stop() {
            runBlocking { withContext(captureDispatcher) { link.stop("test") } }
            assertEquals("what the sensor was asked for by", setOf(ADDRESS), sensor.askedFor.toSet())
        }

        fun checkSilence() = runBlocking { withContext(captureDispatcher) { link.checkSilence(clock.stamp()) } }

        /** The first connection's ECG and motion, for a test that keeps them delivering across helpers. */
        lateinit var ecg: ScriptedSensor.StreamCollection<PolarEcgData>
        lateinit var acc: ScriptedSensor.StreamCollection<PolarAccelerometerData>
    }

    /** A [Linked] whose link has given the sensor its callback. */
    private fun linked(): Linked = Linked().also { runBlocking { withContext(captureDispatcher) { it.link.connect() } } }

    private fun ecgFrame(index: Int) = PolarEcgData(listOf(EcgSample(index.toLong(), 100)))
    private fun accFrame(index: Int) = PolarAccelerometerData(listOf(PolarAccelerometerData.PolarAccelerometerDataSample(index.toLong(), 1, 2, 3)))

    private fun written(file: File): List<RawRecord> =
        file.readLines().filter { it.isNotBlank() }.map { (RawCodec.decode(it) as RawLine.Record).record }

    /** Waits until [count] ECG lines are in [file], or 5 s have passed; the assertions say which. */
    private fun awaitEcgLines(file: File, count: Int) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (file.readLines().count { it.startsWith(ECG_LINE) } < count && System.nanoTime() < deadline) Thread.sleep(10)
    }

    /** Waits until a `stream_error` is in [file], or 5 s have passed; the assertions say which. */
    private fun awaitStreamError(file: File) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (file.readLines().none { STREAM_ERROR_EVENT in it } && System.nanoTime() < deadline) Thread.sleep(10)
    }

    /**
     * The device's clocks, counting each time the intake thread reads them, which it does once for
     * every frame it stamps. The thread is told apart by identity, not by name: under these tests
     * kotlinx.coroutines adds the running coroutine to it, as in "test-intake @coroutine#6"
     * (observed 2026-11-30).
     */
    private inner class TestClock : DeviceClock {
        private val intakeStamps = AtomicInteger()

        private val skippedNs = AtomicLong()

        /** Moves the monotonic clock on, for a test of what takes longer than a test may. */
        fun skip(seconds: Long) = skippedNs.addAndGet(seconds * 1_000_000_000)

        override fun wallMs(): Long = System.currentTimeMillis()

        /** Counted once the time is read, so a stamp counted is one already taken. */
        override fun monoNs(): Long {
            val now = System.nanoTime() + skippedNs.get()
            if (Thread.currentThread() === intakeThread) intakeStamps.incrementAndGet()
            return now
        }

        /** Waits until the intake thread has stamped [count] frames; false if [timeoutMs] runs out first. */
        fun awaitIntakeStamps(count: Int, timeoutMs: Long): Boolean {
            val deadline = System.nanoTime() + timeoutMs * 1_000_000
            while (intakeStamps.get() < count) {
                if (System.nanoTime() > deadline) return false
                Thread.sleep(1)
            }
            return true
        }
    }

    /**
     * A sensor that hands frames on the way the Polar SDK 9.0.0 does (`BlePMDClient.safeParseAndEmit`
     * and `ChannelUtils.monitorNotifications`, read from its bytecode on 2026-11-30): each collector
     * of a stream gets a buffer of 64 ([Channel.BUFFERED]), which [deliver] fills with `trySend`,
     * dropping a frame that finds it full, and a job in the collector's context moves frames from it
     * into the flow. It connects at once, and only its ECG stream delivers anything.
     */
    private class SdkLikeSensor : SensorApi {
        private val ecgBuffers = CopyOnWriteArraySet<Channel<PolarEcgData>>()
        private val accBuffers = CopyOnWriteArraySet<Channel<PolarAccelerometerData>>()

        @Volatile
        private var callback: PolarBleApiCallbackProvider? = null
        private val accepted = AtomicInteger()
        private val taken = AtomicInteger()
        val dropped = AtomicInteger()
        val collected = CountDownLatch(1)
        val accCollected = CountDownLatch(1)

        /** What the SDK does with each frame the sensor sends: offers it to every collector's buffer. */
        fun deliver(frame: PolarEcgData) = offer(ecgBuffers, frame)

        /** As [deliver], for the accelerometer. */
        fun deliver(frame: PolarAccelerometerData) = offer(accBuffers, frame)

        private fun <T> offer(buffers: Set<Channel<T>>, frame: T) {
            for (buffer in buffers) {
                if (buffer.trySend(frame).isSuccess) accepted.incrementAndGet() else dropped.incrementAndGet()
            }
        }

        /** Waits until every frame [deliver] put in a buffer has been taken out of it; false if [timeoutMs] runs out first. */
        fun awaitTaken(timeoutMs: Long): Boolean {
            val deadline = System.nanoTime() + timeoutMs * 1_000_000
            while (taken.get() < accepted.get()) {
                if (System.nanoTime() > deadline) return false
                Thread.sleep(1)
            }
            return true
        }

        override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
            this.callback = callback
        }

        override fun connectToDevice(identifier: String) {
            val callback = checkNotNull(callback)
            callback.deviceConnected(SENSOR)
            callback.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        }

        override fun disconnectFromDevice(identifier: String) = Unit

        override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting = settingsFor(feature)

        override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> = sdkLike(ecgBuffers, collected)

        override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> =
            sdkLike(accBuffers, accCollected)

        /** A stream whose collector gets its own buffer in [buffers], as the SDK gives one; [collected] counts down once it has. */
        private fun <T> sdkLike(buffers: MutableSet<Channel<T>>, collected: CountDownLatch): Flow<T> = callbackFlow {
            val buffer = Channel<T>(Channel.BUFFERED)
            buffers += buffer
            launch {
                for (frame in buffer) {
                    taken.incrementAndGet()
                    send(frame)
                }
            }
            collected.countDown()
            awaitClose {
                buffers -= buffer
                buffer.cancel()
            }
        }

        override fun startHrStreaming(identifier: String): Flow<PolarHrData> = flow { awaitCancellation() }

        override fun searchForDevice(): Flow<PolarDeviceInfo> = flow { awaitCancellation() }
    }

    /**
     * A sensor that reports only what the test tells it to, one callback at a time, as the SDK would
     * report them. It keeps each stream it is asked for, so the test can send frames into one, fail it,
     * and see whether it was ended.
     */
    private class ScriptedSensor : SensorApi {

        /** One collection of a stream: frames sent to it are delivered, and [ended] once it is. */
        class StreamCollection<T>(private val frames: SendChannel<T>) {
            val ended = CountDownLatch(1)

            fun send(frame: T) = check(frames.trySend(frame).isSuccess) { "the stream did not take the frame" }

            /** Fails the stream while the sensor stays connected, once the frames sent have been delivered. */
            fun fail(error: Exception) = check(frames.close(error)) { "the stream had ended already" }

            /** Ends the stream without an error, once the frames sent have been delivered. */
            fun end() = check(frames.close()) { "the stream had ended already" }
        }

        @Volatile
        private var callback: PolarBleApiCallback? = null

        /** Counted when the link asks for the stream, on its capture thread. */
        val ecgStarts = AtomicInteger()
        val ecgCollections = CopyOnWriteArrayList<StreamCollection<PolarEcgData>>()
        val accCollections = CopyOnWriteArrayList<StreamCollection<PolarAccelerometerData>>()
        val heartRateCollections = CopyOnWriteArrayList<StreamCollection<PolarHrData>>()
        val heartRateStarted = CountDownLatch(1)

        fun connect() = checkNotNull(callback).deviceConnected(SENSOR)

        fun disconnect() = checkNotNull(callback).deviceDisconnected(
            SENSOR,
            PolarBleDisconnectInfo(PolarBleDisconnectReason.CONNECTION_LOST, PolarBleRecoveryAction.NONE, null, null),
        )

        fun ready(feature: PolarBleSdkFeature) = checkNotNull(callback).bleSdkFeatureReady(DEVICE_ID, feature)

        fun unavailable(feature: PolarBleSdkFeature) = checkNotNull(callback).bleSdkFeaturesReadiness(DEVICE_ID, emptyList(), listOf(feature))

        /** Counted once the link has asked to disconnect. */
        val disconnectAsked = CountDownLatch(1)

        /** The [number]th ECG collection, counting from 1, once it has begun; fails after 5 s without it. */
        fun awaitEcgCollection(number: Int): StreamCollection<PolarEcgData> = await("ECG", ecgCollections, number)

        /** As [awaitEcgCollection], for the heart rate. */
        fun awaitHeartRateCollection(number: Int): StreamCollection<PolarHrData> = await("heart rate", heartRateCollections, number)

        /** As [awaitEcgCollection], for the accelerometer. */
        fun awaitAccCollection(number: Int): StreamCollection<PolarAccelerometerData> = await("motion", accCollections, number)

        private fun <T> await(stream: String, collections: List<StreamCollection<T>>, number: Int): StreamCollection<T> {
            val deadline = System.nanoTime() + 5_000_000_000L
            while (collections.size < number) {
                if (System.nanoTime() > deadline) throw AssertionError("$stream stream $number never began; ${collections.size} did")
                Thread.sleep(1)
            }
            return collections[number - 1]
        }

        // The typed disconnect is on the SDK's callback class, not its provider interface; the link
        // passes one of those.
        override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
            this.callback = callback as PolarBleApiCallback
        }

        /**
         * Every identifier the link named the sensor by. The link lets out no failure of a request to
         * connect or disconnect, so a wrong identifier is caught here, not by the failure it throws.
         */
        val askedFor: MutableSet<String> = CopyOnWriteArraySet()

        /**
         * A device that has paired the sensor at two addresses gets no connection by its device id
         * (decision `0007`), so every call has to name the address it advertises.
         */
        private fun requireAddress(identifier: String) {
            askedFor += identifier
            require(identifier == ADDRESS) { "asked for $identifier; the sensor is at $ADDRESS" }
        }

        override fun connectToDevice(identifier: String) = requireAddress(identifier)

        override fun disconnectFromDevice(identifier: String) {
            requireAddress(identifier)
            if (disconnectAsked.count > 0) openWhenDisconnected = (ecgCollections + accCollections + heartRateCollections).filter { it.ended.count > 0 }.toSet()
            disconnectAsked.countDown()
        }

        /**
         * The collections still open when the link first asked to disconnect. One the
         * link ended before then would have had the SDK send the sensor a stop command while connected.
         */
        @Volatile
        var openWhenDisconnected: Set<StreamCollection<*>>? = null

        /** Counted down for the sensor to answer a request for a stream's settings; null to answer each at once. */
        @Volatile
        var settingsAnswer: CountDownLatch? = null
        val settingsAsked = CountDownLatch(2)

        /**
         * Waits for the answer as the SDK does, on a thread of its own that cancelling does not
         * interrupt, and returns it even to a caller cancelled meanwhile, as a call that does not check
         * for cancellation would: [suspendCoroutine] resumes its caller either way, where `withContext`
         * would throw on the way back.
         */
        override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting {
            requireAddress(identifier)
            settingsAsked.countDown()
            settingsAnswer?.let { answer ->
                suspendCoroutine { reply ->
                    thread(isDaemon = true) {
                        answer.await()
                        reply.resume(Unit)
                    }
                }
            }
            return settingsFor(feature)
        }

        override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> {
            requireAddress(identifier)
            startedWith[RawStreams.ECG] = sensorSetting.settings
            ecgStarts.incrementAndGet()
            return keptIn(ecgCollections)
        }

        /** The settings each stream was last started with. */
        val startedWith = ConcurrentHashMap<String, Map<SettingType, Set<Int>>>()

        /** A stream that adds each of its collections to [collections]. */
        private fun <T> keptIn(collections: MutableList<StreamCollection<T>>): Flow<T> = callbackFlow {
            val collection = StreamCollection(channel)
            collections += collection
            awaitClose { collection.ended.countDown() }
        }

        override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> {
            requireAddress(identifier)
            startedWith[RawStreams.ACC] = sensorSetting.settings
            return keptIn(accCollections)
        }

        override fun startHrStreaming(identifier: String): Flow<PolarHrData> {
            requireAddress(identifier)
            heartRateStarted.countDown()
            return keptIn(heartRateCollections)
        }

        override fun searchForDevice(): Flow<PolarDeviceInfo> = flow { awaitCancellation() }
    }

    private companion object {
        const val DEVICE_ID = "0FA4E001"
        const val ADDRESS = "02:00:00:00:00:01"
        const val ECG_LINE = "{\"type\":\"ecg\""
        const val HR_LINE = "{\"type\":\"hr\""
        const val STREAM_ERROR_EVENT = "\"event\":\"stream_error\""
        const val DISCONNECTED_EVENT = "\"event\":\"disconnected\""

        /**
         * How long to wait for a disconnection that a stream delivering again should have called off: the
         * first pause before one (decision `0098`), which started before the wait, and 3 s more for the
         * disconnection to be asked for. Tied to the pause, so a longer pause cannot pass on silence.
         */
        const val PAST_THE_FIRST_PAUSE_MS = ReconnectPauses.FIRST_MS + 3_000

        val SENSOR = PolarDeviceInfo(
            DEVICE_ID,
            ADDRESS,
            -50,
            "Polar H10 $DEVICE_ID",
            isConnectable = true,
            hasHeartRateService = true,
            hasFileSystemService = false,
            hasSAGRFCFileSystem = false,
        )

        /** What the H10 offers, as every reference recording's `settings` lists it. */
        fun settingsFor(feature: PolarDeviceDataType): PolarSensorSetting = when (feature) {
            PolarDeviceDataType.ECG -> offering(SettingType.SAMPLE_RATE to setOf(130), SettingType.RESOLUTION to setOf(14))
            else -> offering(
                SettingType.SAMPLE_RATE to setOf(25, 50, 100, 200),
                SettingType.RESOLUTION to setOf(16),
                SettingType.RANGE to setOf(2, 4, 8),
            )
        }

        /**
         * A setting with several values to choose from, as the SDK makes from the sensor's answer. Its
         * constructor is internal to the SDK's own Kotlin, and public in its bytecode (SDK 9.0.0).
         */
        private fun offering(vararg values: Pair<SettingType, Set<Int>>): PolarSensorSetting =
            PolarSensorSetting::class.java.getConstructor(List::class.java).newInstance(values.toList())

        /** 200 frames in all, while the first is being written: well past the SDK's 64. */
        const val BATCHES = 4
        const val BATCH = 50
    }
}
