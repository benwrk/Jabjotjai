package com.benwrk.jabjotjai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.ui.BluetoothPermissionGate
import com.benwrk.jabjotjai.ui.monitor.MonitorScreen
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import com.benwrk.jabjotjai.ui.picker.DevicePickerScreen
import com.benwrk.jabjotjai.ui.picker.ScanViewModel
import com.benwrk.jabjotjai.ui.rememberBluetoothRequest
import com.benwrk.jabjotjai.ui.recordings.MainScreen
import com.benwrk.jabjotjai.ui.recordings.RecordingScreen
import com.benwrk.jabjotjai.ui.recordings.RecordingsViewModel
import com.benwrk.jabjotjai.ui.recordings.BinScreen
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * The only screen host. It shows the monitor while a recording runs, until Back leaves it for
 * Main, and otherwise Main, the list of recordings, and the pages reached from it (`docs/spec.md`
 * 0.8 items 3 to 7). Capturing itself runs in [com.benwrk.jabjotjai.capture.CaptureService] and
 * does not depend on this activity existing.
 */
class MainActivity : ComponentActivity() {

    private val scanViewModel: ScanViewModel by viewModels()
    private val monitorViewModel: MonitorViewModel by viewModels()
    private val recordingsViewModel: RecordingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JabjotjaiTheme(darkTheme = true, dynamicColor = false) {
                App(scanViewModel, monitorViewModel, recordingsViewModel)
            }
        }
        askToStopIf(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askToStopIf(intent)
    }

    /**
     * The notification's Stop opens the app with [EXTRA_ASK_TO_STOP], so the monitor asks before
     * stopping, as its own stop does. Only while a recording runs: there is nothing to stop otherwise.
     */
    private fun askToStopIf(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ASK_TO_STOP, false) != true) return
        intent.removeExtra(EXTRA_ASK_TO_STOP)
        if (Capture.state.value is CaptureState.Running) StopQuestion.ask()
    }

    companion object {
        const val EXTRA_ASK_TO_STOP = "com.benwrk.jabjotjai.extra.ASK_TO_STOP"
    }
}

/** What the app shows when the monitor is not on screen. */
private sealed interface Page {
    data object Main : Page
    data object Picker : Page
    data object Bin : Page
    data class Recording(val recordingId: String) : Page
}

/** Keeps the page across the activity being recreated, as one string. */
private val PageSaver = Saver<Page, String>(
    save = { page ->
        when (page) {
            Page.Main -> "main"
            Page.Picker -> "picker"
            Page.Bin -> "bin"
            is Page.Recording -> "recording:" + page.recordingId
        }
    },
    restore = { saved ->
        when {
            saved == "picker" -> Page.Picker
            saved == "bin" -> Page.Bin
            saved.startsWith("recording:") -> Page.Recording(saved.removePrefix("recording:"))
            else -> Page.Main
        }
    },
)

@Composable
private fun App(scanViewModel: ScanViewModel, monitorViewModel: MonitorViewModel, recordingsViewModel: RecordingsViewModel) {
    val context = LocalContext.current
    val state by Capture.state.collectAsState()
    val running = state as? CaptureState.Running
    val stopAsked by StopQuestion.asked.collectAsState()
    var page by rememberSaveable(stateSaver = PageSaver) { mutableStateOf<Page>(Page.Main) }

    // The monitor opens for each segment as it starts, and when the app is opened while one runs;
    // Back leaves it for Main, and the running recording's row there opens it again. [monitorFor]
    // is the segment it last opened for, so a segment not yet seen shows it from the first frame.
    var monitorFor by rememberSaveable { mutableStateOf<String?>(null) }
    var monitorOpen by rememberSaveable { mutableStateOf(false) }
    val runningPath = running?.file?.path
    LaunchedEffect(runningPath) {
        if (runningPath != null && runningPath != monitorFor) {
            monitorFor = runningPath
            monitorOpen = true
        } else if (runningPath == null && monitorFor != null) {
            // The recording ended: back to Main, whichever page it was started from.
            monitorFor = null
            monitorOpen = false
            page = Page.Main
        }
    }
    // The notification's Stop asks on the monitor.
    LaunchedEffect(stopAsked) { if (stopAsked) monitorOpen = true }
    val monitored = running?.takeIf { monitorOpen || runningPath != monitorFor || stopAsked }

    // Main needs no Bluetooth; Start asks for it, and a refusal leads to the picker's explanation.
    val withBluetooth = rememberBluetoothRequest(onRefused = { page = Page.Picker })

    // The monitor keeps its bars clear of the system bars and the camera cut-out itself, so that its
    // chart can reach under the cut-out (see MonitorScreen); every other screen keeps clear of both.
    Scaffold(containerColor = MonitorColors.Background, contentWindowInsets = WindowInsets(0)) { frame ->
        val insets = if (monitored != null) Modifier else Modifier.windowInsetsPadding(ScaffoldDefaults.contentWindowInsets)
        // [frame] is only what the Scaffold's own bars take, none so far.
        Box(Modifier.fillMaxSize().padding(frame).then(insets)) {
            if (monitored != null) {
                BackHandler { monitorOpen = false }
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
                        if (address != null) withBluetooth { Capture.start(context, sensor.id, sensor.name, address) }
                    },
                    onScan = { page = Page.Picker },
                    onOpenMonitor = { monitorOpen = true },
                    onOpenRecording = { page = Page.Recording(it) },
                    onOpenBin = { page = Page.Bin },
                    onResume = { stopped -> Capture.resume(context, stopped) },
                )
                Page.Picker -> {
                    BackHandler { page = Page.Main }
                    // The scan ends with the picker, rather than running on behind Main until it times out.
                    DisposableEffect(Unit) { onDispose { scanViewModel.stopScan() } }
                    Column {
                        TextButton(onClick = { page = Page.Main }, modifier = Modifier.padding(start = 12.dp, top = 12.dp)) {
                            Text(stringResource(R.string.back))
                        }
                        BluetoothPermissionGate {
                            DevicePickerScreen(
                                viewModel = scanViewModel,
                                failure = (state as? CaptureState.Failed)?.message,
                                onPick = { sensor ->
                                    scanViewModel.stopScan()
                                    Capture.start(context, sensor.id, sensor.name, sensor.address)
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
                    )
                }
                Page.Bin -> {
                    BackHandler { page = Page.Main }
                    BinScreen(viewModel = recordingsViewModel, onBack = { page = Page.Main })
                }
            }
        }
    }
}
