package com.benwrk.jabjotjai.raw

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

/**
 * Appends records to a new raw file, one line each. Each record is written through to the OS
 * with one write call and no buffer in the app, so a reader tailing the file sees it at once. A
 * sync to storage follows once [syncIntervalNs] has passed since the last one, checked as each
 * record is written and whenever the caller calls [syncIfDue]: with the caller calling it every
 * interval, a record waits at most about twice the interval, which bounds what a power cut can lose.
 *
 * How long each write call and each sync took is kept, on [monoNs], until the caller takes it
 * ([takeTimes]).
 *
 * Not thread-safe: the caller serialises calls.
 */
class RawWriter private constructor(
    private val out: FileOutputStream,
    private val syncIntervalNs: Long,
    private val monoNs: () -> Long,
    private val sync: (FileOutputStream) -> Unit,
    private val writeBytes: (FileOutputStream, ByteArray) -> Unit,
) : Closeable {

    private var lastSyncNs = monoNs()
    private var unsynced = false

    /** The file's length as of the last write that succeeded. */
    private var written = 0L

    /** Whether the last write failed, which may have left part of its line in the file. */
    private var failed = false

    private var writeDurations = CallDurations.NONE
    private var syncDurations = CallDurations.NONE

    /**
     * Appends [record] as one line. If the write before it failed after storing part of its line,
     * a newline ends that fragment first, so it reads as one malformed line and this record still
     * starts a line of its own instead of being joined to it.
     *
     * @throws IOException if the line cannot be written; the next write can still be tried
     */
    fun write(record: RawRecord) {
        val line = (RawCodec.encode(record) + "\n").encodeToByteArray()
        val bytes = if (failed && out.channel.size() > written) byteArrayOf(NEWLINE) + line else line
        val startNs = monoNs()
        try {
            writeBytes(out, bytes)
        } catch (e: Exception) {
            failed = true
            throw e
        }
        writeDurations += monoNs() - startNs
        written = if (failed) out.channel.size() else written + bytes.size
        failed = false
        unsynced = true
        syncIfDue()
    }

    /**
     * Syncs to storage if anything is unsynced and [syncIntervalNs] has passed since the last
     * sync. Call it on a timer as well, so the records before a quiet stretch get synced too.
     */
    fun syncIfDue() {
        if (unsynced && monoNs() - lastSyncNs >= syncIntervalNs) syncNow()
    }

    /**
     * How long the write calls and the syncs that succeeded took since this was last called, or
     * since the file was opened, on [monoNs]. A write's time is that of handing its line to the
     * operating system, not of encoding it.
     */
    fun takeTimes(): WriteTimes {
        val times = WriteTimes(writes = writeDurations, syncs = syncDurations)
        writeDurations = CallDurations.NONE
        syncDurations = CallDurations.NONE
        return times
    }

    override fun close() {
        out.use {
            if (unsynced) syncNow()
        }
    }

    private fun syncNow() {
        val startNs = monoNs()
        sync(out)
        lastSyncNs = monoNs()
        syncDurations += lastSyncNs - startNs
        unsynced = false
    }

    companion object {
        private const val NEWLINE = '\n'.code.toByte()

        /** One second between syncs: checked every second as well, a record is synced within about two. */
        const val DEFAULT_SYNC_INTERVAL_NS: Long = 1_000_000_000L

        /**
         * Creates [file] and opens it for appending. Refuses a file that already exists, because a
         * raw file that has been written is never reopened.
         *
         * @param monoNs the device's monotonic clock, `SystemClock::elapsedRealtimeNanos` on a device
         */
        fun create(
            file: File,
            monoNs: () -> Long,
            syncIntervalNs: Long = DEFAULT_SYNC_INTERVAL_NS,
        ): RawWriter = createWithSync(file, monoNs, syncIntervalNs) { it.fd.sync() }

        /**
         * [create] with the sync, the writing of each line's bytes and the opening of the file made
         * replaced, so tests can observe when a sync happens, and make a write fail part-way or the
         * opening fail.
         */
        internal fun createWithSync(
            file: File,
            monoNs: () -> Long,
            syncIntervalNs: Long,
            writeBytes: (FileOutputStream, ByteArray) -> Unit = { out, bytes -> out.write(bytes) },
            open: (File) -> FileOutputStream = { FileOutputStream(it, true) },
            sync: (FileOutputStream) -> Unit,
        ): RawWriter {
            val directory = file.absoluteFile.parentFile
            if (directory != null && !directory.isDirectory && !directory.mkdirs()) {
                throw IOException("cannot create directory $directory")
            }
            if (!file.createNewFile()) {
                throw IOException("refusing to reopen an existing raw file: $file")
            }
            val out = try {
                open(file)
            } catch (e: IOException) {
                // Made but not opened, as when the process has no file descriptor left. Left empty, it
                // would be taken for a segment with nothing in it. This call has just made it, so it is
                // not a raw file already written.
                if (!file.delete()) e.addSuppressed(IOException("cannot delete $file, made but not opened"))
                throw e
            }
            return RawWriter(out, syncIntervalNs, monoNs, sync, writeBytes)
        }
    }
}

/** How many calls were timed, how long they took together and the longest of them, in nanoseconds. */
data class CallDurations(val count: Int, val totalNs: Long, val longestNs: Long) {
    operator fun plus(ns: Long) = CallDurations(count + 1, totalNs + ns, maxOf(longestNs, ns))

    /** As `"60 syncs, mean 3.204 ms, longest 9.875 ms"`, or `"0 syncs"` when none was timed. */
    fun describe(calls: String): String = if (count == 0) {
        "0 $calls"
    } else {
        String.format(Locale.ROOT, "%d %s, mean %.3f ms, longest %.3f ms", count, calls, totalNs / 1e6 / count, longestNs / 1e6)
    }

    companion object {
        val NONE = CallDurations(count = 0, totalNs = 0, longestNs = 0)
    }
}

/** How long a [RawWriter]'s write calls and syncs took (see [RawWriter.takeTimes]). */
data class WriteTimes(val writes: CallDurations, val syncs: CallDurations) {
    /** As `"431 writes, mean 0.041 ms, longest 0.388 ms; 60 syncs, mean 3.204 ms, longest 9.875 ms"`. */
    fun describe(): String = "${writes.describe("writes")}; ${syncs.describe("syncs")}"
}
