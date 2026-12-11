package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.StreamDropout
import com.benwrk.jabjotjai.raw.StreamDropouts
import com.benwrk.jabjotjai.raw.streamDropoutsIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** These read back the file the segment wrote, because the file is what has to be right. */
class SegmentCaptureTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val file by lazy { File(temp.root, "segment.jsonl") }
    private val segment by lazy { SegmentCapture(RawWriter.create(file, monoNs = { 0L })) }

    private val header = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = "s",
        app = "0.1.0 (1000)",
        sdk = "9.0.0",
        device = Device("samsung", "SM-S931B", "17", 37),
        start = Stamp(0, 0),
        sensor = Sensor("A1B2C3D4", "Polar H10 A1B2C3D4"),
        sensorEpoch = "2000-01-01",
    )

    private fun ecg(monoNs: Long, vararg tNs: Long) = EcgRecord(monoNs / 1_000_000, monoNs, tNs.toList(), tNs.map { 100 })
    private fun acc(monoNs: Long, vararg tNs: Long) =
        AccRecord(monoNs / 1_000_000, monoNs, tNs.toList(), tNs.map { 1 }, tNs.map { 2 }, tNs.map { 3 })

    private fun hr(monoNs: Long) = HrRecord(
        monoNs / 1_000_000, monoNs, 60, listOf(1024), listOf(1000),
        rrAvailable = true,
        contact = true,
        contactSupported = true,
        correctedBpm = 0,
        ppgQuality = 0,
    )

    private fun disconnect(monoNs: Long) = EventRecord(monoNs / 1_000_000, monoNs, RawEvents.DISCONNECTED, reason = "CONNECTION_LOST")
    private fun streamError(monoNs: Long, stream: String) = EventRecord(monoNs / 1_000_000, monoNs, RawEvents.STREAM_ERROR, stream = stream, message = "x")

    private fun written(): List<RawRecord> = file.readLines().map { (RawCodec.decode(it) as RawLine.Record).record }

    /**
     * As on a full disk. A file left without its header would be taken for an interrupted segment, and
     * one resumed from it would continue a segment that cannot be read, splitting its recording.
     */
    @Test
    fun aSegmentWhoseHeaderCannotBeWrittenLeavesNoFile() {
        val failure = assertThrows(IOException::class.java) {
            SegmentCapture.startIn(file, header) {
                RawWriter.createWithSync(
                    it,
                    monoNs = { 0L },
                    syncIntervalNs = 0,
                    writeBytes = { out, bytes ->
                        out.write(bytes, 0, 40)
                        throw IOException("No space left on device")
                    },
                    sync = {},
                )
            }
        }
        assertEquals("No space left on device", failure.message)
        assertFalse(file.exists())
    }

    @Test
    fun aSegmentWhoseHeaderWasWrittenIsKeptThoughItsStartFailed() {
        assertThrows(IOException::class.java) {
            SegmentCapture.startIn(file, header) {
                RawWriter.createWithSync(it, monoNs = { 0L }, syncIntervalNs = 0, sync = { throw IOException("the sync failed") })
            }
        }
        assertEquals(listOf<RawRecord>(header), written())
    }

    /**
     * What a failed start leaves is a segment only once its header is in it: the capture service then
     * keeps it remembered, and otherwise remembers again the segment it was to continue, which is
     * offered. A file left empty, as when it could not be opened and then not deleted, was kept
     * remembered, and offered as a recording that cannot be read.
     */
    @Test
    fun aFileIsASegmentOnlyOnceItsHeaderIsInIt() {
        assertFalse("never made", SegmentCapture.isSegment(file))
        file.writeText("")
        assertFalse("empty", SegmentCapture.isSegment(file))
        file.writeText(RawCodec.encode(header).take(40))
        assertFalse("part of its header", SegmentCapture.isSegment(file))
        file.writeText(RawCodec.encode(header) + "\n")
        assertTrue("its header", SegmentCapture.isSegment(file))
        file.writeText("not a header\n")
        assertTrue("a first line that cannot be read, which is kept", SegmentCapture.isSegment(file))
    }

    /** A raw file is never reopened, so one already there is not the failed start's to delete. */
    @Test
    fun aFileAlreadyThereIsRefusedAndKept() {
        file.writeText("kept")
        assertThrows(IOException::class.java) { SegmentCapture.startIn(file, header) { RawWriter.create(it, monoNs = { 0L }) } }
        assertEquals("kept", file.readText())
    }

    /** The dropouts every reader finds in what the segment wrote (decision `0127`). */
    private fun dropouts() = streamDropoutsIn(written().asSequence())

    /**
     * A dropout gets no record: the file holds the frames and the disconnection as they came, from which
     * the dropout a 3.0 build wrote as a `dropout` record, with both ends, is found.
     */
    @Test
    fun aDisconnectIsWrittenAsAnEventAndItsDropoutFoundWithBothEnds() {
        segment.start(header)
        segment.frame(ecg(1_000, 10, 20))
        segment.disconnected(disconnect(2_000))
        segment.frame(ecg(9_000, 900, 910))
        segment.end(Stamp(10, 10_000), "user_stop")

        assertEquals(
            listOf(header, ecg(1_000, 10, 20), disconnect(2_000), ecg(9_000, 900, 910), EndRecord(10, 10_000, "user_stop")),
            written(),
        )
        assertEquals(
            StreamDropouts(
                ended = listOf(StreamDropout(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 1_000, toMonoNs = 9_000, fromTNs = 20, toTNs = 900)),
                open = emptyList(),
            ),
            dropouts(),
        )
    }

    @Test
    fun everyStreamThatWasDeliveringHasItsOwnDropout() {
        segment.start(header)
        segment.frame(ecg(1_000, 10))
        segment.frame(acc(1_100, 11))
        segment.frame(hr(1_200))
        segment.disconnected(disconnect(2_000))
        segment.frame(hr(8_000))
        segment.frame(acc(8_100, 811))
        segment.frame(ecg(8_200, 812))
        segment.end(Stamp(10, 10_000), "user_stop")

        assertEquals(
            listOf(
                // Heart rate has no sensor time, so its dropout has none either.
                StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1_200, toMonoNs = 8_000),
                StreamDropout(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 1_100, toMonoNs = 8_100, fromTNs = 11, toTNs = 811),
                StreamDropout(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 1_000, toMonoNs = 8_200, fromTNs = 10, toTNs = 812),
            ),
            dropouts().ended,
        )
    }

    @Test
    fun aStreamErrorDuringAnOpenDropoutDoesNotOpenASecondOneOrChangeTheReason() {
        segment.start(header)
        segment.frame(ecg(1_000, 10))
        segment.disconnected(disconnect(2_000))
        segment.streamError(streamError(2_100, RawStreams.ECG))
        segment.frame(ecg(9_000, 900))
        segment.end(Stamp(10, 10_000), "user_stop")

        assertEquals(listOf(RawEvents.DISCONNECTED), dropouts().ended.map { it.reason })
    }

    @Test
    fun aStreamErrorWhileConnectedIsADropoutOfThatStreamOnly() {
        segment.start(header)
        segment.frame(ecg(1_000, 10))
        segment.frame(acc(1_100, 11))
        segment.streamError(streamError(2_000, RawStreams.ACC))
        segment.frame(ecg(2_500, 20))
        segment.frame(acc(5_000, 500))
        segment.end(Stamp(10, 10_000), "user_stop")

        assertEquals(
            listOf(StreamDropout(RawStreams.ACC, RawEvents.STREAM_ERROR, fromMonoNs = 1_100, toMonoNs = 5_000, fromTNs = 11, toTNs = 500)),
            dropouts().ended,
        )
    }

    @Test
    fun aStreamThatNeverDeliveredHasNoDropoutAndOneThatNeverCameBackEndsTheSegmentOut() {
        segment.start(header)
        segment.frame(ecg(1_000, 10))
        segment.disconnected(disconnect(2_000))
        segment.frame(acc(3_000, 30))
        segment.end(Stamp(10, 10_000), "user_stop")

        // The end lists nothing; ECG never came back, so the segment ended inside its dropout, which has no "to" side.
        assertEquals(EndRecord(10, 10_000, "user_stop"), written().last())
        assertEquals(
            StreamDropouts(ended = emptyList(), open = listOf(StreamDropout(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 1_000, fromTNs = 10))),
            dropouts(),
        )
    }

    /**
     * As on a device that fills up just as the recording stops: the `end` record is not written, but the
     * file is still closed, with its closing sync, so the frames before it reach storage and nothing more is
     * written to it. It was left open, its last frames unsynced, and the capture loop ticked on.
     */
    @Test
    fun anEndRecordThatCannotBeWrittenStillClosesTheFileWithItsSync() {
        var opened: FileOutputStream? = null
        var syncs = 0
        val writer = RawWriter.createWithSync(
            file,
            monoNs = { 0L },
            syncIntervalNs = Long.MAX_VALUE,
            writeBytes = { out, bytes ->
                if (bytes.decodeToString().startsWith("{\"type\":\"end\"")) throw IOException("No space left on device")
                out.write(bytes)
            },
            open = { FileOutputStream(it, true).also { stream -> opened = stream } },
            sync = { syncs++ },
        )
        val segment = SegmentCapture(writer)
        segment.start(header)
        segment.frame(ecg(1, 1))
        assertThrows(IOException::class.java) { segment.end(Stamp(2, 2), "user_stop") }
        assertFalse("ended, though its end record was not written", segment.ended)
        assertEquals("closing syncs", 1, syncs)
        assertFalse("the file is still open", requireNotNull(opened).channel.isOpen)
        assertEquals(listOf(header, ecg(1, 1)), written())
        // Nothing more is synced or written, as the capture loop's next tick and a late frame would try.
        segment.syncIfDue()
        assertThrows(IllegalStateException::class.java) { segment.frame(ecg(3, 3)) }
        assertEquals(1, syncs)
        assertEquals(listOf(header, ecg(1, 1)), written())
    }

    @Test
    fun nothingCanBeWrittenAfterTheEnd() {
        segment.start(header)
        segment.end(Stamp(1, 1), "user_stop")
        assertThrows(IllegalStateException::class.java) { segment.frame(ecg(2, 2)) }
        assertEquals(2, file.readLines().size)
    }

    // A stream silent for 10 s while connected (decision 0028).

    private val second = 1_000_000_000L
    private fun started(monoNs: Long, stream: String) = EventRecord(monoNs / 1_000_000, monoNs, RawEvents.STREAM_STARTED, stream = stream)
    private fun silentSince(monoNs: Long, stream: String, sinceMonoNs: Long) =
        EventRecord(monoNs / 1_000_000, monoNs, RawEvents.STREAM_SILENT, stream = stream, sinceMonoNs = sinceMonoNs)

    @Suppress("SameParameterValue") // Its stream named, as started and silentSince name theirs.
    private fun heard(monoNs: Long, stream: String) = EventRecord(monoNs / 1_000_000, monoNs, RawEvents.STREAM_HEARD, stream = stream)
    private fun checkSilenceAt(monoNs: Long, arrivedNs: (String) -> Long? = { null }) = segment.checkSilence(Stamp(monoNs / 1_000_000, monoNs), arrivedNs)
    private fun end(monoNs: Long) = segment.end(Stamp(monoNs / 1_000_000, monoNs), "user_stop")

    @Test
    fun aStreamWhoseFramesArrivedButWaitToBeWrittenIsNotSilent() {
        segment.start(header)
        segment.event(started(1 * second, RawStreams.ECG))
        segment.frame(ecg(2 * second, 10))
        // The capture thread was held from 2 s to 13 s; frames kept arriving, the last at 12.5 s.
        checkSilenceAt(13 * second) { stream -> if (stream == RawStreams.ECG) 12 * second + second / 2 else null }
        segment.frame(ecg(3 * second, 11))
        // Once it truly delivers nothing for 10 s, it is silent since its last arrival.
        checkSilenceAt(23 * second) { 12 * second + second / 2 }
        end(24 * second)

        val events = written().filterIsInstance<EventRecord>().filter { it.event != RawEvents.STREAM_STARTED }
        assertEquals(listOf(silentSince(23 * second, RawStreams.ECG, sinceMonoNs = 12 * second + second / 2)), events)
    }

    @Test
    fun aStreamThatNeverDeliversIsWrittenSilentOnceWhenTenSecondsRunOut() {
        segment.start(header)
        segment.event(started(1 * second, RawStreams.HR))
        checkSilenceAt(11 * second - 1)
        checkSilenceAt(11 * second)
        checkSilenceAt(12 * second)
        end(13 * second)

        assertEquals(
            listOf(
                header,
                started(1 * second, RawStreams.HR),
                silentSince(11 * second, RawStreams.HR, sinceMonoNs = 1 * second),
                EndRecord(13_000, 13 * second, "user_stop"),
            ),
            written(),
        )
    }

    @Test
    fun aStreamThatStopsDeliveringIsWrittenSilentThenHeardAgainJustBeforeItsNextFrame() {
        segment.start(header)
        segment.event(started(0, RawStreams.HR))
        segment.frame(hr(1 * second))
        checkSilenceAt(11 * second)
        segment.frame(hr(20 * second))
        checkSilenceAt(29 * second)
        end(30 * second)

        assertEquals(
            listOf(
                header,
                started(0, RawStreams.HR),
                hr(1 * second),
                silentSince(11 * second, RawStreams.HR, sinceMonoNs = 1 * second),
                heard(20 * second, RawStreams.HR),
                hr(20 * second),
                EndRecord(30_000, 30 * second, "user_stop"),
            ),
            written(),
        )
    }

    /** As every stream paused for 5.1 to 5.5 s on 2026-11-28, losing nothing. */
    @Test
    fun aPauseShorterThanTenSecondsWritesNothing() {
        segment.start(header)
        segment.event(started(0, RawStreams.HR))
        segment.frame(hr(1 * second))
        checkSilenceAt(6_600_000_000L)
        segment.frame(hr(6_600_000_000L))
        checkSilenceAt(16 * second)
        end(16 * second)

        assertEquals(
            listOf(header, started(0, RawStreams.HR), hr(1 * second), hr(6_600_000_000L), EndRecord(16_000, 16 * second, "user_stop")),
            written(),
        )
    }

    @Test
    fun aDisconnectionLeavesItsDropoutToSayWhatHappenedUntilTheStreamStartsAgain() {
        segment.start(header)
        segment.event(started(0, RawStreams.HR))
        segment.frame(hr(1 * second))
        segment.disconnected(disconnect(2 * second))
        checkSilenceAt(30 * second)
        segment.event(started(31 * second, RawStreams.HR))
        checkSilenceAt(41 * second)
        end(42 * second)

        assertEquals(
            listOf(
                header,
                started(0, RawStreams.HR),
                hr(1 * second),
                disconnect(2 * second),
                started(31 * second, RawStreams.HR),
                silentSince(41 * second, RawStreams.HR, sinceMonoNs = 31 * second),
                EndRecord(42_000, 42 * second, "user_stop"),
            ),
            written(),
        )
    }

    @Test
    fun aStreamErrorEndsTheWatchOnThatStreamOnly() {
        segment.start(header)
        segment.event(started(0, RawStreams.HR))
        segment.event(started(0, RawStreams.ECG))
        segment.frame(hr(1 * second))
        segment.frame(ecg(1 * second, 10, 20))
        segment.streamError(streamError(2 * second, RawStreams.HR))
        checkSilenceAt(11 * second)
        end(12 * second)

        val silences = written().filterIsInstance<EventRecord>().filter { it.event == RawEvents.STREAM_SILENT }
        assertEquals(listOf(silentSince(11 * second, RawStreams.ECG, sinceMonoNs = 1 * second)), silences)
    }
}
