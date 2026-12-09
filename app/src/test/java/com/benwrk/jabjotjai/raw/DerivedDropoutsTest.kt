package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The dropouts a segment's events and frames say, closed in the order their streams resumed, and those open at its last line. */
internal data class DerivedDropouts(val closed: List<DropoutRecord>, val open: List<DropoutRecord>)

/**
 * The dropouts of a segment worked out from its events and frames alone, its `dropout` (`gap`) records
 * and its `end` record's open ones passed over: the rule capture writes them by (`SegmentCapture`), a
 * `disconnected` event opening one for every stream that has delivered a frame in the segment, in the
 * order they first did, and a `stream_error` one for its stream if that has, unless one is open; the
 * stream's next frame closing it, from the receive time and last sample of its frame before to the
 * receive time and first sample of that frame. Whether capture need go on writing the records is open
 * (decision `0126`); this is the evidence, not something the app uses.
 */
internal fun derivedDropouts(records: Sequence<RawRecord>): DerivedDropouts {
    val lastFrames = LinkedHashMap<String, Pair<Long, Long?>>()
    val open = LinkedHashMap<String, DropoutRecord>()
    val closed = mutableListOf<DropoutRecord>()
    fun open(stream: String, reason: String) {
        if (stream in open) return
        val (monoNs, tNs) = lastFrames[stream] ?: return
        open[stream] = DropoutRecord(stream = stream, reason = reason, fromMonoNs = monoNs, fromTNs = tNs)
    }
    fun frame(stream: String, monoNs: Long, firstTNs: Long?, lastTNs: Long?) {
        open.remove(stream)?.let { closed += it.copy(toMonoNs = monoNs, toTNs = firstTNs) }
        lastFrames[stream] = monoNs to lastTNs
    }
    for (record in records) {
        when (record) {
            is EventRecord -> when (record.event) {
                RawEvents.DISCONNECTED -> lastFrames.keys.toList().forEach { open(it, RawEvents.DISCONNECTED) }
                RawEvents.STREAM_ERROR -> record.stream?.let { open(it, RawEvents.STREAM_ERROR) }
            }
            is EcgRecord -> frame(RawStreams.ECG, record.monoNs, record.tNs.firstOrNull(), record.tNs.lastOrNull())
            is AccRecord -> frame(RawStreams.ACC, record.monoNs, record.tNs.firstOrNull(), record.tNs.lastOrNull())
            is HrRecord -> frame(RawStreams.HR, record.monoNs, null, null)
            else -> Unit
        }
    }
    return DerivedDropouts(closed, open.values.toList())
}

class DerivedDropoutsTest {

    private val root = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /**
     * In every reference recording, 3.0's written by app 0.13 on an emulator among them, the dropout
     * records and an `end` record's open ones are what the events and frames say, every field and in
     * the same order. Over the 203 segments kept outside the repository, schemas 1.0 to 2.1, the same
     * held for all 45 records, written by apps 0.7.0 to 0.12.0, and the open ones of all 84 `end`
     * records (decision `0126`, Open).
     */
    @Test
    fun theDropoutRecordsOfEveryReferenceRecordingAreWhatItsEventsAndFramesSay() {
        var compared = 0
        var openCompared = 0
        for (file in root.walk().filter { it.name.endsWith(".jsonl") }.sortedBy { it.path }) {
            val records = RawReader(file).lines().use { lines -> lines.asSequence().map { (it.decoded as RawLine.Record).record }.toList() }
            val derived = derivedDropouts(records.asSequence())
            val written = records.filterIsInstance<DropoutRecord>()
            assertEquals(file.path, written, derived.closed)
            compared += written.size
            (records.last() as? EndRecord)?.let { end ->
                assertEquals(file.path, end.openDropouts, derived.open)
                openCompared += end.openDropouts.size
            }
        }
        // Not vacuous: the three of 2.1, of 3.0 and of 1.2's part of 20261128T121407Z-ea1f, and the three
        // open at the end of 2.1 and of 3.0.
        assertEquals(9, compared)
        assertEquals(6, openCompared)
    }

    /** A rule that differed from capture's would not pass: a `stream_error` opening every stream's, as a disconnection does. */
    @Test
    fun aStreamErrorOpensOnlyItsOwnStreamsDropout() {
        val derived = derivedDropouts(
            sequenceOf(
                Samples.hr.copy(monoNs = 1),
                Samples.ecg.copy(monoNs = 2),
                EventRecord(wallMs = 0, monoNs = 3, event = RawEvents.STREAM_ERROR, stream = RawStreams.ECG),
                Samples.hr.copy(monoNs = 4),
                Samples.ecg.copy(monoNs = 5),
            ),
        )
        val ecg = Samples.ecg.tNs
        assertEquals(
            listOf(DropoutRecord(RawStreams.ECG, RawEvents.STREAM_ERROR, fromMonoNs = 2, toMonoNs = 5, fromTNs = ecg.last(), toTNs = ecg.first())),
            derived.closed,
        )
        assertTrue(derived.open.isEmpty())
    }
}
