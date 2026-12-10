package com.benwrk.jabjotjai.ui.monitor

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import com.benwrk.jabjotjai.monitor.JUMP_NS
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.nodesOnScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What the monitor puts at the top of the screen, in the app as it runs, with the fake sensor: the
 * steel-blue bar that says the past is shown, at the very top above the top bar, in the viewer and in the
 * running recording's past (decision `0133`).
 */
@RunWith(AndroidJUnit4::class)
class MonitorTopEdgeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation = instrumentation.uiAutomation
    private val context = instrumentation.targetContext
    private val seeded = File(File(context.filesDir, "raw"), VIEWED)

    @Before
    fun grantPermissions() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            automation.grantRuntimePermission(context.packageName, permission)
        }
    }

    /** What UiAutomation reported before [reportWindows], put back after each test for the tests after it. */
    private var serviceFlags = 0

    /** Has UiAutomation report the windows on screen, which [nodes] finds the app's among ([nodesOnScreen]). */
    @Before
    fun reportWindows() {
        val info = automation.serviceInfo
        serviceFlags = info.flags
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
    }

    private lateinit var settingsBefore: DisplaySettings

    @Before
    fun keepTheDisplaySettings() {
        DisplaySettingsStore.init(context)
        settingsBefore = DisplaySettingsStore.settings.value
    }

    /** A finished recording to view: one the app wrote on an emulator, its sensor's identity replaced. */
    @Before
    fun seedARecording() {
        seeded.parentFile?.mkdirs()
        instrumentation.context.assets.open("4.0/$VIEWED").use { input -> seeded.outputStream().use { input.copyTo(it) } }
    }

    @After
    fun asItWas() {
        automation.serviceInfo = automation.serviceInfo.apply { flags = serviceFlags }
        automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        DisplaySettingsStore.update { settingsBefore }
        seeded.delete()
    }

    /** In the running recording's past, the banner is the very top of the monitor, above the top bar. */
    @Test
    fun theReplayBannerIsAtTheVeryTopAboveTheTopBar() = onTheRunningMonitor {
        onMain { viewModel().jump(-JUMP_NS) }
        assertAtTheTopAbove(context.getString(R.string.spoken_replay), FAKE_SENSOR)
    }

    /** In the viewer, its bar, with Back, is the very top of the monitor, above the top bar. */
    @Test
    fun theViewersBarIsAtTheVeryTopAboveTheTopBar() = onTheViewer {
        assertAtTheTopAbove(context.getString(R.string.back), SEEDED_SENSOR)
    }

    /**
     * That the bar described as [bar], or with a part so described, is the topmost thing on the monitor and lies
     * wholly above the top bar's sensor, named [sensor]. Read once the screen has settled: a node is what the
     * screen was as it was read.
     */
    private fun assertAtTheTopAbove(bar: String, sensor: String) {
        await(bar) { findDescribed(bar) }
        SystemClock.sleep(SETTLE_MS)
        val barAt = bounds(await(bar) { findDescribed(bar) })
        val sensorAt = bounds(await("the top bar's sensor") { findDescribed(sensor) })
        assertTrue("the bar at $barAt is not above the top bar's sensor at $sensorAt", barAt.bottom <= sensorAt.top)
        val above = nodes().filter { bounds(it).bottom <= barAt.top && !bounds(it).isEmpty }
        assertEquals("above the bar at $barAt: ${above.map { it.text ?: it.contentDescription }}", 0, above.size)
    }

    /** Starts a recording, opens its monitor upright, waits until there is something to go back to, and runs [test], stopping it whatever fails. */
    private fun onTheRunningMonitor(test: () -> Unit) {
        val sensor = (context.applicationContext as FakeSensorApplication).fakeSensor
        ActivityScenario.launch(MainActivity::class.java).use {
            upright()
            Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
            try {
                await("the recording to start") { Capture.state.value as? CaptureState.Running }
                click(await("the running recording's card") { find(context.getString(R.string.main_live_mark)) })
                await("enough to go back to", timeoutMs = JUMP_NS / 1_000_000 + WAIT_MS) {
                    val start = Capture.live.value.snapshot.header?.start?.monoNs ?: return@await null
                    (SystemClock.elapsedRealtimeNanos() - start).takeIf { it > JUMP_NS + REWOUND_NS }
                }
                test()
            } finally {
                Capture.stop(context)
                await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
            }
        }
    }

    /** Opens the seeded recording in the viewer from Main, upright, and runs [test]. */
    private fun onTheViewer(test: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            upright()
            // Main lists the newest first, so recordings made by tests before this one can push it out of view.
            click(
                await("the seeded recording on Main") {
                    val onScreen = nodes()
                    onScreen.firstOrNull { node -> listOfNotNull(node.text, node.contentDescription).any { SEEDED_ID in it } } ?: run {
                        onScreen.firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                        null
                    }
                },
            )
            await("its segments read") { find(context.getString(R.string.playback_play)) ?: find(context.getString(R.string.playback_pause)) }
            test()
        }
    }

    private fun upright() {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        await("the activity upright") { resumedActivity()?.takeIf { onMain { it.resources.configuration.orientation } == Configuration.ORIENTATION_PORTRAIT } }
    }

    private fun viewModel(): MonitorViewModel = ViewModelProvider(activity())[MonitorViewModel::class.java]

    private fun activity(): MainActivity = checkNotNull(resumedActivity()) { "no activity on screen" }

    private fun resumedActivity(): MainActivity? = onMain {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().firstOrNull()
    }

    private fun <T> onMain(block: () -> T): T {
        if (android.os.Looper.getMainLooper().isCurrentThread) return block()
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return checkNotNull(result).getOrThrow()
    }

    private fun nodes(): List<AccessibilityNodeInfo> = automation.nodesOnScreen(context.packageName)

    private fun find(text: String): AccessibilityNodeInfo? = nodes().firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }

    /** The node whose description starts with [description]: a description may go on with a value. */
    private fun findDescribed(description: String): AccessibilityNodeInfo? = nodes().firstOrNull { it.contentDescription?.startsWith(description) == true }

    private fun bounds(node: AccessibilityNodeInfo): Rect = Rect().also(node::getBoundsInScreen)

    /** Clicks [node], or the nearest of its parents that takes a click. */
    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
        check(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "could not click $node" }
    }

    private fun <T : Any> await(what: String, timeoutMs: Long = WAIT_MS, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            check()?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        throw AssertionError("waited $timeoutMs ms for $what")
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
        const val SETTLE_MS = 1_500L

        /** How far into the recording a jump back from live lands, at least: past its start, so in the past. */
        const val REWOUND_NS = 5_000_000_000L

        /**
         * The fake sensor's name, which the top bar's sensor says to a screen reader, its id drawn being part
         * of the one target with its connection ([com.benwrk.jabjotjai.capture.FakeSensor]).
         */
        const val FAKE_SENSOR = "Polar H10 0FA4E001"

        /** A reference recording the app wrote on an emulator, the id its sensor's was replaced by, and its name. */
        const val VIEWED = "20261210T092504Z-1ef0.jsonl"
        const val SEEDED_ID = "A1B2C3D4"
        const val SEEDED_SENSOR = "Polar H10 $SEEDED_ID"
    }
}
