package com.benwrk.jabjotjai.recordings

import android.content.Context
import android.util.Log

/**
 * Why the app ended each segment whose `end` record it could not write, as on a full device, by the
 * segment's id (decision `0081`): kept with the app's own data, as what it remembers of the running
 * segment is, so that the recording's row says what the offer and the notice say rather than a cause
 * unknown. The raw format does not change for it before schema 3.0 (decision `0079`). Kept for good, one
 * short entry for each such end; lost only with the app's data, when the row says what the files say.
 */
object UnwrittenEnds {
    private const val PREFERENCES_FILE = "unwritten_ends"
    private const val TAG = "UnwrittenEnds"

    /** The app ended [segment] for [reason], other than Stop, and its `end` record could not be written. */
    fun save(context: Context, segment: String, reason: String) {
        // Written at once: the process may be ended next. On a device too full for this too, the row
        // says what the files say, as before.
        val saved = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit().putString(segment, reason).commit()
        if (!saved) Log.w(TAG, "could not keep why $segment ended")
    }

    /** Every segment kept, with why the app ended it. */
    fun all(context: Context): Map<String, String> = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).all
        .mapNotNull { (segment, reason) -> (reason as? String)?.let { segment to it } }
        .toMap()
}
