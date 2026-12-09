package com.benwrk.jabjotjai.recordings

import android.content.Context
import android.util.Log

/**
 * Android's count of start-ups (`StartUp.count`) as a segment started, [started], and as its stop was
 * noted, [noted], null until it is.
 */
data class SegmentStartUps(val started: Int, val noted: Int? = null) {
    /**
     * Whether the device, or only its system process, started up between the segment's start and the
     * note of its stop; null until its stop is noted.
     */
    val startedUpSince: Boolean? get() = noted?.let { it != started }
}

/**
 * The [SegmentStartUps] of each segment the app has started, by the segment's id, kept with the app's
 * own data so that Main's battery suggestion and the offer to resume tell a restart as resuming does
 * (decision `0120`). Not in the raw files, which it says nothing about, and not beside what the app
 * remembers of the running segment, which a resume replaces and the boot receiver writes over. Neither a
 * backup nor a device-to-device transfer takes it (`data_extraction_rules.xml`): another device's count
 * means nothing on this one.
 *
 * An entry goes once nothing will ask for it: when Stop or the app itself ends its segment, which is
 * never put down to battery optimisation; when its recording goes to the bin; and, once its stop has been
 * noted, when the battery suggestion is answered, after which that stop is no longer suggested about. At
 * most [MAX_KEPT] are kept, the oldest going first, so that entries nothing removes, such as one for a
 * start that failed before its file was made, cannot pile up.
 */
object StartUpCounts {
    private const val PREFERENCES_FILE = "start_ups"
    private const val TAG = "StartUpCounts"

    /** Far more than a night's segments, each a few dozen bytes. */
    const val MAX_KEPT = 64

    /** [segment] is starting, in start-up [count]. */
    @Synchronized
    fun started(context: Context, segment: String, count: Int) {
        val kept = keptOf(all(context) + (segment to SegmentStartUps(count)))
        // Written at once, as what is remembered of the segment is: the process may be killed a moment later.
        write(context, kept)
    }

    /** [segment]'s stop has been noted, in start-up [count]; kept only for an entry not noted already. */
    @Synchronized
    fun noted(context: Context, segment: String, count: Int) {
        val entries = all(context)
        val entry = entries[segment]?.takeIf { it.noted == null } ?: return
        write(context, entries + (segment to entry.copy(noted = count)))
    }

    /** Nothing will ask about [segments] again. */
    @Synchronized
    fun forget(context: Context, segments: Collection<String>) {
        val entries = all(context)
        if (segments.none { it in entries }) return
        write(context, entries - segments.toSet())
    }

    /** The battery suggestion has been answered, which answers every stop noted until now. */
    @Synchronized
    fun answered(context: Context) {
        val entries = all(context)
        write(context, entries.filterValues { it.noted == null })
    }

    /** Every entry kept. One that cannot be read is left out, as one never kept. */
    fun all(context: Context): Map<String, SegmentStartUps> = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).all
        .mapNotNull { (segment, value) -> (value as? String)?.let(::decode)?.let { segment to it } }
        .toMap()

    /**
     * [entries] with at most [max] kept, the newest: segment ids begin with their start time in UTC
     * (`SegmentNames`), so they sort oldest first.
     */
    internal fun keptOf(entries: Map<String, SegmentStartUps>, max: Int = MAX_KEPT): Map<String, SegmentStartUps> =
        if (entries.size <= max) entries else entries.toSortedMap().entries.toList().takeLast(max).associate { it.key to it.value }

    /**
     * Keeps [entries] in place of every entry, at once (commit, not apply).
     *
     * A write that fails, as on a device too full for it, still leaves [entries] in place until the process
     * ends. `commit()` puts them in the map the preferences hold in memory before it writes their file, and
     * a write that fails deletes what it wrote, leaving the backup it made of the file before, which is read
     * in its place (AOSP's `SharedPreferencesImpl`, `commitToMemory`, `writeToFile` and `loadFromDisk`, the
     * same on frameworks/base main and android-15.0.0_r1, read 2026-12-10; `Editor.commit()`'s documentation
     * does not say what a failed write leaves). So this process reads them as kept, and keeps them with the
     * next write that succeeds; the next process reads what the last one that succeeded wrote. There an
     * entry written since is missing, or has no count for its stop, and a stop without both counts is told
     * by the device's uptime, as before; an entry forgotten since is back, with the counts it had.
     */
    private fun write(context: Context, entries: Map<String, SegmentStartUps>) {
        val editor = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit().clear()
        for ((segment, entry) in entries) editor.putString(segment, encode(entry))
        if (!editor.commit()) Log.w(TAG, "could not keep the start-up counts")
    }

    /** `started`, or `started,noted`. */
    private fun encode(entry: SegmentStartUps): String = listOfNotNull(entry.started, entry.noted).joinToString(",")

    private fun decode(text: String): SegmentStartUps? {
        val counts = text.split(",").map { it.toIntOrNull() ?: return null }
        return when (counts.size) {
            1 -> SegmentStartUps(counts[0])
            2 -> SegmentStartUps(counts[0], counts[1])
            else -> null
        }
    }
}
