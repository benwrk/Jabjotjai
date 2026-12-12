package com.benwrk.jabjotjai.capture

import android.content.Context
import android.content.res.Resources
import android.text.format.Formatter
import androidx.annotation.StringRes
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.currentHeartRate
import com.benwrk.jabjotjai.monitor.dropoutsAt
import com.benwrk.jabjotjai.monitor.missingAt
import com.benwrk.jabjotjai.monitor.waitingForSensor
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.recordings.RecordingText

/**
 * What the recording's notification is posted with: its [title] and [text], if any, and the heart rate
 * its icon and its status-bar chip show, or null for neither. Equal ones need not be posted again.
 */
data class NotificationWords(val title: String, val text: String?, val bpm: Int?)

/**
 * How long the recording has run, as its notification says it (decision `0085`): [ms] to the second while
 * the device's screen is on, [toTheSecond], so that it counts up as it is watched; and in whole minutes
 * while the screen is off, so that the notification is posted at most once a minute while nobody sees it.
 */
data class RunningFor(val ms: Long, val toTheSecond: Boolean) {
    /**
     * As written: to the second with the zeros at its end kept, "2h15m00s", so it does not shorten at each
     * whole minute; in whole minutes as any duration is, "2h15m", and nothing in the first minute.
     */
    fun text(resources: Resources): String? = when {
        toTheSecond -> Durations.counting(resources, ms)
        ms > 0 -> Durations.short(resources, ms)
        else -> null
    }

    companion object {
        private const val SECOND_MS = 1_000L
        private const val MINUTE_MS = 60_000L

        /** A length of [lengthMs] counted down to the second while [screenOn], and otherwise to the minute; less than none is none. */
        fun of(lengthMs: Long, screenOn: Boolean): RunningFor {
            val unit = if (screenOn) SECOND_MS else MINUTE_MS
            return RunningFor(lengthMs.coerceAtLeast(0) / unit * unit, toTheSecond = screenOn)
        }

        /**
         * How long to wait, from a look at a length of [lengthMs], until just after its next whole second,
         * when what the notification says may next change; a second where the length is not known. Waiting
         * a plain second from each look would let the time each look takes add up, until the notification
         * skipped a second of the length.
         */
        fun untilNextSecondMs(lengthMs: Long?): Long = if (lengthMs == null) SECOND_MS else SECOND_MS - lengthMs.mod(SECOND_MS) + AFTER_THE_SECOND_MS

        /** How far past the length's whole second the next look comes, so it never comes just before it. */
        private const val AFTER_THE_SECOND_MS = 10L
    }
}

/**
 * What the recording's notification and Main's card for the running recording say, taken from the raw
 * file as read so far. Both take their wording from here, so the two cannot drift apart.
 *
 * @param bpm the sensor's heart rate, or null if there is none, it is stale, the sensor reports no skin
 *   contact (decision `0072`), or the screen is off
 * @param rrMs the last RR interval the sensor reported, in ms, under the same conditions as [bpm]
 * @param contact whether the sensor reports skin contact, or null while unknown or the heart rate is
 *   stale; kept while the screen is off, since it changes rarely
 * @param connection the last connection event, one of the `RawEvents` connection values, or null
 * @param dropouts the recording's dropouts, across all its segments, one still going on included
 *   (decision `0064`)
 * @param readFailed the reader could not read the file
 * @param spaceLeftBytes the space left where recordings are kept, down to the megabyte, so that the
 *   notification is posted again about once a megabyte rather than every second; null while there is
 *   more than [DiskSpace.WARN_WHILE_RECORDING_BYTES] left, or while it is not known
 * @param waiting nothing has been received from the sensor since the segment started, which is said in
 *   place of the readings (decision `0052`)
 * @param bluetoothOff the device's Bluetooth is off, so nothing can be received until it is turned on,
 *   which is said in place of the readings whatever was received before, and in place of what
 *   [waiting] says
 * @param missingStreams the streams that have sent nothing for a minute, one or two of them while the
 *   others go on, or all three (decision `0078`), said beside the readings; none while [readingsGiveWay],
 *   which says it in their place
 * @param missingSinceWallMs since when none of [missingStreams] has been received, on the wall clock
 * @param runningFor how long the recording has run, or null while that is not known, as on Main's card,
 *   which says it on its own
 */
data class NotificationContent(
    val bpm: Int?,
    val rrMs: Int?,
    val contact: Boolean?,
    val connection: String?,
    val dropouts: Int,
    val batteryPercentage: Int?,
    val readFailed: Boolean,
    val spaceLeftBytes: Long? = null,
    val waiting: Boolean = false,
    val bluetoothOff: Boolean = false,
    val missingStreams: Set<String> = emptySet(),
    val missingSinceWallMs: Long? = null,
    val runningFor: RunningFor? = null,
) {
    /** Whether the readings give way to what [waiting] or [bluetoothOff] says. */
    val readingsGiveWay: Boolean get() = waiting || bluetoothOff

    /** What Main's card says in place of its readings, and the monitor across its chart, while [readingsGiveWay]. */
    @get:StringRes
    val inPlaceOfReadings: Int get() = if (bluetoothOff) R.string.waiting_for_bluetooth else R.string.waiting_for_sensor

    /** The connection in words, which a screen reader hears for the card's icon. */
    fun connectionText(resources: Resources): String = resources.getString(
        when (connection) {
            RawEvents.CONNECTED -> R.string.monitor_connected
            RawEvents.CONNECTING -> R.string.monitor_connecting
            RawEvents.DISCONNECTED -> R.string.monitor_disconnected
            else -> R.string.monitor_waiting
        },
    )

    /** The dropouts in words, which a screen reader hears for the card's icon and number. */
    fun dropoutsText(resources: Resources): String = resources.getString(R.string.monitor_dropouts, dropouts)

    /** Skin contact, as the card shows it beside its icon: "OK", "OFF", or a dash while unknown. */
    fun contactText(resources: Resources): String = resources.getString(
        when (contact) {
            true -> R.string.monitor_contact_ok_short
            false -> R.string.monitor_contact_off_short
            null -> R.string.monitor_no_value
        },
    )

    /** The space left in words, while it is low. */
    fun spaceLeftText(context: Context): String? =
        spaceLeftBytes?.let { context.getString(R.string.capture_space_left, Formatter.formatShortFileSize(context, it)) }

    /** Which streams are missing, and since when, as "No ECG since 18:55" (decision `0078`); null while none is. */
    fun missingText(context: Context): String? {
        val sinceWallMs = missingSinceWallMs ?: return null
        if (missingStreams.isEmpty()) return null
        return RecordingText.missing(context.resources, missingStreams, RecordingText.time(context, sinceWallMs))
    }

    /**
     * The notification: the heart rate, the last RR interval and the connection, then which streams are
     * missing, how long the recording has run (decision `0085`), the dropouts, the sensor's battery and
     * skin contact; or, while [readingsGiveWay], that the recording waits for its sensor and what to do
     * about it. Space running out comes before those, as what most needs doing (`docs/spec.md`
     * `recording-notification`).
     */
    fun words(context: Context): NotificationWords {
        val resources = context.resources
        if (readingsGiveWay) {
            // In the words Main and the monitor use in place of the readings (inPlaceOfReadings), split into a
            // title and what to do, so the three say one thing.
            val toDo = if (bluetoothOff) R.string.capture_notification_bluetooth_off else R.string.capture_notification_waiting
            return NotificationWords(
                title = resources.getString(R.string.monitor_waiting),
                text = listOfNotNull(spaceLeftText(context), resources.getString(toDo)).joinToString(" · "),
                bpm = null,
            )
        }
        val heartRate = bpm?.let { resources.getString(R.string.capture_notification_hr, it) } ?: resources.getString(R.string.capture_notification_hr_none)
        val readings = if (readFailed) {
            listOf(resources.getString(R.string.capture_notification_read_error))
        } else {
            listOfNotNull(
                dropoutsText(resources),
                batteryPercentage?.let { resources.getString(R.string.monitor_battery, it) },
                resources.getString(R.string.capture_notification_contact, contactText(resources)),
            )
        }
        return NotificationWords(
            title = listOfNotNull(
                heartRate,
                rrMs?.let {
                    resources.getString(R.string.capture_notification_rr, it)
                },
                connectionText(resources),
            ).joinToString(" · "),
            text = (listOfNotNull(spaceLeftText(context), missingText(context), runningFor?.text(resources)) + readings).joinToString(" · "),
            bpm = bpm.takeUnless { readFailed },
        )
    }

    /**
     * The notification on the lock screen of a user who hides the heart rate there: only that a recording
     * is running, and for how long, as [runningFor] says it, or no more than that while that is not known
     * or in its first minute with the screen off. While [readingsGiveWay] it says what [words] says
     * instead, since nothing is being recorded then.
     */
    fun wordsOnLockScreen(context: Context): NotificationWords {
        if (readingsGiveWay) return words(context)
        val title = runningFor?.text(context.resources)?.let { context.getString(R.string.capture_notification_running_for, it) }
            ?: context.getString(R.string.capture_notification_running)
        return NotificationWords(title, text = null, bpm = null)
    }

    companion object {
        /** A megabyte in SI units, as Android's formatter writes sizes (`Formatter`, SDK 37 source, read 2026-12-01). */
        private const val MEGABYTE = 1_000_000L

        /** Before anything has been read. */
        val STARTING = of(MonitorSnapshot.EMPTY, nowMonoNs = 0, readFailed = false, screenOn = true)

        /**
         * While the screen is off, the heart rate and the RR interval are left out. Both change
         * at every beat, so following them would mean posting every second all night for nobody,
         * and a heart rate left up would show a stale number on an always-on display and for a
         * moment after the screen wakes. The rest changes rarely and is kept. While the sensor
         * reports no skin contact, neither is shown, as the monitor shows neither (decision `0072`).
         * [freeBytes] is the space left as last looked at, which the content keeps only while it is
         * low. [lengthMs] is how long the recording has run, which it keeps to the second while the
         * screen is on and to the minute while it is off, for the same reason (decision `0085`).
         */
        fun of(
            snapshot: MonitorSnapshot,
            nowMonoNs: Long,
            readFailed: Boolean,
            screenOn: Boolean,
            freeBytes: Long? = null,
            lengthMs: Long? = null,
        ): NotificationContent {
            val heartRate = snapshot.currentHeartRate(nowMonoNs)?.takeIf { screenOn }
            // A file that cannot be read does not say that nothing was received, nor how Bluetooth is.
            val waiting = snapshot.waitingForSensor && !readFailed
            val bluetoothOff = snapshot.bluetoothOff && !readFailed
            val missing = snapshot.missingAt(nowMonoNs)?.takeUnless { readFailed || waiting || bluetoothOff }
            val header = snapshot.header
            return NotificationContent(
                bpm = heartRate?.bpmToShow,
                rrMs = heartRate?.lastRrMsToShow,
                contact = snapshot.currentHeartRate(nowMonoNs)?.contact,
                connection = snapshot.connection,
                dropouts = snapshot.dropoutsAt(nowMonoNs),
                batteryPercentage = snapshot.batteryPercentage,
                readFailed = readFailed,
                spaceLeftBytes = freeBytes?.takeIf { it < DiskSpace.WARN_WHILE_RECORDING_BYTES }?.let { it / MEGABYTE * MEGABYTE },
                waiting = waiting,
                bluetoothOff = bluetoothOff,
                missingStreams = missing?.streams.orEmpty(),
                // Placed on the wall clock by the segment's start, as every moment of it is.
                missingSinceWallMs = missing?.let { streams -> header?.let { it.start.wallMs + (streams.sinceMonoNs - it.start.monoNs) / 1_000_000 } },
                runningFor = lengthMs?.let { RunningFor.of(it, screenOn) },
            )
        }
    }
}
