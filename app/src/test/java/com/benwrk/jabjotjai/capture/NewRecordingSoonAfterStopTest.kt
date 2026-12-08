package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.polar.androidcommunications.api.ble.model.gatt.BleGattTxInterface
import com.polar.androidcommunications.api.ble.model.gatt.client.pmd.BlePMDClient
import com.polar.androidcommunications.api.ble.model.gatt.client.pmd.PmdMeasurementType
import com.polar.androidcommunications.api.ble.model.gatt.client.pmd.PmdRecordingType
import com.polar.androidcommunications.api.ble.model.gatt.client.pmd.PmdSetting
import com.polar.sdk.api.PolarBleApi.PolarBleSdkFeature
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import com.polar.sdk.api.model.PolarSensorSetting.SettingType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * A recording stopped, and another started right after. ECG and the accelerometer are set up, started
 * and stopped by the Polar SDK's own [BlePMDClient] (9.0.0, the class the app ships), over a fake
 * transport on which the sensor answers each command in 60 ms while it is connected.
 */
class NewRecordingSoonAfterStopTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val captureExecutor = Executors.newSingleThreadExecutor { Thread(it, "test-capture") }
    private val captureDispatcher = captureExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + captureDispatcher)
    private val sensor = SdkSensor()
    private val clock = object : DeviceClock {
        override fun wallMs(): Long = System.currentTimeMillis()
        override fun monoNs(): Long = System.nanoTime()
    }

    @After
    fun shutDown() {
        sensor.shutDown()
        scope.cancel()
        captureExecutor.shutdownNow()
    }

    /**
     * The connection goes down before the sensor can answer anything sent as the first recording
     * stops. The SDK waits 30 s for such an answer, and the next recording's streams with it.
     */
    @Test
    fun itsEcgAndMotionStartAtOnce() {
        val first = Recording("first.jsonl")
        first.start()
        assertTrue("the first recording's streams never started: ${first.told()}", first.streamsStarted())
        first.stop()
        // The sensor has disconnected by then.
        Thread.sleep(200)
        val second = Recording("second.jsonl")
        second.start()
        assertTrue("the second recording's streams had not started 10 s later: ${second.told()}", second.streamsStarted())
        second.stop()
    }

    private inner class Recording(name: String) {
        private val file = File(temp.root, name)
        private val writer = RawWriter.createWithSync(file, clock::monoNs, RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {})
        private val link = PolarH10Link(sensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), clock, scope, Dispatchers.IO)

        fun start() = runBlocking { withContext(captureDispatcher) { link.connect() } }
        fun stop() = runBlocking { withContext(captureDispatcher) { link.stop("user_stop") } }

        private fun events(): List<EventRecord> = file.readLines().filter { it.isNotBlank() }
            .mapNotNull { (RawCodec.decode(it) as? RawLine.Record)?.record as? EventRecord }

        /** Whether ECG and the accelerometer are written as started and the sensor is measuring both, within 10 s. */
        fun streamsStarted(): Boolean {
            val deadline = System.nanoTime() + 10_000_000_000L
            while (System.nanoTime() < deadline) {
                val started = events().filter { it.event == RawEvents.STREAM_STARTED }.map { it.stream }
                if (RawStreams.ECG in started && RawStreams.ACC in started && sensor.measuring.get() == 2) return true
                Thread.sleep(20)
            }
            return false
        }

        fun told() = "the sensor was sent ${sensor.commands}, and the file has ${events().map { listOfNotNull(it.event, it.stream).joinToString(" ") }}"
    }

    /**
     * The SDK over a fake transport. The streams' ends are as `BDBleApiImpl.startStreaming` has them
     * (SDK 9.0.0): a collection that ends while the session is open has the SDK send the sensor a stop
     * command, in the background. Disconnecting takes the session out of the open state before it
     * returns, and the connection goes down 10 ms later.
     */
    private class SdkSensor : SensorApi {
        private val radio = Executors.newSingleThreadScheduledExecutor { Thread(it, "test-radio").apply { isDaemon = true } }
        private val sdkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var callback: PolarBleApiCallbackProvider? = null

        @Volatile
        private var sessionOpen = false

        @Volatile
        private var linkUp = false

        /** How many of the two streams the sensor has started on this connection. */
        val measuring = AtomicInteger()

        /** What was sent to the sensor, and whether it was answered. */
        val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())

        private val transport = object : BleGattTxInterface {
            override fun transmitMessage(serviceUuid: UUID, characteristicUuid: UUID, packet: ByteArray, withResponse: Boolean) {
                val command = "${COMMANDS[packet[0].toInt()]} ${if (packet[1].toInt() == 0) "ECG" else "ACC"}"
                radio.schedule(
                    {
                        commands += if (linkUp) command else "$command (unanswered)"
                        if (linkUp) client.processServiceData(BlePMDClient.PMD_CP, byteArrayOf(0xF0.toByte(), packet[0], packet[1], 0, 0) + SETTINGS, 0, true)
                    },
                    60,
                    TimeUnit.MILLISECONDS,
                )
            }

            override fun transmitMessages(serviceUuid: UUID, characteristicUuid: UUID, packets: List<ByteArray>, withResponse: Boolean) = Unit
            override fun readValue(serviceUuid: UUID, characteristicUuid: UUID) = Unit
            override fun setCharacteristicNotify(serviceUuid: UUID, characteristicUuid: UUID, enable: Boolean) = Unit
            override fun gattClientRequestStopScanning() = Unit
            override fun gattClientResumeScanning() = Unit
            override fun transportQueueSize(): Int = 0
            override fun isCharacteristicWriteInFlight(): Boolean = false
            override fun isConnected(): Boolean = linkUp
        }

        /** One for the sensor for as long as the process lives, as the SDK keeps it across connections. */
        private val client: BlePMDClient = BlePMDClient(transport)

        fun shutDown() {
            sdkScope.cancel()
            radio.shutdownNow()
        }

        override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
            this.callback = callback
        }

        override fun connectToDevice(identifier: String) {
            linkUp = true
            sessionOpen = true
            measuring.set(0)
            client.descriptorWritten(BlePMDClient.PMD_CP, true, 0)
            client.descriptorWritten(BlePMDClient.PMD_DATA, true, 0)
            callback?.deviceConnected(SENSOR)
            callback?.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        }

        override fun disconnectFromDevice(identifier: String) {
            sessionOpen = false
            radio.schedule(
                {
                    linkUp = false
                    client.reset()
                },
                10,
                TimeUnit.MILLISECONDS,
            )
        }

        override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting {
            client.querySettings(if (feature == PolarDeviceDataType.ECG) PmdMeasurementType.ECG else PmdMeasurementType.ACC, PmdRecordingType.ONLINE)
            return PolarSensorSetting(mapOf(SettingType.SAMPLE_RATE to 130, SettingType.RESOLUTION to 14))
        }

        private fun <T> stream(type: PmdMeasurementType): Flow<T> = flow {
            client.startMeasurement(type, PmdSetting(mapOf(PmdSetting.PmdSettingType.SAMPLE_RATE to 130, PmdSetting.PmdSettingType.RESOLUTION to 14)))
            measuring.incrementAndGet()
            try {
                awaitCancellation()
            } finally {
                // A failure is dropped: the SDK only logs it (BDBleApiImpl.stopPmdStreaming, SDK 9.0.0's bytecode, read 2026-12-08).
                if (sessionOpen) sdkScope.launch { val _ = runCatching { client.stopMeasurement(type) } }
            }
        }

        override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> = stream(PmdMeasurementType.ECG)
        override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> = stream(PmdMeasurementType.ACC)
        override fun startHrStreaming(identifier: String): Flow<PolarHrData> = flow { awaitCancellation() }
        override fun searchForDevice(): Flow<PolarDeviceInfo> = flow { awaitCancellation() }
    }

    private companion object {
        const val DEVICE_ID = "0FA4E001"
        const val ADDRESS = "02:00:00:00:00:01"

        val COMMANDS = listOf("?", "GET_SETTINGS", "START", "STOP")

        /** 130 Hz and 14 bits, as the sensor lists its settings. */
        val SETTINGS = byteArrayOf(0, 1, 130.toByte(), 0, 1, 1, 14, 0)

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
    }
}
