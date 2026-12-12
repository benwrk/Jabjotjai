package com.benwrk.jabjotjai.capture

import android.content.Context
import android.content.Intent
import android.os.storage.StorageManager
import android.util.Log
import java.io.IOException

/**
 * How much space is left for recordings, and when the app warns that it is running out
 * (`docs/spec.md` `space-warning`): before a recording starts with under [WARN_BEFORE_START_BYTES] left,
 * and during one under [WARN_WHILE_RECORDING_BYTES], thresholds wide because the device writes other
 * things meanwhile.
 */
object DiskSpace {
    const val WARN_BEFORE_START_BYTES = 2_000_000_000L
    const val WARN_WHILE_RECORDING_BYTES = 1_000_000_000L

    /**
     * How often a recording looks. The platform asks an app allocating space progressively, "such
     * as when recording a video", to "avoid calling this method more than once every 30 seconds"
     * (`StorageManager.getAllocatableBytes`, SDK 37 source, read 2026-12-01); once a minute is
     * plenty, since at about [BYTES_PER_HOUR] a recording uses under a megabyte a minute.
     */
    const val CHECK_EVERY_MS = 60_000L

    /** About what an hour of recording takes: 260 MB for 7h01m on the test phone, the night of 2026-12-01. */
    const val BYTES_PER_HOUR = 37_000_000L

    /**
     * Whether [freeBytes] is too little to resume a recording in (decision `0081`): under about an hour of
     * recording, when Main's warning says "less than 1h", since a resume there would fill the device
     * again within the hour and end as the last one did. Not when the space left could not be told: the
     * resume then tries, and fails as any write does if there is none.
     */
    fun tooFullToResume(freeBytes: Long?): Boolean = freeBytes != null && freeBytes < BYTES_PER_HOUR

    /**
     * The bytes the app can still write where recordings are kept, counting cached files the
     * operating system would delete to make room (`StorageManager.getAllocatableBytes`, SDK 37
     * source, read 2026-12-01): what the app can still write, not how far the disk is from full, since
     * "attempts to allocate disk space beyond the returned value will fail". Null if the operating
     * system could not tell, which is logged.
     */
    fun allocatableBytes(context: Context): Long? = try {
        val storage = context.getSystemService(StorageManager::class.java)
        storage.getAllocatableBytes(storage.getUuidForPath(context.filesDir))
    } catch (e: IOException) {
        Log.w(TAG, "cannot tell the space left", e)
        null
    }

    /**
     * The operating system's screen for freeing space, asked to help reach [WARN_BEFORE_START_BYTES]
     * where recordings are kept: "the management UI will help guide the user to free up enough disk
     * space to reach this requested value" (`StorageManager.EXTRA_REQUESTED_BYTES`, SDK 37 source,
     * read 2026-12-01). It is to be started for a result, so the user sees which app asks. Where the
     * storage volume cannot be told, the screen opens for the device's own.
     */
    fun freeUpSpace(context: Context): Intent {
        val request = Intent(StorageManager.ACTION_MANAGE_STORAGE).putExtra(StorageManager.EXTRA_REQUESTED_BYTES, WARN_BEFORE_START_BYTES)
        try {
            request.putExtra(StorageManager.EXTRA_UUID, context.getSystemService(StorageManager::class.java).getUuidForPath(context.filesDir))
        } catch (e: IOException) {
            Log.w(TAG, "cannot tell where recordings are kept", e)
        }
        return request
    }

    private const val TAG = "DiskSpace"
}
