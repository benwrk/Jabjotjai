package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.StoppedNotification
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingList
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.SegmentCount
import com.benwrk.jabjotjai.recordings.SegmentStartUps
import com.benwrk.jabjotjai.recordings.StartUpCounts
import com.benwrk.jabjotjai.recordings.UnwrittenEnds
import com.benwrk.jabjotjai.recordings.idsWithNothingRecorded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** Something Main or the bin tells the user once, with an action where one undoes it (see [ShowNotices]). */
sealed interface Notice {
    /** [deleted] went to the bin at the user's asking; Undo restores them. */
    data class Deleted(val deleted: List<DeletedRecording>) : Notice

    /** [deleted] went to the bin when it stopped, because nothing was recorded in it; Restore restores it. */
    data class NothingRecorded(val deleted: DeletedRecording) : Notice

    /**
     * [restored] went back from the bin to the list. Said only on the bin's page, where a restored
     * recording leaves the list, with Undo, which puts them back in the bin as they were; on Main,
     * after Undo, a recording can be seen coming back.
     */
    data class Restored(val restored: List<DeletedRecording>) : Notice

    /** Something asked for could not be done, and [message] says why. */
    data class Failed(val message: String) : Notice
}

/**
 * What the bin holds, as last listed, or that it could not be listed: never an empty bin for one that could not
 * be read, which would say "The bin is empty." whatever it held (`AGENTS.md`, a failure never becomes the value
 * that means nothing).
 */
sealed interface BinListing {
    /** The recordings in the bin, the most recently deleted first. */
    data class Listed(val deleted: List<DeletedRecording>) : BinListing

    /** The bin could not be listed, and [message] says why. */
    data class Unreadable(val message: String) : BinListing
}

/** What the bin holds, or nothing where it could not be listed, for what has nothing to say of a bin that cannot be read. */
val BinListing.listed: List<DeletedRecording> get() = (this as? BinListing.Listed)?.deleted.orEmpty()

/**
 * Feeds Main, a recording's page and the bin from the raw directory and the bin. Every read
 * and every move runs on one background thread, one after another, the one the capture service moves a
 * recording to the bin on too ([RecordingStorage.moves]), so a list is never read while
 * a recording is half moved.
 */
class RecordingsViewModel(application: Application) : AndroidViewModel(application) {

    private val rawDirectory = RecordingStorage.rawDirectory(application)
    private val bin = RecordingStorage.bin(application)

    private val io = RecordingStorage.moves

    private val mutableList = MutableStateFlow(RecordingList.EMPTY)
    val list: StateFlow<RecordingList> = mutableList.asStateFlow()

    private val mutableReadWhileRunning = MutableStateFlow<File?>(null)

    /**
     * The segment being captured as [list] was read, or null: its recording is listed as it was then,
     * without its end, which a row would call a stop with no record of how. Main leaves it out (see
     * [listedOnMain]) until a read made since it ended replaces the list.
     */
    val readWhileRunning: StateFlow<File?> = mutableReadWhileRunning.asStateFlow()

    // The sensor chosen in the picker, which New recording starts with until another is chosen,
    // kept between runs (`docs/spec.md` `one-way-to-start`). Until one is, Main names the newest recording's.
    private val sensorPreferences = application.getSharedPreferences(SENSOR_PREFERENCES, Context.MODE_PRIVATE)
    private val mutableChosenSensor = MutableStateFlow(readChosenSensor())
    val chosenSensor: StateFlow<Sensor?> = mutableChosenSensor.asStateFlow()

    /** Chooses the sensor with [id], named [name], seen advertising from [address], to start with. */
    fun chooseSensor(id: String, name: String, address: String) {
        sensorPreferences.edit(commit = true) {
            putString(KEY_ID, id)
            putString(KEY_NAME, name)
            putString(KEY_ADDRESS, address)
        }
        mutableChosenSensor.value = Sensor(id = id, name = name, address = address)
    }

    private fun readChosenSensor(): Sensor? {
        val id = sensorPreferences.getString(KEY_ID, null) ?: return null
        val name = sensorPreferences.getString(KEY_NAME, null) ?: return null
        val address = sensorPreferences.getString(KEY_ADDRESS, null) ?: return null
        return Sensor(id = id, name = name, address = address)
    }

    // When the user last answered the suggestion to let the app run unrestricted (`docs/spec.md`
    // `battery-suggestion`); absent until they first do. A file of its own, which the backup rules leave
    // out: whether battery optimisation is on is the device's own setting, not one to carry over.
    private val batteryPreferences = application.getSharedPreferences(BATTERY_PREFERENCES, Context.MODE_PRIVATE)
    private val mutableBatteryAnsweredWallMs = MutableStateFlow(
        if (batteryPreferences.contains(KEY_ANSWERED_WALL_MS)) batteryPreferences.getLong(KEY_ANSWERED_WALL_MS, 0L) else null,
    )
    val batteryAnsweredWallMs: StateFlow<Long?> = mutableBatteryAnsweredWallMs.asStateFlow()

    /**
     * Answers the suggestion now, by the request or Not now: it shows again only after a later stop. The
     * counts of start-ups kept for the stops noted until now go with it, as nothing asks about those again.
     */
    fun answerBatterySuggestion() {
        val now = System.currentTimeMillis()
        batteryPreferences.edit(commit = true) { putLong(KEY_ANSWERED_WALL_MS, now) }
        mutableBatteryAnsweredWallMs.value = now
        launchIo {
            StartUpCounts.answered(getApplication())
            mutableStartUps.value = StartUpCounts.all(getApplication())
        }
    }

    private val mutableStartUps = MutableStateFlow<Map<String, SegmentStartUps>>(emptyMap())

    /**
     * Android's count of start-ups as each segment started and as its stop was noted, by the segment's id,
     * as far as the app kept them (decision `0120`): what the battery suggestion and the offer to resume
     * tell a restart by.
     */
    val startUps: StateFlow<Map<String, SegmentStartUps>> = mutableStartUps.asStateFlow()

    private val mutableLoaded = MutableStateFlow(false)

    /** Whether the list has been read at least once, so an empty one means there are none. */
    val loaded: StateFlow<Boolean> = mutableLoaded.asStateFlow()

    private val mutableNothingRecordedIds = MutableStateFlow<Set<String>>(emptySet())

    /**
     * The listed recordings in which nothing was recorded (`docs/spec.md` `nothing-recorded-marked`), by id, which Main
     * marks and whose View it greys out. One that could not be read to tell is not among them, and
     * neither is the one being recorded.
     */
    val nothingRecordedIds: StateFlow<Set<String>> = mutableNothingRecordedIds.asStateFlow()

    private val mutableInBin = MutableStateFlow<BinListing>(BinListing.Listed(emptyList()))
    val inBin: StateFlow<BinListing> = mutableInBin.asStateFlow()

    private val mutableNothingRecordedInBin = MutableStateFlow<Set<String>>(emptySet())

    /**
     * The recordings in the bin in which nothing was recorded, by id, which the bin's rows say as Main's
     * do ([nothingRecordedIds]). One that could not be read to tell is not among them.
     */
    val nothingRecordedInBin: StateFlow<Set<String>> = mutableNothingRecordedInBin.asStateFlow()

    private val dropoutCounts = RecordingStorage.dropoutCounts(application)
    private val mutableSegmentCounts = MutableStateFlow<Map<File, SegmentCount>>(emptyMap())

    /**
     * What each segment listed on Main and in the bin lost to dropouts, by its file, as far as counted
     * (see [countDropouts]); never the segment being recorded, whose count the capture service's reader
     * keeps. Read a recording's from it with [RecordingDropouts.of].
     */
    val segmentCounts: StateFlow<Map<File, SegmentCount>> = mutableSegmentCounts.asStateFlow()

    private var counting: Job? = null

    private val mutableRecovery = MutableStateFlow<Recovery>(Recovery.None)

    /** A recording the app did not end, which nothing resumed by itself, to offer to resume. */
    val recovery: StateFlow<Recovery> = mutableRecovery.asStateFlow()

    private val mutableNotice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = mutableNotice.asStateFlow()

    init {
        viewModelScope.launch(io) {
            // When the app is opened (decision 0020).
            try {
                val purged = bin.purge()
                if (purged > 0) Log.i(TAG, "deleted permanently $purged recordings kept 30 days in the bin")
            } catch (e: IOException) {
                Log.w(TAG, "could not empty the bin of old recordings", e)
            }
        }
        // Read again as a recording starts or ends, whichever page shows: a recording's page holds the
        // recording as the list was last read, which only Main read again then.
        viewModelScope.launch {
            Capture.state.map { (it as? CaptureState.Running)?.file }.distinctUntilChanged().drop(1).collect { refresh() }
        }
        viewModelScope.launch {
            Capture.nothingRecorded.filterNotNull().collect { recordingId ->
                Capture.clearNothingRecorded()
                launchIo {
                    readAll()
                    mutableInBin.value.listed.firstOrNull { it.id == recordingId }?.let { mutableNotice.value = Notice.NothingRecorded(it) }
                }
            }
        }
    }

    /** Reads the recordings and the bin again, and looks for a recording to offer to resume. */
    fun refresh() = launchIo {
        // Why the app ended a segment, held while it could not be written beside the segment, goes there
        // now if it can, before the list reads it (decision `0140`).
        UnwrittenEnds.moveHeld(getApplication(), rawDirectory, RecordingStorage.binDirectory(getApplication()))
        // Before the list, so the ending note it may write is listed with its recording.
        val found = CaptureRecovery.find(getApplication())
        // Before the offer, so the count kept as its stop was noted is there when the offer shows.
        mutableStartUps.value = StartUpCounts.all(getApplication())
        mutableRecovery.value = found
        readAll()
    }

    /**
     * Moves [recordings] to the bin, each as it is now rather than as a screen last read it, and never one
     * being captured. A recording resumed since its page read it has a segment being written that the page's
     * copy does not hold: moved as the page has it, its segments went to the bin while the one continuing
     * them was written. One no longer listed under its id is left alone.
     */
    fun delete(recordings: List<Recording>) = launchIo {
        val deleted = mutableListOf<DeletedRecording>()
        try {
            val now = RecordingIndex.read(rawDirectory, UnwrittenEnds.held(getApplication())).recordings.associateBy { it.id }
            // After the read, so that a segment started during it is known, by the segment it continues
            // where the read missed it.
            val running = (Capture.state.value as? CaptureState.Running)?.file
            val continued = running?.let { RawReader(it).header()?.continues }
            for (asked in recordings) {
                val recording = now[asked.id] ?: continue
                if (running != null && (recording.holds(running) || recording.segments.any { it.id == continued })) continue
                withdrawOfferFor(recording)
                deleted += bin.delete(recording)
            }
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
        if (deleted.isNotEmpty() && mutableNotice.value !is Notice.Failed) mutableNotice.value = Notice.Deleted(deleted)
    }

    /** Restores [deleted] from the bin; with [say], says so once it is done (see [Notice.Restored]). */
    fun restore(deleted: List<DeletedRecording>, say: Boolean = false) = launchIo {
        val restored = try {
            deleted.forEach(bin::restore)
            true
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
            false
        }
        readAll()
        if (restored && say) mutableNotice.value = Notice.Restored(deleted)
    }

    /**
     * Puts [restored] back in the bin, each counted as deleted when it first went there, so its 30
     * days run on as before: the Undo of a restore (see [Notice.Restored]).
     */
    fun undoRestore(restored: List<DeletedRecording>) = launchIo {
        val listed = mutableList.value.recordings.associateBy { it.id }
        try {
            for (deleted in restored) {
                val recording = listed[deleted.id] ?: continue
                bin.delete(recording, deletedWallMs = deleted.deletedWallMs)
            }
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
    }

    fun deletePermanently(deleted: List<DeletedRecording>) = launchIo {
        try {
            deleted.forEach(bin::deletePermanently)
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
    }

    /** When [deleted] is deleted permanently, on the device's wall clock. */
    fun keptUntilWallMs(deleted: DeletedRecording): Long = bin.keptUntilWallMs(deleted)

    /** Forgets [shown], once it has been shown; a newer notice that has taken its place stays. */
    fun dismissNotice(shown: Notice) {
        mutableNotice.compareAndSet(shown, null)
    }

    /** Declines the offer to resume: the app forgets that the recording was running, and it stays listed. */
    fun dismissRecovery() {
        // What is declined is what the screen shows now: this may wait behind a read of the list, with
        // the offer still shown and its recording resumed meanwhile.
        val declined = mutableRecovery.value
        launchIo {
            // Its notice, if the watchdog or a restart posted one, goes with it: its Resume would find nothing.
            if (CaptureRecovery.forget(getApplication()) { it.segment == declined.running?.segment }) StoppedNotification.cancel(getApplication())
            mutableRecovery.compareAndSet(declined, Recovery.None)
        }
    }

    /** The offer to resume goes with the recording it would continue, whose file is leaving. */
    private fun withdrawOfferFor(recording: Recording) {
        if (CaptureRecovery.forget(getApplication()) { recording.holds(it.file) }) mutableRecovery.value = Recovery.None
    }

    private fun readAll() {
        val started = SystemClock.elapsedRealtime()
        // Looked at before reading: a recording that ends during the read may be read without its end.
        val runningAtRead = (Capture.state.value as? CaptureState.Running)?.file
        // Before the list, so that a stop it lists comes with the counts kept for it, and the battery
        // suggestion never reads it without them.
        mutableStartUps.value = StartUpCounts.all(getApplication())
        // With why the app ended a segment whose `end` record a full device kept out (decision `0081`).
        val read = RecordingIndex.read(rawDirectory, UnwrittenEnds.held(getApplication()))
        Log.i(
            TAG,
            "listed ${read.recordings.size} recordings, ${
                read.recordings.sumOf {
                    it.segments.size
                }
            } segments, in ${SystemClock.elapsedRealtime() - started} ms",
        )
        mutableList.value = read
        // After the list, so a screen never pairs the list read while a recording ran with none
        // marked as read so.
        mutableReadWhileRunning.value = runningAtRead
        val running = (Capture.state.value as? CaptureState.Running)?.file
        mutableNothingRecordedIds.value = idsWithNothingRecorded(
            read.recordings.filter { running == null || !it.holds(running) },
            onUnknown = { recording, e -> Log.w(TAG, "could not tell whether ${recording.id} holds anything", e) },
        )
        mutableLoaded.value = true
        mutableInBin.value = try {
            BinListing.Listed(bin.list())
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
            BinListing.Unreadable(e.message ?: e.toString())
        }
        val binned = mutableInBin.value.listed.flatMap { it.contents.recordings }
        mutableNothingRecordedInBin.value = idsWithNothingRecorded(
            binned,
            onUnknown = { recording, e -> Log.w(TAG, "could not tell whether ${recording.id}, in the bin, holds anything", e) },
        )
        countDropouts(read.recordings + binned, running)
    }

    /**
     * Counts the dropouts of each segment of [recordings] not yet counted at the length it has, newest
     * recording first, but for [running]'s. Each file is read whole once and its count kept (see
     * [com.benwrk.jabjotjai.recordings.DropoutCounts]), so after the first time this costs a small read
     * a segment. It runs apart from the reads and moves, which never wait for it, and a newer listing
     * starts it again, stopping it part-way through the file it is reading; a count that failed is
     * tried again then, as a file being moved to the bin or back can fail to read.
     */
    private fun countDropouts(recordings: List<Recording>, running: File?) {
        counting?.cancel()
        val listed = recordings.flatMap { it.segments }.filter { it.file != running }
        val listedFiles = listed.mapTo(HashSet()) { it.file }
        mutableSegmentCounts.update { counts -> counts.filterKeys { it in listedFiles } }
        counting = viewModelScope.launch(Dispatchers.IO) {
            val started = SystemClock.elapsedRealtime()
            var read = 0
            for (segment in listed) {
                ensureActive()
                if ((mutableSegmentCounts.value[segment.file] as? SegmentCount.Counted)?.bytes == segment.bytes) continue
                val count = try {
                    SegmentCount.Counted(segment.bytes, dropoutCounts.of(segment.file) { isActive })
                } catch (e: IOException) {
                    Log.w(TAG, "cannot count the dropouts of ${segment.file.name}", e)
                    SegmentCount.Failed(segment.bytes, e.message ?: e.toString())
                }
                read++
                mutableSegmentCounts.update { it + (segment.file to count) }
            }
            if (read > 0) Log.i(TAG, "counted the dropouts of $read segments in ${SystemClock.elapsedRealtime() - started} ms")
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(io) { block() }
    }

    private companion object {
        const val TAG = "Recordings"
        const val SENSOR_PREFERENCES = "sensor"
        const val KEY_ID = "id"
        const val KEY_NAME = "name"
        const val KEY_ADDRESS = "address"
        const val BATTERY_PREFERENCES = "battery"
        const val KEY_ANSWERED_WALL_MS = "answered_wall_ms"
    }
}
