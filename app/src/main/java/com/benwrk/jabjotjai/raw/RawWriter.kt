package com.benwrk.jabjotjai.raw

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Appends records to a new raw file, one line each. Each record is written through to the OS
 * with one write call and no buffer in the app, so a reader tailing the file sees it at once. A
 * sync to storage follows once [syncIntervalNs] has passed since the last one, checked as each
 * record is written and whenever the owner calls [syncIfDue]: with the owner calling it every
 * interval, a record waits at most about twice the interval, which bounds what a power cut can lose.
 *
 * Not thread-safe: the owner serialises calls.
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
        try {
            writeBytes(out, bytes)
        } catch (e: Exception) {
            failed = true
            throw e
        }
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

    override fun close() {
        out.use {
            if (unsynced) syncNow()
        }
    }

    private fun syncNow() {
        sync(out)
        lastSyncNs = monoNs()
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
