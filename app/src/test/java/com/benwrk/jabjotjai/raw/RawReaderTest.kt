package com.benwrk.jabjotjai.raw

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.time.Duration.Companion.milliseconds

/**
 * These run against real files and, when following one, real time, with a short poll interval.
 * Every file the reader is to decode starts with a header, as every file the writer produces does.
 */
class RawReaderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val timeoutMs = 5_000L

    private fun newFile(): File = File(temp.root, "segment.jsonl")

    private fun line(record: RawRecord): String = RawCodec.encode(record) + "\n"

    /** A header line, which a finished file needs before the lines a case is about. */
    private val headerLine = line(Samples.header)

    private val headerBytes = headerLine.toByteArray(Charsets.UTF_8).size.toLong()

    private fun file(text: String): File = newFile().apply { writeBytes(text.toByteArray(Charsets.UTF_8)) }

    private fun CoroutineScope.follow(reader: RawReader, from: RawReader.Start = RawReader.Start.Beginning): Pair<Channel<RawLine>, Job> {
        val received = Channel<RawLine>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) { reader.follow(from, pollIntervalMs = 5).collect { received.send(it.decoded) } }
        return received to job
    }

    /** What following [file] to its end emits: each line's offset and what it decodes to. */
    private suspend fun followed(file: File, from: RawReader.Start = RawReader.Start.Beginning): List<Pair<Long, RawLine>> =
        withTimeout(timeoutMs.milliseconds) { RawReader(file).follow(from, pollIntervalMs = 5).map { it.offset to it.decoded }.toList() }

    private suspend fun failureOf(file: File): Throwable? {
        var failure: Throwable? = null
        withTimeout(timeoutMs.milliseconds) { RawReader(file).follow(pollIntervalMs = 5).catch { failure = it }.collect {} }
        return failure
    }

    /** The lines of a finished [file] from [from], each as its offset and text. */
    private fun linesOf(file: File, from: Long = 0L, bufferBytes: Int = 4): List<Pair<Long, String>> =
        RawReader(file, bufferBytes).lines(from).use { lines -> lines.asSequence().map { it.offset to it.text }.toList() }

    private fun lastTextsOf(file: File, tailBytes: Long): List<String> = RawReader(file).lastLines(tailBytes).map { it.text }

    // Following a growing file.

    @Test
    fun waitsForTheHeaderOfANewFileThenEmitsWhatIsAppended() = runBlocking {
        val file = newFile()
        RawWriter.create(file, monoNs = { 0L }).use { writer ->
            // The file exists but is empty: the reader has to wait for the header.
            val (received, job) = follow(RawReader(file))
            delay(50.milliseconds)
            writer.write(Samples.header)
            assertEquals(RawLine.Record(Samples.header), withTimeout(timeoutMs.milliseconds) { received.receive() })
            writer.write(Samples.ecg)
            assertEquals(RawLine.Record(Samples.ecg), withTimeout(timeoutMs.milliseconds) { received.receive() })
            job.cancel()
        }
    }

    @Test
    fun holdsATornLineBackUntilItsNewlineArrives() = runBlocking {
        val file = newFile().apply { writeText(headerLine) }
        val text = line(Samples.ecg)
        val (received, job) = follow(RawReader(file))
        assertEquals(RawLine.Record(Samples.header), withTimeout(timeoutMs.milliseconds) { received.receive() })

        file.appendText(text.substring(0, 25))
        delay(150.milliseconds)
        assertNull("a torn line must not be emitted", received.tryReceive().getOrNull())

        file.appendText(text.substring(25))
        // The positive half: the same reader does emit once the line is whole.
        assertEquals(RawLine.Record(Samples.ecg), withTimeout(timeoutMs.milliseconds) { received.receive() })
        job.cancel()
    }

    /**
     * A buffer far smaller than any line, so each line is put together from many reads, and one
     * arrives in two parts with a wait between them; a line before it holds characters outside
     * ASCII, so counting characters rather than bytes would put every later offset wrong.
     */
    @Test
    fun aLineReadInPartsStartsAtTheByteOffsetWhereItBegins() = runBlocking {
        val file = newFile().apply { writeText(headerLine) }
        val settings = line(Samples.settings.copy(value = "µV ±"))
        val ecg = line(Samples.ecg)
        val received = Channel<Pair<Long, RawLine>>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) { RawReader(file, bufferBytes = 7).follow(pollIntervalMs = 5).collect { received.send(it.offset to it.decoded) } }
        assertEquals(0L to RawLine.Record(Samples.header), withTimeout(timeoutMs.milliseconds) { received.receive() })

        file.appendText(settings + ecg.substring(0, 25))
        val settingsAt = headerBytes
        assertEquals(settingsAt to RawLine.Record(Samples.settings.copy(value = "µV ±")), withTimeout(timeoutMs.milliseconds) { received.receive() })
        delay(150.milliseconds)
        assertNull("a torn line must not be emitted", received.tryReceive().getOrNull())

        file.appendText(ecg.substring(25) + line(Samples.hr))
        val ecgAt = settingsAt + settings.toByteArray(Charsets.UTF_8).size
        assertEquals(ecgAt to RawLine.Record(Samples.ecg), withTimeout(timeoutMs.milliseconds) { received.receive() })
        assertEquals(ecgAt + ecg.length to RawLine.Record(Samples.hr), withTimeout(timeoutMs.milliseconds) { received.receive() })
        job.cancel()
    }

    @Test
    fun startingNearTheEndSkipsToTheNextCompleteLine() = runBlocking {
        val file = newFile().apply { writeText(headerLine + line(Samples.hr) + line(Samples.ecg)) }
        // Lands inside the hr line, so the first line emitted is the ecg one.
        val from = RawReader.Start.NearEnd(bytes = line(Samples.ecg).length + 5L)
        val (received, job) = follow(RawReader(file), from)
        assertEquals(RawLine.Record(Samples.ecg), withTimeout(timeoutMs.milliseconds) { received.receive() })
        job.cancel()
    }

    @Test
    fun startingExactlyAtALineStartDoesNotDropThatLine() = runBlocking {
        val file = newFile().apply { writeText(headerLine + line(Samples.hr) + line(Samples.ecg)) }
        val from = RawReader.Start.NearEnd(bytes = line(Samples.ecg).length.toLong())
        val (received, job) = follow(RawReader(file), from)
        assertEquals(RawLine.Record(Samples.ecg), withTimeout(timeoutMs.milliseconds) { received.receive() })
        job.cancel()
    }

    @Test
    fun completesAfterTheEndRecord() = runBlocking {
        val file = newFile().apply { writeText(headerLine + line(Samples.end)) }
        assertEquals(listOf(RawLine.Record(Samples.header), RawLine.Record(Samples.end)), followed(file).map { it.second })
    }

    /** Said once for each stretch written, not at every look at a file nothing is written to. */
    @Test
    fun saysWhenEveryLineWrittenSoFarHasBeenEmitted() = runBlocking {
        val file = newFile().apply { writeText(headerLine + line(Samples.hr)) }
        val received = Channel<RawReader.Followed>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) { RawReader(file).followWithEnds(pollIntervalMs = 5).collect { received.send(it) } }
        fun said(followed: RawReader.Followed) = (followed as? RawReader.Line)?.let { (it.decoded as RawLine.Record).record } ?: followed

        val first = withTimeout(timeoutMs.milliseconds) { List(3) { said(received.receive()) } }
        assertEquals(listOf(Samples.header, Samples.hr, RawReader.AtEnd), first)
        delay(50.milliseconds)
        assertNull("nothing said again while nothing is written", received.tryReceive().getOrNull())

        file.appendText(line(Samples.ecg))
        val second = withTimeout(timeoutMs.milliseconds) { List(2) { said(received.receive()) } }
        assertEquals(listOf(Samples.ecg, RawReader.AtEnd), second)
        file.appendText(line(Samples.end))
        withTimeout(timeoutMs.milliseconds) { job.join() }
    }

    @Test
    fun reportsAMalformedLineInsteadOfSkippingIt() = runBlocking {
        val file = newFile().apply { writeText(headerLine + "not json\n" + line(Samples.end)) }
        val lines = followed(file).map { it.second }
        assertEquals(3, lines.size)
        assertTrue(lines[1] is RawLine.Malformed)
        assertEquals(RawLine.Record(Samples.end), lines[2])
    }

    @Test
    fun readsANewerMinorSkippingWhatItDoesNotKnow() = runBlocking {
        val newerHeader = RawCodec.encode(Samples.header.copy(schema = "3.7"))
            .replace("\"sensor_epoch\"", "\"added_in_3_7\":true,\"sensor_epoch\"")
        val file = newFile().apply {
            writeText(newerHeader + "\n" + """{"type":"annotation","text":"x"}""" + "\n" + line(Samples.hr) + line(Samples.end))
        }
        assertEquals(
            listOf(
                RawLine.Record(Samples.header.copy(schema = "3.7")),
                RawLine.Unknown("annotation"),
                RawLine.Record(Samples.hr),
                RawLine.Record(Samples.end),
            ),
            followed(file).map { it.second },
        )
    }

    @Test
    fun refusesAFileWhoseSchemaMajorItCannotRead() = runBlocking {
        val file = newFile().apply { writeText(line(Samples.header.copy(schema = "4.0")) + line(Samples.end)) }
        val failure = failureOf(file)
        assertTrue("expected UnreadableRawFileException, got $failure", failure is UnreadableRawFileException)
    }

    @Test
    fun refusesAFileThatDoesNotStartWithAHeader() = runBlocking {
        val file = newFile().apply { writeText(line(Samples.ecg) + line(Samples.end)) }
        val failure = failureOf(file)
        assertTrue("expected UnreadableRawFileException, got $failure", failure is UnreadableRawFileException)
    }

    @Test
    fun failsIfTheFileGetsShorter() = runBlocking {
        val file = newFile().apply { writeText(headerLine) }
        val failure = Channel<Throwable>(1)
        val received = Channel<RawLine>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) {
            RawReader(file).follow(pollIntervalMs = 5)
                .catch { failure.send(it) }
                .collect { received.send(it.decoded) }
        }
        // Wait until the header has been read, so the shrink happens behind the read position.
        assertEquals(RawLine.Record(Samples.header), withTimeout(timeoutMs.milliseconds) { received.receive() })
        RandomAccessFile(file, "rw").use { it.setLength(0) }
        val thrown = withTimeout(timeoutMs.milliseconds) { failure.receive() }
        assertTrue(thrown is IOException && thrown !is UnreadableRawFileException)
        job.cancel()
    }

    @Test
    fun eachLineComesWithTheByteOffsetWhereItStarts() = runBlocking {
        // The settings event carries a non-ASCII value, so characters and bytes differ.
        val records = listOf(Samples.header, Samples.ecg, Samples.settings.copy(value = "µV ±"), Samples.hr, Samples.end)
        val texts = records.map(::line)
        val file = newFile().apply { writeText(texts.joinToString("")) }
        val expectedOffsets = texts.runningFold(0L) { offset, text -> offset + text.toByteArray(Charsets.UTF_8).size }.dropLast(1)

        val read = followed(file)

        assertEquals(expectedOffsets, read.map { it.first })
        assertEquals(records.map { RawLine.Record(it) }, read.map { it.second })
    }

    @Test
    fun startingAtAReportedOffsetResumesAtThatLine() = runBlocking {
        val records = listOf(Samples.header, Samples.ecg, Samples.settings.copy(value = "µV ±"), Samples.hr, Samples.acc, Samples.end)
        val file = newFile().apply { writeText(records.joinToString("") { line(it) }) }
        val all = followed(file)

        for (startIndex in 1 until all.size) {
            assertEquals("from line $startIndex", all.drop(startIndex), followed(file, RawReader.Start.At(all[startIndex].first)))
        }
    }

    @Test
    fun anOffsetInsideALineMovesOnToTheNextLine() = runBlocking {
        val records = listOf(Samples.header, Samples.ecg, Samples.hr, Samples.end)
        val file = newFile().apply { writeText(records.joinToString("") { line(it) }) }
        val all = followed(file)
        assertEquals(all.drop(2), followed(file, RawReader.Start.At(all[1].first + 3)))
    }

    @Test
    fun eachLineIsDecodedBeforeItIsEmitted() = runBlocking {
        val file = newFile().apply { writeText(headerLine + line(Samples.end)) }
        // The reader's own dispatcher decodes; a collector finds each line already decoded.
        val decodedThere = RawReader(file).follow(pollIntervalMs = 5).map { it.isDecoded() }.toList()
        assertEquals(listOf(true, true), decodedThere)
    }

    // The header.

    @Test
    fun theHeaderIsReadOrNullWhileItIsIncomplete() {
        val file = newFile().apply { writeText(RawCodec.encode(Samples.header).substring(0, 10)) }
        assertNull(RawReader(file).header())
        file.writeText(headerLine + line(Samples.ecg))
        assertEquals(Samples.header, RawReader(file).header())
    }

    @Test
    fun theHeaderOfAnUnknownMajorIsRefused() {
        val file = newFile().apply { writeText(line(Samples.header.copy(schema = "4.0"))) }
        assertThrows(UnreadableRawFileException::class.java) { RawReader(file).header() }
    }

    // A finished file, onwards from a place.

    @Test
    fun offsetsCountBytesSoALineAfterOneOutsideAsciiStartsWhereItIs() {
        // "é" is one character and two bytes.
        val text = headerLine + "{\"model\":\"é\"}\n{\"b\":2}\n"
        val lines = linesOf(file(text))
        assertEquals(listOf("{\"model\":\"é\"}", "{\"b\":2}"), lines.drop(1).map { it.second })
        val second = lines[2].first
        assertEquals(headerBytes + 15L, second)
        // Counting characters, as a reader of text would, gives one fewer: inside the line before.
        assertEquals(14, "{\"model\":\"é\"}\n".length)
        // Starting at the reported offset reads exactly that line.
        assertEquals(listOf(second to "{\"b\":2}"), linesOf(file(text), from = second))
    }

    @Test
    fun linesLongerThanTheBufferAreReadWhole() {
        val text = headerLine + "abcdefghij\nkl\n"
        assertEquals(
            listOf(0L to headerLine.trimEnd('\n'), headerBytes to "abcdefghij", headerBytes + 11 to "kl"),
            linesOf(file(text), bufferBytes = 3),
        )
    }

    @Test
    fun startingPartWayThroughALineMovesOnToTheNextWholeOne() {
        val text = headerLine + "first line\nsecond\n"
        assertEquals(listOf(headerBytes + 11 to "second"), linesOf(file(text), from = headerBytes + 3))
        // Right after a newline is a line's start, so nothing is passed over.
        assertEquals(listOf(headerBytes + 11 to "second"), linesOf(file(text), from = headerBytes + 11))
    }

    @Test
    fun aLastLineWithoutItsNewlineIsLeftOut() {
        assertEquals(listOf("whole"), linesOf(file(headerLine + "whole\n{\"type\":\"ecg\",\"cut")).drop(1).map { it.second })
    }

    @Test
    fun anEmptyFileAndAStartAtTheEndHaveNoLines() {
        assertEquals(emptyList<Pair<Long, String>>(), linesOf(file("")))
        assertEquals(emptyList<Pair<Long, String>>(), linesOf(file(headerLine + "a\n"), from = headerBytes + 2))
        assertEquals(emptyList<Pair<Long, String>>(), linesOf(file(headerLine + "a\n"), from = headerBytes + 99))
    }

    @Test
    fun linesAreDecodedByTheHeadersSchemaOnlyWhenAskedFor() {
        // A 1.x file names the sensor's information event `device_info`; it reads as 2.0 names it.
        val header1 = RawCodec.encode(Samples.header.copy(schema = "1.2")).replace("\"segment\"", "\"session\"").replace("\"device\"", "\"phone\"")
        val info = RawCodec.encode(EventRecord(wallMs = 1, monoNs = 2, event = RawEvents.SENSOR_INFO, key = "model", value = "H10"))
        val file = file(header1 + "\n" + info.replace(RawEvents.SENSOR_INFO, "device_info") + "\n" + line(Samples.ecg))
        RawReader(file).lines().use { lines ->
            val all = lines.asSequence().toList()
            assertEquals(listOf(RecordType.HEADER, RecordType.EVENT, RecordType.ECG), all.map { it.type })
            assertTrue("nothing is decoded until asked for", all.none { it.isDecoded() })
            assertEquals(RawLine.Record(Samples.header.copy(schema = "1.2", build = null, timeZone = null)), all[0].decoded)
            assertEquals(RawLine.Record(EventRecord(wallMs = 1, monoNs = 2, event = RawEvents.SENSOR_INFO, key = "model", value = "H10")), all[1].decoded)
            assertFalse("a line not asked for stays undecoded", all[2].isDecoded())
        }
    }

    @Test
    fun aFileOfASchemaItCannotReadIsRefusedBeforeAnyLine() {
        val file = file(line(Samples.header.copy(schema = "4.0")) + line(Samples.hr))
        assertThrows(UnreadableRawFileException::class.java) { RawReader(file).lines() }
        assertThrows(UnreadableRawFileException::class.java) { RawReader(file).lines(from = 50) }
        assertThrows(UnreadableRawFileException::class.java) { RawReader(file).lastLines() }
    }

    // Both ways of reading onwards agree.

    @Test
    fun anOffsetFollowingReportsIsAStartForAFinishedFileAndTheOtherWayRound() = runBlocking {
        val records = listOf(Samples.header, Samples.ecg, Samples.settings.copy(value = "µV ±"), Samples.hr, Samples.acc, Samples.end)
        val file = newFile().apply { writeText(records.joinToString("") { line(it) }) }
        val followedAll = followed(file)
        val finishedAll = RawReader(file).lines().use { lines -> lines.asSequence().map { it.offset to it.decoded }.toList() }
        assertEquals(6, followedAll.size)
        assertEquals(followedAll, finishedAll)
        for (i in followedAll.indices) {
            val offset = followedAll[i].first
            val finished = RawReader(file).lines(offset).use { lines -> lines.asSequence().map { it.offset to it.decoded }.toList() }
            assertEquals("from line $i", followedAll.drop(i), finished)
        }
        // Part-way through a line, both move on to the next; not the end's, which following would
        // pass over and then wait after for ever.
        for (i in 0 until followedAll.size - 1) {
            val inside = followedAll[i].first + 1
            val finished = RawReader(file).lines(inside).use { lines -> lines.asSequence().map { it.offset to it.decoded }.toList() }
            assertEquals("inside line $i", followedAll.drop(i + 1), finished)
            assertEquals("inside line $i", followedAll.drop(i + 1), followed(file, RawReader.Start.At(inside)))
        }
    }

    // Only what a file ends with.

    @Test
    fun aFileShorterThanThePartReadKeepsItsFirstLine() {
        assertEquals(listOf(headerLine.trimEnd('\n'), "one", "two"), lastTextsOf(file(headerLine + "one\ntwo\n"), tailBytes = 10_000))
    }

    @Test
    fun aLineBegunBeforeThePartReadIsLeftOut() {
        // The last 6 bytes are "e\ntwo\n": the "e" ends "one", which began before them.
        assertEquals(listOf("two"), lastTextsOf(file(headerLine + "one\ntwo\n"), tailBytes = 6))
    }

    @Test
    fun aPartThatStartsJustAfterANewlineKeepsItsFirstLine() {
        // The last 4 bytes are "two\n", and the byte before them is the newline ending "one".
        assertEquals(listOf("two"), lastTextsOf(file(headerLine + "one\ntwo\n"), tailBytes = 4))
        assertEquals(listOf("one", "two"), lastTextsOf(file(headerLine + "one\ntwo\n"), tailBytes = 8))
    }

    @Test
    fun aTornLastLineIsLeftOut() {
        assertEquals(listOf("one"), lastTextsOf(file(headerLine + "one\ntw"), tailBytes = 7))
        assertEquals(emptyList<String>(), lastTextsOf(file("on"), tailBytes = 100))
        assertEquals(emptyList<String>(), lastTextsOf(file(""), tailBytes = 100))
    }

    @Test
    fun aLineTheWholePartFallsInsideIsNotReturned() {
        // Only "ee" of "threee" is read: neither its start nor its end.
        assertEquals(emptyList<String>(), lastTextsOf(file(headerLine + "one\nthreee"), tailBytes = 2))
    }

    @Test
    fun theLastLinesDecodeAsTheHeaderSays() {
        val file = file(headerLine + line(Samples.hr) + line(Samples.end))
        assertEquals(listOf(RawLine.Record(Samples.end)), RawReader(file).lastLines(tailBytes = line(Samples.end).length.toLong()).map { it.decoded })
    }
}
