package com.benwrk.jabjotjai.capture

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.FakeSensorApplication
import com.polar.androidcommunications.api.ble.model.DisInfo
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHealthThermometerData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The fake sensor keeps the frames it sends only from a test's [FakeSensor.keepSentFrames] until its
 * [FakeSensor.dropSentFrames], so a recording no test compares, a night among them, fills none of the
 * app's heap with them however long it runs.
 *
 * Each test has a fake sensor of its own, connected to a callback that does nothing, and takes the
 * streams' frames itself, as the app would; the app's own fake sensor is left alone.
 */
@RunWith(AndroidJUnit4::class)
class FakeSensorTest {

    private val sensor = FakeSensorApplication.newFakeSensor()

    @Before
    fun connect() {
        val connected = CompletableDeferred<Unit>()
        sensor.setApiCallback(
            object : PolarBleApiCallback() {
                override fun deviceConnected(polarDeviceInfo: PolarDeviceInfo) {
                    connected.complete(Unit)
                }

                override fun disInformationReceived(identifier: String, disInfo: DisInfo) = Unit
                override fun htsNotificationReceived(identifier: String, data: PolarHealthThermometerData) = Unit
            },
        )
        sensor.connectToDevice(sensor.address)
        runBlocking { withTimeout(WAIT_MS) { connected.await() } }
    }

    @After
    fun disconnect() {
        sensor.disconnectFromDevice(sensor.address)
    }

    @Test
    fun framesSentWithoutAMarkAreNotKept() {
        val sent = receive()
        assertEquals("frames received of ECG, motion and heart rate", listOf(FRAMES, FRAMES, FRAMES), sent.sizes)
        assertEquals("frames kept of ECG, motion and heart rate", listOf(0, 0, 0), kept().sizes)
    }

    @Test
    fun framesSentSinceAMarkAreKeptUntilTheTestDropsThem() {
        receive()
        sensor.keepSentFrames()
        val sent = receive()
        assertEquals("the frames sent since the mark, in order", sent, kept())

        sensor.dropSentFrames()
        assertEquals("frames kept once dropped", listOf(0, 0, 0), kept().sizes)
        receive()
        assertEquals("frames kept since they were dropped", listOf(0, 0, 0), kept().sizes)
    }

    /** Each stream's frames, oldest first. */
    private data class Frames(val ecg: List<PolarEcgData>, val acc: List<PolarAccelerometerData>, val hr: List<PolarHrData>) {
        val sizes: List<Int> get() = listOf(ecg.size, acc.size, hr.size)
    }

    private fun kept() = Frames(sensor.sentEcg, sensor.sentAcc, sensor.sentHr)

    /** The next [FRAMES] frames of each stream, started together with the settings the app would choose and taken as they are sent. */
    private fun receive(): Frames = runBlocking {
        withTimeout(WAIT_MS) {
            val ecgSetting = settings(PolarDeviceDataType.ECG)
            val accSetting = settings(PolarDeviceDataType.ACC)
            val ecg = async { sensor.startEcgStreaming(sensor.address, ecgSetting).take(FRAMES).toList() }
            val acc = async { sensor.startAccStreaming(sensor.address, accSetting).take(FRAMES).toList() }
            val hr = async { sensor.startHrStreaming(sensor.address).take(FRAMES).toList() }
            Frames(ecg.await(), acc.await(), hr.await())
        }
    }

    private suspend fun settings(stream: PolarDeviceDataType): PolarSensorSetting =
        PolarSensorSetting(StreamSettings.choose(sensor.requestStreamSettings(sensor.address, stream).settings, preferred = emptyMap()))

    private companion object {
        /** Frames taken of each stream at a time: at the reference's pace, about 3 s of heart rate. */
        const val FRAMES = 3

        const val WAIT_MS = 30_000L
    }
}
