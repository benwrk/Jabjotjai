package com.benwrk.jabjotjai.capture

import android.os.SystemClock
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawStreams
import com.polar.androidcommunications.api.ble.model.DisInfo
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.time.Duration.Companion.milliseconds

/**
 * A reference file's frames, oldest first, with when each arrived on the test phone, and for each
 * stream the settings the sensor had [available] there and the ones [selected].
 */
class ReferenceFrames(
    val ecg: List<EcgRecord>,
    val acc: List<AccRecord>,
    val hr: List<HrRecord>,
    val available: Map<String, Map<String, List<Int>>>,
    val selected: Map<String, Map<String, Int>>,
) {
    companion object {
        /** Reads a raw file's [lines] with the app's own decoders, which upgrade an older schema's records. */
        fun read(lines: Sequence<String>): ReferenceFrames {
            val iterator = lines.iterator()
            val decode = RawDecoders.forHeaderLine(iterator.next(), "the reference file")
            val ecg = mutableListOf<EcgRecord>()
            val acc = mutableListOf<AccRecord>()
            val hr = mutableListOf<HrRecord>()
            val available = mutableMapOf<String, Map<String, List<Int>>>()
            val selected = mutableMapOf<String, Map<String, Int>>()
            for (line in iterator) {
                if (line.isBlank()) continue
                when (val record = (decode(line) as? RawLine.Record)?.record) {
                    is EcgRecord -> ecg += record
                    is AccRecord -> acc += record
                    is HrRecord -> hr += record
                    is EventRecord -> if (record.event == RawEvents.SETTINGS) {
                        val stream = requireNotNull(record.stream)
                        available[stream] = requireNotNull(record.available)
                        selected[stream] = requireNotNull(record.selected)
                    }

                    else -> Unit
                }
            }
            require(ecg.isNotEmpty() && acc.isNotEmpty() && hr.isNotEmpty()) { "the reference file lacks frames of some stream" }
            require(RawStreams.ECG in selected && RawStreams.ACC in selected) { "the reference file lacks a stream's settings" }
            return ReferenceFrames(ecg, acc, hr, available, selected)
        }
    }
}

/**
 * A Polar H10 for the tests that need one (decision `0021`). It replays [reference]'s frames at the
 * pace they arrived on the test phone, over and over, and tells the app's callback what the SDK told
 * it there: connecting and connected, on the main thread as the SDK does ([announceConnection]), its
 * features ready, battery and device information. A test can
 * make it [dropOut] and [comeBack], or [fail] a stream. Its clock keeps running while it is away, as
 * the H10's did when Bluetooth was switched off on the test phone: in raw file
 * `20261128T121407Z-ea1f` (2026-11-28), the ECG gap spans 12.23 s of sensor time and 12.79 s of
 * receive time. Or it starts again from its default on cue, as an H10's does when the sensor shuts
 * down ([restartClock]).
 *
 * A test that compares what the app wrote with exactly what arrived calls [keepSentFrames] before it
 * starts recording, and reads the frames sent since in [sentEcg], [sentAcc] and [sentHr]. Otherwise
 * none is kept: the fake sensor runs in the app's process, so every frame it keeps counts against the
 * app's heap, and a recording kept whole filled a one-core emulator's 192 MiB after 4 h 57 min
 * (decision `0119`, Evidence).
 *
 * It answers only to the address it advertises, as a sensor paired at two addresses does (decision
 * `0007`), offers each stream the settings the H10 offered there, and keeps the ones the app started
 * it with, in [startedWith].
 */
class FakeSensor(private val reference: ReferenceFrames) : SensorApi {

    val deviceId = "0FA4E001"
    val address = "02:00:00:00:00:01"
    val name = "Polar H10 $deviceId"

    /** Guards [keeping] and the frames kept, so no frame is added once [dropSentFrames] has dropped them. */
    private val sentLock = Any()

    /** Whether frames sent are kept: from [keepSentFrames] until [dropSentFrames]. */
    private var keeping = false

    private val keptEcg = mutableListOf<PolarEcgData>()
    private val keptAcc = mutableListOf<PolarAccelerometerData>()
    private val keptHr = mutableListOf<PolarHrData>()

    /** The ECG frames sent since [keepSentFrames], oldest first; none without it. */
    val sentEcg: List<PolarEcgData> get() = synchronized(sentLock) { keptEcg.toList() }

    /** The accelerometer frames sent since [keepSentFrames], oldest first; none without it. */
    val sentAcc: List<PolarAccelerometerData> get() = synchronized(sentLock) { keptAcc.toList() }

    /** The heart-rate frames sent since [keepSentFrames], oldest first; none without it. */
    val sentHr: List<PolarHrData> get() = synchronized(sentLock) { keptHr.toList() }

    /**
     * Keeps every frame sent from now on, until [dropSentFrames], and drops any kept before. A test
     * calls it before it starts recording, so what it keeps begins with the recording's first frame.
     */
    fun keepSentFrames() {
        synchronized(sentLock) {
            dropKept()
            keeping = true
        }
    }

    /** Stops keeping frames and drops those kept, as a test that called [keepSentFrames] ends. */
    fun dropSentFrames() {
        synchronized(sentLock) {
            keeping = false
            dropKept()
        }
    }

    private fun dropKept() {
        keptEcg.clear()
        keptAcc.clear()
        keptHr.clear()
    }

    private fun <F> keep(kept: MutableList<F>, frame: F) {
        synchronized(sentLock) { if (keeping) kept += frame }
    }

    private val info = PolarDeviceInfo(
        deviceId,
        address,
        RSSI_DBM,
        name,
        isConnectable = true,
        hasHeartRateService = true,
        hasFileSystemService = false,
        hasSAGRFCFileSystem = false,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var callback: PolarBleApiCallbackProvider? = null

    /** Counts connections, so a stream started on an earlier one stops. */
    @Volatile
    private var connection = 0

    @Volatile
    private var connected = false

    /**
     * Streams held quiet by [hold]: each frame that falls due while its stream is held is skipped,
     * as a stream that stops delivering while the connection stays up. Frames skipped are lost.
     */
    private val held: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** How long disconnecting keeps its caller waiting, which draws out a segment's ending as much. */
    @Volatile
    var disconnectMs = 0L

    /** Streams that fail as their next frame falls due (see [fail]). */
    private val failing: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** The settings each stream was last started with, named as the raw file names them. */
    val startedWith: MutableMap<String, Map<String, Int>> = Collections.synchronizedMap(mutableMapOf())

    /** When replaying began, on the device's monotonic clock; the reference's first frame is due then. */
    @Volatile
    private var replayStartNs = 0L

    private val firstNs = minOf(reference.ecg.first().monoNs, reference.acc.first().monoNs, reference.hr.first().monoNs)

    /** How long one pass of the reference lasts before it repeats, from its first frame to a pause after its last. */
    private val loopNs = maxOf(reference.ecg.last().monoNs, reference.acc.last().monoNs, reference.hr.last().monoNs) - firstNs + LOOP_PAUSE_NS

    /**
     * How far the sensor's clock reads ahead of the reference's receive times: the most that a
     * reference frame's last sample time exceeds its receive time by, as if that frame, the one that
     * came through quickest, arrived the moment its last sample was taken. So no sample is sent timed
     * later than the clock reads as it is sent.
     */
    private val leadNs = maxOf(reference.ecg.maxOf { it.tNs.last() - it.monoNs }, reference.acc.maxOf { it.tNs.last() - it.monoNs })

    /** How far [restartClock] has set the sensor's clock back, all told: every sample is timed that much earlier. */
    @Volatile
    private var clockSetBackNs = 0L

    override fun setApiCallback(callback: PolarBleApiCallbackProvider) {
        this.callback = callback
    }

    override fun connectToDevice(identifier: String) {
        requireAddress(identifier)
        scope.launch { announceConnection() }
    }

    override fun disconnectFromDevice(identifier: String) {
        requireAddress(identifier)
        Thread.sleep(disconnectMs)
        connected = false
        reportDisconnection()
    }

    /**
     * Every identifier the app named the sensor by. The app lets out no failure of a request to
     * connect again or to disconnect, so a wrong identifier is caught by a test reading this, not by
     * the failure [requireAddress] throws.
     */
    val askedFor: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private fun requireAddress(identifier: String) {
        askedFor += identifier
        require(identifier == address) { "asked for $identifier; the fake sensor is at $address" }
    }

    override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting {
        requireAddress(identifier)
        val stream = when (feature) {
            PolarDeviceDataType.ECG -> RawStreams.ECG
            PolarDeviceDataType.ACC -> RawStreams.ACC
            else -> throw IllegalArgumentException("the fake sensor has no $feature stream")
        }
        return offering(reference.available.getValue(stream).map { (name, values) -> settingType(name) to values.toSet() })
    }

    /**
     * A setting with several values to choose from, as the SDK makes from the sensor's answer. Its
     * constructor is internal to the SDK's own Kotlin, and public in its bytecode (SDK 9.0.0).
     */
    private fun offering(values: List<Pair<SettingType, Set<Int>>>): PolarSensorSetting =
        PolarSensorSetting::class.java.getConstructor(List::class.java).newInstance(values)

    private fun started(stream: String, identifier: String, sensorSetting: PolarSensorSetting) {
        requireAddress(identifier)
        startedWith[stream] = reference.available.getValue(stream).keys.associateWith { sensorSetting.settings.getValue(settingType(it)).single() }
    }

    override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> {
        started(RawStreams.ECG, identifier, sensorSetting)
        return replay(RawStreams.ECG, reference.ecg, EcgRecord::monoNs) { frame, shiftNs ->
            PolarEcgData(frame.tNs.indices.map { EcgSample(frame.tNs[it] + shiftNs, frame.uV[it]) }).also { keep(keptEcg, it) }
        }
    }

    override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> {
        started(RawStreams.ACC, identifier, sensorSetting)
        return replay(RawStreams.ACC, reference.acc, AccRecord::monoNs) { frame, shiftNs ->
            PolarAccelerometerData(
                frame.tNs.indices.map {
                    PolarAccelerometerData.PolarAccelerometerDataSample(frame.tNs[it] + shiftNs, frame.xMg[it], frame.yMg[it], frame.zMg[it])
                },
            ).also { keep(keptAcc, it) }
        }
    }

    override fun startHrStreaming(identifier: String): Flow<PolarHrData> {
        requireAddress(identifier)
        return replay(RawStreams.HR, reference.hr, HrRecord::monoNs) { frame, _ ->
            PolarHrData(
                listOf(
                    PolarHrData.PolarHrSample(
                        frame.bpm,
                        frame.correctedBpm,
                        frame.ppgQuality,
                        frame.rr1024,
                        frame.rrMs,
                        frame.rrAvailable,
                        frame.contact,
                        frame.contactSupported,
                    ),
                ),
            ).also { keep(keptHr, it) }
        }
    }

    /** How many scans have looked for it. */
    var searches = 0
        private set

    /**
     * Reported twice, as a sensor in range is heard again and again during a scan: the picker lists one
     * from its second report (`HeardSensors`).
     */
    override fun searchForDevice(): Flow<PolarDeviceInfo> = flowOf(info, info).onStart { searches++ }

    /**
     * Drops out, as when the device's Bluetooth is switched off: the app is told the sensor
     * disconnected, and nothing more is sent until [comeBack].
     */
    fun dropOut() {
        connected = false
        reportDisconnection()
    }

    /** Connects again after [dropOut], each stream carrying on from where the sensor's clock has got to. */
    fun comeBack() {
        scope.launch { announceConnection() }
    }

    /**
     * Switches the device's Bluetooth off as the SDK reports it, the power first and then the sensor's
     * disconnection, as in `raw-reference/2.1/20261130T160236Z-f075.jsonl`; nothing more is sent
     * until [bluetoothOn].
     */
    fun bluetoothOff() {
        callback?.blePowerStateChanged(false)
        dropOut()
    }

    /** Switches it on again: the power, then the sensor connects. */
    fun bluetoothOn() {
        callback?.blePowerStateChanged(true)
        comeBack()
    }

    /** Stops sending [stream], one of `RawStreams`, while staying connected, until [release]. */
    fun hold(stream: String) {
        held += stream
    }

    /** Sends [stream] again after [hold], from the frame now due. */
    fun release(stream: String) {
        held -= stream
    }

    /**
     * Fails [stream] as its next frame falls due, while staying connected. Failing ECG and the
     * accelerometer before [dropOut] gives the order the first dropout in
     * `raw-reference/2.1/20261130T160236Z-f075.jsonl` came in; [dropOut] alone gives the second's.
     */
    fun fail(stream: String) {
        failing += stream
    }

    /**
     * Starts the sensor's clock again from its default, [CLOCK_DEFAULT_NS], as an H10's does whenever
     * the sensor shuts down (`docs/raw-format.md`, "Three clocks"): from now on each sample is timed
     * by how long after this it was taken, counted on from the default. An H10 shuts down only once it
     * is off the strap and has no connection, so a test calls this after [dropOut], as when the strap
     * is taken off long enough, and a second or more before [comeBack]: replaying the reference, a
     * frame's first sample is timed up to 0.65 s before the clock reads as the frame is sent, and a
     * sensor sends nothing it took before it started. Or before a recording starts, as for a sensor
     * just put on.
     */
    fun restartClock() {
        check(!connected) { "an H10 shuts down only once it has no connection" }
        val nowNs = SystemClock.elapsedRealtimeNanos()
        if (replayStartNs == 0L) replayStartNs = nowNs
        clockSetBackNs += clockNs(nowNs) - CLOCK_DEFAULT_NS
    }

    /** What the sensor's clock reads at [monoNs] on the device's monotonic clock, once replaying has begun. */
    private fun clockNs(monoNs: Long): Long = monoNs - replayStartNs + firstNs + leadNs - clockSetBackNs

    /**
     * Connecting and connected are told on the main thread, and what starts the streams only once
     * connected has returned there, as SDK 9.0.0 does: its state monitor calls `deviceConnecting` and
     * `deviceConnected` each in `withContext(Dispatchers.Main)`, and sets the device up only after
     * (`BDBleApiImpl.startDevicesStateMonitor`, read from its bytecode on 2026-12-09). So a main thread held
     * up holds up connecting as much. The disconnection is still told at once, before the streams end
     * ([reportDisconnection]), though on the test phone the ECG and accelerometer streams ended with an
     * error 17 to 18 ms before the disconnection was told, when Bluetooth was switched off (raw file
     * `20261128T121407Z-ea1f`, 2026-11-28): told in that order, a dropout's reason depends on which comes
     * first.
     */
    private suspend fun announceConnection() {
        val callback = callback ?: return
        withContext(Dispatchers.Main) { callback.deviceConnecting(info) }
        delay(CONNECT_DELAY_MS.milliseconds)
        if (replayStartNs == 0L) replayStartNs = SystemClock.elapsedRealtimeNanos()
        connection++
        connected = true
        withContext(Dispatchers.Main) { callback.deviceConnected(info) }
        callback.bleSdkFeatureReady(deviceId, PolarBleSdkFeature.FEATURE_HR)
        callback.bleSdkFeatureReady(deviceId, PolarBleSdkFeature.FEATURE_DEVICE_INFO)
        callback.bleSdkFeatureReady(deviceId, PolarBleSdkFeature.FEATURE_BATTERY_INFO)
        callback.bleSdkFeatureReady(deviceId, PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING)
        callback.batteryLevelReceived(deviceId, BATTERY_PERCENTAGE)
        callback.disInformationReceived(deviceId, DisInfo(DEVICE_INFO_KEY, deviceId))
    }

    /** Both disconnect overloads, as the SDK calls both (see `PolarH10Link`'s callback); the older one is deprecated. */
    @Suppress("DEPRECATION")
    private fun reportDisconnection() {
        val callback = callback ?: return
        callback.deviceDisconnected(info)
        (callback as? PolarBleApiCallback)?.deviceDisconnected(
            info,
            PolarBleDisconnectInfo(PolarBleDisconnectReason.CONNECTION_LOST, PolarBleRecoveryAction.NONE, null, null),
        )
    }

    /**
     * How long the replay has gone on since its last silence ended, the pause between one pass of
     * the reference and the next; nothing sent during that pause, a sweep shows it as a hole.
     */
    fun sinceLoopPauseNs(): Long = (SystemClock.elapsedRealtimeNanos() - replayStartNs).mod(loopNs)

    /** How long a pass lasts with its pause: frames are sent for this less [LOOP_PAUSE_NS]. */
    val passNs: Long get() = loopNs

    /**
     * [frames] sent at the pace they arrived, from the one due now, each made with the shift that
     * keeps the sensor's clock running on from pass to pass, less how far [restartClock] has set it
     * back. It fails once the connection it started on has gone, as the SDK's streams did when the
     * connection dropped.
     */
    private fun <F, T> replay(stream: String, frames: List<F>, monoNs: (F) -> Long, toSdk: (frame: F, shiftNs: Long) -> T): Flow<T> = flow {
        val startedOn = connection
        val elapsedNs = SystemClock.elapsedRealtimeNanos() - replayStartNs
        var pass = elapsedNs / loopNs
        var index = frames.indexOfFirst { monoNs(it) - firstNs >= elapsedNs - pass * loopNs }
        if (index < 0) {
            index = 0
            pass++
        }
        while (true) {
            val frame = frames[index]
            val dueNs = replayStartNs + (monoNs(frame) - firstNs) + pass * loopNs
            val waitMs = (dueNs - SystemClock.elapsedRealtimeNanos()) / 1_000_000
            if (waitMs > 0) delay(waitMs.milliseconds)
            check(connected && connection == startedOn) { "the fake sensor's connection has gone" }
            check(!failing.remove(stream)) { "the fake sensor's $stream stream was made to fail" }
            if (stream !in held) emit(toSdk(frame, pass * loopNs - clockSetBackNs))
            if (++index == frames.size) {
                index = 0
                pass++
            }
        }
    }

    private fun settingType(name: String): SettingType = when (name) {
        "rate_hz" -> SettingType.SAMPLE_RATE
        "bits" -> SettingType.RESOLUTION
        "range_g", "range" -> SettingType.RANGE
        "channels" -> SettingType.CHANNELS
        else -> throw IllegalArgumentException("unknown stream setting $name")
    }

    companion object {
        /**
         * An H10's clock as it starts when its time has not been set, 2019-01-01T00:00:00Z, in
         * nanoseconds since the SDK's epoch, 2000-01-01T00:00:00Z (`docs/raw-format.md`, "Three clocks").
         */
        const val CLOCK_DEFAULT_NS = 599_616_000_000_000_000L

        private const val RSSI_DBM = -50
        private const val CONNECT_DELAY_MS = 200L
        private const val BATTERY_PERCENTAGE = 90
        private const val DEVICE_INFO_KEY = "SYSTEM_ID_HEX"
        private const val LOOP_PAUSE_NS = 1_000_000_000L
    }
}
