package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawFileLines
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawSchema
import com.benwrk.jabjotjai.raw.UnreadableRawFileException
import java.io.File
import java.io.IOException

/**
 * Whether nothing was recorded in [recording]: none of its segments holds an ECG, accelerometer or
 * heart-rate frame (`docs/spec.md` 0.8 item 8). Only a segment whose file is read to its end with
 * nothing but its header, events, gaps and its end counts as empty; a line that cannot be read, or
 * of a type this build does not know, counts as something recorded, so a recording is never taken
 * for empty because a line could not be read. Each file is read only as far as its first frame,
 * which comes early in any segment that has one.
 *
 * @throws java.io.IOException if a file cannot be read
 */
fun nothingRecorded(recording: Recording): Boolean = recording.segments.all { holdsNoFrame(it.file, it.header) }

/**
 * The ids of those of [recordings] in which nothing was recorded, by [holdsNothing]. One that cannot be
 * read to tell, whose check throws, is not among them, so it is never marked as holding nothing on
 * the strength of a failed read; [onUnknown] hears of it.
 */
fun idsWithNothingRecorded(
    recordings: List<Recording>,
    holdsNothing: (Recording) -> Boolean = ::nothingRecorded,
    onUnknown: (Recording, IOException) -> Unit = { _, _ -> },
): Set<String> = recordings.filter { recording ->
    try {
        holdsNothing(recording)
    } catch (e: IOException) {
        onUnknown(recording, e)
        false
    }
}.mapTo(mutableSetOf()) { it.id }

private fun holdsNoFrame(file: File, header: HeaderRecord): Boolean {
    val decode = RawSchema.parse(header.schema)?.let(RawDecoders::forSchema)
        ?: throw UnreadableRawFileException("$file declares schema ${header.schema}, which this build cannot read")
    return RawFileLines(file).use { lines ->
        lines.asSequence().none { line ->
            when (val decoded = decode(line.text)) {
                is RawLine.Record -> when (decoded.record) {
                    is HeaderRecord, is EventRecord, is GapRecord, is EndRecord -> false
                    is EcgRecord, is AccRecord, is HrRecord -> true
                }

                is RawLine.Unknown, is RawLine.Malformed -> true
            }
        }
    }
}
