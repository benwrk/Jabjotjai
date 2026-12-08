package com.benwrk.jabjotjai.ui

import android.content.res.Resources
import com.benwrk.jabjotjai.R

/**
 * How long something lasted, in the units it is written in everywhere in the app
 * (`docs/rules/ui.md`): its three largest units of days, hours, minutes and seconds, from the
 * largest that is not zero, or below a second its tenths. Whole units are counted down, not
 * rounded, so a recording never reads longer than it ran.
 */
sealed interface DurationParts {
    data class Days(val days: Long, val hours: Long, val minutes: Long) : DurationParts
    data class Hours(val hours: Long, val minutes: Long, val seconds: Long) : DurationParts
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
                seconds >= 86_400 -> Days(seconds / 86_400, seconds % 86_400 / 3_600, seconds % 3_600 / 60)
                seconds >= 3_600 -> Hours(seconds / 3_600, seconds % 3_600 / 60, seconds % 60)
                seconds >= 60 -> Minutes(seconds / 60, seconds % 60)
                seconds >= 1 || clamped < 100 -> Seconds(seconds)
                else -> Tenths(clamped / 100)
            }
        }
    }
}

/** Durations written for the eye and for a screen reader. */
object Durations {

    /**
     * [ms] as written on screen: "2h15m08s", "1d02h15m", "1m05s", "39s", "0.4s". Units at the end that
     * are zero are left out ("2h15m", "1h", "15m"); a zero between two units is kept ("1h00m08s").
     */
    fun short(resources: Resources, ms: Long): String = written(resources, DurationParts.of(ms), zerosAtTheEnd = false)

    /**
     * [ms] as written where it counts up while it is watched, as a running recording's length on Main
     * and in its notification: as [short], but with every unit kept at the end, zero or not
     * ("2h15m00s"), so that the text does not shorten for a second at each whole minute and grow again.
     * It changes length only when a larger unit first appears.
     */
    fun counting(resources: Resources, ms: Long): String = written(resources, DurationParts.of(ms), zerosAtTheEnd = true)

    private fun written(resources: Resources, parts: DurationParts, zerosAtTheEnd: Boolean): String = when (parts) {
        is DurationParts.Days -> when {
            zerosAtTheEnd || parts.minutes != 0L -> resources.getString(R.string.duration_days_hours_minutes, parts.days, parts.hours, parts.minutes)
            parts.hours != 0L -> resources.getString(R.string.duration_days_hours, parts.days, parts.hours)
            else -> resources.getString(R.string.duration_days, parts.days)
        }

        is DurationParts.Hours -> when {
            zerosAtTheEnd || parts.seconds != 0L -> resources.getString(R.string.duration_hours_minutes_seconds, parts.hours, parts.minutes, parts.seconds)
            parts.minutes != 0L -> resources.getString(R.string.duration_hours_minutes, parts.hours, parts.minutes)
            else -> resources.getString(R.string.duration_hours, parts.hours)
        }

        is DurationParts.Minutes -> if (zerosAtTheEnd || parts.seconds != 0L) {
            resources.getString(R.string.duration_minutes_seconds, parts.minutes, parts.seconds)
        } else {
            resources.getString(R.string.duration_minutes, parts.minutes)
        }

        is DurationParts.Seconds -> resources.getString(R.string.duration_seconds, parts.seconds)
        is DurationParts.Tenths -> resources.getString(R.string.duration_fraction, tenthsText(parts.tenths))
    }

    /**
     * [ms] as a screen reader should say it, in words, each unit that is not zero: "2 hours 15 minutes
     * 8 seconds", "1 hour 8 seconds". Spoken from [short]'s letters a reader may say "4 m" as metres.
     */
    fun spoken(resources: Resources, ms: Long): String = when (val parts = DurationParts.of(ms)) {
        is DurationParts.Days ->
            words(resources, R.plurals.spoken_days to parts.days, R.plurals.spoken_hours to parts.hours, R.plurals.spoken_minutes to parts.minutes)

        is DurationParts.Hours ->
            words(resources, R.plurals.spoken_hours to parts.hours, R.plurals.spoken_minutes to parts.minutes, R.plurals.spoken_seconds to parts.seconds)

        is DurationParts.Minutes -> words(resources, R.plurals.spoken_minutes to parts.minutes, R.plurals.spoken_seconds to parts.seconds)
        is DurationParts.Seconds -> resources.getQuantityString(R.plurals.spoken_seconds, parts.seconds.toInt(), parts.seconds)
        is DurationParts.Tenths -> resources.getString(R.string.spoken_fraction_seconds, tenthsText(parts.tenths))
    }

    /** The first of [units], each a plural and its count, then each of the rest that is not zero, in words. */
    private fun words(resources: Resources, vararg units: Pair<Int, Long>): String =
        units.filterIndexed { index, (_, count) -> index == 0 || count != 0L }
            .joinToString(" ") { (plural, count) -> resources.getQuantityString(plural, count.toInt(), count) }

    /** Tenths of a second after a point, whatever the device's language: "0.4". */
    private fun tenthsText(tenths: Long): String = "${tenths / 10}.${tenths % 10}"
}
