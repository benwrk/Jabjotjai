package com.benwrk.jabjotjai.raw

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.time.Duration.Companion.milliseconds

/**
 * The one reader of raw files, in three ways: [follow] a file as it grows, as the live monitor does
 * (`AGENTS.md`, "Live is a reader tailing the raw file"); read a finished one onwards from a place,
 * [lines]; and read only what it ends with, [lastLines]. All three split the file into lines with
 * one [LineSplitter], so they agree on where each line starts, and none returns a last line whose
 * newline has not arrived, as a crash can leave. Offsets count bytes, not characters, so a place one
 * way reports is a place another can start from even after a line holding a character outside
 * ASCII. Lines are decoded as the file's header says (decision `0006`).
 *
 * @param bufferBytes how much is read at a time
 */
class RawReader(private val file: File, private val bufferBytes: Int = BUFFER_BYTES) {

    /** Where [follow] starts. */
    sealed interface Start {
        data object Beginning : Start

        /**
         * About [bytes] before the current end of the file, moved forward to the start of the
         * next complete line.
         */
        data class NearEnd(val bytes: Long) : Start

        /**
         * At [offset], a line's start as a [Line] reported it. An offset that is not a line's start
         * is moved forward to the start of the next complete line.
         */
        data class At(val offset: Long) : Start
    }

    /** What [followWithEnds] comes to: a [Line], or [AtEnd]. */
    sealed interface Followed

    /** Every line written so far has been read; a line after this was written later. */
    data object AtEnd : Followed

    /**
     * A complete line of the file, without its newline: the byte offset where it starts, its text,
     * and its [type] and [monoNs] as told from the text. [decoded] decodes it the first time it is
     * asked for, so a reader that passes over a line by its type does no decoding.
     */
    class Line internal constructor(val offset: Long, val text: String, private val decode: (String) -> RawLine) : Followed {

        /** The record type the line opens with (see [RecordType.of]). */
        val type: RecordType? = RecordType.of(text)

        /** The time in the line's `mono_ns` field, found without decoding it (see [monoNsOf]). */
        val monoNs: Long? get() = monoNsOf(text)

        private var decodedLine: RawLine? = null

        /**
         * The line decoded by the decoder its file's header calls for.
         *
         * @throws UnreadableRawFileException if the file had no complete first line when it was
         *   opened, so no header to decode it by
         */
        val decoded: RawLine get() = decodedLine ?: decode(text).also { decodedLine = it }

        /** Whether [decoded] has been worked out yet, so tests can check what is decoded and where. */
        internal fun isDecoded(): Boolean = decodedLine != null

        override fun toString(): String = "Line(offset=$offset, text=$text)"
    }

    /**
     * Waits for the file's header, chooses a decoder from the schema it declares, then emits each
     * complete line from [from] onwards and keeps waiting for more until an [EndRecord] has been
     * emitted. A line whose newline has not arrived yet is held back until it does, which also
     * leaves a crash's torn last line alone. Lines are read and decoded on [dispatcher], so a
     * collector on the main thread does no decoding. The file must already exist.
     *
     * @throws UnreadableRawFileException if the file does not start with a header, or its schema
     *   major is one this build cannot read
     * @throws IOException if the file gets shorter, which an append-only file never does
     */
    fun follow(
        from: Start = Start.Beginning,
        pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): Flow<Line> = followWithEnds(from, pollIntervalMs, dispatcher).filterIsInstance()

    /**
     * As [follow], saying [AtEnd] each time every line written so far has been emitted: for a reader
     * that has to show what there is without waiting for a next line, which with the sensor
     * disconnected may never come.
     */
    fun followWithEnds(
        from: Start = Start.Beginning,
        pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): Flow<Followed> = flow {
        val decode = RawDecoders.forHeaderLine(awaitFirstLine(pollIntervalMs), file)
        RandomAccessFile(file, "r").use { access ->
            val start = when (from) {
                Start.Beginning -> 0L
                is Start.NearEnd -> (access.length() - from.bytes).coerceAtLeast(0L)
                is Start.At -> from.offset.coerceIn(0L, access.length())
            }
            val splitter = LineSplitter(access, start, bufferBytes)
            var saidAtEnd = false
            while (true) {
                val text = splitter.next()
                if (text == null) {
                    val length = access.length()
                    if (length < splitter.position) {
                        throw IOException("raw file shrank from ${splitter.position} to $length bytes: $file")
                    }
                    if (length == splitter.position || splitter.read() <= 0) {
                        if (!saidAtEnd) emit(AtEnd)
                        saidAtEnd = true
                        delay(pollIntervalMs.milliseconds)
                    }
                    continue
                }
                saidAtEnd = false
                val line = Line(splitter.lineOffset, text, decode)
                // Decoded here, on the reader's dispatcher, rather than by whoever collects.
                val decoded = line.decoded
                emit(line)
                if (decoded is RawLine.Record && decoded.record is EndRecord) return@flow
            }
        }
    }.flowOn(dispatcher)

    /**
     * The lines from [from] to the file's current end, without waiting for more: from a line's
     * start, such as an offset a [Line] reported, or else from the start of the next complete line.
     * A last line without its newline is left out. A line is decoded only if its [Line.decoded] is
     * asked for. Close it, or read it with `use`, so the file is closed however reading stops.
     *
     * @throws UnreadableRawFileException if the file's first line is not a header, or its schema
     *   major is one this build cannot read
     */
    fun lines(from: Long = 0L): Lines = Lines(from)

    /** The lines [lines] returns, one at a time. */
    inner class Lines internal constructor(from: Long) :
        Iterator<Line>,
        Closeable {

        private val access = RandomAccessFile(file, "r")
        private val decode: (String) -> RawLine
        private val splitter: LineSplitter
        private var next: Line? = null
        private var finished = false

        init {
            try {
                // Chosen now, so a file of a schema this build cannot read fails here, before any line.
                decode = firstLineText()?.let { RawDecoders.forHeaderLine(it, file) } ?: { _: String ->
                    throw UnreadableRawFileException("$file had no complete first line when it was opened, so no header to decode it by")
                }
                splitter = LineSplitter(access, from.coerceIn(0L, access.length()), bufferBytes)
            } catch (e: Exception) {
                access.close()
                throw e
            }
        }

        override fun hasNext(): Boolean {
            while (next == null && !finished) {
                val text = splitter.next()
                if (text != null) {
                    next = Line(splitter.lineOffset, text, decode)
                } else if (splitter.read() <= 0) {
                    finished = true
                }
            }
            return next != null
        }

        override fun next(): Line {
            if (!hasNext()) throw NoSuchElementException()
            return next!!.also { next = null }
        }

        override fun close() = access.close()
    }

    /**
     * The complete lines in the last [tailBytes] of the file, oldest first: what it ends with, its
     * `end` record or the last moment it received, read without reading the rest. A line begun
     * before the part read is left out, and so is a torn last line.
     *
     * @throws UnreadableRawFileException as [lines] does
     */
    fun lastLines(tailBytes: Long = TAIL_BYTES): List<Line> =
        lines(from = (file.length() - tailBytes).coerceAtLeast(0L)).use { it.asSequence().toList() }

    /**
     * The file's header, decoded with the decoder its own schema calls for, or null if the file has
     * no complete line yet.
     *
     * @throws UnreadableRawFileException if the first line is not a header this build can read
     */
    fun header(): HeaderRecord? {
        val text = firstLineText() ?: return null
        val line = RawDecoders.forHeaderLine(text, file)(text)
        return ((line as? RawLine.Record)?.record as? HeaderRecord)
            ?: throw UnreadableRawFileException("the first line of $file does not decode as a header: $line")
    }

    /** The file's first line, once it is complete. A new file is empty until its header lands. */
    private suspend fun awaitFirstLine(pollIntervalMs: Long): String {
        while (true) {
            firstLineText()?.let { return it }
            delay(pollIntervalMs.milliseconds)
        }
    }

    /** The file's first line without its newline, or null if no line is complete yet. */
    private fun firstLineText(): String? = RandomAccessFile(file, "r").use { access ->
        val splitter = LineSplitter(access, 0L, FIRST_LINE_BUFFER_BYTES)
        var text = splitter.next()
        while (text == null && splitter.read() > 0) text = splitter.next()
        text
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS: Long = 20L

        /** Enough for several of the longest lines a segment holds, an ECG or accelerometer frame. */
        const val TAIL_BYTES: Long = 64 * 1024L

        private const val BUFFER_BYTES = 64 * 1024

        /** A header line is well under this, so reading one takes a single read. */
        private const val FIRST_LINE_BUFFER_BYTES = 4 * 1024
    }
}

/**
 * Splits a raw file's bytes into complete lines from [start], each with the byte offset where it
 * starts. Every way [RawReader] reads goes through one, so they agree on where a line starts, on
 * passing over a line begun before [start], and on holding back a last line whose newline has not
 * arrived.
 */
private class LineSplitter(private val access: RandomAccessFile, start: Long, bufferBytes: Int) {

    private val buffer = ByteArray(bufferBytes)

    /** The bytes of a line begun in an earlier fill of [buffer]. */
    private val carry = ByteArrayOutputStream()

    /** The file offset of [buffer]'s first byte, how many bytes it holds, and the next to look at. */
    private var bufferStart = start
    private var length = 0
    private var index = 0

    /** Where the line being read starts. */
    private var lineStart = start

    /** Whether reading is still passing over a line begun before [start]. */
    private var skipping = start > 0L && access.run {
        seek(start - 1)
        read() != NEWLINE.toInt()
    }

    /** Where the line [next] last returned starts. */
    var lineOffset = start
        private set

    /** The end of what has been read so far, where [read] goes on from. */
    val position: Long get() = bufferStart + length

    /**
     * The next complete line in what has been read so far, without its newline, or null once all
     * of it has been split; a line still without its newline is kept for [read] to bring the rest.
     */
    fun next(): String? {
        while (index < length) {
            var newline = index
            while (newline < length && buffer[newline] != NEWLINE) newline++
            if (newline == length) {
                if (!skipping) carry.write(buffer, index, length - index)
                index = length
                return null
            }
            val text = when {
                skipping -> null
                carry.size() == 0 -> String(buffer, index, newline - index, Charsets.UTF_8)
                else -> {
                    carry.write(buffer, index, newline - index)
                    String(carry.toByteArray(), Charsets.UTF_8).also { carry.reset() }
                }
            }
            skipping = false
            val offset = lineStart
            index = newline + 1
            lineStart = bufferStart + index
            if (text != null) {
                lineOffset = offset
                return text
            }
        }
        return null
    }

    /**
     * Reads on from [position], as much as the buffer holds, once [next] has split everything
     * before it. Returns how many bytes it read: none, 0 or less, at the file's current end.
     */
    fun read(): Int {
        check(index >= length) { "read before everything already read was split" }
        bufferStart += length
        length = 0
        index = 0
        access.seek(bufferStart)
        val read = access.read(buffer)
        if (read > 0) length = read
        return read
    }

    private companion object {
        const val NEWLINE = '\n'.code.toByte()
    }
}

/** When the device received this record, on both its clocks, or wrote it, for an end; null for a header, whose time is its `start`. */
fun RawRecord.receivedAt(): Stamp? = when (this) {
    is EventRecord -> Stamp(wallMs, monoNs)
    is EcgRecord -> Stamp(wallMs, monoNs)
    is AccRecord -> Stamp(wallMs, monoNs)
    is HrRecord -> Stamp(wallMs, monoNs)
    is EndRecord -> Stamp(wallMs, monoNs)
    is HeaderRecord -> null
}
