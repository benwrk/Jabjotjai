package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawWriter
import com.polar.androidcommunications.api.ble.model.BleDeviceSession
import com.polar.androidcommunications.api.ble.model.BleDeviceSession.DeviceSessionState
import com.polar.androidcommunications.api.ble.model.advertisement.BleAdvertisementContent
import com.polar.androidcommunications.enpoints.ble.bluedroid.host.BDDeviceSessionImpl
import com.polar.androidcommunications.enpoints.ble.bluedroid.host.connection.ConnectionHandler
import com.polar.androidcommunications.enpoints.ble.bluedroid.host.connection.ConnectionHandlerObserver
import com.polar.androidcommunications.enpoints.ble.bluedroid.host.connection.ConnectionInterface
import com.polar.androidcommunications.enpoints.ble.bluedroid.host.connection.ScannerInterface
import com.polar.sdk.api.PolarBleApi.PolarBleSdkFeature
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.PolarBleDisconnectInfo
import com.polar.sdk.api.PolarBleDisconnectReason
import com.polar.sdk.api.PolarBleRecoveryAction
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.atomic.AtomicInteger

/**
 * That a recording goes on trying to connect for as long as it runs (decision `0057`). Connecting is
 * decided by the Polar SDK's own [ConnectionHandler] (9.0.0, the class the app ships), so these also
 * fail if an SDK upgrade gives up where [PolarH10Link] expects it to go on. Only two things are stood
 * in for: Android's Bluetooth beneath it, and the code above it that turns its states into callbacks.
 *
 * Time is simulated, in the SDK too, so the times below are the sensor's and the app's. It passes only
 * as a test lets it (see [pass]), and whatever falls due then runs on the test's own thread, one task
 * at a time, in the order it fell due: what a test sees depends on the code, not on how busy the
 * machine is. Run on real time sped up, a busy machine slipped each step by its scheduling delays
 * times the speed-up, and failed the tests that time a connection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KeepsConnectingTest {

    @get:Rule
    val temp = TemporaryFolder()

    /**
     * The simulated time, and what falls due when. A dispatcher made on it runs nothing itself: it hands
     * each task, and each `delay`, to the scheduler, which runs them as [pass] lets time pass.
     */
    private val time = TestCoroutineScheduler()

    /**
     * What the link's own coroutines on [scope] failed with, checked after each test: with no handler, a
     * failure would only be printed, and the test pass.
     */
    private val failures: MutableList<Throwable> = CopyOnWriteArrayList()
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(time, "test-capture") + CoroutineExceptionHandler { _, e -> failures += e })

    /** Where the link takes the streams' frames: a thread of its own in the app, on the simulated time here. */
    private val intake = StandardTestDispatcher(time, "test-intake")

    /** The device's clocks, reading the simulated time. */
    private val clock = object : DeviceClock {
        override fun wallMs(): Long = time.currentTime
        override fun monoNs(): Long = time.currentTime * 1_000_000
    }

    private var sensor: SdkSensor? = null

    @After
    fun shutDown() {
        sensor?.shutDown()
        scope.cancel()
        assertEquals("what the link's coroutines failed with", emptyList<Throwable>(), failures.toList())
    }

    /**
     * AOSP gives an attempt 30 s (`DIRECT_CONNECT_TIMEOUT`, connection_manager.cc, android16-release),
     * as long as the SDK does, which reports Android's answer 500 ms late and so gives up first.
     */
    @Test
    fun aSensorSwitchedOnLaterIsConnectedWhereAndroidGivesUpAfter30Seconds() = aSensorSwitchedOnLaterIsConnected(androidGivesUpAfterMs = 30_000)

    /** As on the test phone: the SDK parks its session, and Android waits for the sensor with no limit. */
    @Test
    fun aSensorSwitchedOnLaterIsConnectedWhereAndroidGivesUpAfter10Seconds() = aSensorSwitchedOnLaterIsConnected(androidGivesUpAfterMs = 10_000)

    private fun aSensorSwitchedOnLaterIsConnected(androidGivesUpAfterMs: Long) {
        val sensor = sensor(androidGivesUpAfterMs)
        val recording = Recording("segment.jsonl", sensor)
        recording.start()
        waitUntil("the SDK to try to connect") { sensor.session.sessionState == DeviceSessionState.SESSION_OPENING }
        pass(THREE_MINUTES_MS)
        assertEquals("connected to a sensor that was off", 0, recording.count(RawEvents.CONNECTED))
        if (androidGivesUpAfterMs >= 30_000) {
            // Asked again 1 s after each time the SDK closes its session at 30 s, where asking only every
            // 60 s would leave the sensor untried for half of each 90. Told by how soon each close is
            // followed by an ask.
            val closes = sensor.closes.toList()
            val asked = sensor.askedAtMs.toList()
            assertTrue("the SDK closed its session ${closes.size} times in three minutes: ${recording.told()}", closes.size >= 3)
            // The last may have come too near the end to be followed yet.
            for (close in closes.dropLast(1)) {
                val afterMs = asked.getOrNull(close.asksBefore)?.let { it - close.atMs }
                val told = "asked again ${afterMs ?: "never"} ms after the SDK closed its session: ${recording.told()}"
                assertTrue(told, afterMs != null && afterMs <= ASKED_AGAIN_WITHIN_MS)
            }
        }
        sensor.switchOn()
        waitUntil("the sensor to be connected", recording::told) { recording.count(RawEvents.CONNECTED) == 1 }
        recording.stop()
    }

    /**
     * At the edge of reach the link comes up, but reading the sensor's services fails: the SDK closes
     * its session.
     */
    @Test
    fun aReconnectionWhoseServiceDiscoveryFailsIsTriedAgain() {
        val sensor = sensor()
        val recording = connectedRecording(sensor)
        sensor.discoveriesToFail.set(3)
        sensor.dropOut()
        sensor.switchOn()
        waitUntil("the sensor to be connected again", recording::told) { recording.count(RawEvents.CONNECTED) == 2 }
        assertEquals("the discoveries that were to fail did not", 0, sensor.discoveriesToFail.get())
        recording.stop()
    }

    /** The SDK blames the pairing for a disconnection the device's own side made, and closes its session. */
    @Test
    fun aConnectionLostToWhatTheSdkTakesForThePairingIsTriedAgainAtOnce() {
        val sensor = sensor()
        val recording = connectedRecording(sensor)
        val lostNs = clock.monoNs()
        sensor.dropOut(BleDeviceSession.DisconnectReason.PAIRING_NEGOTIATION_FAILED)
        assertEquals(DeviceSessionState.SESSION_CLOSED, sensor.session.sessionState)
        sensor.switchOn()
        waitUntil("the sensor to be connected again", recording::told) { recording.count(RawEvents.CONNECTED) == 2 }
        val awayMs = (clock.monoNs() - lostNs) / 1_000_000
        assertTrue("it took $awayMs ms, as if the SDK were still waiting for the sensor", awayMs < 45_000)
        recording.stop()
    }

    /** The SDK does nothing when asked to connect while it is still closing the last recording's session. */
    @Test
    fun aRecordingStartedWhileTheLastOneIsStillDisconnectingConnects() {
        val sensor = sensor()
        sensor.disconnectingTakesMs = 10_000
        connectedRecording(sensor).stop()
        val second = Recording("second.jsonl", sensor)
        second.start()
        assertEquals(DeviceSessionState.SESSION_CLOSING, sensor.session.sessionState)
        waitUntil("the second recording to connect", second::told) { second.count(RawEvents.CONNECTED) == 1 }
        second.stop()
    }

    /** After a connection is lost the SDK waits for the sensor with no limit, and asking it again would end that wait. */
    @Test
    fun aLostConnectionIsFirstLeftToTheSdk() {
        val sensor = sensor()
        val recording = connectedRecording(sensor)
        sensor.dropOut()
        pass(20_000)
        sensor.switchOn()
        waitUntil("the sensor to be connected again", recording::told) { recording.count(RawEvents.CONNECTED) == 2 }
        assertEquals("the SDK was not left to reconnect by itself", 1, sensor.asked.get())
        recording.stop()
    }

    /** The app disconnects a sensor whose streaming the SDK found unavailable, so it connects it again, at once. */
    @Test
    fun aSensorDisconnectedForItsStreamingIsConnectedAgainAtOnce() {
        val sensor = sensor()
        val recording = connectedRecording(sensor)
        val foundNs = clock.monoNs()
        sensor.streamingUnavailable()
        waitUntil("the sensor to be connected again", recording::told) { recording.count(RawEvents.CONNECTED) == 2 }
        val awayMs = (clock.monoNs() - foundNs) / 1_000_000
        assertTrue("it took $awayMs ms, as if the SDK were still waiting for the sensor", awayMs < 45_000)
        recording.stop()
    }

    /**
     * The SDK looks twice as the sensor connects, and the second look can find streaming available
     * where the first did not; a look that finds it unavailable once ECG is streaming is outdated. The
     * sensor is disconnected only for streaming that stays unavailable.
     */
    @Test
    fun streamingFoundAvailableOnTheSecondLookKeepsTheConnection() {
        val sensor = sensor()
        val recording = connectedRecording(sensor)
        sensor.streamingUnavailable()
        sensor.streamingReady()
        sensor.streamingUnavailable()
        pass(30_000)
        assertEquals("disconnected though streaming was found available: ${recording.told()}", 0, sensor.disconnects.get())
        assertEquals("ECG and the accelerometer written as failed", 2, recording.count(RawEvents.STREAM_ERROR))
        recording.stop()
    }

    /** Each disconnection costs heart rate, so a sensor whose streaming stays unavailable is disconnected less and less often. */
    @Test
    fun streamingThatStaysUnavailableIsLookedForLessAndLessOften() {
        val sensor = sensor()
        sensor.streamingUnavailableOnEveryConnection = true
        val recording = connectedRecording(sensor)
        // The five pauses take 135 s, and each connection a few seconds more.
        pass(FOUR_MINUTES_MS)
        recording.assertDisconnectedAfterThePauses()
        recording.stop()
    }

    /**
     * A stream that fails is got back by connecting the sensor again (decision `0080`), and each
     * disconnection costs every other stream, so one that fails on every connection is connected
     * again less and less often.
     */
    @Test
    fun aStreamThatFailsOnEveryConnectionIsConnectedAgainLessAndLessOften() {
        val sensor = sensor()
        sensor.heartRateFailsOnEveryConnection = true
        val recording = connectedRecording(sensor)
        pass(FOUR_MINUTES_MS)
        recording.assertDisconnectedAfterThePauses()
        val connections = recording.count(RawEvents.CONNECTED)
        // The last may not have been followed by its connection yet.
        val disconnects = sensor.disconnects.get()
        assertTrue("the link disconnected $disconnects times for $connections connections", disconnects in connections - 1..connections)
        recording.stop()
    }

    /** Asking after the recording has stopped would connect the sensor again with nothing recording it. */
    @Test
    fun aStoppedRecordingNoLongerAsksToConnect() {
        val sensor = sensor()
        val recording = Recording("segment.jsonl", sensor)
        recording.start()
        waitUntil("the SDK to try to connect") { sensor.session.sessionState == DeviceSessionState.SESSION_OPENING }
        recording.stop()
        val asked = sensor.asked.get()
        pass(THREE_MINUTES_MS)
        assertEquals(asked, sensor.asked.get())
        assertEquals(DeviceSessionState.SESSION_CLOSED, sensor.session.sessionState)
    }

    private fun sensor(androidGivesUpAfterMs: Long = 30_000) = SdkSensor(time, androidGivesUpAfterMs).also { sensor = it }

    /** A recording whose [sensor] is worn and connected. */
    private fun connectedRecording(sensor: SdkSensor): Recording {
        sensor.switchOn()
        val recording = Recording("segment.jsonl", sensor)
        recording.start()
        waitUntil("the sensor to be connected", recording::told) { recording.count(RawEvents.CONNECTED) == 1 }
        return recording
    }

    private inner class Recording(name: String, private val sensor: SdkSensor) {
        private val file = File(temp.root, name)
        private val writer = RawWriter.createWithSync(file, clock::monoNs, RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {})
        private val link = PolarH10Link(sensor, DEVICE_ID, ADDRESS, SegmentCapture(writer), clock, scope, intake)

        fun start() = runOnCaptureThread { link.connect() }

        /** Stops the link, and checks that it named the sensor only by its address throughout. */
        fun stop() {
            runOnCaptureThread { link.stop("test") }
            assertEquals("what the sensor was asked for by", setOf(ADDRESS), sensor.askedFor.toSet())
        }

        private fun events(): List<String> = file.readLines().filter { it.isNotBlank() }
            .mapNotNull { ((RawCodec.decode(it) as? RawLine.Record)?.record as? EventRecord)?.event }

        fun count(event: String): Int = events().count { it == event }

        /**
         * Each connection is ended by the link 5, 10, 20, 40 and then 60 s after it came up (decision
         * `0098`), give or take the moment the stream fails in it: pauses that grew four times each time,
         * 5, 20 and 60 s, or that did not grow, fail this.
         */
        fun assertDisconnectedAfterThePauses() {
            val timed = file.readLines().filter { it.isNotBlank() }.mapNotNull { (RawCodec.decode(it) as? RawLine.Record)?.record as? EventRecord }
            val lasted = timed.withIndex().filter { it.value.event == RawEvents.CONNECTED }.mapNotNull { (i, connected) ->
                timed.drop(i + 1).firstOrNull { it.event == RawEvents.DISCONNECTED }?.let { (it.monoNs - connected.monoNs) / 1_000_000 }
            }
            val pauses = listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L)
            assertTrue("${lasted.size} connections ended in four minutes, lasting $lasted ms: ${told()}", lasted.size >= pauses.size)
            for ((pauseMs, lastedMs) in pauses.zip(lasted)) {
                assertTrue(
                    "connections lasted $lasted ms, where each should last its pause, $pauses, and at most 3 s more",
                    lastedMs in pauseMs..pauseMs + 3_000,
                )
            }
        }

        fun told(): String =
            "the SDK's session is ${sensor.session.sessionState}, it was asked to connect ${sensor.asked.get()} time(s), and the file has ${events()}"
    }

    /** Lets [ms] pass, running what falls due meanwhile and then. */
    private fun pass(ms: Long) {
        time.advanceTimeBy(ms)
        time.runCurrent()
    }

    /** Lets time pass until [condition] holds, looking every [LOOK_EVERY_MS], for up to three minutes; fails with [told] without it. */
    private fun waitUntil(what: String, told: () -> String = { "" }, condition: () -> Boolean) {
        val deadlineMs = time.currentTime + THREE_MINUTES_MS
        time.runCurrent()
        while (!condition()) {
            if (time.currentTime >= deadlineMs) throw AssertionError("waited three minutes for $what: ${told()}")
            pass(LOOK_EVERY_MS)
        }
    }

    /**
     * Runs [block] on the capture thread, as the app does, lets time pass until it has finished, and
     * throws what it threw, as calling it there would.
     */
    private fun runOnCaptureThread(block: suspend () -> Unit) {
        val running = scope.async { block() }
        waitUntil("the capture thread to finish") { running.isCompleted }
        running.getCompletionExceptionOrNull()?.let { throw it }
    }

    /** The SDK's connection handling over a simulated radio, both on [time]. */
    private class SdkSensor(private val time: TestCoroutineScheduler, private val androidGivesUpAfterMs: Long) : SensorApi {
        private val radio = CoroutineScope(SupervisorJob() + StandardTestDispatcher(time, "test-radio"))
        private val sdkScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(time, "test-sdk"))

        @Volatile
        private var callback: PolarBleApiCallback? = null

        /** Whether the sensor is worn, and so within reach. */
        @Volatile
        private var on = false

        /** The attempts Android has been asked for and has not yet answered: a direct one by its number, or one with no limit. */
        @Volatile
        private var direct = 0

        @Volatile
        private var background = false

        /** How many of the next connections come up without the sensor's services being read. */
        val discoveriesToFail = AtomicInteger()

        @Volatile
        var disconnectingTakesMs = 50L

        /** How often the app has asked the SDK to connect, and to disconnect. */
        val asked = AtomicInteger()
        val disconnects = AtomicInteger()

        /** When, in ms of [time], the app asked the SDK to connect. */
        val askedAtMs: MutableList<Long> = CopyOnWriteArrayList()

        /** Each time the SDK closed its session. */
        val closes: MutableList<Close> = CopyOnWriteArrayList()

        /**
         * Every identifier the app named the sensor by. The link lets out no failure of a request to
         * connect or disconnect, so the identifiers are kept rather than refused.
         */
        val askedFor: MutableSet<String> = CopyOnWriteArraySet()

        /** Whether the SDK finds ECG and the accelerometer unable to stream on every connection. */
        @Volatile
        var streamingUnavailableOnEveryConnection = false

        /** Whether the heart rate is reported ready on every connection, and fails as soon as it is started. */
        @Volatile
        var heartRateFailsOnEveryConnection = false
        val session: BDDeviceSessionImpl = sessionWithoutAndroid()

        private val android = object : ConnectionInterface {
            private var attempts = 0

            override fun connectDevice(session: BDDeviceSessionImpl?) {
                val attempt = ++attempts
                direct = attempt
                if (on) later(300) { linkUp() }
                // The SDK's GattCallback hands the failed attempt on 500 ms after Android reports it. So
                // where Android gives an attempt as long as the SDK's own watchdog, the watchdog closes
                // the session first.
                later(androidGivesUpAfterMs + 500) {
                    if (direct == attempt) {
                        direct = 0
                        handler.deviceDisconnected(this@SdkSensor.session)
                    }
                }
            }

            override fun connectDeviceInBackground(session: BDDeviceSessionImpl?) {
                background = true
                if (on) later(300) { linkUp() }
            }

            override fun disconnectDevice(session: BDDeviceSessionImpl?) =
                later(disconnectingTakesMs) { handler.deviceDisconnected(this@SdkSensor.session) }

            override fun cancelDeviceConnection(session: BDDeviceSessionImpl?) {
                direct = 0
                background = false
            }

            override fun startServiceDiscovery(session: BDDeviceSessionImpl?): Boolean {
                // A discovery that fails has GattCallback.onServicesDiscovered disconnect.
                val fails = discoveriesToFail.getAndUpdate { (it - 1).coerceAtLeast(0) } > 0
                later(100) { if (fails) handler.disconnectDevice(this@SdkSensor.session) else handler.servicesDiscovered(this@SdkSensor.session) }
                return true
            }

            override fun setPhy(session: BDDeviceSessionImpl?) = later(50) { handler.phyUpdated(this@SdkSensor.session) }

            override fun readPhy(session: BDDeviceSessionImpl?) = Unit

            override fun setMtu(session: BDDeviceSessionImpl?): Boolean {
                later(50) { handler.mtuUpdated(this@SdkSensor.session) }
                return true
            }

            override val isPowered: Boolean = true
        }

        /** As `BDDeviceListenerImpl` and `BDBleApiImpl.startDevicesStateMonitor` pass a session's state on (SDK 9.0.0). */
        private val observer = object : ConnectionHandlerObserver {
            override fun deviceSessionStateChanged(session: BDDeviceSessionImpl) {
                val previous = session.previousState
                when (session.sessionState) {
                    DeviceSessionState.SESSION_OPENING -> callback?.deviceConnecting(SENSOR)
                    DeviceSessionState.SESSION_OPEN -> {
                        callback?.deviceConnected(SENSOR)
                        if (streamingUnavailableOnEveryConnection) streamingUnavailable()
                        if (heartRateFailsOnEveryConnection) callback?.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_HR)
                    }
                    DeviceSessionState.SESSION_OPEN_PARK -> if (previous == DeviceSessionState.SESSION_OPEN) disconnected(session)
                    DeviceSessionState.SESSION_CLOSED -> if (previous != DeviceSessionState.SESSION_CLOSED) {
                        closes += Close(atMs = time.currentTime, asksBefore = askedAtMs.size)
                        disconnected(session)
                    }
                    else -> Unit
                }
            }

            private fun disconnected(session: BDDeviceSessionImpl) {
                val reason = PolarBleDisconnectReason.valueOf(session.disconnectReason.name)
                callback?.deviceDisconnected(SENSOR, PolarBleDisconnectInfo(reason, PolarBleRecoveryAction.NONE, null, null))
            }

            override fun deviceConnected(session: BDDeviceSessionImpl) = Unit
            override fun deviceDisconnected(session: BDDeviceSessionImpl) = Unit
            override fun deviceConnectionCancelled(session: BDDeviceSessionImpl) = Unit
        }

        private val scanner = object : ScannerInterface {
            override fun connectionHandlerResumeScanning() = Unit
            override fun connectionHandlerRequestStopScanning() = Unit
        }

        private val handler: ConnectionHandler = ConnectionHandler(android, scanner, observer, sdkScope)

        private fun later(ms: Long, action: () -> Unit) {
            radio.launch {
                delay(ms)
                action()
            }
        }

        private fun linkUp() {
            if (direct == 0 && !background) return
            direct = 0
            background = false
            session.setReason(BleDeviceSession.DisconnectReason.UNKNOWN)
            handler.connectionInitialized(session)
        }

        /** The sensor is worn: any attempt still waiting reaches it. */
        fun switchOn() {
            on = true
            later(300) { linkUp() }
        }

        /** The connected sensor goes out of reach, for what the SDK takes as [reason]. */
        fun dropOut(reason: BleDeviceSession.DisconnectReason = BleDeviceSession.DisconnectReason.CONNECTION_LOST) {
            on = false
            session.setReason(reason)
            handler.deviceDisconnected(session)
        }

        /** The SDK reports that ECG and the accelerometer cannot stream on this connection. */
        fun streamingUnavailable() {
            callback?.bleSdkFeaturesReadiness(DEVICE_ID, emptyList(), listOf(PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING))
        }

        /** The SDK's other look finds that they can. */
        fun streamingReady() {
            callback?.bleSdkFeatureReady(DEVICE_ID, PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        }

        fun shutDown() {
            sdkScope.cancel()
            radio.cancel()
        }

        override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
            this.callback = callback as PolarBleApiCallback
        }

        /** `BDBleApiImpl.connectToDevice` opens a session only if it is closed or parked. */
        override fun connectToDevice(identifier: String) {
            askedFor += identifier
            asked.incrementAndGet()
            askedAtMs += time.currentTime
            val state = session.sessionState
            if (state == DeviceSessionState.SESSION_CLOSED || state == DeviceSessionState.SESSION_OPEN_PARK) handler.connectDevice(session, true)
        }

        override fun disconnectFromDevice(identifier: String) {
            askedFor += identifier
            disconnects.incrementAndGet()
            handler.disconnectDevice(session)
        }

        override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting {
            askedFor += identifier
            awaitCancellation()
        }
        override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> = flow { awaitCancellation() }
        override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> = flow { awaitCancellation() }
        override fun startHrStreaming(identifier: String): Flow<PolarHrData> = flow {
            if (heartRateFailsOnEveryConnection) throw IllegalStateException("the heart rate failed")
            awaitCancellation()
        }
        override fun searchForDevice(): Flow<PolarDeviceInfo> = flow { awaitCancellation() }
    }

    /** The SDK closed its session at [atMs], in ms of the simulated time, after the app had asked it to connect [asksBefore] times. */
    private data class Close(val atMs: Long, val asksBefore: Int)

    private companion object {
        const val THREE_MINUTES_MS = 3 * 60_000L
        const val FOUR_MINUTES_MS = 4 * 60_000L

        /** How often [waitUntil] looks: more finely than any test here times what it waits for. */
        const val LOOK_EVERY_MS = 100L

        /**
         * How soon after the SDK closes its session the app must ask again: the app's 1 s, and no more,
         * since time is simulated and nothing can stretch it, so a pause that grew fails this.
         */
        const val ASKED_AGAIN_WITHIN_MS = 1_000L
        const val DEVICE_ID = "0FA4E001"
        const val ADDRESS = "02:00:00:00:00:01"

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

        fun BDDeviceSessionImpl.setPrivate(declaringClass: Class<*>, field: String, value: Any) =
            declaringClass.getDeclaredField(field).apply { isAccessible = true }.set(this, value)

        fun BDDeviceSessionImpl.setReason(reason: BleDeviceSession.DisconnectReason) = setPrivate(BleDeviceSession::class.java, "disconnectReason", reason)

        /**
         * A closed session, as the SDK holds for a sensor it knows, made without its constructor,
         * which needs Android. Its Bluetooth device is the stand-in in `BluetoothDevice.kt`, as
         * Android's own throws in a JVM test.
         */
        fun sessionWithoutAndroid(): BDDeviceSessionImpl {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val session = unsafeClass.getMethod("allocateInstance", Class::class.java)
                .invoke(unsafe, BDDeviceSessionImpl::class.java) as BDDeviceSessionImpl
            session.setPrivate(
                BDDeviceSessionImpl::class.java,
                "bluetoothDevice",
                Class.forName("android.bluetooth.BluetoothDevice").getConstructor().newInstance(),
            )
            session.setPrivate(BDDeviceSessionImpl::class.java, "gattMutex", Any())
            session.setPrivate(BDDeviceSessionImpl::class.java, "attOperations", LinkedBlockingDeque<Any>())
            session.setPrivate(BleDeviceSession::class.java, "sessionState", DeviceSessionState.SESSION_CLOSED)
            session.setPrivate(BleDeviceSession::class.java, "previousState", DeviceSessionState.SESSION_CLOSED)
            session.setPrivate(BleDeviceSession::class.java, "advertisementContent", BleAdvertisementContent())
            session.setPrivate(BleDeviceSession::class.java, "connectionUuids", ArrayList<String>())
            session.setReason(BleDeviceSession.DisconnectReason.UNKNOWN)
            return session
        }
    }
}
