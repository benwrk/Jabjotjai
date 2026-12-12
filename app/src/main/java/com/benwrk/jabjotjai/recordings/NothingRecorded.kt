package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import java.io.File
import java.io.IOException

/**
 * Whether nothing was recorded in [recording]: none of its segments holds an ECG, accelerometer or
 * heart-rate frame (`docs/spec.md` `nothing-recorded-to-bin`). Only a segment whose file is read to its end with
 * nothing but its header, events and end, and an older schema's dropout records, counts as empty; a
 * line that cannot be read, or of a type this build does not know, counts as something recorded, so a
 * recording is never taken for empty because a line could not be read. Each file is read only as far
 * as its first frame, which comes early in any segment that has one.
 *
 * @throws java.io.IOException if a file cannot be read
 */
fun nothingRecorded(recording: Recording): Boolean = recording.segments.all { holdsNoFrame(it.file) }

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

/** [file]'s lines are decoded as its header says, and one of a schema this build cannot read throws. */
private fun holdsNoFrame(file: File): Boolean = RawReader(file).lines().use { lines ->
    lines.asSequence().none { line ->
        when (val decoded = line.decoded) {
            is RawLine.Record -> when (decoded.record) {
                is HeaderRecord, is EventRecord, is EndRecord -> false
                is EcgRecord, is AccRecord, is HrRecord -> true
            }

            is RawLine.Retired -> false

            is RawLine.Unknown, is RawLine.Malformed -> true
        }
    }
}
