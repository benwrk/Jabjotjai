package com.benwrk.jabjotjai.capture

import android.content.Context
import android.os.SystemClock
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage

/**
 * Remembers a segment of [sensor]'s as the one being captured, begun [startedAgoMs] ago, its file cut
 * short and its ending note saying the operating system ended its process for [exitReason] a second
 * after it began, as recovery finds a segment whose process was killed. Remembered with nothing more
 * than the segment, its file and its sensor, so with no start-up count, as versions up to 0.12
 * remembered one. Its header names [continues] as the segment it continues, if given. Returns its id.
 */
internal fun rememberStoppedSegment(context: Context, sensor: FakeSensor, exitReason: Int, startedAgoMs: Long = 60_000L, continues: String? = null): String {
    val startWallMs = System.currentTimeMillis() - startedAgoMs
    val segment = SegmentNames.newId(startWallMs)
    val file = SegmentNames.rawFile(RecordingStorage.rawDirectory(context).apply { mkdirs() }, segment)
    val start = Stamp(wallMs = startWallMs, monoNs = SystemClock.elapsedRealtimeNanos() - startedAgoMs * 1_000_000)
    val header = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = segment,
        app = "test",
        sdk = "test",
        device = Device(make = "test", model = "test", android = "17", api = 37),
        start = start,
        sensor = Sensor(id = sensor.deviceId, name = sensor.name, address = sensor.address),
        sensorEpoch = "2000-01-01",
        continues = continues,
    )
    file.writeText(RawCodec.encode(header) + "\n")
    val exit = ProcessExit(ExitReasons.name(exitReason), exitReason, wallMs = startWallMs + 1_000)
    val note = EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = start, exit = exit)
    CaptureRecovery.ending(file).writeText(RawCodec.encode(note) + "\n")
    RunningCaptureStore.save(context, RunningCapture(segment, file, sensor.deviceId, sensor.name, sensor.address, pid = null))
    return segment
}
