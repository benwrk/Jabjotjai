package com.benwrk.jabjotjai.raw

/**
 * A raw line's record type, told from how the line opens rather than by decoding it, so a reader
 * can pass over the waveform frames that make up most of a file for little more than the cost of
 * reading them. Every line [RawCodec.encode] writes opens with its `type` (`RawCodecTest` pins the
 * exact text), and `RecordTypeTest` checks each type against what it writes, so a change to how
 * records are written cannot leave this telling them wrongly. A line written any other way, or of
 * a type this build does not know, is told as none: only decoding it says what it is.
 */
enum class RecordType(val tag: String) {
    HEADER("header"),
    EVENT("event"),
    ECG("ecg"),
    ACC("acc"),
    HR("hr"),
    GAP("gap"),
    END("end"),
    ;

    /** How a line of this type opens; the closing quote keeps `end` from matching an `ending` note. */
    private val opening = "{\"type\":\"$tag\""

    companion object {
        /** The type [line] opens with, or null if it opens any other way. */
        fun of(line: String): RecordType? = entries.firstOrNull { line.startsWith(it.opening) }
    }
}

/**
 * The time in a raw line's `"mono_ns":` field, found as text rather than by decoding the line: the
 * receive time of an event, a frame or an end, and a header's start. A gap has none: its times are
 * `from_mono_ns` and `to_mono_ns`, which, like an event's `since_mono_ns`, are other fields. No
 * record [RawCodec.encode] writes holds more than one `mono_ns`. A value too large for a [Long], as
 * only a damaged line could hold, is no time at all rather than a wrapped, wrong one.
 */
fun monoNsOf(line: String): Long? {
    val at = line.indexOf(MONO_FIELD)
    if (at < 0) return null
    var i = at + MONO_FIELD.length
    var value = 0L
    var digits = 0
    while (i < line.length && line[i] in '0'..'9') {
        val digit = line[i] - '0'
        if (value > (Long.MAX_VALUE - digit) / 10) return null
        value = value * 10 + digit
        i++
        digits++
    }
    return value.takeIf { digits > 0 }
}

private const val MONO_FIELD = "\"mono_ns\":"
