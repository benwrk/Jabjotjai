package com.benwrk.jabjotjai.raw

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The raw file schema this build writes, as `major.minor`. Every version's definition is in
 * `docs/raw-format.md`. The minor number grows for additive changes, the major number for any
 * change a reader of the previous version would misread.
 */
const val RAW_SCHEMA: String = "3.0"

/**
 * One line of a raw file. The serialised form of each subtype is the file format, so within one
 * schema major version a field's name, unit and meaning never change.
 */
@Serializable
sealed interface RawRecord

/** The device's two clocks, read at one instant. */
@Serializable
data class Stamp(
    /** `System.currentTimeMillis()`. Wall-clock time, which the user or the network can move. */
    @SerialName("wall_ms") val wallMs: Long,
    /** `SystemClock.elapsedRealtimeNanos()`. Monotonic since boot, including time asleep. */
    @SerialName("mono_ns") val monoNs: Long,
)

/** The device the app runs on, a phone or a tablet. */
@Serializable
data class Device(
    val make: String,
    val model: String,
    val android: String,
    val api: Int,
)

@Serializable
data class Sensor(
    val id: String,
    val name: String,
    /** The Bluetooth address the app connected to. Added in schema 1.1; absent in 1.0 files. */
    val address: String? = null,
)

/**
 * The build of the app that wrote a segment, as git told the build when the app was built (decisions
 * `0079` and `0104`). Schema 3.0.
 */
@Serializable
data class AppBuild(
    /** The full hash of the commit the app was built from. */
    val commit: String,
    /** Whether the tree it was built from had changes not committed, files git does not track and does not ignore among them. */
    @SerialName("uncommitted_changes") val uncommittedChanges: Boolean,
) {
    companion object {
        /**
         * The build as the app's `BuildConfig` gives it, whose [commit] is empty for a build made
         * outside a git checkout, which has no commit to name and so no build to write.
         */
        fun of(commit: String, uncommittedChanges: Boolean): AppBuild? = if (commit.isEmpty()) null else AppBuild(commit, uncommittedChanges)
    }
}

/** The first line of every raw file. */
@Serializable
@SerialName("header")
data class HeaderRecord(
    val schema: String,
    /** This segment's id: its start time and a random suffix, which names its file (decision `0022`). */
    val segment: String,
    /** The app's version name and code; [build] says which build of it, as the version moves only before a release. */
    val app: String,
    /** The build that wrote the segment; absent for one made outside a git checkout. Schema 3.0, absent before. */
    val build: AppBuild? = null,
    val sdk: String,
    val device: Device,
    val start: Stamp,
    /**
     * The id of the time zone the device was in as the segment started, such as `Asia/Bangkok`, and no
     * offset: every time in the file is UTC whatever it says, and a change of zone during the segment is
     * not recorded (decisions `0069` and `0103`). Schema 3.0, absent before.
     */
    @SerialName("time_zone") val timeZone: String? = null,
    val sensor: Sensor,
    /** The date sensor timestamps count from, at midnight UTC (`docs/raw-format.md`, "Three clocks"). */
    @SerialName("sensor_epoch") val sensorEpoch: String,
    /**
     * The `segment` this one continues, when the app resumed a recording that Stop did not end;
     * absent for a fresh start (schema 1.2, decisions `0013` and `0058`).
     */
    val continues: String? = null,
) : RawRecord

/** Something that happened to the connection or to a stream. Fields that do not apply are absent. */
@Serializable
@SerialName("event")
data class EventRecord(
    @SerialName("wall_ms") val wallMs: Long,
    @SerialName("mono_ns") val monoNs: Long,
    /** One of [RawEvents]. */
    val event: String,
    /** One of [RawStreams], for stream events. */
    val stream: String? = null,
    /** SDK feature name, for [RawEvents.FEATURE_READY]. */
    val feature: String? = null,
    /** SDK disconnect reason, for [RawEvents.DISCONNECTED]. */
    val reason: String? = null,
    /** SDK recovery action, for [RawEvents.DISCONNECTED]. */
    val recovery: String? = null,
    @SerialName("gatt_status") val gattStatus: Int? = null,
    @SerialName("device_command") val deviceCommand: String? = null,
    /** The sensor's Device Information name, for [RawEvents.SENSOR_INFO]. */
    val key: String? = null,
    /** Its value, for [RawEvents.SENSOR_INFO]; `on` or `off`, for [RawEvents.BLE_POWER]. */
    val value: String? = null,
    @SerialName("level_pct") val levelPct: Int? = null,
    /** Every value the sensor offers per setting, for [RawEvents.SETTINGS]. */
    val available: Map<String, List<Int>>? = null,
    /** The value requested per setting, for [RawEvents.SETTINGS]. */
    val selected: Map<String, Int>? = null,
    val message: String? = null,
    /**
     * For [RawEvents.STREAM_SILENT]: the receive time of the stream's last frame, or of its
     * `stream_started` if it has delivered none. Schema 2.1.
     */
    @SerialName("since_mono_ns") val sinceMonoNs: Long? = null,
) : RawRecord

/**
 * How long a started stream may deliver nothing while connected before it is recorded as silent:
 * twice the longest stall that lost nothing, on 2026-11-28 (decision `0028`).
 */
const val SILENCE_NS: Long = 10_000_000_000L

/** The values of [EventRecord.event]. */
object RawEvents {
    const val CONNECTING = "connecting"
    const val CONNECTED = "connected"
    const val DISCONNECTED = "disconnected"
    const val FEATURE_READY = "feature_ready"

    /** One item of the sensor's Bluetooth Device Information; `device_info` in schema 1.x. */
    const val SENSOR_INFO = "sensor_info"
    const val BATTERY = "battery"
    const val SETTINGS = "settings"
    const val STREAM_STARTED = "stream_started"
    const val STREAM_ERROR = "stream_error"

    /**
     * A started stream has delivered nothing for [SILENCE_NS] while connected (decision `0028`).
     * Not a dropout: it may end with every sample arriving late. Schema 2.1.
     */
    const val STREAM_SILENT = "stream_silent"

    /** A stream written as [STREAM_SILENT] delivered again; its frame follows. Schema 2.1. */
    const val STREAM_HEARD = "stream_heard"

    /** The device's Bluetooth was switched on or off, its [EventRecord.value] one of the two below. */
    const val BLE_POWER = "ble_power"
    const val BLE_POWER_ON = "on"
    const val BLE_POWER_OFF = "off"
}

/** The values of [EventRecord.stream] and [DropoutRecord.stream]. */
object RawStreams {
    const val ECG = "ecg"
    const val ACC = "acc"
    const val HR = "hr"
}

/** One ECG frame, with its samples exactly as the SDK delivered them. */
@Serializable
@SerialName("ecg")
data class EcgRecord(
    @SerialName("wall_ms") val wallMs: Long,
    @SerialName("mono_ns") val monoNs: Long,
    /** Sensor timestamp of each sample, in nanoseconds since [HeaderRecord.sensorEpoch]. */
    @SerialName("t_ns") val tNs: List<Long>,
    /** Each sample's voltage, in microvolts. */
    @SerialName("uV") val uV: List<Int>,
) : RawRecord {
    init {
        require(uV.size == tNs.size) { "ecg frame has ${tNs.size} timestamps but ${uV.size} samples" }
    }
}

/** One accelerometer frame, with its samples exactly as the SDK delivered them. */
@Serializable
@SerialName("acc")
data class AccRecord(
    @SerialName("wall_ms") val wallMs: Long,
    @SerialName("mono_ns") val monoNs: Long,
    /** Sensor timestamp of each sample, in nanoseconds since [HeaderRecord.sensorEpoch]. */
    @SerialName("t_ns") val tNs: List<Long>,
    /** Acceleration per axis in milli-g, including gravity. */
    @SerialName("x_mG") val xMg: List<Int>,
    @SerialName("y_mG") val yMg: List<Int>,
    @SerialName("z_mG") val zMg: List<Int>,
) : RawRecord {
    init {
        require(xMg.size == tNs.size && yMg.size == tNs.size && zMg.size == tNs.size) {
            "acc frame has ${tNs.size} timestamps but ${xMg.size}/${yMg.size}/${zMg.size} samples"
        }
    }
}

/**
 * One heart-rate notification, with every field the SDK delivered. It carries no sensor
 * timestamp, so the device's receive time is the only time it has.
 */
@Serializable
@SerialName("hr")
data class HrRecord(
    @SerialName("wall_ms") val wallMs: Long,
    @SerialName("mono_ns") val monoNs: Long,
    val bpm: Int,
    /** R-R intervals in 1/1024 s, as the Bluetooth heart-rate service sent them. */
    @SerialName("rr_1024") val rr1024: List<Int>,
    /** The same intervals as the SDK converted them to milliseconds. */
    @SerialName("rr_ms") val rrMs: List<Int>,
    @SerialName("rr_available") val rrAvailable: Boolean,
    val contact: Boolean,
    @SerialName("contact_supported") val contactSupported: Boolean,
    @SerialName("corrected_bpm") val correctedBpm: Int,
    @SerialName("ppg_quality") val ppgQuality: Int,
) : RawRecord

/**
 * A dropout: a stretch in which a stream delivered nothing because something went wrong. It is
 * written when the stream resumes, so both ends are known. In [EndRecord.openDropouts] the `to`
 * fields are absent because the stream never resumed. Schemas 1.x and 2.x call it `gap`, and a
 * reader renames it as it reads them (decision `0079`).
 */
@Serializable
@SerialName("dropout")
data class DropoutRecord(
    /** One of [RawStreams]. */
    val stream: String,
    /** Why the stream stopped: [RawEvents.DISCONNECTED] or [RawEvents.STREAM_ERROR]. */
    val reason: String,
    /** Receive time of the last frame before the dropout. */
    @SerialName("from_mono_ns") val fromMonoNs: Long,
    /** Receive time of the first frame after the dropout. */
    @SerialName("to_mono_ns") val toMonoNs: Long? = null,
    /** Sensor time of the last sample before the dropout. Absent for streams without sensor time. */
    @SerialName("from_t_ns") val fromTNs: Long? = null,
    /** Sensor time of the first sample after the dropout. */
    @SerialName("to_t_ns") val toTNs: Long? = null,
) : RawRecord

/** The last line of a raw file that was closed deliberately. */
@Serializable
@SerialName("end")
data class EndRecord(
    @SerialName("wall_ms") val wallMs: Long,
    @SerialName("mono_ns") val monoNs: Long,
    val reason: String,
    /** Dropouts still open when the file was closed; `open_gaps` in schemas 1.x and 2.x. */
    @SerialName("open_dropouts") val openDropouts: List<DropoutRecord> = emptyList(),
) : RawRecord

/**
 * How a segment ended that the app did not end itself, written when the app next started, to
 * `<segment>.ending.json` beside its raw file, which is never reopened (schema 1.2, decision
 * `0013`). Not a record of the raw file: a file of its own, one line.
 *
 * @param lastLine the receive time of the raw file's last complete line
 * @param exit why the operating system ended the app's process, as it recorded it; absent if it kept
 *   no record
 */
@Serializable
data class EndingNote(
    val type: String = TYPE,
    val schema: String = RAW_SCHEMA,
    /** The segment it describes; `session` in schema 1.x. */
    val segment: String,
    @SerialName("noted_wall_ms") val notedWallMs: Long,
    @SerialName("last_line") val lastLine: Stamp? = null,
    val exit: ProcessExit? = null,
) {
    companion object {
        const val TYPE = "ending"
    }
}

/**
 * The operating system's record of why a process ended (`android.app.ApplicationExitInfo`).
 *
 * @param reason the reason's name without its `REASON_` prefix, such as `LOW_MEMORY` or `USER_REQUESTED`
 * @param reasonCode the reason's number, kept in case a later Android version adds a reason this build
 *   cannot name
 * @param wallMs when it ended, on the device's wall clock
 * @param description what the operating system added, if anything
 */
@Serializable
data class ProcessExit(
    val reason: String,
    @SerialName("reason_code") val reasonCode: Int,
    @SerialName("wall_ms") val wallMs: Long,
    val description: String? = null,
)
