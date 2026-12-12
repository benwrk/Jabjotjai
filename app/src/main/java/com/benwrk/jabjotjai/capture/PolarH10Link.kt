package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Stamp
import com.polar.androidcommunications.api.ble.model.DisInfo
import com.polar.sdk.api.PolarBleApi.PolarBleSdkFeature
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.PolarBleDisconnectInfo
import com.polar.sdk.api.PolarBleDisconnectReason
import com.polar.sdk.api.model.EcgSample
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarHealthThermometerData
import com.polar.sdk.api.model.PolarSensorSetting
import com.polar.sdk.api.model.PolarSensorSetting.SettingType
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

/**
 * Connects to one H10 and turns everything the SDK reports into records in [segment]: connection
 * events, the sensor's information and battery as events, and the ECG, accelerometer and
 * heart-rate streams as frames, each stamped with the device's clocks when it arrives.
 *
 * Everything that touches the segment runs on [scope], which must be single-threaded, so the
 * segment sees one ordered sequence of calls. What the SDK reports is stamped before it is handed
 * over: a callback on the thread the SDK calls it on, a stream's frames on [intake] (see
 * [stampedOnArrival]).
 *
 * Every SDK call names the sensor by the Bluetooth [address] the scan saw it advertising from, not
 * by [deviceId], the SDK's name for the sensor's id. The SDK resolves a device id to the first of
 * its sessions with that id (`PolarServiceClientUtils.sessionByDeviceId`, SDK 9.0.0), and a device
 * that has bonded the same sensor at two addresses holds two such sessions; resolving to the stale
 * one leaves the connection pending for good (observed 2026-11-27 on a phone with two bonds for
 * one H10).
 */
class PolarH10Link(
    private val api: SensorApi,
    private val deviceId: String,
    private val address: String,
    private val segment: SegmentCapture,
    private val clock: DeviceClock,
    private val scope: CoroutineScope,
    private val intake: CoroutineDispatcher,
) {

    /**
     * A stream's collection, and the connection it was started on. Completing [closing] has it stop taking
     * frames from the SDK and write those it took (see [stampedOnArrival]).
     */
    private class RunningStream(val connection: Int, val job: Job, val closing: CompletableJob)

    private val streams = HashMap<String, RunningStream>()

    /** Counts the sensor's connections, so a stream started on an earlier one is known to be stale. */
    private var connection = 0
    private var stopped = false

    /** Whether the sensor is connected, as the SDK last reported. */
    private var connected = false

    /** When the SDK last reported trying to connect, on the device's monotonic clock; null if it has not. */
    private var attemptNs: Long? = null

    /** Asks the SDK to connect while the sensor is not connected (see [askAgain]). */
    private var asking: Job? = null

    fun connect() {
        api.setApiCallback(callback)
        api.connectToDevice(address)
        askAgain(ASK_EVERY_MS)
    }

    /**
     * Asks the SDK to connect after [pauseMs], then every [ASK_EVERY_MS], until the sensor is
     * connected or the recording stops (decision `0057`).
     *
     * Asking once is not enough: `connectToDevice` "does not wait at all. It assumes that device is
     * ready for connection" (Polar, polar-ble-sdk issue 812, read 2026-12-05). The SDK tries again by
     * itself only while its session is parked, as it is after a connection was lost. It closes the
     * session, and never tries it again, when an attempt reaches the SDK's own limit of 30 s, when
     * service discovery fails, and after a disconnection it blames on the pairing (`ConnectionHandler`
     * and `GattCallback`, SDK 9.0.0, read from its bytecode on 2026-12-05).
     */
    private fun askAgain(pauseMs: Long) {
        asking?.cancel()
        asking = scope.launch {
            delay(pauseMs.milliseconds)
            while (true) {
                try {
                    api.connectToDevice(address)
                } catch (_: Exception) {
                    // The file already says the sensor is not connected. Let out, this would end the
                    // recording, where the next ask may connect it.
                }
                delay(ASK_EVERY_MS.milliseconds)
            }
        }
    }

    /**
     * How long after a disconnection for [reason], reported at [now], to ask the SDK to connect again.
     *
     * Where the SDK has closed its session, that is at once, with attempts at least
     * [ATTEMPTS_APART_MS] apart. Where it has parked it, the SDK waits for the sensor by itself with no
     * limit, and an ask would end that wait for an attempt that has one, so it is left to wait for
     * [ASK_EVERY_MS].
     *
     * The SDK does not say which it did. It reports a disconnection from a session it then parks only
     * if the sensor was connected, and it closes a connected one only when it blames the pairing, which
     * it does for every disconnection the device's own side made, GATT status 22 (the classes that
     * [askAgain] names).
     */
    private fun pauseAfterDisconnection(now: Stamp, reason: PolarBleDisconnectReason): Long {
        val parked = connected && reason != PolarBleDisconnectReason.PAIRING_NEGOTIATION_FAILED &&
            reason != PolarBleDisconnectReason.PAIRING_INFORMATION_REMOVED
        if (parked) return ASK_EVERY_MS
        val sinceAttemptMs = attemptNs?.let { (now.monoNs - it) / 1_000_000 } ?: ATTEMPTS_APART_MS
        return (ATTEMPTS_APART_MS - sinceAttemptMs).coerceAtLeast(CLOSED_PAUSE_MS)
    }

    /**
     * Held while what the SDK reported is recorded, and by [stop], so that each is recorded whole and in
     * the order reported, though a disconnection waits for the streams to write what they took (see
     * [letGo]) and the capture thread runs other work meanwhile. "The mutex created is fair: lock is
     * granted in first come, first served order" (`Mutex`, kotlinx.coroutines 1.11.0 sources, read
     * 2026-12-12), and each report asks for it in the order it reached the capture thread.
     */
    private val reporting = Mutex()

    /** When each stream's latest frame arrived, on the device's monotonic clock, set on [intake]. */
    private val arrivedNs = ConcurrentHashMap<String, Long>()

    /** Since when each silent stream has been silent with another one delivering, on the device's monotonic clock. */
    private val silentAloneSinceNs = HashMap<String, Long>()

    /**
     * Records the streams that have fallen silent by [now] (see [SegmentCapture.checkSilence]), and takes
     * one that has then been silent for [MISSING_AFTER_NS] with another delivering all the while for
     * missing, to be got back by connecting the sensor again (see [reconnectFor]). Call it on [scope],
     * every second or so.
     *
     * A collection can be open and waiting while the sensor's notifications are off: the SDK switches
     * them off when any one collection of the heart rate ends, and has some of its own
     * (`BleHrClient.observeHrNotifications`, SDK 9.0.0, read from its bytecode on 2026-12-05). With
     * every stream silent the connection itself has stalled, as it has for 5 s with every frame then
     * arriving late (decision `0028`), and connecting again would lose those frames.
     */
    fun checkSilence(now: Stamp) {
        segment.checkSilence(now) { arrivedNs[it] }
        for (stream in streams.keys) {
            val alone = stream in segment.silentStreams && arrivedNs.any { (other, ns) -> other != stream && now.monoNs - ns < DELIVERING_NS }
            if (!alone) {
                silentAloneSinceNs -= stream
            } else if (now.monoNs - silentAloneSinceNs.getOrPut(stream) { now.monoNs } >= MISSING_AFTER_NS) {
                silentAloneSinceNs -= stream
                // Its collection is left open: ended while connected, it would have the SDK send the
                // sensor a stop command, which can hold up the next connection's streams (see [stop]).
                segment.streamError(streamError(stream, SILENT_WHILE_ANOTHER_DELIVERED))
                reconnectFor(listOf(stream), now.monoNs)
            }
        }
    }

    /**
     * Disconnects, stops every stream, and ends the segment. Call it on [scope].
     *
     * Disconnecting comes first. A stream that ends while the sensor is connected has the SDK send the
     * sensor a stop command in the background, and a disconnection right after it can cut off the
     * answer. The SDK waits 30 s for that answer, and the next recording's ECG and accelerometer wait
     * with it (`BDBleApiImpl.stopPmdStreaming` and `BlePMDClient.sendControlPointCommand`, SDK 9.0.0,
     * read on 2026-12-05). Once disconnecting, it sends none, and the sensor needs none: after a dropout,
     * which leaves no time for one, its streams start again (`raw-reference/2.1` has one).
     *
     * Each stream then stops taking frames from the SDK and writes those it already took, stamped
     * when they arrived, before the end: cancelling it would drop them, and the file would read as
     * if the sensor had sent nothing in its last moments. A stream still being set up, or one whose
     * writes keep the capture thread longer, is given [DRAIN_MS], then cancelled. It is not waited
     * for: the SDK can take up to 30 s to notice, and a cancelled stream writes nothing more.
     *
     * A report of the SDK's being recorded, as a disconnection waiting for its streams' frames, is
     * finished first, so the end comes after it; one reported later is not recorded.
     */
    suspend fun stop(reason: String) = reporting.withLock {
        if (stopped) return@withLock
        stopped = true
        asking?.cancel()
        reconnecting?.cancel()
        api.setApiCallback(SilentCallback)
        disconnect()
        letGo(streams.values.toList())
        streams.clear()
        segment.end(clock.stamp(), reason)
    }

    /**
     * Has each of [ending] stop taking frames from the SDK and write those it took, as they arrived,
     * waiting up to [DRAIN_MS] for them, then cancels it: a stream still being set up, or one whose writes
     * keep the capture thread longer, writes nothing more.
     */
    private suspend fun letGo(ending: List<RunningStream>) {
        ending.forEach { it.closing.complete() }
        withTimeoutOrNull(DRAIN_MS.milliseconds) { ending.forEach { it.job.join() } }
        ending.forEach { it.job.cancel() }
    }

    private fun disconnect() {
        try {
            api.disconnectFromDevice(address)
        } catch (_: Exception) {
            // It changes nothing that is recorded: the segment ends, or the sensor stays connected.
        }
    }

    /** Disconnects the sensor to get missing streams back (see [reconnectFor]). */
    private var reconnecting: Job? = null
    private val reconnectPauses = ReconnectPauses()

    /** When the sensor last connected, on the device's monotonic clock. */
    private var connectedNs = 0L

    /** The streams missing on this connection, each since when, on the device's monotonic clock (see [reconnectFor]). */
    private val missingSinceNs = HashMap<String, Long>()

    /**
     * [missing] went missing at [nowNs] while the sensor is connected: one failed or ended, fell silent
     * while another delivered (see [checkSilence]), or could not start. The sensor is disconnected after
     * the next of [reconnectPauses], unless each has delivered again by then, and the SDK is asked to
     * connect it again, which starts every stream (decision `0080`), as Polar's own example app restarts
     * its streams only once it has connected again (`OnlineRecordingViewModel.handleStreamError`,
     * polar-ble-sdk tag 9.0.0, read 2026-12-08). A stream is not started again on the same connection.
     *
     * Disconnecting comes before any collection is ended. The SDK sends the sensor a stop command when a
     * collection ends while the sensor is connected, and waits up to 30 s for each command's answer
     * under one lock that every later command waits for, which nothing interrupts
     * (`BDBleApiImpl.startStreaming` and `BlePMDClient`, SDK 9.0.0, read 2026-12-08). Once
     * disconnecting, the SDK's session is closing and it sends none (see [stop]), and the collections
     * end as the disconnection is reported. A failed stream's own collection has ended before the app
     * knows of it, so its stop command may still hold up the next connection's start.
     */
    private fun reconnectFor(missing: Collection<String>, nowNs: Long) {
        // Missing since now, though it went missing before: one that came back by itself and is missing
        // again must deliver after this to count as back.
        for (stream in missing) missingSinceNs[stream] = nowNs
        if (!connected || reconnecting?.isActive == true) return
        val pauseMs = reconnectPauses.next(connectedForNs = nowNs - connectedNs)
        reconnecting = scope.launch {
            while (true) {
                delay(pauseMs.milliseconds)
                if (!stillMissing()) {
                    // Each has delivered again, so none is missing any longer.
                    missingSinceNs.clear()
                    return@launch
                }
                // Disconnected from here, the SDK closes its session, so it is asked to connect at once;
                // and the streams that fail meanwhile are not recorded as failing (see [startStream]).
                connected = false
                disconnect()
                // Again, after the same pause, only if the disconnection is never reported, which would
                // cancel this. The next pause is taken only for the next disconnection the link makes: taken
                // here, as each disconnection is asked for, the pauses grew four times each time.
            }
        }
    }

    /** Whether a stream that went missing on this connection has delivered nothing since. */
    private fun stillMissing(): Boolean = missingSinceNs.any { (stream, sinceNs) -> (arrivedNs[stream] ?: Long.MIN_VALUE) < sinceNs }

    /**
     * Records that ECG and the accelerometer cannot start, and takes them for missing (see
     * [reconnectFor]), for the SDK to look again once connected (decision `0057`). It looks whether the
     * sensor's streaming is available only as the sensor connects, and calls it unavailable if its
     * notifications could not be switched on (`BDBleApiImpl.setupDevice` and
     * `isOnlineStreamingAvailable`, SDK 9.0.0, read on 2026-12-05). Heart rate does not depend on them and
     * goes on, so the recording would otherwise look whole.
     */
    private fun reconnectForStreaming() {
        // Not connected, the SDK looks again by itself as it connects; and where ECG has been started on
        // this connection, it has looked twice and found it available once.
        if (!connected || streams[RawStreams.ECG]?.connection == connection) return
        val unavailable = listOf(RawStreams.ECG, RawStreams.ACC)
        for (stream in unavailable) segment.streamError(streamError(stream, STREAMING_UNAVAILABLE))
        reconnectFor(unavailable, clock.monoNs())
    }

    /**
     * Stamps now, on the caller's thread, then runs [block] on the capture thread, after every report
     * before it has been recorded (see [reporting]), unless the link has stopped by then.
     */
    private fun onCaptureThread(block: suspend (Stamp) -> Unit) {
        val stamp = clock.stamp()
        scope.launch { reporting.withLock { if (!stopped) block(stamp) } }
    }

    /** A frame as the SDK delivered it, and when it arrived. */
    private data class Arrival<T>(val stamp: Stamp, val frame: T)

    /**
     * Takes a stream's frames from the SDK on [intake], stamps each as it comes, and hands them to
     * the capture thread through a buffer with no limit, so a write or a sync that keeps the
     * capture thread waiting delays frames rather than losing them, and does not move their
     * receive times.
     *
     * The SDK hands each frame to a collector through a buffer of 64 (`Channel.BUFFERED`) with
     * `trySend`, discarding the result, so a frame that finds the buffer full is dropped without a
     * word; and the job that empties that buffer runs in the collector's context
     * (`BlePMDClient.safeParseAndEmit`, `BleHrClient` and `ChannelUtils.monitorNotifications`,
     * SDK 9.0.0, read from its bytecode on 2026-11-30). Collected on the capture thread, which also
     * writes and syncs the file, any wait of 64 frames there, about 11 s of accelerometer frames at
     * the pace the test sensor sent them, would lose frames and leave no gap to show for it.
     * [intake] does nothing else, so it keeps that buffer empty. A frame kept waiting here costs
     * memory until it is written; one dropped in the SDK is gone. The arrival is also kept for
     * [checkSilence], so a stream is judged silent by when it delivered, not when it was written.
     *
     * A stream that fails, as each does when the connection drops, or ends without an error, is reported
     * to the collector as a [StreamFailed] once every frame taken before that is collected, stamped here
     * as the SDK reports it, as a frame is: stamped as it was written, it was late by however long the
     * capture thread was held up.
     *
     * Completing [closing], as [stop] and a disconnection do ([letGo]), ends the taking, not the stream.
     */
    private fun <T> Flow<T>.stampedOnArrival(stream: String, closing: Job): Flow<Arrival<T>> = channelFlow {
        val taking = launch(intake) {
            try {
                this@stampedOnArrival.collect { frame ->
                    val stamp = clock.stamp()
                    arrivedNs[stream] = stamp.monoNs
                    send(Arrival(stamp, frame))
                }
                // Ended by the SDK, not by a cancellation from this side, which would end it by throwing.
                ensureActive()
                close(StreamFailed(cause = null, stamp = clock.stamp()))
            } catch (e: Exception) {
                // A taking cancelled from this side has not failed: it ends by the cancellation.
                ensureActive()
                // Sent after the frames, through the same buffer. Thrown here it would cancel the
                // collector instead, and the frames still waiting to be written would be lost.
                close(StreamFailed(e, clock.stamp()))
            }
        }
        // The channel then closes once what was taken is collected, where a cancelled collector would
        // drop it.
        val closer = launch {
            closing.join()
            taking.cancel()
        }
        taking.join()
        closer.cancel()
    }.buffer(Channel.UNLIMITED)

    private fun event(stamp: Stamp, event: String) = EventRecord(wallMs = stamp.wallMs, monoNs = stamp.monoNs, event = event)

    /**
     * Callbacks that carry the sensor's info: the address tells this sensor's SDK session from a
     * stale one.
     */
    private fun isThisSensor(info: PolarDeviceInfo) = info.address.equals(address, ignoreCase = true)

    /**
     * Callbacks that carry only an identifier get the SDK session's device id, or its address when
     * it has none (`BDBleApiImpl`, SDK 9.0.0, lines 3152 and 3342). Only the connected SDK session
     * raises them.
     */
    private fun isThisSensor(identifier: String) = identifier == deviceId || identifier.equals(address, ignoreCase = true)

    private val callback = object : PolarBleApiCallback() {

        override fun blePowerStateChanged(powered: Boolean) = onCaptureThread {
            segment.event(event(it, RawEvents.BLE_POWER).copy(value = if (powered) RawEvents.BLE_POWER_ON else RawEvents.BLE_POWER_OFF))
        }

        override fun deviceConnecting(polarDeviceInfo: PolarDeviceInfo) {
            if (!isThisSensor(polarDeviceInfo)) return
            onCaptureThread {
                attemptNs = it.monoNs
                segment.event(event(it, RawEvents.CONNECTING))
            }
        }

        override fun deviceConnected(polarDeviceInfo: PolarDeviceInfo) {
            if (!isThisSensor(polarDeviceInfo)) return
            onCaptureThread {
                connection++
                connected = true
                connectedNs = it.monoNs
                asking?.cancel()
                segment.event(event(it, RawEvents.CONNECTED))
            }
        }

        // The SDK calls both disconnect overloads, one after the other (BDBleApiImpl, SDK 9.0.0,
        // lines 1666 and 1668), so only the typed one is recorded.
        override fun deviceDisconnected(polarDeviceInfo: PolarDeviceInfo, info: PolarBleDisconnectInfo) {
            if (!isThisSensor(polarDeviceInfo)) return
            onCaptureThread {
                // The next connection starts every stream.
                reconnecting?.cancel()
                missingSinceNs.clear()
                silentAloneSinceNs.clear()
                askAgain(pauseAfterDisconnection(it, info.reason))
                // Before the streams are let go, so that one ending as it is let go is not taken for
                // missing (see [startStream]).
                connected = false
                // Each stops taking frames and writes those it took before the disconnection is written:
                // the dropout it opens starts after them, where a frame written after it would read as
                // the stream back at once. Cancelled, the streams dropped those frames, which can include
                // any the SDK hands over after reporting the disconnection: it reports the one on a
                // thread of its own and hands the others over from its own buffer, and does not say in
                // which order. Ended now, while nothing is connected, so that ending cannot switch off
                // what the next connection's streams switch on (see [startStream]).
                letGo(streams.values.toList())
                streams.clear()
                segment.disconnected(
                    event(it, RawEvents.DISCONNECTED).copy(
                        reason = info.reason.name,
                        recovery = info.recoveryAction.name,
                        gattStatus = info.gattStatus,
                        deviceCommand = info.deviceCommand?.name,
                    ),
                )
            }
        }

        override fun bleSdkFeaturesReadiness(identifier: String, ready: List<PolarBleSdkFeature>, unavailable: List<PolarBleSdkFeature>) {
            if (!isThisSensor(identifier) || PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING !in unavailable) return
            onCaptureThread { reconnectForStreaming() }
        }

        override fun bleSdkFeatureReady(identifier: String, feature: PolarBleSdkFeature) {
            if (!isThisSensor(identifier)) return
            onCaptureThread {
                segment.event(event(it, RawEvents.FEATURE_READY).copy(feature = feature.name))
                when (feature) {
                    PolarBleSdkFeature.FEATURE_POLAR_ONLINE_STREAMING -> {
                        // The SDK's second look found streaming available after its first did not: ECG
                        // and motion, missing only for that, start now. One that failed on this
                        // connection stays missing, as it is not started again (see [startStream]).
                        for (stream in listOf(RawStreams.ECG, RawStreams.ACC)) {
                            if (streams[stream]?.connection != connection) missingSinceNs -= stream
                        }
                        if (missingSinceNs.isEmpty()) reconnecting?.cancel()
                        startStream(RawStreams.ECG)
                        startStream(RawStreams.ACC)
                    }

                    PolarBleSdkFeature.FEATURE_HR -> startStream(RawStreams.HR)
                    else -> Unit
                }
            }
        }

        // The SDK calls both device-information overloads for each item (BDBleApiImpl, SDK 9.0.0,
        // lines 3293 and 3301), so only the key-value one is recorded.
        override fun disInformationReceived(identifier: String, disInfo: DisInfo) {
            if (!isThisSensor(identifier)) return
            onCaptureThread { segment.event(event(it, RawEvents.SENSOR_INFO).copy(key = disInfo.key, value = disInfo.value)) }
        }

        override fun batteryLevelReceived(identifier: String, level: Int) {
            if (!isThisSensor(identifier)) return
            onCaptureThread { segment.event(event(it, RawEvents.BATTERY).copy(levelPct = level)) }
        }

        // Health-thermometer service: abstract in the SDK's base class, and not a feature this app enables.
        override fun htsNotificationReceived(identifier: String, data: PolarHealthThermometerData) = Unit
    }

    /**
     * Starts one stream, at most once per connection.
     *
     * The SDK reports a feature ready more than once on a single connection: `FEATURE_HR` three
     * times and `FEATURE_POLAR_ONLINE_STREAMING` twice, in each of three recordings with the test
     * sensor (SDK 9.0.0, 2026-11-27). Restarting the stream on each report lost heart rate for a
     * whole recording: logcat showed the Heart Rate Measurement characteristic's notifications
     * switched on four times and then off, last, and no heart rate arrived afterwards. In a
     * recording where they ended switched on, heart rate arrived. The SDK switches them off whenever
     * one collection ends, however many others are open (see [checkSilence]), which may be why. So a
     * stream already started on this connection is left alone; one left from an earlier connection is
     * replaced.
     *
     * A stream that fails, or ends, while the sensor stays connected is recorded and is not started
     * again on that connection: the sensor is connected again, which starts every stream, each writing
     * its `settings` and `stream_started` again (see [reconnectFor], decision `0080`). A stream that fails
     * once the link has begun disconnecting the sensor itself is not recorded as failing: the
     * disconnection that follows opens its dropout.
     */
    private fun startStream(stream: String) {
        val running = streams[stream]
        if (running != null && running.connection == connection) return
        running?.job?.cancel()
        val startedOn = connection
        val closing = Job()
        streams[stream] = RunningStream(
            startedOn,
            scope.launch {
                collectUntilMissing(
                    attempt = {
                        when (stream) {
                            RawStreams.ECG -> streamEcg(closing)
                            RawStreams.ACC -> streamAcc(closing)
                            RawStreams.HR -> streamHr(closing)
                        }
                    },
                    // Stamped as the SDK reported it, where it did; a failure to set the stream up is
                    // met here, on the capture thread.
                    onMissing = { message, stamp ->
                        segment.streamError(streamError(stream, message, stamp ?: clock.stamp()))
                        reconnectFor(listOf(stream), clock.monoNs())
                    },
                    wanted = { !stopped && connected && connection == startedOn },
                )
            },
            closing,
        )
    }

    private fun streamError(stream: String, message: String, stamp: Stamp = clock.stamp()) =
        event(stamp, RawEvents.STREAM_ERROR).copy(stream = stream, message = message)

    private suspend fun streamEcg(closing: Job) {
        val available = api.requestStreamSettings(address, PolarDeviceDataType.ECG)
        val selected = StreamSettings.choose(available.settings, preferred = emptyMap())
        recordSettings(RawStreams.ECG, available, selected)
        api.startEcgStreaming(address, PolarSensorSetting(selected)).stampedOnArrival(RawStreams.ECG, closing).collect { (stamp, data) ->
            val samples = data.samples.map {
                it as? EcgSample ?: throw IllegalStateException("unexpected ECG sample type ${it::class.simpleName}")
            }
            stored { segment.frame(EcgRecord(stamp.wallMs, stamp.monoNs, samples.map { it.timeStamp }, samples.map { it.voltage })) }
        }
    }

    private suspend fun streamAcc(closing: Job) {
        val available = api.requestStreamSettings(address, PolarDeviceDataType.ACC)
        val selected = StreamSettings.choose(available.settings, preferred = ACC_PREFERRED)
        recordSettings(RawStreams.ACC, available, selected)
        api.startAccStreaming(address, PolarSensorSetting(selected)).stampedOnArrival(RawStreams.ACC, closing).collect { (stamp, data) ->
            val samples = data.samples
            stored {
                segment.frame(
                    AccRecord(
                        wallMs = stamp.wallMs,
                        monoNs = stamp.monoNs,
                        tNs = samples.map { it.timeStamp },
                        xMg = samples.map { it.x },
                        yMg = samples.map { it.y },
                        zMg = samples.map { it.z },
                    ),
                )
            }
        }
    }

    private suspend fun streamHr(closing: Job) {
        stored { segment.event(event(clock.stamp(), RawEvents.STREAM_STARTED).copy(stream = RawStreams.HR)) }
        api.startHrStreaming(address).stampedOnArrival(RawStreams.HR, closing).collect { (stamp, data) ->
            // Each field by name, not destructured, though the IDE's DestructuringDeclaration
            // inspection offers to: destructuring goes by the SDK's field order, and its sample holds
            // three Ints and three Booleans in a row, so a reordering would still compile and write
            // each value under another field's name in every raw file.
            @Suppress("DestructuringDeclaration")
            for (sample in data.samples) {
                stored {
                    segment.frame(
                        HrRecord(
                            wallMs = stamp.wallMs,
                            monoNs = stamp.monoNs,
                            bpm = sample.hr,
                            rr1024 = sample.rrs,
                            rrMs = sample.rrsMs,
                            rrAvailable = sample.rrAvailable,
                            contact = sample.contactStatus,
                            contactSupported = sample.contactStatusSupported,
                            correctedBpm = sample.correctedHr,
                            ppgQuality = sample.ppgQuality,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun recordSettings(stream: String, available: PolarSensorSetting, selected: Map<SettingType, Int>) {
        // [stop] cancels a stream still being set up without waiting for it, so the segment may have
        // ended by the time the SDK answers.
        currentCoroutineContext().ensureActive()
        val stamp = clock.stamp()
        stored {
            segment.event(
                event(stamp, RawEvents.SETTINGS).copy(
                    stream = stream,
                    available = available.settings.entries.associate { (type, values) -> nameOf(type, stream) to values.sorted() },
                    selected = selected.entries.associate { (type, value) -> nameOf(type, stream) to value },
                ),
            )
            segment.event(event(stamp, RawEvents.STREAM_STARTED).copy(stream = stream))
        }
    }

    /** Setting names as `docs/raw-format.md` defines them. */
    private fun nameOf(type: SettingType, stream: String): String = when (type) {
        SettingType.SAMPLE_RATE -> "rate_hz"
        SettingType.RESOLUTION -> "bits"
        SettingType.CHANNELS -> "channels"
        SettingType.RANGE -> if (stream == RawStreams.ACC) "range_g" else "range"
    }

    private object SilentCallback : PolarBleApiCallback() {
        override fun disInformationReceived(identifier: String, disInfo: DisInfo) = Unit
        override fun htsNotificationReceived(identifier: String, data: PolarHealthThermometerData) = Unit
    }

    companion object {
        /** How long [stop] waits for the streams to write what they took before cancelling them. */
        private const val DRAIN_MS = 1_000L

        /** What the file says ECG and the accelerometer failed with (see [reconnectForStreaming]). */
        private const val STREAMING_UNAVAILABLE = "the SDK found the sensor's streaming unavailable on this connection"

        /** What the file says a stream taken for missing in [checkSilence] failed with. */
        private const val SILENT_WHILE_ANOTHER_DELIVERED = "silent while another stream delivered, so the sensor is connected again"

        /** How long a stream is silent while another delivers before it is taken for missing, on top of `SILENCE_NS`. */
        private const val MISSING_AFTER_NS = 10_000_000_000L

        /** A stream whose last frame arrived within this is delivering: 99.99% of frames arrived within 2.4 s (decision `0028`). */
        private const val DELIVERING_NS = 3_000_000_000L

        /** How often the SDK is asked to connect while the sensor is not connected, whatever it last reported. */
        private const val ASK_EVERY_MS = 60_000L

        /** How long after the SDK has closed its session it is asked to connect again, at the soonest. */
        private const val CLOSED_PAUSE_MS = 1_000L

        /**
         * How far apart attempts to connect start, so that a sensor within reach that fails each one at
         * once, as when its pairing is gone, is not tried every second all night.
         */
        private const val ATTEMPTS_APART_MS = 10_000L

        /**
         * 200 Hz and 8 G: the highest rate and range the H10 offers, "sample rates of 25Hz, 50Hz, 100Hz
         * and 200Hz and range of 2G, 4G and 8G" (polar-ble-sdk `documentation/products/PolarH10.md`,
         * read 2026-12-01), as the sensor's own `settings` list in every reference recording; and a
         * range a run does not clip (`docs/spec.md` `capture-streams`).
         */
        private val ACC_PREFERRED = mapOf(SettingType.SAMPLE_RATE to 200, SettingType.RANGE to 8)
    }
}
