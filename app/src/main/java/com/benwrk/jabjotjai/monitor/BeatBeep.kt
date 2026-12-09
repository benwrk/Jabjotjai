package com.benwrk.jabjotjai.monitor

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** What the beat beep sounds (decision `0096`). */
enum class BeepFollows {
    /** Nothing: the beep is off, or nothing it follows is to be heard. */
    NOTHING,

    /** The running recording, as its reader reads it. */
    LIVE,

    /** The past on the screen in front: the running recording's in REPLAY, or a finished recording's in the viewer. */
    PAST,
}

/**
 * What the beep sounds, by [settings]: the past while a screen showing it is in front ([pastInFront]),
 * playing or not, so that the running recording is silent under it; otherwise the running recording,
 * while one is [recording], with its monitor on screen ([monitorOnScreen]) or the beep set to go on in
 * the background (decision `0096`).
 */
fun beepFollows(settings: DisplaySettings, recording: Boolean, monitorOnScreen: Boolean, pastInFront: Boolean): BeepFollows = when {
    !settings.beep -> BeepFollows.NOTHING
    pastInFront -> BeepFollows.PAST
    recording && (monitorOnScreen || settings.beepInBackground) -> BeepFollows.LIVE
    else -> BeepFollows.NOTHING
}

/**
 * The beats a screen in front sounds while it shows the past, moved onto the real clock at the playing
 * speed ([replayBeatsOnRealClock]): none while paused or faster than [MAX_BEEP_SPEED], so that what is
 * heard is still not the running recording; and null, with no past to be heard, while it shows live,
 * while it is not on screen ([onScreen]), and while its page is not the one the app is on
 * ([pageShown]): a page a back gesture previews, or one giving way to another, is composed and read
 * on screen, but is not in front (decision `0055`).
 */
fun pastInFront(onScreen: Boolean, pageShown: Boolean, shown: Shown): List<Long>? =
    if (onScreen && pageShown) replayBeatsOnRealClock(shown.past?.beats.orEmpty(), shown.playback) else null

/**
 * The beat beep, one for the whole app (decision `0096`): one track ([beepAtBeats]), open while anything
 * is to be heard, that sounds the past on the screen in front where there is one ([showPast]), and
 * otherwise the running recording's beats as its reader reads them ([Capture.live]). It lives in the
 * process rather than in the capture service, so that it beeps for a finished recording with nothing
 * recording; the capture service keeps the process going in the background.
 *
 * Its calls block, so the track is written off the main thread; any failure stops the beep, is shown on
 * the monitor ([error]), and leaves the recording alone.
 */
object BeatBeep {
    private const val TAG = "BeatBeep"

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, error -> Log.e(TAG, "the beat beep failed", error) },
    )

    private val started = AtomicBoolean(false)

    /**
     * The beats each screen showing the past plays, under its own key: two pages can be composed at once
     * while one gives way to another (decision `0055`). The newest to show a past is the one heard.
     */
    private val pasts = MutableStateFlow<Map<Any, List<Long>>>(emptyMap())

    /** The pasts given by [showPast], under each screen's key, for a test to see whose are to be heard. */
    @VisibleForTesting
    internal val shownPasts: StateFlow<Map<Any, List<Long>>> = pasts.asStateFlow()

    private val mutableError = MutableStateFlow<String?>(null)

    /** Why the beat beep cannot sound, or null if nothing is stopping it. */
    val error: StateFlow<String?> = mutableError.asStateFlow()

    /**
     * What the screen of [owner] shows of the past, while it is in front: the beats it plays, on the real
     * clock, or none while they are not to be heard; null once it is not in front or shows live.
     */
    fun showPast(owner: Any, beats: List<Long>?) {
        pasts.update { shown -> if (beats == null) shown - owner else shown + (owner to beats) }
    }

    /** Starts following what is to be heard, once in the process; later calls do nothing. */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        DisplaySettingsStore.init(context)
        scope.launch { beepWhileWanted() }
    }

    private suspend fun beepWhileWanted() {
        combine(DisplaySettingsStore.settings, Capture.state, Capture.monitorVisible, pasts) { settings, state, monitorOnScreen, pasts ->
            beepFollows(settings, recording = state is CaptureState.Running, monitorOnScreen, pastInFront = pasts.isNotEmpty()) != BeepFollows.NOTHING
        }.distinctUntilChanged().collectLatest { wanted ->
            mutableError.value = null
            if (!wanted) return@collectLatest
            try {
                withContext(Dispatchers.IO) {
                    beepAtBeats(
                        // What is followed may change while the track stays open, from the past to live and back.
                        beats = { pasts.value.values.lastOrNull() ?: Capture.live.value.snapshot.beats },
                        gain = { DisplaySettingsStore.settings.value.beepGain },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "the beat beep stopped", e)
                mutableError.value = e.message ?: e.toString()
            }
        }
    }
}
