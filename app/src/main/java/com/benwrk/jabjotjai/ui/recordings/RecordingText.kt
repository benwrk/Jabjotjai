package com.benwrk.jabjotjai.ui.recordings

import android.content.Context
import android.text.format.DateFormat
import android.text.format.Formatter
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.StopCause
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

    /** The date [wallMs] falls on, in the device's medium form, such as "28 Nov 2026". */
    fun date(context: Context, wallMs: Long): String = DateFormat.getMediumDateFormat(context).format(Date(wallMs))

    /** [wallMs] as a date and a time of day, in the device's formats. */
    fun dateAndTime(context: Context, wallMs: Long): String = date(context, wallMs) + " " + time(context, wallMs)

    /** The day [wallMs] falls on, in the device's time zone. */
    fun day(wallMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(wallMs).atZone(zone).toLocalDate()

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

    /** How long, to the minute from an hour, to the second below it. */
    fun duration(context: Context, ms: Long): String {
        val seconds = ms / 1000
        return when {
            seconds >= 3600 -> context.getString(R.string.duration_hours, seconds / 3600, seconds % 3600 / 60)
            seconds >= 60 -> context.getString(R.string.duration_minutes, seconds / 60, seconds % 60)
            else -> context.getString(R.string.duration_seconds, seconds)
        }
    }

    fun size(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    /** How a segment, or the recording it ends, ended. */
    fun ending(context: Context, ending: SegmentEnding): String = when (ending) {
        is SegmentEnding.Ended -> when (ending.reason) {
            CaptureService.STOP_BY_USER -> context.getString(R.string.ending_stopped)
            CaptureService.STOP_ON_ERROR -> context.getString(R.string.ending_error)
            CaptureService.STOP_SERVICE_DESTROYED -> context.getString(R.string.ending_service)
            else -> context.getString(R.string.ending_other, ending.reason)
        }
        // No else branch: a new cause does not compile until it is given its wording here.
        is SegmentEnding.Noted -> context.getString(
            when (StopCause.of(ending.note.exit)) {
                StopCause.OPERATING_SYSTEM -> R.string.ending_operating_system
                StopCause.UPDATED -> R.string.ending_updated
                StopCause.FORCE_STOPPED -> R.string.ending_force_stopped
                StopCause.TASK_MANAGER -> R.string.ending_task_manager
                StopCause.CRASHED -> R.string.ending_crashed
                StopCause.UNKNOWN -> R.string.ending_unknown
            },
        )
        SegmentEnding.Open -> context.getString(R.string.ending_open)
        is SegmentEnding.NoteUnreadable -> context.getString(R.string.ending_note_unreadable)
    }
}
