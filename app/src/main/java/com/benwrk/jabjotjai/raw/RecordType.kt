package com.benwrk.jabjotjai.raw

/**
 * A raw line's record type, told from how the line opens rather than by decoding it, so a reader
 * can pass over the waveform frames that make up most of a file for little more than the cost of
 * reading them. Every line [RawCodec.encode] writes opens with its `type` (`RawCodecTest` pins the
 * exact text), and `RecordTypeTest` checks each type against what it writes, so a change to how
 * records are written cannot leave this telling them wrongly. A line written any other way, or of
 * a type this build does not know, is told as none: only decoding it says what it is.
 *
 * A type an older schema named otherwise is told by that name too, its `formerTag`, so a reader tells the
 * lines of every schema it reads alike: 1.x's and 2.x's `gap` is a [DROPOUT]. No schema since has a
 * type of that name, so a line of a later schema is never mistaken for one.
 */
enum class RecordType(val tag: String, formerTag: String? = null) {
    HEADER("header"),
    EVENT("event"),
    ECG("ecg"),
    ACC("acc"),
    HR("hr"),
    DROPOUT("dropout", formerTag = Schema2.GAP),
    END("end"),
    ;

    /** How a line of this type opens; the closing quote keeps `end` from matching an `ending` note. */
    private val openings = listOfNotNull(tag, formerTag).map { "{\"type\":\"$it\"" }

    companion object {
        /** The type [line] opens with, or null if it opens any other way. */
        fun of(line: String): RecordType? = entries.firstOrNull { type -> type.openings.any(line::startsWith) }
    }
}

/**
 * Whether [line] holds one whole JSON object, told from its text without decoding it, for a reader
 * that passes over a line by its type: it opens with `{` and ends with the `}` that closes it,
 * nothing closes it before then, every bracket inside is closed by its own kind, a bracket or a
 * string opens only where a value or a key can start, and it holds no control character, which JSON
 * allows only escaped. A line damaged after it was written fails, such as one with a run of zero
 * bytes in it, one run into the next where a newline was lost, or the start of one spliced to the
 * end of another. A digit changed into another digit passes: nothing in the file could tell.
 */
fun isWholeObject(line: String): Boolean {
    if (line.isEmpty() || line.first() != '{' || line.last() != '}') return false
    var depth = 0
    // Which of the brackets open at each depth is a `[`, a bit for each depth.
    var squares = 0L
    var inString = false
    var escaped = false
    // The last character outside a string other than a space, a closing quote counting as one.
    var last = ' '
    for (i in line.indices) {
        val c = line[i]
        if (c < ' ') return false
        if (inString) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> inString = false
            }
            continue
        }
        when (c) {
            '"' -> {
                if (last !in VALUE_STARTS) return false
                inString = true
            }

            '{', '[' -> {
                if (i > 0 && last !in VALUE_STARTS) return false
                if (++depth >= Long.SIZE_BITS) return false
                squares = if (c == '[') squares or (1L shl depth) else squares and (1L shl depth).inv()
            }

            '}', ']' -> {
                val square = ((squares shr depth) and 1L) == 1L
                if (depth == 0 || square != (c == ']') || last == ',' || last == ':') return false
                if (--depth == 0 && i != line.lastIndex) return false
            }
        }
        if (c != ' ') last = c
    }
    return depth == 0 && !inString
}

/** What a string or a bracket may follow in JSON: the start of an object or an array, a comma or a colon. */
private const val VALUE_STARTS = "{[,:"

/**
 * The time in a raw line's `"mono_ns":` field, found as text rather than by decoding the line: the
 * receive time of an event, a frame or an end, and a header's start. A dropout has none: its times are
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
