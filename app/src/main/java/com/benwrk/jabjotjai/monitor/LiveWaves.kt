package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The waveforms of the running segment in [file], whose header is [header], for the monitor at live:
 * the last [keepNs] of them as it grows, each time everything written so far has been read, so a
 * sweep fills at once.
 *
 * The end of the file that holds [keepNs] is [keptBytes] long, and takes the longer to read the more
 * rows a trace has, while the traces show only its last [shownBytes] at the speeds they are at. So
 * that is read too, at the same time, and shown until the whole of [keptBytes] has been read, which
 * is shown from then on: opening the monitor never waits for more than it shows.
 *
 * Lines are read and decoded on [dispatcher], and taken into the model wherever this is collected.
 */
fun liveWaves(
    file: File,
    header: HeaderRecord,
    keepNs: Long,
    shownBytes: Long,
    keptBytes: Long,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
): Flow<MonitorSnapshot> {
    if (shownBytes >= keptBytes) return waves(file, header, keepNs, keptBytes, dispatcher)
    return channelFlow {
        val shown = launch { waves(file, header, keepNs, shownBytes, dispatcher).collect { send(it) } }
        waves(file, header, keepNs, keptBytes, dispatcher).collect { kept ->
            // Stops the shorter read before the whole one is first sent, so nothing of it comes after;
            // from then on it has already stopped.
            shown.cancelAndJoin()
            send(kept)
        }
    }
}

/** The waveforms in [file] from about its last [bytes] on, each time everything written so far has been read. */
private fun waves(file: File, header: HeaderRecord, keepNs: Long, bytes: Long, dispatcher: CoroutineDispatcher): Flow<MonitorSnapshot> = flow {
    val model = MonitorModel(keepNs)
    model.setHeader(header)
    RawReader(file).followWithEnds(RawReader.Start.NearEnd(bytes), dispatcher = dispatcher).collect { followed ->
        if (followed is RawReader.Line) model.accept(followed.decoded) else emit(model.snapshot())
    }
}
