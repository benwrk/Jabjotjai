package com.benwrk.jabjotjai.ui

import android.content.res.Resources
import com.benwrk.jabjotjai.R

/**
 * How long something lasted, in the units it is written in everywhere in the app
 * (`docs/rules/ui.md`): its two largest units of days, hours, minutes and seconds, the second
 * left out when it is zero, or below a second its tenths. Whole units are counted down, not
 * rounded, so a recording never reads longer than it ran.
 */
sealed interface DurationParts {
    data class Days(val days: Long, val hours: Long) : DurationParts
    data class Hours(val hours: Long, val minutes: Long) : DurationParts
    data class Minutes(val minutes: Long, val seconds: Long) : DurationParts
    data class Seconds(val seconds: Long) : DurationParts

    /** Under a second, in tenths: written after a point, as "0.4s". */
    data class Tenths(val tenths: Long) : DurationParts

    companion object {
        /** The parts of [ms] milliseconds; a negative length counts as none. */
        fun of(ms: Long): DurationParts {
            val clamped = ms.coerceAtLeast(0)
            val seconds = clamped / 1_000
            return when {
                seconds >= 86_400 -> Days(seconds / 86_400, seconds % 86_400 / 3_600)
                seconds >= 3_600 -> Hours(seconds / 3_600, seconds % 3_600 / 60)
                seconds >= 60 -> Minutes(seconds / 60, seconds % 60)
                seconds >= 1 || clamped < 100 -> Seconds(seconds)
                else -> Tenths(clamped / 100)
            }
        }
    }
}

/** Durations written for the eye and for a screen reader. */
object Durations {

    /** [ms] as written on screen: "1d 02h", "14h 04m", "1m 05s", "39s", "1h", "0.4s". */
    fun short(resources: Resources, ms: Long): String = when (val parts = DurationParts.of(ms)) {
        is DurationParts.Days -> if (parts.hours == 0L) {
            resources.getString(R.string.duration_days, parts.days)
        } else {
            resources.getString(R.string.duration_days_hours, parts.days, parts.hours)
        }

        is DurationParts.Hours -> if (parts.minutes == 0L) {
            resources.getString(R.string.duration_hours, parts.hours)
        } else {
            resources.getString(R.string.duration_hours_minutes, parts.hours, parts.minutes)
        }

        is DurationParts.Minutes -> if (parts.seconds == 0L) {
            resources.getString(R.string.duration_minutes, parts.minutes)
        } else {
            resources.getString(R.string.duration_minutes_seconds, parts.minutes, parts.seconds)
        }

        is DurationParts.Seconds -> resources.getString(R.string.duration_seconds, parts.seconds)
        is DurationParts.Tenths -> resources.getString(R.string.duration_fraction, tenthsText(parts.tenths))
    }

    /**
     * [ms] as a screen reader should say it, in words: "14 hours 4 minutes". Spoken from [short]'s
     * letters a reader may say "4 m" as metres.
     */
    fun spoken(resources: Resources, ms: Long): String = when (val parts = DurationParts.of(ms)) {
        is DurationParts.Days -> words(resources, R.plurals.spoken_days, parts.days, R.plurals.spoken_hours, parts.hours)
        is DurationParts.Hours -> words(resources, R.plurals.spoken_hours, parts.hours, R.plurals.spoken_minutes, parts.minutes)
        is DurationParts.Minutes -> words(resources, R.plurals.spoken_minutes, parts.minutes, R.plurals.spoken_seconds, parts.seconds)
        is DurationParts.Seconds -> resources.getQuantityString(R.plurals.spoken_seconds, parts.seconds.toInt(), parts.seconds)
        is DurationParts.Tenths -> resources.getString(R.string.spoken_fraction_seconds, tenthsText(parts.tenths))
    }

    private fun words(resources: Resources, first: Int, firstCount: Long, second: Int, secondCount: Long): String {
        val head = resources.getQuantityString(first, firstCount.toInt(), firstCount)
        return if (secondCount == 0L) head else head + " " + resources.getQuantityString(second, secondCount.toInt(), secondCount)
    }

    /** Tenths of a second after a point, whatever the device's language: "0.4". */
    private fun tenthsText(tenths: Long): String = "${tenths / 10}.${tenths % 10}"
}
