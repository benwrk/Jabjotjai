package com.benwrk.jabjotjai.ui.recordings

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingList
import com.benwrk.jabjotjai.ui.Durations
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The question before deleting permanently names the one recording it would delete, by when it
 * started and how long it is, so a tap on the icon of the row beside it is not confirmed blind. On a
 * device, since the words are the app's resources.
 */
@RunWith(AndroidJUnit4::class)
class DeletePermanentlyBodyTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resources = context.resources
    private val directory = File(context.cacheDir, "delete-permanently-body-test")

    /** A binned recording that started at [startWallMs] and lasted [lengthMs], read back from its file. */
    private fun binned(segment: String, startWallMs: Long, lengthMs: Long): DeletedRecording {
        val folder = File(directory, segment).apply {
            deleteRecursively()
            mkdirs()
        }
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
            start = Stamp(wallMs = startWallMs, monoNs = 1_000_000_000),
            sensor = Sensor(id = "A0B1C2D3", name = "Polar H10 A0B1C2D3", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + lengthMs, monoNs = 1_000_000_000 + lengthMs * 1_000_000, reason = "user_stop")
        File(folder, "$segment.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        return DeletedRecording(folder, deletedWallMs = startWallMs + lengthMs, RecordingIndex.read(folder))
    }

    @Test
    fun oneRecordingIsNamedByItsStartAndItsLength() {
        val night = binned("20261128T165000Z-0a1b", startWallMs = 1_796_057_400_000, lengthMs = 25_260_000)
        val started = RecordingText.dateAndTime(context, 1_796_057_400_000)
        assertEquals(
            "The recording from $started, 7h01m long, will be removed from this device and cannot be restored.",
            deletePermanentlyBody(context, listOf(night)) { Durations.short(resources, it) },
        )
        assertEquals(
            "The recording from $started, 7 hours 1 minute long, will be removed from this device and cannot be restored.",
            deletePermanentlyBody(context, listOf(night)) { Durations.spoken(resources, it) },
        )
    }

    @Test
    fun oneThatCannotBeReadIsSaidSoAndSeveralByTheirCount() {
        val unreadable = DeletedRecording(File(directory, "20261128T010000Z-0c0d"), deletedWallMs = 0, RecordingList.EMPTY)
        assertEquals(
            "The recording that cannot be read will be removed from this device and cannot be restored.",
            deletePermanentlyBody(context, listOf(unreadable)) { Durations.short(resources, it) },
        )
        val night = binned("20261128T165000Z-0a1b", startWallMs = 1_796_057_400_000, lengthMs = 25_260_000)
        assertEquals(
            "2 recordings will be removed from this device and cannot be restored.",
            deletePermanentlyBody(context, listOf(night, unreadable)) { Durations.short(resources, it) },
        )
    }
}
