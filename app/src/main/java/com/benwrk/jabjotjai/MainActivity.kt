package com.benwrk.jabjotjai

import android.content.ComponentName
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.DiskSpace
import com.benwrk.jabjotjai.capture.Recovery
import com.benwrk.jabjotjai.capture.StoppedNotification
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.capture.updatedLately
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.ui.BluetoothOnGate
import com.benwrk.jabjotjai.ui.BluetoothPermissionGate
import com.benwrk.jabjotjai.ui.StartQuestionsDialog
import com.benwrk.jabjotjai.ui.StartRequest
import com.benwrk.jabjotjai.ui.components.SaySettingsNotOpened
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.currentWindowClass
import com.benwrk.jabjotjai.ui.licences.LicencesScreen
import com.benwrk.jabjotjai.ui.monitor.MonitorScreen
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import com.benwrk.jabjotjai.ui.monitor.ViewerScreen
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.pages.Page
import com.benwrk.jabjotjai.ui.pages.PageHost
import com.benwrk.jabjotjai.ui.pages.PageStack
import com.benwrk.jabjotjai.ui.picker.DevicePickerScreen
import com.benwrk.jabjotjai.ui.picker.PickerTopBar
import com.benwrk.jabjotjai.ui.picker.ScanViewModel
import com.benwrk.jabjotjai.ui.readableWidth
import com.benwrk.jabjotjai.ui.recordings.BinScreen
import com.benwrk.jabjotjai.ui.recordings.JustStarted
import com.benwrk.jabjotjai.ui.recordings.MainScreen
import com.benwrk.jabjotjai.ui.recordings.MainWithPage
import com.benwrk.jabjotjai.ui.recordings.RecordingScreen
import com.benwrk.jabjotjai.ui.recordings.RecordingsViewModel
import com.benwrk.jabjotjai.ui.recordings.sensorToStartWith
import com.benwrk.jabjotjai.ui.rememberStartQuestions
import com.benwrk.jabjotjai.ui.settings.SettingsScreen
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The only screen host. It shows Main, the list of recordings, and the pages reached from it
 * (`docs/spec.md` `main-list`, `recording-page`, `bin-page`), one of which plays a finished recording
 * back in the monitor (`playback`), and over them the running recording's monitor once it is asked
 * for (`opens-as-left`).
 * Capturing itself runs in [com.benwrk.jabjotjai.capture.CaptureService] and does not depend on
 * this activity existing.
 */
class MainActivity : ComponentActivity() {

    private val scanViewModel: ScanViewModel by viewModels()
    private val monitorViewModel: MonitorViewModel by viewModels()
    private val recordingsViewModel: RecordingsViewModel by viewModels()
    private val resumeRequestTaken: ResumeRequestTaken by viewModels()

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
        // Neither when recreated: the intent it was started with comes back, already acted on.
        val recreated = savedInstanceState != null
        askToStopIf(intent, recreated)
        resumeIf(intent, recreated)
        // Each time the app comes on screen during a recording, and when one starts while it is. The block
        // is cancelled when the activity stops, which runs the finally.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Capture.setAppVisible(true)
                try {
                    Capture.state.collect { if (it is CaptureState.Running) Capture.appOnScreen(this@MainActivity) }
                } finally {
                    Capture.setAppVisible(false)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askToStopIf(intent, recreated = false)
        resumeIf(intent, recreated = false)
    }

    /**
     * The notification's Stop opens the app through [NOTIFICATION_ACTION] with [EXTRA_ASK_TO_STOP], so the
     * monitor asks before stopping, as its own stop does; the extra in an intent to the activity under its own
     * name, which other apps can open, is dropped. Only while a recording runs: there is nothing to stop otherwise.
     * Taken only from the tap itself, as [resumeIf] takes its request: not when the activity is
     * [recreated], nor when it is reopened from Recents, which hands it the intent its task was started
     * with, so a question already answered is not asked again. A question not yet answered as the activity
     * is recreated is still asked, being kept in the process ([StopQuestion]).
     */
    private fun askToStopIf(intent: Intent?, recreated: Boolean) {
        if (intent?.getBooleanExtra(EXTRA_ASK_TO_STOP, false) != true) return
        intent.removeExtra(EXTRA_ASK_TO_STOP)
        if (!fromNotification(intent) || recreated || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        (Capture.state.value as? CaptureState.Running)?.let(StopQuestion::ask)
    }

    /**
     * The stopped recording's notification's Resume opens the app through [NOTIFICATION_ACTION] with
     * [EXTRA_RESUME], naming the segment whose recording to resume (decisions `0044` and `0045`); the extra in an
     * intent to the activity under its own name, which other apps can open, is dropped. Taken only from the tap
     * itself: not when the activity is [recreated], nor when it is reopened from Recents, which hands
     * it the intent its task was started with ("set for you by the system if this activity is being
     * launched from history", `Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`, SDK 37 source, read
     * 2026-12-01), so an old tap can never resume a later recording.
     *
     * Recreated, it takes over the tap still waiting for the segment its intent names, if any: where the
     * operating system destroyed the activity that took it without finishing it, which also cleared that
     * one's [ResumeRequestTaken], this one finishing lets the tap go, where it used to outlive both.
     */
    private fun resumeIf(intent: Intent?, recreated: Boolean) {
        val segment = intent?.getStringExtra(EXTRA_RESUME) ?: return
        intent.removeExtra(EXTRA_RESUME)
        if (!fromNotification(intent)) return
        if (recreated) {
            ResumeRequest.asked.value?.takeIf { it.segment == segment }?.let { resumeRequestTaken.request = it }
            return
        }
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        resumeRequestTaken.request = ResumeRequest.ask(segment)
    }

    override fun onDestroy() {
        // Finishing for good, not to be recreated: a request this activity took and has not acted on goes
        // with it (see [ResumeRequestTaken]).
        if (isFinishing) resumeRequestTaken.request?.let(ResumeRequest::done)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ASK_TO_STOP = "com.benwrk.jabjotjai.extra.ASK_TO_STOP"
        const val EXTRA_RESUME = "com.benwrk.jabjotjai.extra.RESUME"

        /**
         * This activity under the name the app's own notifications open it by, for their Stop and Resume: an
         * `<activity-alias>` in the manifest that is not exported, so only the app, through its notification's
         * pending intent, and the operating system can open it (decision `0144`). [EXTRA_ASK_TO_STOP] and
         * [EXTRA_RESUME] are taken only from an intent to it. The activity itself is exported, as the
         * launcher's entry, so another app could open it with either extra, and so ask to stop a recording or
         * resume one.
         */
        const val NOTIFICATION_ACTION = "com.benwrk.jabjotjai.NotificationAction"

        /** An intent to [NOTIFICATION_ACTION], for a notification's Stop or Resume to put its extra in. */
        fun notificationAction(context: Context): Intent = Intent().setComponent(ComponentName(context, NOTIFICATION_ACTION))

        /**
         * Whether [intent] came through [NOTIFICATION_ACTION]. An intent started through an alias keeps the
         * alias's name as its component, as the activity receives it, whether in `onCreate` or `onNewIntent`
         * (`NotificationActionTest`).
         */
        private fun fromNotification(intent: Intent): Boolean = intent.component?.className == NOTIFICATION_ACTION

        private const val VIEWER_KEY = "viewer"
    }
}

/**
 * The request Resume in the stopped recording's notification made, until the app has read its
 * recordings and acted on it, whether that recording could still be resumed or not. Kept in the process
 * rather than by an activity, so a request not yet acted on outlives the activity being recreated, as
 * on a rotation, and the new one acts on it. It does not outlive the process, which leaves the notice
 * and Main's offer as they were before the tap, nor the activity that took it finishing for good (see
 * [ResumeRequestTaken]).
 */
internal object ResumeRequest {
    /**
     * One tap's request to resume the recording of [segment], told apart from a later tap's for the same
     * segment by being another object: equal only to itself.
     */
    class Request(val segment: String)

    private val mutableAsked = MutableStateFlow<Request?>(null)
    val asked: StateFlow<Request?> = mutableAsked.asStateFlow()

    fun ask(segment: String): Request = Request(segment).also { mutableAsked.value = it }

    /** [request] has been acted on, or is let go; one made since stays. */
    fun done(request: Request) {
        mutableAsked.compareAndSet(request, null)
    }
}

/**
 * The [ResumeRequest.Request] an activity took, held as a view model is, across the activity being
 * recreated, so that it can be let go once the activity finishes for good without acting on it: then
 * nothing would act on it until the app was next opened in the same process, which would resume the
 * recording with no new tap. Back on Main finishes an activity the notice opened, its process living on:
 * from Android 14 on, Back moves the task to the back instead only where the launcher's intent opened it
 * and the home screen was the last to bring it to the front (`ActivityClientController.shouldMoveTaskToBack`,
 * AOSP android14-release to android17-release, read 2026-12-09; seen on API 36 and 37 emulators; decision
 * `0121`). Let go only where the activity is finishing, not where the operating system destroys it to
 * recreate it later, which also clears its view models: those are cleared on any destruction that is no
 * configuration change (`ComponentActivity`, activity 1.13.0 source, read 2026-12-09).
 */
internal class ResumeRequestTaken : ViewModel() {
    var request: ResumeRequest.Request? = null
}

/** Keeps where the app is across the activity being recreated, as one string. */
private val PageStackSaver = Saver<PageStack, String>(save = { it.save() }, restore = PageStack::restore)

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

    // The running recording's monitor shows only when asked for: by a tap on its card on Main, or by
    // the notification's Stop, which asks there. Starting a recording stays on Main, where the card
    // to start one becomes the running one's, and the app comes back as it was left, the monitor
    // included, which `rememberSaveable` keeps across a rotation and the activity being recreated
    // (decision `0039`). [wasRunning] lets the recording's end be seen once.
    var stack by rememberSaveable(stateSaver = PageStackSaver) { mutableStateOf(PageStack()) }
    var wasRunning by rememberSaveable { mutableStateOf(false) }
    // Kept here, so that Main comes back, and is previewed by a back gesture, where it was left.
    val mainList = rememberLazyListState()
    // A recording just started, by New recording or by Resume, until Main has shown its card coming in
    // and said which; let go if the start fails instead.
    var justStarted by rememberSaveable { mutableStateOf<JustStarted?>(null) }
    LaunchedEffect(state) { if (state is CaptureState.Failed) justStarted = null }
    // The segment the user just stopped with Stop on the monitor, until Main has said so once its recording
    // is listed, or read the list without it.
    var justStopped by rememberSaveable { mutableStateOf<String?>(null) }
    val runningPath = running?.file?.path
    LaunchedEffect(runningPath) {
        if (runningPath != null) {
            wasRunning = true
        } else if (wasRunning) {
            // The recording ended: back to Main, whichever page it was started from, unless another
            // recording is being viewed, which goes on (`docs/spec.md` `playback`).
            wasRunning = false
            stack = stack.afterRecording()
        }
    }
    // The notification's Stop asks on the monitor.
    LaunchedEffect(stopAsked) { if (stopAsked) stack = stack.withMonitor() }
    val shown = when {
        running == null -> stack.closed(Page.Monitor)
        stopAsked -> stack.withMonitor()
        else -> stack
    }
    // Where the window has room for two panes, a recording's page opened from Main, by Details or by the
    // tap that opens the recording in the monitor, shows beside Main's list rather than over it, and every
    // other page that covers the window keeps to a readable width (decision `0136`). On a phone, either way
    // up, every page covers the window, as before.
    val window = currentWindowClass()
    val panes = shown.shown(window.twoPanes)

    // Main needs no Bluetooth; a start asks for its permissions, and a refusal leads to the picker's
    // explanation. Before a recording the user starts with a tap, Bluetooth that is off is asked to be
    // turned on (decision `0061`), and before one started on Main, notifications that are off are asked
    // about (decision `0046`); a resume the app makes by itself asks neither.
    val startQuestions = rememberStartQuestions(
        onRefused = { stack = PageStack().opened(Page.Picker) },
        onStart = { request ->
            justStarted = when (request) {
                is StartRequest.New -> {
                    Capture.start(context, request.sensorId, request.sensorName, request.sensorAddress)
                    JustStarted.NEW
                }

                is StartRequest.Resume -> {
                    Capture.resume(context, request.previous)
                    JustStarted.RESUMED
                }
            }
        },
    )
    StartQuestionsDialog(startQuestions)

    // An update resumes the recording it stopped by itself (`docs/spec.md` `update-resumes-within-an-hour`),
    // through UpdateReceiver. When the operating system skipped telling the updated app, as One UI
    // did with the app in front on the test phone on 2026-12-01 (`mBroadcastConsumerSkip`), the
    // app, once opened, resumes it here, as Resume would. Any other stop is offered, not resumed, and
    // so is an update's from a while ago (decision `0058`).
    val recovery by recordingsViewModel.recovery.collectAsState()
    LaunchedEffect(recovery, running == null) {
        val found = recovery as? Recovery.Found ?: return@LaunchedEffect
        if (running == null && found.unclean.updatedLately(System.currentTimeMillis())) {
            // Looked for again, as [recovery] is only what a screen last read: one that resumed it
            // from another page, then was stopped, would otherwise resume it again.
            val now = stoppedNow(context, found.unclean.running.segment)
            if (now == null) {
                recordingsViewModel.refresh()
                return@LaunchedEffect
            }
            startQuestions.ask(StartRequest.Resume.of(now.running), turnOnBluetooth = false, askNotifications = false)
        }
    }
    // Resume from the stopped recording's notification (decisions `0044` and `0045`): once the
    // recordings are read, the recording of the segment it names is resumed, as Resume would, if it
    // is still the one stopped when looked for again; otherwise the notice goes. The request goes
    // either way. While the device is too full to resume in, or how the recording ended cannot be told,
    // as on a device too full even to note it, nothing starts and the notice stays: Main's offer or its
    // card says why, and that space must be freed first where it must (decision `0081`).
    val resumeAsked by ResumeRequest.asked.collectAsState()
    val loaded by recordingsViewModel.loaded.collectAsState()
    LaunchedEffect(resumeAsked, loaded) {
        val asked = resumeAsked ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        val now = if (running == null) withContext(Dispatchers.IO) { CaptureRecovery.find(context) } else Recovery.None
        val stillStopped = now.running?.segment == asked.segment
        val tooFull = stillStopped && withContext(Dispatchers.IO) { DiskSpace.tooFullToResume(DiskSpace.allocatableBytes(context)) }
        // The request goes only now, once nothing is left to wait for. Letting it go changes this
        // effect's key, and the recomposition that follows cancels the effect wherever it waits: let go
        // before the looks above, it was cancelled during the first, and nothing was resumed. Cancelled
        // before here, as when the activity is recreated, the request stays for the next one to act on.
        ResumeRequest.done(asked)
        when {
            !stillStopped -> StoppedNotification.cancel(context)
            now is Recovery.Found && !tooFull ->
                startQuestions.ask(StartRequest.Resume.of(now.unclean.running), turnOnBluetooth = true, askNotifications = false)

            else -> recordingsViewModel.refresh()
        }
    }

    // The monitor keeps its bars clear of the system bars and the camera cut-out itself, so that its
    // chart can reach under the cut-out (see MonitorScreen); every other page keeps clear of both. It
    // keeps clear of the system bars even while they are hidden, so that one shown behind the monitor,
    // which hides them, does not move as they come back.
    val clearOfBars = Modifier.windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0)) { frame ->
        // [frame] is only what the Scaffold's own bars take, none so far.
        PageHost(panes.whole, onBack = { stack = shown.closed(shown.top) }, modifier = Modifier.padding(frame)) { page ->
            when (page) {
                Page.Main -> {
                    val main: @Composable (Modifier, String?) -> Unit = { modifier, pageBeside ->
                        MainScreen(
                            viewModel = recordingsViewModel,
                            running = running,
                            failure = (state as? CaptureState.Failed)?.message,
                            onStartWith = { sensor ->
                                // Main offers a sensor to start with only if its address is known.
                                val address = sensor.address
                                if (address != null) {
                                    startQuestions.ask(StartRequest.New(sensor.id, sensor.name, address), turnOnBluetooth = true, askNotifications = true)
                                }
                            },
                            onScan = { stack = stack.opened(Page.Picker) },
                            onOpenMonitor = { stack = stack.withMonitor() },
                            onOpenRecording = {
                                stack = if (window.twoPanes) stack.besideMain(Page.Recording(it)) else stack.opened(Page.Recording(it))
                            },
                            onViewRecording = { stack = stack.viewedFromMain(it, window.twoPanes) },
                            onOpenBin = { stack = stack.opened(Page.Bin) },
                            // Resume asks for Bluetooth as New recording does: Android can take its permissions
                            // back from an app left unused, and without them the capture service cannot start.
                            onResume = { stopped ->
                                startQuestions.ask(StartRequest.Resume.of(stopped), turnOnBluetooth = true, askNotifications = true)
                            },
                            justStarted = justStarted,
                            onStartShown = { justStarted = null },
                            listState = mainList,
                            modifier = modifier,
                            pageBeside = pageBeside,
                            justStopped = justStopped,
                            onStopShown = { justStopped = null },
                            onOpenSettings = { stack = stack.opened(Page.Settings) },
                        )
                    }
                    if (window.twoPanes) {
                        val beside = panes.besideMain
                        // Back closes the page beside the list, as it closes the page where it covers Main.
                        // Not while a back gesture only previews Main, as from a recording viewed from here.
                        BackHandler(enabled = beside != null && LocalPageShown.current) { beside?.let { stack = stack.closed(it) } }
                        val listed by recordingsViewModel.list.collectAsState()
                        MainWithPage(
                            page = beside?.recordingId,
                            recordings = listed.recordings.isNotEmpty(),
                            list = { main(Modifier, beside?.recordingId) },
                            pageOf = { id ->
                                RecordingScreen(
                                    viewModel = recordingsViewModel,
                                    recordingId = id,
                                    running = running,
                                    onBack = { stack = stack.closed(Page.Recording(id)) },
                                    onOpenMonitor = { stack = stack.withMonitor() },
                                    onView = { stack = stack.opened(Page.View(id)) },
                                    besideList = true,
                                )
                            },
                            modifier = clearOfBars,
                        )
                    } else {
                        main(clearOfBars.readableWidth(), null)
                    }
                }

                Page.Picker -> {
                    // The scan ends with the picker, not with the activity as the device is turned.
                    DisposableEffect(Unit) { onDispose { if (Page.Picker !in stack.pages) scanViewModel.close() } }
                    // Where the window's height is compact, the top bar scrolls away with the sensors heard.
                    val topBarScroll = rememberPageTopBarScroll()
                    // Where the device has no page in its settings for the app, which Open app settings opens
                    // while Bluetooth is not allowed, the picker says so.
                    val snackbar = remember { SnackbarHostState() }
                    SaySettingsNotOpened(snackbar)
                    val chosen by recordingsViewModel.chosenSensor.collectAsState()
                    val listed by recordingsViewModel.list.collectAsState()
                    Box(clearOfBars.readableWidth()) {
                        Column(Modifier.topBarScroll(topBarScroll)) {
                            PickerTopBar(onBack = { stack = stack.closed(page) }, scrollBehavior = topBarScroll)
                            BluetoothPermissionGate {
                                // A scan with Bluetooth off would hear nothing; one under way when it goes off
                                // ends, and the picker scans afresh once it is on.
                                BluetoothOnGate(onOff = scanViewModel::close) {
                                    DevicePickerScreen(
                                        viewModel = scanViewModel,
                                        failure = (state as? CaptureState.Failed)?.message,
                                        onPick = { sensor ->
                                            // The picker chooses the sensor; New recording on Main starts with it, the
                                            // one way to start (`docs/spec.md` `one-way-to-start`).
                                            recordingsViewModel.chooseSensor(sensor.id, sensor.name, sensor.address)
                                            stack = stack.closed(page)
                                        },
                                        startsWith = sensorToStartWith(chosen, listed.recordings),
                                    )
                                }
                            }
                        }
                        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(MaterialTheme.spacing.large))
                    }
                }

                is Page.Recording -> RecordingScreen(
                    viewModel = recordingsViewModel,
                    recordingId = page.recordingId,
                    running = running,
                    onBack = { stack = stack.closed(page) },
                    onOpenMonitor = { stack = stack.withMonitor() },
                    onView = { stack = stack.opened(Page.View(page.recordingId)) },
                    modifier = clearOfBars.readableWidth(),
                )

                is Page.View -> {
                    val back = { stack = stack.closed(page) }
                    // What was read of the recording is let go once none is viewed, rather than as the
                    // activity is recreated, so a rotation does not read it again.
                    DisposableEffect(Unit) { onDispose { if (stack.pages.none { it is Page.View }) viewerViewModel.close() } }
                    val list by recordingsViewModel.list.collectAsState()
                    val loaded by recordingsViewModel.loaded.collectAsState()
                    // Opened straight into the viewer after the operating system ended the app, the
                    // list has not been read yet.
                    LaunchedEffect(Unit) { if (!loaded) recordingsViewModel.refresh() }
                    val recording = list.recordings.firstOrNull { it.id == page.recordingId }
                    if (recording != null) {
                        ViewerScreen(
                            viewModel = viewerViewModel,
                            recording = recording,
                            onBack = back,
                        )
                    } else if (loaded && LocalPageShown.current) {
                        // Gone meanwhile: its page says so. Not while a back gesture only previews this one.
                        LaunchedEffect(Unit) { back() }
                    }
                }

                Page.Bin -> BinScreen(viewModel = recordingsViewModel, onBack = { stack = stack.closed(page) }, modifier = clearOfBars.readableWidth())

                Page.Monitor -> {
                    // Once its recording has ended, the monitor still shows it as the page leaves.
                    var last by remember { mutableStateOf(running) }
                    if (running != null) last = running
                    last?.let {
                        MonitorScreen(
                            viewModel = monitorViewModel,
                            running = it,
                            onStop = {
                                // Main says so, once the recording is listed.
                                justStopped = it.file.path
                                Capture.stop(context)
                            },
                        )
                    }
                }

                Page.Settings -> SettingsScreen(
                    onBack = { stack = stack.closed(page) },
                    onOpenLicences = { stack = stack.opened(Page.Licences) },
                    modifier = clearOfBars.readableWidth(),
                )

                Page.Licences -> LicencesScreen(onBack = { stack = stack.closed(page) }, modifier = clearOfBars.readableWidth())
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
