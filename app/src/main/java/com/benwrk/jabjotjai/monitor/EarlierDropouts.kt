package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.recordings.Dropouts
import java.io.File
import java.io.IOException

/**
 * What the segments a running one continues lost to dropouts, every one back to the recording's first
 * (decision `0064`), as the capture service adds it to the running segment's own count.
 */
sealed interface EarlierDropouts {
    /** What the segments that could be read lost: every segment's when [Counted]. */
    val counted: Dropouts

    data class Counted(override val counted: Dropouts) : EarlierDropouts

    /**
     * A segment could not be read to count them, and [message] says why; [counted] leaves it out. The
     * count on the monitor and in the notification still adds [counted], the most that is known, while
     * Main's card and the recording's page say the dropouts are not known, as a finished recording's
     * row does (see [com.benwrk.jabjotjai.recordings.RecordingDropouts.Failed]).
     */
    data class Failed(override val counted: Dropouts, val message: String) : EarlierDropouts
}

/**
 * What the segments [current] continues, in [directory], lost to dropouts, each followed back through
 * its header's `continues` to the recording's first ([earlierSegments]) and counted by [count]. A
 * segment whose file is there but cannot be read, to its header or to its end, makes it
 * [EarlierDropouts.Failed]; one whose file is not on the device does not, as Main says of the
 * recording that its beginning is not on this device.
 *
 * @param count what one segment's file lost to dropouts, such as [com.benwrk.jabjotjai.recordings.DropoutCounts.of];
 *   it throws [IOException] if the file cannot be read
 */
fun earlierDropouts(directory: File, current: HeaderRecord, count: (File) -> Dropouts): EarlierDropouts {
    val chain = earlierSegments(directory, current, historyNs = null)
    var total = Dropouts.NONE
    var failure: String? = chain.brokenAt
        ?.let { File(directory, it + RawFiles.SUFFIX) }
        ?.takeIf { it.exists() }
        ?.let { "cannot read the header of ${it.name}" }
    for ((file, _) in chain.segments) {
        try {
            total += count(file)
        } catch (e: IOException) {
            failure = failure ?: (e.message ?: e.toString())
        }
    }
    return failure?.let { EarlierDropouts.Failed(total, it) } ?: EarlierDropouts.Counted(total)
}
