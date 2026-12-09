package com.benwrk.jabjotjai.capture

import android.Manifest
import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.SegmentStartUps
import com.benwrk.jabjotjai.recordings.StartUpCounts
import com.benwrk.jabjotjai.ui.recordings.batteryMayBeWhy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The app keeps Android's count of start-ups, read on the device, as each segment starts and as its stop
 * is noted, and the offer to resume tells a restart by them, as resuming does (decision `0120`).
 */
@RunWith(AndroidJUnit4::class)
class StartUpCountTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor
    private val made = mutableListOf<File>()

    /** The device's count, which every test here needs: an emulator gives one, from API 24. */
    private val count: Int by lazy {
        val count = requireNotNull(StartUp.count(context)) { "the device gives no count of start-ups" }
        Log.i(TAG, "start-up count $count, device up since ${SystemDeviceClock.bootWallMs()}")
        assertTrue("a count with one before it", count >= 1)
        count
    }

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        CaptureRecovery.forget(context) { true }
    }

    @After
    fun cleanUp() {
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
        StartUpCounts.forget(context, made.map { it.nameWithoutExtension })
        for (file in made) {
            file.delete()
            CaptureRecovery.ending(file).delete()
        }
    }

    /** Kept as it starts, and gone once Stop has ended it, which is never put down to battery optimisation. */
    @Test
    fun aSegmentsStartUpIsKeptFromItsStartUntilStopEndsIt() {
        val expected = count
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val file = await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
        assertEquals(SegmentStartUps(expected), StartUpCounts.all(context)[file.nameWithoutExtension])
        // Nothing of it in the file, which says nothing of the device's start-ups.
        val header = await("its header") { runCatching { file.readLines().firstOrNull() }.getOrNull() }
        assertFalse(header, header.contains("boot"))

        Capture.stop(context)
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertNull(StartUpCounts.all(context)[file.nameWithoutExtension])
    }

    /**
     * As a restart of only Android's system process leaves a segment (decision `0058`): no record of the
     * process's exit, its last line after the device last started up, since the device's uptime runs on
     * across such a restart, and started in the start-up before. Told by the uptime, it read as a stop of
     * unknown cause with no start-up since, and the offer put it down to battery optimisation.
     */
    @Test
    fun aStopWithAStartUpSinceItsStartIsNotPutDownToBatteryOptimisation() {
        val bootWallMs = SystemDeviceClock.bootWallMs()
        val restarted = rememberUncleanSegment(startedIn = count - 1)
        val found = CaptureRecovery.find(context) as Recovery.Found
        // What a restart leaves, which the uptime cannot tell from a stop of unknown cause.
        assertEquals(restarted.nameWithoutExtension, found.unclean.running.segment)
        assertNull(found.unclean.note.exit)
        assertTrue("the last line after the device's start", requireNotNull(found.unclean.note.lastLine).wallMs > bootWallMs)
        // Kept as the note was written, and not in the note.
        val startUps = StartUpCounts.all(context)[restarted.nameWithoutExtension]
        assertEquals(SegmentStartUps(count - 1, noted = count), startUps)
        val note = CaptureRecovery.ending(restarted).readText()
        assertFalse(note, note.contains("boot"))
        assertFalse(found.unclean.batteryMayBeWhy(startUps, bootWallMs))

        // Started in the start-up it was noted in: nothing restarted, and battery optimisation may be why.
        CaptureRecovery.forget(context) { true }
        val notRestarted = rememberUncleanSegment(startedIn = count)
        val again = CaptureRecovery.find(context) as Recovery.Found
        assertEquals(notRestarted.nameWithoutExtension, again.unclean.running.segment)
        assertNull(again.unclean.note.exit)
        assertTrue(again.unclean.batteryMayBeWhy(StartUpCounts.all(context)[notRestarted.nameWithoutExtension], bootWallMs))
    }

    /**
     * Remembers a segment begun a minute ago in start-up [startedIn], with its count kept, as the capture
     * service does, its file holding its header and one line 5 s ago and no `end` record, so that recovery
     * notes it. Remembered as captured by this process, which has no recorded exit, so none is found for it.
     */
    private fun rememberUncleanSegment(startedIn: Int): File {
        val nowWallMs = System.currentTimeMillis()
        val nowMonoNs = SystemClock.elapsedRealtimeNanos()
        val segment = SegmentNames.newId(nowWallMs - 60_000)
        val file = SegmentNames.rawFile(RecordingStorage.rawDirectory(context).apply { mkdirs() }, segment)
        made += file
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "test",
            device = Device(make = "test", model = "test", android = "17", api = 37),
            start = Stamp(wallMs = nowWallMs - 60_000, monoNs = nowMonoNs - 60_000_000_000),
            sensor = Sensor(id = sensor.deviceId, name = sensor.name, address = sensor.address),
            sensorEpoch = "2000-01-01",
        )
        val last = EventRecord(wallMs = nowWallMs - 5_000, monoNs = nowMonoNs - 5_000_000_000, event = RawEvents.CONNECTING)
        file.writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(last) + "\n")
        StartUpCounts.started(context, segment, startedIn)
        RunningCaptureStore.save(
            context,
            RunningCapture(segment, file, sensor.deviceId, sensor.name, sensor.address, pid = Process.myPid(), startUp = startedIn),
        )
        return file
    }

    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) fail("waited $WAIT_MS ms for $what; the state is ${Capture.state.value}")
            Thread.sleep(POLL_MS)
        }
    }

    private companion object {
        const val TAG = "StartUpCountTest"
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
    }
}
