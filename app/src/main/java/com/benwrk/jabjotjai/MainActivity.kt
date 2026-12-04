package com.benwrk.jabjotjai

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.StopCause
import com.benwrk.jabjotjai.capture.StoppedNotification
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.ui.BluetoothPermissionGate
import com.benwrk.jabjotjai.ui.components.NotificationsAskDialog
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.rememberNotificationsAsk
import com.benwrk.jabjotjai.ui.monitor.MonitorScreen
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import com.benwrk.jabjotjai.ui.monitor.ViewerScreen
import com.benwrk.jabjotjai.ui.picker.DevicePickerScreen
import com.benwrk.jabjotjai.ui.picker.ScanViewModel
import com.benwrk.jabjotjai.ui.recordings.BinScreen
import com.benwrk.jabjotjai.ui.recordings.MainScreen
import com.benwrk.jabjotjai.ui.recordings.RecordingScreen
import com.benwrk.jabjotjai.ui.recordings.RecordingsViewModel
import com.benwrk.jabjotjai.ui.rememberBluetoothRequest
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The only screen host. It shows Main, the list of recordings, and the pages reached from it
 * (`docs/spec.md` 0.8 items 3 to 7), one of which plays a finished recording back in the monitor
 * (item 11), and over them the running recording's monitor once it is asked for (0.11 item 1).
 * Capturing itself runs in [com.benwrk.jabjotjai.capture.CaptureService] and does not depend on
 * this activity existing.
 */
class MainActivity : ComponentActivity() {

    private val scanViewModel: ScanViewModel by viewModels()
    private val monitorViewModel: MonitorViewModel by viewModels()
    private val recordingsViewModel: RecordingsViewModel by viewModels()

    /**
     * The monitor that plays back a finished recording, beside the running recording's. An
     * activity's view models are kept in its store by key, and survive the activity being
     * recreated, as on rotation; `by viewModels()` keys one by its class, so a second of the same
     * class needs a key of its own. One serves every recording viewed, and lets each go when the
     * viewer closes (see [MonitorViewModel.close]): a key per recording would keep each one read
     * until the activity finished.
     */
    private val viewerViewModel: MonitorViewModel by lazy {
        ViewModelProvider(this, MonitorViewModel.VIEWER_FACTORY)[VIEWER_KEY, MonitorViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark bars whatever the device is set to, so their icons are light on the app's black.
        // Without styles, enableEdgeToEdge() picks each bar's icons from the device's dark-theme
        // setting (SystemBarStyle.auto, EdgeToEdge.kt in the activity 1.13.0 sources, read
        // 2026-11-30), which drew dark icons on black on a device set to light. Transparent: the
        // app's black shows through, and the system adds no scrim of its own for a dark style.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            JabjotjaiTheme {
                App(scanViewModel, monitorViewModel, viewerViewModel, recordingsViewModel)
            }
        }
        askToStopIf(intent)
        // Not when recreated: the intent it was started with comes back, already acted on.
        resumeIf(intent, recreated = savedInstanceState != null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askToStopIf(intent)
        resumeIf(intent, recreated = false)
    }

    /**
     * The notification's Stop opens the app with [EXTRA_ASK_TO_STOP], so the monitor asks before
     * stopping, as its own stop does. Only while a recording runs: there is nothing to stop otherwise.
     */
    private fun askToStopIf(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ASK_TO_STOP, false) != true) return
        intent.removeExtra(EXTRA_ASK_TO_STOP)
        (Capture.state.value as? CaptureState.Running)?.let(StopQuestion::ask)
    }

    /**
     * The stopped recording's notification's Resume opens the app with [EXTRA_RESUME], naming the
     * segment whose recording to resume (decisions `0044` and `0045`). Taken only from the tap
     * itself: not when the activity is [recreated], nor when it is reopened from Recents, which hands
     * it the intent its task was started with ("set for you by the system if this activity is being
     * launched from history", `Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`, SDK 37 source, read
     * 2026-12-01), so an old tap can never resume a later recording.
     */
    private fun resumeIf(intent: Intent?, recreated: Boolean) {
        val segment = intent?.getStringExtra(EXTRA_RESUME) ?: return
        intent.removeExtra(EXTRA_RESUME)
        if (recreated || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        ResumeRequest.ask(segment)
    }

    companion object {
        const val EXTRA_ASK_TO_STOP = "com.benwrk.jabjotjai.extra.ASK_TO_STOP"
        const val EXTRA_RESUME = "com.benwrk.jabjotjai.extra.RESUME"

        private const val VIEWER_KEY = "viewer"
    }
}

/**
 * The segment whose recording Resume in the stopped recording's notification asked to resume, until
 * the app has read its recordings and acted on it, whether that recording could still be resumed or
 * not.
 */
internal object ResumeRequest {
    private val mutableAsked = MutableStateFlow<String?>(null)
    val asked: StateFlow<String?> = mutableAsked.asStateFlow()

    fun ask(segment: String) {
        mutableAsked.value = segment
    }

    fun done() {
        mutableAsked.value = null
    }
}

/** What the app shows when the running recording's monitor is not on screen. */
private sealed interface Page {
    data object Main : Page
    data object Picker : Page
    data object Bin : Page
    data class Recording(val recordingId: String) : Page

    /**
     * A finished recording, played back in the monitor; Back returns to its page, or to Main when
     * it was opened [fromMain], by the View on its row there.
     */
    data class View(val recordingId: String, val fromMain: Boolean = false) : Page
}

/** Keeps the page across the activity being recreated, as one string. */
private val PageSaver = Saver<Page, String>(
    save = { page ->
        when (page) {
            Page.Main -> "main"
            Page.Picker -> "picker"
            Page.Bin -> "bin"
            is Page.Recording -> "recording:" + page.recordingId
            is Page.View -> (if (page.fromMain) "view-from-main:" else "view:") + page.recordingId
        }
    },
    restore = { saved ->
        when {
            saved == "picker" -> Page.Picker
            saved == "bin" -> Page.Bin
            saved.startsWith("recording:") -> Page.Recording(saved.removePrefix("recording:"))
            saved.startsWith("view:") -> Page.View(saved.removePrefix("view:"))
            saved.startsWith("view-from-main:") -> Page.View(saved.removePrefix("view-from-main:"), fromMain = true)
            else -> Page.Main
        }
    },
)

@Composable
private fun App(
    scanViewModel: ScanViewModel,
    monitorViewModel: MonitorViewModel,
    viewerViewModel: MonitorViewModel,
    recordingsViewModel: RecordingsViewModel,
) {
    val context = LocalContext.current
    val state by Capture.state.collectAsState()
    val running = state as? CaptureState.Running
    val stopAskedAbout by StopQuestion.askedAbout.collectAsState()
    val stopAsked = StopQuestion.isFor(state, stopAskedAbout)
    var page by rememberSaveable(stateSaver = PageSaver) { mutableStateOf(Page.Main) }

    // The running recording's monitor shows only when asked for: by a tap on its card on Main, or by
    // the notification's Stop, which asks there. Starting a recording stays on Main, where the card
    // to start one becomes the running one's, and the app comes back as it was left, the monitor
    // included, which `rememberSaveable` keeps across a rotation and the activity being recreated
    // (decision `0039`). [wasRunning] lets the recording's end be seen once.
    var monitorOpen by rememberSaveable { mutableStateOf(false) }
    var wasRunning by rememberSaveable { mutableStateOf(false) }
    // A recording just started, by New recording or by Resume, until Main has shown its card coming in
    // and said so; let go if the start fails instead.
    var justStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { if (state is CaptureState.Failed) justStarted = false }
    val runningPath = running?.file?.path
    LaunchedEffect(runningPath) {
        if (runningPath != null) {
            wasRunning = true
        } else if (wasRunning) {
            // The recording ended: back to Main, whichever page it was started from, unless another
            // recording is being viewed, which goes on (`docs/spec.md` 0.8 item 11).
            wasRunning = false
            monitorOpen = false
            if (page !is Page.View) page = Page.Main
        }
    }
    // What was read of a viewed recording is let go once it is no longer viewed. The page is kept
    // across the activity being recreated, so a rotation does not read it again.
    LaunchedEffect(page) { if (page !is Page.View) viewerViewModel.close() }
    // The notification's Stop asks on the monitor.
    LaunchedEffect(stopAsked) { if (stopAsked) monitorOpen = true }
    val monitored = running?.takeIf { monitorOpen || stopAsked }

    // Main needs no Bluetooth; Start asks for it, and a refusal leads to the picker's explanation.
    val withBluetooth = rememberBluetoothRequest(onRefused = { page = Page.Picker })
    // Before a recording the user starts, notifications that are off are asked about (decision
    // `0046`); the automatic resumes and the notice's own Resume start without asking.
    val notificationsAsk = rememberNotificationsAsk()
    NotificationsAskDialog(notificationsAsk)

    // An update resumes the recording it stopped by itself (`docs/spec.md` 0.3 item 2, 0.12 item 3),
    // through UpdateReceiver. When the operating system skipped telling the updated app, as One UI
    // did with the app in front on the test phone on 2026-12-01 (`mBroadcastConsumerSkip`), the
    // app, once opened, resumes it here, as Resume would. Any other stop is offered, not resumed.
    val recovery by recordingsViewModel.recovery.collectAsState()
    LaunchedEffect(recovery, running == null) {
        val found = recovery as? Recovery.Found ?: return@LaunchedEffect
        if (running == null && found.unclean.cause == StopCause.UPDATED) {
            // Looked for again, as [recovery] is only what a screen last read: one that resumed it
            // from another page, then was stopped, would otherwise resume it again.
            val now = stoppedNow(context, found.unclean.running.segment)
            if (now == null) {
                recordingsViewModel.refresh()
                return@LaunchedEffect
            }
            withBluetooth {
                Capture.resume(context, now.running)
                justStarted = true
            }
        }
    }
    // Resume from the stopped recording's notification (decisions `0044` and `0045`): once the
    // recordings are read, the recording of the segment it names is resumed, as Resume would, if it
    // is still the one stopped when looked for again; otherwise the notice goes. The request goes
    // either way.
    val resumeAsked by ResumeRequest.asked.collectAsState()
    val loaded by recordingsViewModel.loaded.collectAsState()
    LaunchedEffect(resumeAsked, loaded) {
        val asked = resumeAsked ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        ResumeRequest.done()
        val now = if (running == null) stoppedNow(context, asked) else null
        if (now == null) {
            StoppedNotification.cancel(context)
            return@LaunchedEffect
        }
        withBluetooth {
            Capture.resume(context, now.running)
            justStarted = true
        }
    }

    // The monitor keeps its bars clear of the system bars and the camera cut-out itself, so that its
    // chart can reach under the cut-out (see MonitorScreen); every other screen keeps clear of both.
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0)) { frame ->
        val insets = if (monitored != null || page is Page.View) Modifier else Modifier.windowInsetsPadding(ScaffoldDefaults.contentWindowInsets)
        // [frame] is only what the Scaffold's own bars take, none so far.
        Box(Modifier.fillMaxSize().padding(frame).then(insets)) {
            if (monitored != null) {
                // Back goes to Main, where the running recording's card is, so never to the page the
                // monitor was opened over; a recording being viewed goes on (`docs/spec.md` 0.8 item 11).
                BackHandler {
                    monitorOpen = false
                    if (page !is Page.View) page = Page.Main
                }
                MonitorScreen(viewModel = monitorViewModel, running = monitored, onStop = { Capture.stop(context) })
                return@Box
            }
            when (val current = page) {
                Page.Main -> MainScreen(
                    viewModel = recordingsViewModel,
                    running = running,
                    failure = (state as? CaptureState.Failed)?.message,
                    onStartWith = { sensor ->
                        // Main offers a sensor to start with only if its address is known.
                        val address = sensor.address
                        if (address != null) {
                            withBluetooth {
                                notificationsAsk.beforeStarting {
                                    Capture.start(context, sensor.id, sensor.name, address)
                                    justStarted = true
                                }
                            }
                        }
                    },
                    onScan = { page = Page.Picker },
                    onOpenMonitor = { monitorOpen = true },
                    onOpenRecording = { page = Page.Recording(it) },
                    onViewRecording = { page = Page.View(it, fromMain = true) },
                    onOpenBin = { page = Page.Bin },
                    // Resume asks for Bluetooth as New recording does: Android can take it back from
                    // an app left unused, and without it the capture service cannot start.
                    onResume = { stopped ->
                        withBluetooth {
                            notificationsAsk.beforeStarting {
                                Capture.resume(context, stopped)
                                justStarted = true
                            }
                        }
                    },
                    justStarted = justStarted,
                    onStartShown = { justStarted = false },
                )

                Page.Picker -> {
                    BackHandler { page = Page.Main }
                    // The scan ends with the picker, rather than running on behind Main until it times out.
                    DisposableEffect(Unit) { onDispose { scanViewModel.stopScan() } }
                    Column {
                        ScreenTopBar(title = stringResource(R.string.picker_title), onBack = { page = Page.Main })
                        BluetoothPermissionGate {
                            DevicePickerScreen(
                                viewModel = scanViewModel,
                                failure = (state as? CaptureState.Failed)?.message,
                                onPick = { sensor ->
                                    // The picker chooses the sensor; New recording on Main starts with it, the
                                    // one way to start (`docs/spec.md` 0.11 item 3).
                                    scanViewModel.stopScan()
                                    recordingsViewModel.chooseSensor(sensor.id, sensor.name, sensor.address)
                                    page = Page.Main
                                },
                            )
                        }
                    }
                }

                is Page.Recording -> {
                    BackHandler { page = Page.Main }
                    RecordingScreen(
                        viewModel = recordingsViewModel,
                        recordingId = current.recordingId,
                        running = running,
                        onBack = { page = Page.Main },
                        onOpenMonitor = { monitorOpen = true },
                        onView = { page = Page.View(current.recordingId) },
                    )
                }

                is Page.View -> {
                    val back = { page = if (current.fromMain) Page.Main else Page.Recording(current.recordingId) }
                    BackHandler(onBack = back)
                    val list by recordingsViewModel.list.collectAsState()
                    val loaded by recordingsViewModel.loaded.collectAsState()
                    // Opened straight into the viewer after the operating system ended the app, the
                    // list has not been read yet.
                    LaunchedEffect(Unit) { if (!loaded) recordingsViewModel.refresh() }
                    val recording = list.recordings.firstOrNull { it.id == current.recordingId }
                    if (recording != null) {
                        ViewerScreen(viewModel = viewerViewModel, recording = recording, onBack = back)
                    } else if (loaded) {
                        // Gone meanwhile: its page says so.
                        LaunchedEffect(Unit) { back() }
                    }
                }

                Page.Bin -> {
                    BackHandler { page = Page.Main }
                    BinScreen(viewModel = recordingsViewModel, onBack = { page = Page.Main })
                }
            }
        }
    }
}

/**
 * The stopped recording's segment [segment], if it is still the one to resume as recovery finds it
 * now, read off the main thread; null otherwise.
 */
private suspend fun stoppedNow(context: Context, segment: String): UncleanEnd? = withContext(Dispatchers.IO) {
    (CaptureRecovery.find(context) as? Recovery.Found)?.unclean?.takeIf { it.running.segment == segment }
}
