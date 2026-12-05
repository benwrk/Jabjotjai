package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.receivedAt
import java.io.File
import java.io.IOException

/** How one segment of a recording ended, as its file's last lines and the note beside it tell. */
sealed interface SegmentEnding {
    /** Closed by the app with its `end` record; [reason] as stored, such as `user_stop`. */
    data class Ended(val reason: String) : SegmentEnding

    /** Ended without its `end` record, and noted afterwards (decision `0013`). */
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
 * last complete line, or null if it holds only its header; [firstFrame] is when it received its
 * first ECG, accelerometer or heart-rate frame, or null if it holds none.
 */
data class Segment(
    val file: File,
    val header: HeaderRecord,
    val bytes: Long,
    val last: Stamp?,
    val ending: SegmentEnding,
    val firstFrame: Stamp? = null,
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
     * to the next one's first frame. Nothing is received while a resumed segment connects to the
     * sensor, and no gap record covers that wait (`docs/raw-format.md`, "Notes for a reader"), so it
     * is part of the interruption; a resumed segment that received no frame at all is part of it to
     * its last line. Dropouts within a segment are not counted here: finding them needs the whole
     * file, which is read once and its count kept (see [DropoutCounts] and [RecordingDropouts]).
     */
    val interruptedMs: Long
        get() = segments.zipWithNext { earlier, later ->
            ((later.firstFrame?.wallMs ?: later.lastWallMs) - earlier.lastWallMs).coerceAtLeast(0L)
        }.sum()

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
     * unreadable, never taken for one that holds no recordings.
     */
    fun read(rawDirectory: File): RecordingList {
        val files = try {
            filesIn(rawDirectory) { it.isFile && RawFiles.isRawFile(it) }.sortedBy { it.name }
        } catch (e: IOException) {
            return RecordingList(emptyList(), listOf(UnreadableFile(rawDirectory, e.message ?: e.toString())))
        }
        val read = mutableListOf<Segment>()
        val unreadable = mutableListOf<UnreadableFile>()
        for (file in files) {
            try {
                readSegment(file)?.let { read += it }
                    ?: run { unreadable += UnreadableFile(file, "it has no complete first line") }
            } catch (e: IOException) {
                unreadable += UnreadableFile(file, e.message ?: e.toString())
            }
        }
        return RecordingList(join(read), unreadable)
    }

    /** The segment in [file], or null if the file has no complete first line. */
    internal fun readSegment(file: File): Segment? {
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
            note.isFile -> RawCodec.decodeEnding(note.readText().trim())?.let { SegmentEnding.Noted(it) }
                ?: SegmentEnding.NoteUnreadable("the ending note ${note.name} cannot be read")

            else -> SegmentEnding.Open
        }
        return Segment(file, header, file.length(), lastRecords.lastOrNull()?.receivedAt(), ending, firstFrame(file))
    }

    /**
     * When [file] received its first ECG, accelerometer or heart-rate frame, or null if it holds none.
     * Only a frame's line is decoded, and the lines before the first frame are the few events of
     * connecting to the sensor, so this reads a few kilobytes, or a whole file of events where the
     * sensor never sent anything.
     */
    private fun firstFrame(file: File): Stamp? = RawReader(file, FIRST_FRAME_BUFFER_BYTES).lines().use { lines ->
        lines.asSequence().filter { it.type in FRAMES }.firstNotNullOfOrNull { line -> (line.decoded as? RawLine.Record)?.record?.receivedAt() }
    }

    private val FRAMES = setOf(RecordType.ECG, RecordType.ACC, RecordType.HR)

    /**
     * In the reference recordings the first frame comes after 20 to 24 lines, 2.8 to 3.4 KB, so one
     * read of this much usually reaches it.
     */
    private const val FIRST_FRAME_BUFFER_BYTES = 8 * 1024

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
