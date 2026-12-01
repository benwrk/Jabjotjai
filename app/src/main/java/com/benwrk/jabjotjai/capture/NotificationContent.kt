package com.benwrk.jabjotjai.capture

import android.content.res.Resources
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.currentHeartRate
import com.benwrk.jabjotjai.raw.RawEvents

/**
 * What the recording's notification says, taken from the raw file as read so far. Equal contents mean
 * the notification need not be posted again.
 *
 * @param bpm the sensor's heart rate, or null if there is none, it is stale, or the screen is off
 * @param rrMs the last RR interval the sensor reported, in ms, under the same conditions as [bpm]
 * @param contact whether the sensor reports skin contact, or null while unknown or the heart rate is
 *   stale; kept while the screen is off, since it changes rarely
 * @param connection the last connection event, one of the `RawEvents` connection values, or null
 * @param readFailed the reader could not read the file
 * @param spaceLeftBytes the space left where recordings are kept, down to the megabyte, so the
 *   notification is posted again about once a megabyte rather than every second; null while there is
 *   more than [DiskSpace.WARN_WHILE_RECORDING_BYTES] left, or while it is not known
 */
data class NotificationContent(
    val bpm: Int?,
    val rrMs: Int?,
    val contact: Boolean?,
    val connection: String?,
    val gaps: Int,
    val batteryPercentage: Int?,
    val readFailed: Boolean,
    val spaceLeftBytes: Long? = null,
) {
    /** The connection in words, as a screen reader hears it on Main's panel for the running recording. */
    fun connectionText(resources: Resources): String = resources.getString(
        when (connection) {
            RawEvents.CONNECTED -> R.string.monitor_connected
            RawEvents.CONNECTING -> R.string.monitor_connecting
            RawEvents.DISCONNECTED -> R.string.monitor_disconnected
            else -> R.string.monitor_waiting
        },
    )

    companion object {
        /** A megabyte in SI units, as Android's formatter writes sizes (`Formatter`, SDK 37 source, read 2026-12-01). */
        private const val MEGABYTE = 1_000_000L

        /** Before anything has been read. */
        val STARTING = NotificationContent(bpm = null, rrMs = null, contact = null, connection = null, gaps = 0, batteryPercentage = null, readFailed = false)

        /**
         * While the screen is off, the heart rate and the RR interval are left out. Both change
         * at every beat, so following them would mean posting every second all night for nobody,
         * and a heart rate left up would show a stale number on an always-on display and for a
         * moment after the screen wakes. The rest changes rarely and is kept. [freeBytes] is the
         * space left as last looked at, which the content keeps only while it is low.
         */
        fun of(snapshot: MonitorSnapshot, nowMonoNs: Long, readFailed: Boolean, screenOn: Boolean, freeBytes: Long? = null): NotificationContent {
            val heartRate = snapshot.currentHeartRate(nowMonoNs)?.takeIf { screenOn }
            return NotificationContent(
                bpm = heartRate?.bpm,
                rrMs = heartRate?.lastRrMs,
                contact = snapshot.currentHeartRate(nowMonoNs)?.contact,
                connection = snapshot.connection,
                gaps = snapshot.gaps,
                batteryPercentage = snapshot.batteryPercentage,
                readFailed = readFailed,
                spaceLeftBytes = freeBytes?.takeIf { it < DiskSpace.WARN_WHILE_RECORDING_BYTES }?.let { it / MEGABYTE * MEGABYTE },
            )
        }
    }
}
