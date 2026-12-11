package com.benwrk.jabjotjai.ui.recordings

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.FakeSensor
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.StoppedNotification
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Moving a recording to the bin never takes a segment of the one being recorded, whatever the screen that
 * asked last read. A recording's page holds the recording as the list was last read, and only Main read it
 * again when a recording started or ended: resumed while its page was open, it was still the one segment
 * there, and Move to bin on the page binned that segment while the segment continuing it was being written.
 */
@RunWith(AndroidJUnit4::class)
class BinningTheRunningRecordingTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor
    private val rawDirectory = RecordingStorage.rawDirectory(context)
    private val store = ViewModelStore()
    private lateinit var viewModel: RecordingsViewModel
    private val binned = mutableListOf<String>()

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        CaptureRecovery.forget(context) { true }
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(context.applicationContext as Application)
        viewModel = ViewModelProvider.create(store, factory)[RecordingsViewModel::class]
    }

    @After
    fun stopAnyRecording() {
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        store.clear()
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
        // What this test put in the bin, so the bin's other tests find it as they left it.
        val bin = RecordingStorage.bin(context)
        bin.list().filter { it.id in binned }.forEach(bin::deletePermanently)
    }

    @Test
    fun aRecordingResumedSinceItWasReadIsNotMovedToTheBin() {
        val stopped = stoppedRecording()
        viewModel.refresh()
        // As its page holds it: read before it was resumed.
        val asRead: Recording = await("the stopped recording to be listed") { viewModel.list.value.recordings.firstOrNull { it.holds(stopped) } }
        binned += asRead.id
        val found = CaptureRecovery.find(context) as Recovery.Found
        assertTrue("resumed", Capture.resume(context, found.unclean.running))
        val resumed = await("the resumed segment to record") { (Capture.state.value as? CaptureState.Running)?.file }
        assertEquals(stopped.nameWithoutExtension, RawReader(resumed).header()?.continues)

        viewModel.delete(listOf(asRead))
        // Long enough for a move to the bin to be done and said, which it was within a second.
        val deadline = SystemClock.elapsedRealtime() + SAID_WITHIN_MS
        while (SystemClock.elapsedRealtime() < deadline && viewModel.notice.value == null) Thread.sleep(POLL_MS)
        assertEquals("nothing said, as nothing went", null, viewModel.notice.value)
        assertTrue("the segment it continues is still among the recordings", stopped.isFile)
        assertTrue("the segment being written is still among the recordings", resumed.isFile)
        assertFalse("in the bin", RecordingStorage.bin(context).list().any { it.id == asRead.id })

        // Once it has stopped, the same request moves the whole recording, both segments, as it is now.
        Capture.stop(context)
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        viewModel.delete(listOf(asRead))
        val deleted = await("the move to the bin to be said") { viewModel.notice.value as? Notice.Deleted }
        assertEquals(listOf(asRead.id), deleted.deleted.map { it.id })
        assertFalse(stopped.exists())
        assertFalse(resumed.exists())
    }

    /** The list is read again as a recording starts and as it ends, whichever page shows, Main or not. */
    @Test
    fun theListIsReadAgainAsARecordingStartsAndEnds() {
        viewModel.refresh()
        await("the list to be read") { true.takeIf { viewModel.loaded.value } }
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val file = await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
        await("the recording being made to be listed") { viewModel.list.value.recordings.firstOrNull { it.holds(file) } }
        await("a frame") { file.readLines().firstOrNull { it.startsWith("{\"type\":\"ecg\"") } }
        Capture.stop(context)
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        binned += file.nameWithoutExtension
        val ended = await("the recording to be listed as ended") {
            viewModel.list.value.recordings.firstOrNull { it.holds(file) }?.takeIf { it.ending !is SegmentEnding.Open }
        }
        assertEquals(file.nameWithoutExtension, ended.id)
        viewModel.delete(listOf(ended))
        await("its move to the bin to be said") { viewModel.notice.value as? Notice.Deleted }
    }

    /**
     * Records on the fake sensor, then stops its service as the operating system can, leaving a recording
     * to resume; its file.
     */
    private fun stoppedRecording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val file = await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
        // Without a frame, the recording would go to the bin when it ends.
        await("a frame") { file.readLines().firstOrNull { it.startsWith("{\"type\":\"ecg\"") } }
        context.stopService(Intent(context, CaptureService::class.java))
        await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertEquals(rawDirectory, file.parentFile)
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
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
        const val SAID_WITHIN_MS = 5_000L
    }
}
