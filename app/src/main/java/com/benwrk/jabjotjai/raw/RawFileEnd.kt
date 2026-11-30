package com.benwrk.jabjotjai.raw

import java.io.File
import java.io.RandomAccessFile

/**
 * What a raw file ends with: its `end` record, or the last moment it received. [RawTail] follows a
 * file as it grows and [RawFileLines] reads one onwards from a place; this reads only its last part.
 */
object RawFileEnd {

    /** Enough for several of the longest lines a segment holds, an ECG or accelerometer frame. */
    const val TAIL_BYTES: Long = 64 * 1024L

    /**
     * The complete lines in the last [tailBytes] of [file], oldest first, without their newlines. A
     * torn last line, as a crash can leave, is left out, and so is a first line that began before
     * the part read.
     */
    fun lastLineTexts(file: File, tailBytes: Long = TAIL_BYTES): List<String> {
        val (atLineStart, text) = RandomAccessFile(file, "r").use { randomAccess ->
            val start = (randomAccess.length() - tailBytes).coerceAtLeast(0L)
            // The part read starts at a line's start if it starts the file, or follows a newline.
            val atLineStart = start == 0L || randomAccess.run {
                seek(start - 1)
                read() == '\n'.code
            }
            val bytes = ByteArray((randomAccess.length() - start).toInt())
            randomAccess.seek(start)
            randomAccess.readFully(bytes)
            atLineStart to String(bytes, Charsets.UTF_8)
        }
        val lines = text.substringBeforeLast('\n', missingDelimiterValue = "").split('\n')
        return (if (atLineStart) lines else lines.drop(1)).filter { it.isNotEmpty() }
    }
}

/** When the device received this record, on both its clocks; null for a record that has no one receive time. */
fun RawRecord.receivedAt(): Stamp? = when (this) {
    is EventRecord -> Stamp(wallMs, monoNs)
    is EcgRecord -> Stamp(wallMs, monoNs)
    is AccRecord -> Stamp(wallMs, monoNs)
    is HrRecord -> Stamp(wallMs, monoNs)
    is EndRecord -> Stamp(wallMs, monoNs)
    is HeaderRecord, is GapRecord -> null
}
