package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.polar.sdk.api.PolarBleApi.PolarBleSdkFeature
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.model.EcgSample
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A frame the device cannot store ends the recording: [PolarH10Link] gives the failure to its scope,
 * whose handler in [CaptureService] ends the recording and says so. Taken for the stream failing, it
 * would be written as a `stream_error` and the stream tried again, with the app still saying it records.
 */
class FrameNotStoredTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val captureExecutor = Executors.newSingleThreadExecutor()
    private val intakeExecutor = Executors.newSingleThreadExecutor()
    private val failures = LinkedBlockingQueue<Throwable>()
    private val scope = CoroutineScope(SupervisorJob() + captureExecutor.asCoroutineDispatcher() + CoroutineExceptionHandler { _, e -> failures += e })

    @After
    fun shutDown() {
        scope.cancel()
        captureExecutor.shutdownNow()
        intakeExecutor.shutdownNow()
    }

    @Test
    fun anEcgFrameThatCannotBeStoredReachesTheHandler() = cannotStore(RawStreams.ECG)

    @Test
    fun anAccelerometerFrameThatCannotBeStoredReachesTheHandler() = cannotStore(RawStreams.ACC)

    @Test
    fun aHeartRateFrameThatCannotBeStoredReachesTheHandler() = cannotStore(RawStreams.HR)

    /** Only [stream]'s frames fail to be written, so a `stream_error` written in their place would be in the file. */
    private fun cannotStore(stream: String) {
        val file = File(temp.root, "segment.jsonl")
        val writer = RawWriter.createWithSync(
            file,
            monoNs = Clock::monoNs,
            syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS,
            writeBytes = { out, bytes ->
                if (bytes.decodeToString().startsWith("{\"type\":\"$stream\"")) throw IOException(NO_SPACE)
                out.write(bytes)
            },
            sync = {},
        )
        val link = PolarH10Link(OneFrameSensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), Clock, scope, intakeExecutor.asCoroutineDispatcher())
        scope.launch { link.connect() }

        val failure = failures.poll(5, TimeUnit.SECONDS)
        assertTrue("what reached the handler: $failure", failure is IOException)
        assertEquals(NO_SPACE, failure?.message)
        val written = file.readLines()
        assertTrue("the $stream stream never started", written.any { RawEvents.STREAM_STARTED in it && "\"$stream\"" in it })
        assertFalse("written as the stream failing", written.any { RawEvents.STREAM_ERROR in it })
    }

    private object Clock : DeviceClock {
        override fun wallMs(): Long = System.currentTimeMillis()
        override fun monoNs(): Long = System.nanoTime()
    }

    /** A sensor that connects at once and sends one frame on each stream. */
    private object OneFrameSensor : SensorApi {
        private lateinit var callback: PolarBleApiCallbackProvider

        override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
            this.callback = callback
        }

        override fun connectToDevice(identifier: String) {
            callback.deviceConnected(
                PolarDeviceInfo(
                    DEVICE_ID,
                    ADDRESS,
                    -50,
                    "Polar H10 $DEVICE_ID",
                    isConnectable = true,
                    hasHeartRateService = true,
                    hasFileSystemService = false,
                    hasSAGRFCFileSystem = false,
                ),
            )
            callback.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
            callback.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_HR)
        }

        override fun disconnectFromDevice(identifier: String) = Unit

        override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting =
            PolarSensorSetting(mapOf(PolarSensorSetting.SettingType.SAMPLE_RATE to 200, PolarSensorSetting.SettingType.RANGE to 8))

        override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> =
            once(PolarEcgData(listOf(EcgSample(1, 100))))

        override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> =
            once(PolarAccelerometerData(listOf(PolarAccelerometerData.PolarAccelerometerDataSample(1, 1, 2, 3))))

        override fun startHrStreaming(identifier: String): Flow<PolarHrData> =
            once(PolarHrData(listOf(PolarHrData.PolarHrSample(60, 0, 0, listOf(1024), listOf(1000), true, true, true))))

        override fun searchForDevice(): Flow<PolarDeviceInfo> = flow { awaitCancellation() }

        private fun <T> once(frame: T): Flow<T> = flow {
            emit(frame)
            awaitCancellation()
        }
    }

    private companion object {
        const val DEVICE_ID = "0FA4E001"
        const val ADDRESS = "02:00:00:00:00:01"
        const val NO_SPACE = "write failed: ENOSPC (No space left on device)"
    }
}
