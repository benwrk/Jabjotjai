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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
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
 * One opening of the beep's track: [appOnScreen] says whether the app was on screen as it opened, and
 * [reopened] counts the openings again since the beep became wanted, so each is distinct from the last.
 */
data class TrackOpening(val appOnScreen: Boolean, val reopened: Int = 0)

/**
 * When the beep's track is open, by whether the beep is [wanted] and whether the app is on screen
 * ([appVisible]): opened as the beep becomes wanted, closed as it stops being wanted, and opened again,
 * once, when the app comes on screen while the open track was opened with the app off screen; null
 * while it is closed. A value with a higher [TrackOpening.reopened] is a new track for the beep to move
 * onto, which changes nothing heard ([BeatBeeper.renew]; decision `0110`).
 *
 * Opened again whether or not it was silenced: the app cannot tell. The muted state Android keeps for
 * each track is read by system APIs (`AudioPlaybackConfiguration.isMuted` and `getMutedBy`,
 * android17-release source), and the class's public methods do not include it
 * (developer.android.com/reference/android/media/AudioPlaybackConfiguration, read 2026-12-09).
 *
 * Android 17 silences what an app targeting it plays in the background unless its foreground service
 * has the while-in-use capabilities (developer.android.com/about/versions/17/changes/bg-audio, read
 * 2026-12-09), and the app starts its capture service again on coming on screen so that it does
 * (decision `0056`). The audio server decides as a track starts, and is told of a later change only if
 * the app has started that app op since the device started (`AppOpsSession` and
 * `AppOpsService.onUidStateChanged`, android17-release source, read 2026-12-09). So on Google's API 37.0
 * emulator image, after a restart, the beep's track opened in the background stayed silenced with the
 * app on screen and after it, while one opened again on screen played on once the app was left
 * (`docs/observations/the-beep-in-the-background-on-android-17.md`). Android 17's released source and
 * its API 37.2 image do not silence it at all, the app holding Bluetooth (same file).
 */
fun trackOpenings(wanted: Flow<Boolean>, appVisible: Flow<Boolean>): Flow<TrackOpening?> =
    combine(wanted, appVisible) { isWanted, onScreen -> isWanted to onScreen }
        .scan(null as TrackOpening?) { open, (isWanted, onScreen) ->
            when {
                !isWanted -> null
                open == null -> TrackOpening(appOnScreen = onScreen)
                onScreen && !open.appOnScreen -> TrackOpening(appOnScreen = true, reopened = open.reopened + 1)
                else -> open
            }
        }
        // The seed is not a state anything asked for: the first combined value decides.
        .drop(1)
        .distinctUntilChanged()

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
        val wanted = combine(DisplaySettingsStore.settings, Capture.state, Capture.monitorVisible, pasts) { settings, state, monitorOnScreen, pasts ->
            beepFollows(settings, recording = state is CaptureState.Running, monitorOnScreen, pastInFront = pasts.isNotEmpty()) != BeepFollows.NOTHING
        }
        val opening = MutableStateFlow<TrackOpening?>(null)
        coroutineScope {
            launch { trackOpenings(wanted, Capture.appVisible).collect { opening.value = it } }
            // Opened and closed as the beep is wanted; opened again by moving the open beeper onto a new
            // track, which changes nothing heard, rather than closing it.
            opening.map { it != null }.distinctUntilChanged().collectLatest { open ->
                mutableError.value = null
                if (!open) return@collectLatest
                try {
                    withContext(Dispatchers.IO) {
                        beepAtBeats(
                            // What is followed may change while the track stays open, from the past to live and back.
                            beats = { pasts.value.values.lastOrNull() ?: Capture.live.value.snapshot.beats },
                            gain = { DisplaySettingsStore.settings.value.beepGain },
                            renewals = { opening.value?.reopened ?: 0 },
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
}
