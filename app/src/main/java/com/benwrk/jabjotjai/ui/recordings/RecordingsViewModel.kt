package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.RunningCaptureStore
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingList
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.TrashedRecording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.IOException

/** Something Main tells the user once, with an action where one undoes it. */
sealed interface Notice {
    /** [trashed] went to the trash at the user's asking; Undo restores them. */
    data class Deleted(val trashed: List<TrashedRecording>) : Notice

    /** [trashed] went to the trash when it stopped, because nothing was recorded in it; Restore restores it. */
    data class NothingRecorded(val trashed: TrashedRecording) : Notice

    /** Something asked for could not be done, and [message] says why. */
    data class Failed(val message: String) : Notice
}

/**
 * Feeds Main, a recording's page and the trash from the raw directory and the trash. Every read
 * and every move runs on one background thread, one after another, so a list is never read while
 * a recording is half moved.
 */
class RecordingsViewModel(application: Application) : AndroidViewModel(application) {

    private val rawDirectory = RecordingStorage.rawDirectory(application)
    private val trash = RecordingStorage.trash(application)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(1)

    private val mutableList = MutableStateFlow(RecordingList.EMPTY)
    val list: StateFlow<RecordingList> = mutableList.asStateFlow()

    private val mutableLoaded = MutableStateFlow(false)

    /** Whether the list has been read at least once, so an empty one means there are none. */
    val loaded: StateFlow<Boolean> = mutableLoaded.asStateFlow()

    private val mutableTrashed = MutableStateFlow<List<TrashedRecording>>(emptyList())
    val trashed: StateFlow<List<TrashedRecording>> = mutableTrashed.asStateFlow()

    private val mutableRecovery = MutableStateFlow<Recovery>(Recovery.None)

    /** A capture the app did not end, which nothing resumed by itself, to offer to resume. */
    val recovery: StateFlow<Recovery> = mutableRecovery.asStateFlow()

    private val mutableNotice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = mutableNotice.asStateFlow()

    init {
        viewModelScope.launch(io) {
            // When the app is opened (decision 0020).
            try {
                val purged = trash.purge()
                if (purged > 0) Log.i(TAG, "deleted for good $purged recordings kept 30 days in the trash")
            } catch (e: IOException) {
                Log.w(TAG, "could not empty the trash of old recordings", e)
            }
        }
        viewModelScope.launch {
            Capture.nothingRecorded.filterNotNull().collect { session ->
                Capture.clearNothingRecorded()
                launchIo {
                    readAll()
                    mutableTrashed.value.firstOrNull { it.session == session }?.let { mutableNotice.value = Notice.NothingRecorded(it) }
                }
            }
        }
    }

    /** Reads the recordings and the trash again, and looks for a capture to offer to resume. */
    fun refresh() = launchIo {
        // Before the list, so the ending note it may write is listed with its recording.
        mutableRecovery.value = CaptureRecovery.find(getApplication())
        readAll()
    }

    /** Moves [recordings] to the trash; never the one being captured. */
    fun delete(recordings: List<Recording>) = launchIo {
        val running = (Capture.state.value as? CaptureState.Running)?.file
        val trashed = mutableListOf<TrashedRecording>()
        try {
            for (recording in recordings) {
                if (running != null && recording.holds(running)) continue
                withdrawOfferFor(recording)
                trashed += trash.trash(recording)
            }
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
        if (trashed.isNotEmpty() && mutableNotice.value !is Notice.Failed) mutableNotice.value = Notice.Deleted(trashed)
    }

    fun restore(trashed: List<TrashedRecording>) = launchIo {
        try {
            trashed.forEach(trash::restore)
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
    }

    fun deleteForGood(trashed: List<TrashedRecording>) = launchIo {
        try {
            trashed.forEach(trash::deleteForGood)
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
        }
        readAll()
    }

    /** When [trashed] is deleted for good, on the phone's wall clock. */
    fun goesForGoodAtWallMs(trashed: TrashedRecording): Long = trash.goesForGoodAtWallMs(trashed)

    fun dismissNotice() {
        mutableNotice.value = null
    }

    /** Declines the offer to resume: the capture is forgotten, and its recording stays listed. */
    fun dismissRecovery() = launchIo {
        RunningCaptureStore.clear(getApplication())
        mutableRecovery.value = Recovery.None
    }

    /** The offer to resume goes with the recording it would continue, whose file is leaving. */
    private fun withdrawOfferFor(recording: Recording) {
        val offered = RunningCaptureStore.load(getApplication()) ?: return
        if (recording.holds(offered.file)) {
            RunningCaptureStore.clear(getApplication())
            mutableRecovery.value = Recovery.None
        }
    }

    private fun readAll() {
        val started = SystemClock.elapsedRealtime()
        val read = RecordingIndex.read(rawDirectory)
        Log.i(TAG, "listed ${read.recordings.size} recordings, ${read.recordings.sumOf { it.files.size }} files, in ${SystemClock.elapsedRealtime() - started} ms")
        mutableList.value = read
        mutableLoaded.value = true
        mutableTrashed.value = try {
            trash.list()
        } catch (e: IOException) {
            mutableNotice.value = Notice.Failed(e.message ?: e.toString())
            emptyList()
        }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(io) { block() }
    }

    private companion object {
        const val TAG = "Recordings"
    }
}
