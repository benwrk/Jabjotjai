package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawFileEnd
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawSchema
import com.benwrk.jabjotjai.raw.RawTail
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.UnreadableRawFileException
import com.benwrk.jabjotjai.raw.receivedAt
import java.io.File
import java.io.IOException

/** How one raw file of a recording ended, as its last lines and the note beside it tell. */
sealed interface FileEnding {
    /** Closed by the app with its `end` record; [reason] as stored, such as `user_stop`. */
    data class Ended(val reason: String) : FileEnding

    /** Ended without its `end` record, and noted afterwards (decision `0013`). */
    data class Noted(val note: EndingNote) : FileEnding

    /**
     * Neither: the file is still being written, or it ended before the app wrote ending notes, or
     * the app has not looked at it since.
     */
    data object Open : FileEnding

    /** Its ending note is there but cannot be read. */
    data class NoteUnreadable(val message: String) : FileEnding
}

/**
 * One raw file, as its first and last lines tell: [last] is when it received its last complete
 * line, or null if it holds only its header.
 */
data class RecordingFile(val file: File, val header: HeaderRecord, val bytes: Long, val last: Stamp?, val ending: FileEnding) {
    val session: String get() = header.session

    /** Its last moment on the wall clock: its last line, or its start if it has none after the header. */
    val lastWallMs: Long get() = last?.wallMs ?: header.start.wallMs
}

/**
 * A capture with every file it was resumed into (decision `0013`), oldest first: the unit the user
 * sees, starts, deletes and restores. Its [session] is its first file's.
 */
data class Recording(val files: List<RecordingFile>) {
    init {
        require(files.isNotEmpty()) { "a recording has at least one file" }
    }

    val session: String get() = files.first().session
    val startWallMs: Long get() = files.first().header.start.wallMs

    /** Its last moment on the wall clock, which the phone's clock being set can move. */
    val lastWallMs: Long get() = files.last().lastWallMs

    /** From its first file's start to its last file's last line; never negative, whatever the clock did. */
    val durationMs: Long get() = (lastWallMs - startWallMs).coerceAtLeast(0L)

    /** The strap its last file connected to. */
    val sensor: Sensor get() = files.last().header.sensor
    val resumes: Int get() = files.size - 1
    val ending: FileEnding get() = files.last().ending
    val bytes: Long get() = files.sumOf { it.bytes }

    /** Its first file continues a capture whose file is not here, so its start is missing. */
    val startMissing: Boolean get() = files.first().header.continues != null

    fun holds(file: File): Boolean = files.any { it.file == file }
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

    fun read(rawDirectory: File): RecordingList {
        val files = rawDirectory.listFiles { file -> file.isFile && file.name.endsWith(RawFiles.SUFFIX) }.orEmpty().sortedBy { it.name }
        val read = mutableListOf<RecordingFile>()
        val unreadable = mutableListOf<UnreadableFile>()
        for (file in files) {
            try {
                readFile(file)?.let { read += it }
                    ?: run { unreadable += UnreadableFile(file, "it has no complete first line") }
            } catch (e: IOException) {
                unreadable += UnreadableFile(file, e.message ?: e.toString())
            }
        }
        return RecordingList(join(read), unreadable)
    }

    /** [file] as a recording's file, or null if it has no complete first line. */
    internal fun readFile(file: File): RecordingFile? {
        val header = RawTail.readHeader(file) ?: return null
        val decode = RawSchema.parse(header.schema)?.let(RawDecoders::forSchema)
            ?: throw UnreadableRawFileException("$file declares schema ${header.schema}, which this build cannot read")
        // Decoded from the end, and only as far as the last line that has a receive time: decoding
        // the whole of every file's last part made listing 87 files take 1.7 s on an emulator.
        val records = RawFileEnd.lastLineTexts(file).asReversed().asSequence()
            .mapNotNull { (decode(it) as? RawLine.Record)?.record }
        val lastRecords = records.takeUntil { it.receivedAt() != null }
        // An `end` record is the last a file holds.
        val end = lastRecords.firstOrNull() as? EndRecord
        val note = RawFiles.endingNote(file)
        val ending = when {
            end != null -> FileEnding.Ended(end.reason)
            note.isFile -> RawCodec.decodeEnding(note.readText().trim())?.let { FileEnding.Noted(it) }
                ?: FileEnding.NoteUnreadable("the ending note ${note.name} cannot be read")
            else -> FileEnding.Open
        }
        return RecordingFile(file, header, file.length(), lastRecords.lastOrNull()?.receivedAt(), ending)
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
     * Joins files into recordings by the capture each header says it continues, newest recording
     * first. A file whose `continues` names a file that is not among [files] starts a recording of
     * its own, marked as missing its start. Two cases the app never writes still lose no file: if
     * two files continue the same one, each starts a recording of its own after it, rather than one
     * being chosen; and files whose `continues` run in a loop start one where the loop is entered.
     */
    internal fun join(files: List<RecordingFile>): List<Recording> {
        val bySession = files.associateBy { it.session }
        val continuations = files.filter { it.header.continues in bySession }.groupBy { it.header.continues!! }
        val starts = ArrayDeque(files.filter { it.header.continues !in bySession })
        val placed = mutableSetOf<String>()
        val recordings = mutableListOf<Recording>()
        while (true) {
            val first = starts.removeFirstOrNull() ?: files.firstOrNull { it.session !in placed } ?: break
            if (first.session in placed) continue
            val chain = mutableListOf<RecordingFile>()
            var current: RecordingFile? = first
            while (current != null && placed.add(current.session)) {
                chain += current
                val following = continuations[current.session].orEmpty()
                current = following.singleOrNull()
                if (following.size > 1) starts.addAll(following)
            }
            recordings += Recording(chain)
        }
        return recordings.sortedWith(compareByDescending<Recording> { it.startWallMs }.thenByDescending { it.session })
    }
}
