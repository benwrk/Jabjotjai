package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.receivedAt
import java.io.File
import java.io.IOException

/** How one segment of a recording ended, as its file's last lines, the note beside it and what the app kept tell. */
sealed interface SegmentEnding {
    /**
     * Ended by the app itself for [reason], such as `user_stop`: as its `end` record says, or, where a
     * full device kept that record out, as the app kept it beside what it remembers (decision `0081`).
     */
    data class Ended(val reason: String) : SegmentEnding

    /** Ended without its `end` record, the app not knowing why, and noted afterwards (decision `0013`). */
    data class Noted(val note: EndingNote) : SegmentEnding

    /**
     * Neither: the segment is still being written, or it ended before the app wrote ending notes,
     * or the app has not looked at it since.
     */
    data object Open : SegmentEnding

    /** Its ending note is there but cannot be read. */
    data class NoteUnreadable(val message: String) : SegmentEnding
}

/**
 * One segment, as the first and last lines of its [file] tell: [last] is when it received its
 * last complete line, or null if it holds only its header.
 */
data class Segment(
    val file: File,
    val header: HeaderRecord,
    val bytes: Long,
    val last: Stamp?,
    val ending: SegmentEnding,
) {
    val id: String get() = header.segment

    /** Its last moment on the wall clock: its last line, or its start if it has none after the header. */
    val lastWallMs: Long get() = last?.wallMs ?: header.start.wallMs
}

/**
 * Everything from Start to Stop: the first segment and every segment it was resumed into (decision
 * `0013`), oldest first. The unit the user sees, starts, deletes and restores; its [id] is its
 * first segment's.
 */
data class Recording(val segments: List<Segment>) {
    init {
        require(segments.isNotEmpty()) { "a recording has at least one segment" }
    }

    val id: String get() = segments.first().id
    val startWallMs: Long get() = segments.first().header.start.wallMs

    /** Its last moment on the wall clock, which the device's clock being set can move. */
    val lastWallMs: Long get() = segments.last().lastWallMs

    /** From its first segment's start to its last segment's last line; never negative, whatever the clock did. */
    val durationMs: Long get() = (lastWallMs - startWallMs).coerceAtLeast(0L)

    /** The sensor its last segment connected to. */
    val sensor: Sensor get() = segments.last().header.sensor

    /** How many times the app was stopped and then resumed it: one fewer than its segments. */
    val interruptions: Int get() = segments.size - 1

    /**
     * The time not recorded between its segments, on the wall clock: from each segment's last line
     * to the next one's start, while the app was stopped. A resumed segment's wait for its sensor is
     * not part of it: the app was capturing then, and the wait counts as a dropout of that segment
     * once it has lasted a minute, as at Start (decision `0078`, [com.benwrk.jabjotjai.raw.DropoutTracker]).
     * Dropouts within a segment are not counted here: finding them needs the whole file, which is read
     * once and its count kept (see [DropoutCounts] and [RecordingDropouts]).
     */
    val interruptedMs: Long
        get() = segments.zipWithNext { earlier, later -> (later.header.start.wallMs - earlier.lastWallMs).coerceAtLeast(0L) }.sum()

    val ending: SegmentEnding get() = segments.last().ending
    val bytes: Long get() = segments.sumOf { it.bytes }

    /** Its first segment continues one whose file is not here, so its beginning is missing. */
    val beginningMissing: Boolean get() = segments.first().header.continues != null

    fun holds(file: File): Boolean = segments.any { it.file == file }
}

/** A raw file that cannot be listed, and why. It is reported, never dropped. */
data class UnreadableFile(val file: File, val message: String)

/** What [RecordingIndex.read] found: the recordings, newest first, and the files it could not read. */
data class RecordingList(val recordings: List<Recording>, val unreadable: List<UnreadableFile>) {
    companion object {
        val EMPTY = RecordingList(emptyList(), emptyList())
    }
}

/**
 * Lists the recordings in a raw directory. Only each file's first line, its last part and the note
 * beside it are read, so listing a night of several hundred megabytes costs no more than a short one.
 */
object RecordingIndex {

    /**
     * The recordings in [rawDirectory]. A directory that cannot be listed is itself reported as
     * unreadable, never taken for one that holds no recordings. [endedByApp] gives, by segment id, why
     * the app ended each segment whose `end` record it could not write (see `UnwrittenEnds`).
     */
    fun read(rawDirectory: File, endedByApp: Map<String, String> = emptyMap()): RecordingList {
        val files = try {
            filesIn(rawDirectory) { it.isFile && RawFiles.isRawFile(it) }.sortedBy { it.name }
        } catch (e: IOException) {
            return RecordingList(emptyList(), listOf(UnreadableFile(rawDirectory, e.message ?: e.toString())))
        }
        val read = mutableListOf<Segment>()
        val unreadable = mutableListOf<UnreadableFile>()
        for (file in files) {
            try {
                readSegment(file, endedByApp)?.let { read += it }
                    ?: run { unreadable += UnreadableFile(file, "it has no complete first line") }
            } catch (e: IOException) {
                unreadable += UnreadableFile(file, e.message ?: e.toString())
            }
        }
        return RecordingList(join(read), unreadable)
    }

    /** The segment in [file], or null if the file has no complete first line; [endedByApp] as for [read]. */
    internal fun readSegment(file: File, endedByApp: Map<String, String> = emptyMap()): Segment? {
        val reader = RawReader(file)
        val header = reader.header() ?: return null
        // Decoded from the end, and only as far as the last line that has a receive time: decoding
        // the whole of every file's last part made listing 87 files take 1.7 s on an emulator.
        val records = reader.lastLines().asReversed().asSequence()
            .mapNotNull { (it.decoded as? RawLine.Record)?.record }
        val lastRecords = records.takeUntil { it.receivedAt() != null }
        // An `end` record is the last a file holds.
        val end = lastRecords.firstOrNull() as? EndRecord
        val note = RawFiles.endingNote(file)
        val ending = when {
            end != null -> SegmentEnding.Ended(end.reason)
            // Before its note, which a full device let through but which says only how the process ended.
            header.segment in endedByApp -> SegmentEnding.Ended(endedByApp.getValue(header.segment))
            note.isFile -> RawCodec.decodeEnding(note.readText().trim())?.let { SegmentEnding.Noted(it) }
                ?: SegmentEnding.NoteUnreadable("the ending note ${note.name} cannot be read")

            else -> SegmentEnding.Open
        }
        return Segment(file, header, file.length(), lastRecords.lastOrNull()?.receivedAt(), ending)
    }

    /** The elements up to and including the first that matches [last], or all of them if none does. */
    private fun <T> Sequence<T>.takeUntil(last: (T) -> Boolean): List<T> {
        val taken = mutableListOf<T>()
        for (element in this) {
            taken += element
            if (last(element)) break
        }
        return taken
    }

    /**
     * Joins segments into recordings by the segment each header says it continues, newest recording
     * first. A segment whose `continues` names one that is not among [segments] starts a recording
     * of its own, marked as missing its beginning. Two cases the app never writes still lose no
     * segment: if two segments continue the same one, each starts a recording of its own after it,
     * rather than one being chosen; and segments whose `continues` run in a loop start one where the
     * loop is entered.
     */
    internal fun join(segments: List<Segment>): List<Recording> {
        val byId = segments.associateBy { it.id }
        val continuations = segments.filter { it.header.continues in byId }.groupBy { it.header.continues!! }
        val starts = ArrayDeque(segments.filter { it.header.continues !in byId })
        val placed = mutableSetOf<String>()
        val recordings = mutableListOf<Recording>()
        while (true) {
            val first = starts.removeFirstOrNull() ?: segments.firstOrNull { it.id !in placed } ?: break
            if (first.id in placed) continue
            val chain = mutableListOf<Segment>()
            var current: Segment? = first
            while (current != null && placed.add(current.id)) {
                chain += current
                val following = continuations[current.id].orEmpty()
                current = following.singleOrNull()
                if (following.size > 1) starts.addAll(following)
            }
            recordings += Recording(chain)
        }
        return recordings.sortedWith(compareByDescending<Recording> { it.startWallMs }.thenByDescending { it.id })
    }
}
