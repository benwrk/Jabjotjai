package com.benwrk.jabjotjai.capture

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Checks with the real SDK and a worn H10 what `PolarH10LinkTest` checks against a copy of how the
 * SDK hands frames on: that a write holding the capture thread for [HOLD_MS] loses accelerometer
 * frames when the streams are collected on the capture thread, as they were, and none when they
 * are collected on an intake thread of their own. [PolarH10Link] given the capture thread's own
 * dispatcher as its intake collects the old way.
 *
 * It needs the strap, so it runs only when given the strap's id and Bluetooth address, and is
 * skipped otherwise, as on the emulator. Run by hand on the test phone with the strap worn and no
 * recording running, after installing both APKs over the app with `adb install -r`, which keeps
 * its recordings (decision `0021`):
 *
 *     adb shell am instrument -w -e class com.benwrk.jabjotjai.capture.StrapStallTest \
 *         -e strapId <id> -e strapAddress <address> \
 *         com.benwrk.jabjotjai.test/com.benwrk.jabjotjai.JabjotjaiTestRunner
 *
 * It writes only to its own files in the app's cache, which it leaves there to be read.
 */
class StrapStallTest {

    private val arguments = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** What one run found in the file it wrote. */
    private data class Run(val acc: Holes, val ecg: Holes, val disconnections: Int, val streamErrors: Int, val failures: List<Throwable>)

    /** The holes in one stream's sensor time: frames missing between two that were written. */
    private data class Holes(val frames: Int, val count: Int, val missingMs: Long, val longestMs: Long)

    @Test
    fun holdingTheCaptureThreadLosesFramesOnlyWhenItAlsoTakesThemFromTheSdk() {
        val strapId = arguments.getString("strapId")
        val strapAddress = arguments.getString("strapAddress")
        assumeTrue("needs a worn H10: give -e strapId and -e strapAddress", strapId != null && strapAddress != null)

        val onCaptureThread = run("capture-thread", checkNotNull(strapId), checkNotNull(strapAddress), intakeOnCaptureThread = true)
        // Time for the strap to be free to connect again.
        Thread.sleep(BETWEEN_RUNS_MS)
        val onIntakeThread = run("intake-thread", strapId, strapAddress, intakeOnCaptureThread = false)

        // By name, not destructured as the IDE's DestructuringDeclaration offers: three of the five
        // fields are read, and destructuring would tie each to its place in Run.
        @Suppress("DestructuringDeclaration")
        for (run in listOf(onCaptureThread, onIntakeThread)) {
            assertEquals("failures while capturing", emptyList<Throwable>(), run.failures)
            assertEquals("disconnections, which would make holes of their own", 0, run.disconnections)
            assertEquals("stream errors, which would make holes of their own", 0, run.streamErrors)
        }
        assertTrue("the SDK lost no accelerometer frame while the capture thread was held: $onCaptureThread", onCaptureThread.acc.count > 0)
        assertEquals("accelerometer holes with an intake thread: $onIntakeThread", 0, onIntakeThread.acc.count)
        assertEquals("ECG holes with an intake thread: $onIntakeThread", 0, onIntakeThread.ecg.count)
    }

    private fun run(name: String, strapId: String, strapAddress: String, intakeOnCaptureThread: Boolean): Run {
        val file = File(File(context.cacheDir, "strap-stall-test").apply { mkdirs() }, "$name.jsonl").apply { delete() }
        val captureExecutor = Executors.newSingleThreadExecutor { Thread(it, "strap-capture") }
        val captureDispatcher = captureExecutor.asCoroutineDispatcher()
        val intakeExecutor = Executors.newSingleThreadExecutor { Thread(it, "strap-intake") }
        val intake = if (intakeOnCaptureThread) captureDispatcher else intakeExecutor.asCoroutineDispatcher()
        val failures: MutableList<Throwable> = Collections.synchronizedList(mutableListOf())
        val scope = CoroutineScope(SupervisorJob() + captureDispatcher + CoroutineExceptionHandler { _, e -> failures += e })
        val accWrites = AtomicInteger()
        val holding = CountDownLatch(1)
        val writer = RawWriter.createWithSync(
            file,
            monoNs = SystemClock::elapsedRealtimeNanos,
            syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS,
            // One accelerometer frame's write holds the capture thread, as a slow write to storage would.
            writeBytes = { out, bytes ->
                if (bytes.decodeToString().startsWith(ACC_LINE) && accWrites.incrementAndGet() == HOLD_AT_ACC_FRAME) {
                    holding.countDown()
                    Thread.sleep(HOLD_MS)
                }
                out.write(bytes)
            },
            sync = { it.fd.sync() },
        )
        val link = PolarH10Link(PolarSensorApi(PolarApi.get(context)), strapId, strapAddress, SegmentCapture(writer), SystemDeviceClock, scope, intake)
        try {
            scope.launch { link.connect() }
            assertTrue("$name: no accelerometer frames within 60 s; is the strap worn and near?", holding.await(60, TimeUnit.SECONDS))
            Thread.sleep(HOLD_MS + AFTER_HOLD_MS)
            runBlocking { withContext(captureDispatcher) { link.stop("test") } }
        } finally {
            scope.cancel()
            captureExecutor.shutdown()
            intakeExecutor.shutdown()
        }

        val records = file.readLines().filter { it.isNotBlank() }.map { (RawCodec.decode(it) as RawLine.Record).record }
        val run = Run(
            acc = holes(records.filterIsInstance<AccRecord>().map { it.tNs }, intervalNs(records, RawStreams.ACC)),
            ecg = holes(records.filterIsInstance<EcgRecord>().map { it.tNs }, intervalNs(records, RawStreams.ECG)),
            disconnections = records.count { it is EventRecord && it.event == RawEvents.DISCONNECTED },
            streamErrors = records.count { it is EventRecord && it.event == RawEvents.STREAM_ERROR },
            failures = failures.toList(),
        )
        Log.i(TAG, "$name: $run, file ${file.absolutePath}")
        return run
    }

    /** The time between two samples at the rate the stream was started with. */
    private fun intervalNs(records: List<RawRecord>, stream: String): Long {
        val settings = records.filterIsInstance<EventRecord>().last { it.event == RawEvents.SETTINGS && it.stream == stream }
        return 1_000_000_000L / checkNotNull(settings.selected?.get("rate_hz")) { "no rate in $settings" }
    }

    /** A step between two frames longer than [HOLE_NS] is a hole: at least one frame of samples is missing. */
    private fun holes(frames: List<List<Long>>, intervalNs: Long): Holes {
        var count = 0
        var missingNs = 0L
        var longestNs = 0L
        for ((previous, next) in frames.filter { it.isNotEmpty() }.zipWithNext()) {
            val stepNs = next.first() - previous.last()
            if (stepNs <= HOLE_NS) continue
            count++
            missingNs += stepNs - intervalNs
            longestNs = maxOf(longestNs, stepNs - intervalNs)
        }
        return Holes(frames.size, count, missingNs / 1_000_000, longestNs / 1_000_000)
    }

    private companion object {
        const val TAG = "StrapStallTest"
        const val ACC_LINE = "{\"type\":\"acc\""

        /** Long enough to pass the SDK's 64 accelerometer frames, about 11 s, and short of its 64 ECG frames, about 35 s. */
        const val HOLD_MS = 15_000L

        /** About 5 s of accelerometer frames before the hold, so the streams are running. */
        const val HOLD_AT_ACC_FRAME = 30
        const val AFTER_HOLD_MS = 10_000L
        const val BETWEEN_RUNS_MS = 5_000L

        /** Well over one sample and well under one frame of samples, at either stream's rate. */
        const val HOLE_NS = 50_000_000L
    }
}
