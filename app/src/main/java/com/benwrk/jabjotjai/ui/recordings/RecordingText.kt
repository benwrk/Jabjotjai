package com.benwrk.jabjotjai.ui.recordings

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.annotation.StringRes
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.StopCause
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS
import com.benwrk.jabjotjai.recordings.SegmentEnding
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Date

/** How recordings are put into words on Main, a recording's page and the bin. */
internal object RecordingText {

    /** [wallMs] as a time of day, in the 12- or 24-hour format the device is set to. */
    fun time(context: Context, wallMs: Long): String = DateFormat.getTimeFormat(context).format(Date(wallMs))

    /**
     * That [streams] have sent nothing since [time], a time of day already written (decision `0078`):
     * "No ECG since 18:55" or "No ECG or motion since 18:55", and with every stream "Nothing recorded since
     * 18:55", as the notice that nothing is received says it.
     */
    fun missing(resources: Resources, streams: Set<String>, time: String): String =
        if (streams.containsAll(RECORDED_STREAMS)) {
            resources.getString(R.string.nothing_received_title, time)
        } else {
            resources.getString(R.string.streams_missing_title, streamNames(resources, streams, R.string.streams_or), time)
        }

    /**
     * [streams] by name in running text, "ECG", "motion" and "heart rate", in the order [RECORDED_STREAMS]
     * lists them, the last two joined by [lastTwo], such as "%1$s or %2$s", and any before by commas.
     */
    fun streamNames(resources: Resources, streams: Set<String>, @StringRes lastTwo: Int): String {
        val names = RECORDED_STREAMS.filter { it in streams }.map { stream ->
            resources.getString(
                when (stream) {
                    RawStreams.ECG -> R.string.stream_ecg
                    RawStreams.ACC -> R.string.stream_acc
                    else -> R.string.stream_hr
                },
            )
        }
        if (names.size < 2) return names.joinToString()
        return names.dropLast(2).joinToString("") { "$it, " } + resources.getString(lastTwo, names[names.size - 2], names.last())
    }

    /** The date [wallMs] falls on, in the device's medium form, such as "28 Nov 2026". */
    fun date(context: Context, wallMs: Long): String = DateFormat.getMediumDateFormat(context).format(Date(wallMs))

    /** [wallMs] as a date and a time of day, in the device's formats. */
    fun dateAndTime(context: Context, wallMs: Long): String = date(context, wallMs) + " " + time(context, wallMs)

    /** The day [wallMs] falls on, in the device's time zone. */
    fun day(wallMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(wallMs).atZone(zone).toLocalDate()

    /** How long from [wallMs] until the next day starts in [zone], at its own midnight, however long that day is. */
    fun untilNextDayMs(wallMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        day(wallMs, zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - wallMs

    /** Which day a moment fell on, seen from today: the day words can name, or another. */
    enum class RelativeDay { TODAY, YESTERDAY, OTHER }

    /** Which day [wallMs] falls on in [zone], seen from [today]. A moment after today is [RelativeDay.OTHER], so it is dated. */
    fun relativeDay(wallMs: Long, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): RelativeDay = when (day(wallMs, zone)) {
        today -> RelativeDay.TODAY
        today.minusDays(1) -> RelativeDay.YESTERDAY
        else -> RelativeDay.OTHER
    }

    /**
     * [wallMs] for the middle of a sentence, its day as well as its time: "today at 03:12",
     * "yesterday at 23:50" or "on 28 Nov 2026 at 23:50", the time in the 12- or 24-hour format the
     * device is set to.
     */
    fun moment(context: Context, wallMs: Long, today: LocalDate): String = when (relativeDay(wallMs, today)) {
        RelativeDay.TODAY -> context.getString(R.string.moment_today, time(context, wallMs))
        RelativeDay.YESTERDAY -> context.getString(R.string.moment_yesterday, time(context, wallMs))
        RelativeDay.OTHER -> context.getString(R.string.moment_on, date(context, wallMs), time(context, wallMs))
    }

    /**
     * How many days after the day it started a recording from [startWallMs] to [endWallMs] ended,
     * each day taken in [zone], as Main groups recordings by [day]: 0 the same day, 1 the next,
     * whatever the hours between. Negative only for an end before the start.
     */
    fun daysLater(startWallMs: Long, endWallMs: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        ChronoUnit.DAYS.between(day(startWallMs, zone), day(endWallMs, zone)).toInt()

    /**
     * The day of item [index] of a list whose items' days are [itemDays], in order, null for an item
     * that belongs to no day, such as Main's buttons above the first day: the next day at or after
     * it, or failing that the last one before it. Null only when no item has a day.
     */
    fun dayAt(itemDays: List<LocalDate?>, index: Int): LocalDate? {
        if (itemDays.isEmpty()) return null
        val from = index.coerceIn(0, itemDays.lastIndex)
        return itemDays.subList(from, itemDays.size).firstOrNull { it != null }
            ?: itemDays.subList(0, from).lastOrNull { it != null }
    }

    /** A day put shortly, for the fast scroller's bubble: today, yesterday, or its date in the device's medium form. */
    fun dayShort(context: Context, day: LocalDate, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String = when (day) {
        today -> context.getString(R.string.main_today)
        today.minusDays(1) -> context.getString(R.string.main_yesterday)
        else -> date(context, day.atStartOfDay(zone).toInstant().toEpochMilli())
    }

    /** A day as a heading: today, yesterday, or its date in full. */
    fun dayHeading(context: Context, day: LocalDate, today: LocalDate): String = when (day) {
        today -> context.getString(R.string.main_today)
        today.minusDays(1) -> context.getString(R.string.main_yesterday)
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }

    fun size(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    /**
     * How a segment, or the recording it ends, ended: "Stopped" for Stop, and anything else as
     * "Stopped unexpectedly (an update)", the reason in brackets.
     */
    fun ending(context: Context, ending: SegmentEnding): String {
        val reason = when (ending) {
            is SegmentEnding.Ended -> when (ending.reason) {
                CaptureService.STOP_BY_USER -> return context.getString(R.string.ending_stopped)
                CaptureService.STOP_ON_ERROR -> context.getString(R.string.ending_error)
                CaptureService.STOP_SERVICE_DESTROYED -> context.getString(R.string.ending_service)
                // A reason this build does not know, as stored.
                else -> ending.reason
            }
            // No else branch: a new cause does not compile until it is given its wording here.
            is SegmentEnding.Noted -> context.getString(
                when (StopCause.of(ending.note.exit)) {
                    StopCause.OPERATING_SYSTEM -> R.string.ending_operating_system
                    StopCause.UPDATED -> R.string.ending_updated
                    StopCause.FORCE_STOPPED -> R.string.ending_force_stopped
                    StopCause.DEVICE_USER_STOPPED -> R.string.ending_device_user_stopped
                    StopCause.PERMISSION_CHANGED -> R.string.ending_permission_changed
                    StopCause.PUT_TO_SLEEP -> R.string.ending_put_to_sleep
                    StopCause.CRASHED -> R.string.ending_crashed
                    // A note never gives these two, which the app ends with an `end` record, as above.
                    StopCause.CAPTURING_FAILED -> R.string.ending_error
                    StopCause.SERVICE_STOPPED -> R.string.ending_service
                    StopCause.UNKNOWN -> R.string.ending_unknown
                },
            )

            SegmentEnding.Open -> context.getString(R.string.ending_open)
            is SegmentEnding.NoteUnreadable -> context.getString(R.string.ending_note_unreadable)
        }
        return context.getString(R.string.ending_unexpected, reason)
    }
}
