package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.File

/**
 * The waveforms of the running segment in [file], whose header is [header], for the monitor at live:
 * the last [keepNs] of them as it grows, each time everything written so far has been read, so a
 * sweep fills at once.
 *
 * The end of the file that holds [keepNs] is [keptBytes] long, and takes the longer to read the more
 * rows a trace has, while the traces show only its last [shownBytes] at the speeds they are at. So
 * that is read too, at the same time, and shown until the whole of [keptBytes] has been read, which
 * is shown from then on: opening the monitor never waits for more than it shows. The whole read gives
 * way after each line to whatever else waits for [dispatcher], so where the two share a thread, as on
 * the monitor's, the shorter one still looks at the file for more as often as it would alone, and the
 * traces go on with the file while the rest is read.
 *
 * Lines are read, decoded and taken into the model on [dispatcher], and each snapshot is copied out of
 * it there too, so the collector, the main thread in the app, only takes what it is given. A snapshot
 * the collector has not taken by the time the next is made is passed over.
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
        // Its reading started before the whole one's, and gives way to nothing, so that where the two
        // cannot run at once, as on the monitor's one reading thread or a device of one core, the
        // shorter is read first.
        val shown = launch(start = CoroutineStart.UNDISPATCHED) { waves(file, header, keepNs, shownBytes, dispatcher).collect { send(it) } }
        waves(file, header, keepNs, keptBytes, dispatcher, givingWay = true).collect { kept ->
            // Stops the shorter read before the whole one is first sent, so nothing of it comes after;
            // from then on it has already stopped.
            shown.cancelAndJoin()
            send(kept)
        }
    }
}

/**
 * The waveforms in [file] from about its last [bytes] on, each time everything written so far has been
 * read: read, taken in and copied on [dispatcher], the newest only.
 *
 * The reader suspends only once it has read to the file's end, so on a dispatcher of one thread it holds
 * that thread until then. [givingWay] yields it after each line taken in, so that whatever is waiting
 * for it runs between lines rather than after the last.
 */
private fun waves(
    file: File,
    header: HeaderRecord,
    keepNs: Long,
    bytes: Long,
    dispatcher: CoroutineDispatcher,
    givingWay: Boolean = false,
): Flow<MonitorSnapshot> = flow {
    val model = MonitorModel(keepNs)
    model.setHeader(header)
    RawReader(file).followWithEnds(RawReader.Start.NearEnd(bytes), dispatcher = dispatcher).collect { followed ->
        if (followed is RawReader.Line) {
            model.accept(followed.decoded)
            if (givingWay) yield()
        } else {
            emit(model.snapshot())
        }
    }
}.conflate().flowOn(dispatcher)
