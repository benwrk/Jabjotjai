package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.DropoutTracker
import com.benwrk.jabjotjai.raw.MISSING_AFTER_NS
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.frameStampsOf
import com.benwrk.jabjotjai.raw.timeMonoNs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.cancellation.CancellationException

/** How many dropouts there were, and the time they lost in all, on the device's monotonic clock. */
data class Dropouts(val count: Int, val lostNs: Long) {
    operator fun plus(other: Dropouts): Dropouts = Dropouts(count + other.count, lostNs + other.lostNs)

    companion object {
        val NONE = Dropouts(count = 0, lostNs = 0)
    }
}

/** What counting one segment's dropouts came to, with the length its file had when listed. */
sealed interface SegmentCount {
    val bytes: Long

    data class Counted(override val bytes: Long, val dropouts: Dropouts) : SegmentCount

    /** Its file could not be read to count them, and [message] says why. */
    data class Failed(override val bytes: Long, val message: String) : SegmentCount
}

/** What a recording is known to have lost to dropouts, as its segments are counted (decision `0064`). */
sealed interface RecordingDropouts {
    data class Counted(val dropouts: Dropouts) : RecordingDropouts

    /** A segment could not be read to count them, and [message] says why. */
    data class Failed(val message: String) : RecordingDropouts

    /** Not every segment has been counted yet. */
    data object Counting : RecordingDropouts

    companion object {
        /**
         * What [recording] lost to dropouts, from [counts], each segment's by its file: failed if any
         * segment failed, being counted while any has no count for the length it has now, and
         * otherwise counted, every segment's added up.
         */
        fun of(recording: Recording, counts: Map<File, SegmentCount>): RecordingDropouts {
            val found = recording.segments.map { segment -> counts[segment.file]?.takeIf { it.bytes == segment.bytes } }
            found.firstNotNullOfOrNull { it as? SegmentCount.Failed }?.let { return Failed(it.message) }
            if (null in found) return Counting
            return Counted(found.filterIsInstance<SegmentCount.Counted>().fold(Dropouts.NONE) { total, count -> total + count.dropouts })
        }
    }
}

/**
 * What [file]'s segment lost to dropouts, read from its first line to its last: how many began in
 * it, and the time they lost, one still open at its end counted to its last line, as is a wait for a
 * stream's first frame that had lasted [MISSING_AFTER_NS] by then. Waveform frames are told by their
 * line's type, time and first and last sensor timestamps without being decoded, as most of a file is
 * made of them.
 *
 * [keepGoing] is asked at the first line and every [CHECK_EVERY_LINES] lines after it. Once it says
 * no, counting stops there, part-way through the file, with a [CancellationException], so that a count
 * of part of a file never passes for the whole. Given a coroutine's `isActive`, a count no longer
 * wanted stops as the coroutine is cancelled: "A coroutine that throws a CancellationException is
 * considered to be cancelled normally" (kotlinx.coroutines 1.11.0, `Job`, read 2026-12-09).
 *
 * @throws IOException if the file cannot be read, or its header is of a schema this build cannot read
 * @throws CancellationException if [keepGoing] says no
 */
fun dropoutsIn(file: File, keepGoing: () -> Boolean = { true }): Dropouts {
    val tracker = DropoutTracker()
    var lastNs: Long? = null
    var read = 0
    RawReader(file).lines().use { lines ->
        for (line in lines) {
            if (read++ % CHECK_EVERY_LINES == 0 && !keepGoing()) throw CancellationException("stopped counting the dropouts of ${file.name}")
            val timeNs = when (line.type) {
                RecordType.ECG -> line.monoNs?.also { tracker.frame(RawStreams.ECG, it, frameStampsOf(line.text)) }
                RecordType.ACC -> line.monoNs?.also { tracker.frame(RawStreams.ACC, it, frameStampsOf(line.text)) }
                else -> (line.decoded as? RawLine.Record)?.record?.let { record -> record.also(tracker::accept).timeMonoNs() }
            }
            if (timeNs != null) lastNs = maxOf(timeNs, lastNs ?: timeNs)
        }
    }
    val endNs = lastNs ?: return Dropouts(tracker.state.count, 0L)
    return Dropouts(tracker.state.countAt(endNs), tracker.lostNs(endNs))
}

/** How many lines [dropoutsIn] reads between asking whether to go on. */
private const val CHECK_EVERY_LINES = 256

/**
 * What each segment lost to dropouts ([dropoutsIn]), read from its whole file once and then kept in
 * [directory], in the app's cache, so neither Main nor the capture service reads a night's file again
 * each time. A kept count is used only while the file has the length it had when it was counted: a
 * raw file is only ever added to (`AGENTS.md`), so the same length is the same content, and a segment
 * still being written is counted again. [VERSION] moves whenever the way dropouts are counted does, so
 * a count kept by older rules is worked out again. A segment's count goes when its recording is
 * deleted permanently ([forget], [RecordingBin.deletePermanently]). Android "will automatically delete
 * files in this directory as disk space is needed elsewhere on the device" (`Context.getCacheDir`, SDK
 * 37 source, read 2026-12-05), which costs only reading the files again: nothing here is raw data.
 */
class DropoutCounts(private val directory: File) {

    /**
     * What [file]'s segment lost to dropouts. Where it has to be counted, [keepGoing] is asked as
     * [dropoutsIn] asks it, and a count it stops keeps nothing.
     *
     * @throws IOException if it has to be counted and its file cannot be read
     * @throws CancellationException if it has to be counted and [keepGoing] says no
     */
    fun of(file: File, keepGoing: () -> Boolean = { true }): Dropouts {
        val kept = keptFor(file)
        val bytes = file.length()
        read(kept)?.takeIf { it.version == VERSION && it.bytes == bytes }?.let { return Dropouts(it.count, it.lostNs) }
        val counted = dropoutsIn(file, keepGoing)
        keep(kept, KeptDropouts(version = VERSION, bytes = bytes, count = counted.count, lostNs = counted.lostNs))
        return counted
    }

    /**
     * Deletes what is kept of [file]'s count, as once its segment is deleted permanently. One that
     * cannot be deleted stays, a few bytes in the cache.
     */
    fun forget(file: File) {
        keptFor(file).delete()
    }

    /** Where [file]'s count is kept: `<segment>.dropouts.json`. */
    private fun keptFor(file: File): File = File(directory, file.name.removeSuffix(RawFiles.SUFFIX) + KEPT_SUFFIX)

    private fun read(kept: File): KeptDropouts? = try {
        if (kept.isFile) json.decodeFromString(KeptDropouts.serializer(), kept.readText().trim()) else null
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        // A SerializationException, from a file cut short or of another shape: counted again.
        null
    }

    /** Written whole or not at all, so a reader never finds half of it; one that cannot be written is counted again next time. */
    private fun keep(kept: File, counts: KeptDropouts) {
        try {
            if (!directory.isDirectory && !directory.mkdirs()) return
            val written = File.createTempFile(kept.name, null, directory)
            try {
                written.writeText(json.encodeToString(KeptDropouts.serializer(), counts) + "\n")
                Files.move(written.toPath(), kept.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                // Gone once moved; left behind only if writing or moving failed.
                written.delete()
            }
        } catch (e: IOException) {
            // Only a cache: the count is still right, and is worked out again next time.
        }
    }

    /** One segment's count as kept: by which rules, of how many bytes of its file, and what it found. */
    @Serializable
    private data class KeptDropouts(
        val version: Int,
        val bytes: Long,
        val count: Int,
        @SerialName("lost_ns") val lostNs: Long,
    )

    companion object {
        /**
         * The way dropouts are counted; moved whenever [DropoutTracker] counts differently. 2 counts a
         * wait for a stream's first frame of [MISSING_AFTER_NS] or more (decision `0078`); 3 the runs
         * of holes in the waveform streams' frames (decision `0126`); 4 every dropout from the events
         * and frames alone, an older schema's `dropout` records passed over (decision `0127`).
         * `DropoutsTest` pins it beside what [dropoutsIn] finds in every reference recording, so a change
         * to a count fails there until this moves with it.
         */
        const val VERSION = 4

        private const val KEPT_SUFFIX = ".dropouts.json"

        private val json = Json { encodeDefaults = true }
    }
}
