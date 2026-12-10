package com.benwrk.jabjotjai.ui.monitor

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.res.Configuration
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Display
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
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.nodesOnScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What the monitor puts at the top of the screen, in the app as it runs, with the fake sensor: the
 * steel-blue bar that says the past is shown, at the very top above the top bar, in the viewer and in the
 * running recording's past (decision `0133`); and, on a device with a camera punched through the top of
 * its screen, nothing written and no button under the camera, whether the monitor uses the space around
 * it or keeps clear of it (decision `0134`). The camera is Android's own emulated punch hole, which
 * Developer options offer as "Punch Hole": a circle near the top left corner of the screen held upright on
 * API 37.0, and near the top's middle on API 36.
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
        overlayBefore?.let { before ->
            shell("cmd overlay disable $overlayUsed")
            if (before.isNotEmpty()) shell("cmd overlay enable $before")
        }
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
     * With the monitor set to use the space around the camera, the bar at the top goes beside it where it fits, the top
     * bar at live and the steel-blue bar in the past, held upright and on its side; set to keep clear of it,
     * nothing goes in the strip it sits in. Either way nothing written and no button is under it.
     */
    @Test
    fun nothingWrittenAndNoButtonIsUnderTheCamera() {
        punchHole()
        for (useSpace in listOf(true, false)) {
            DisplaySettingsStore.update { it.copy(chartUnderCutout = useSpace) }
            onTheRunningMonitor {
                for (upright in listOf(true, false)) {
                    if (!upright) sideways()
                    await("the sensor on the top bar") { findDescribed(FAKE_SENSOR) }
                    // Whether the top bar's first row fits beside a camera in the middle depends on how wide its
                    // parts are; past one in a corner, every phone has room for it.
                    val topBarBeside = if (useSpace && upright) true.takeIf { cameraInACorner() } else false
                    assertClearOfTheCamera("live, ${side(upright)}, ${use(useSpace)}", topBarBeside)
                    val banner = context.getString(R.string.spoken_replay)
                    onMain { viewModel().jump(-JUMP_NS) }
                    await("the banner") { findDescribed(banner) }
                    assertClearOfTheCamera("in the past, ${side(upright)}, ${use(useSpace)}", useSpace && upright)
                    onMain { viewModel().goLive() }
                    await("live, the banner gone") { (onMain { viewModel().playback.value } as? Playback.Live)?.takeIf { findDescribed(banner) == null } }
                }
            }
            onTheViewer {
                await("Back") { findDescribed(context.getString(R.string.back)) }
                assertClearOfTheCamera("in the viewer, upright, ${use(useSpace)}", useSpace)
            }
        }
    }

    /**
     * With the monitor set to use the space around the camera, nothing written and no button is in a waterfall
     * screen's curved edges, which no bounding rect gives (decision `0134`): at live, in the past and in the
     * viewer, held upright and on its side. They used to reach the screen's sides with the setting on, as with
     * no camera at all. The screen is Android's emulated "Waterfall cutout" from Developer options.
     */
    @Test
    fun nothingWrittenAndNoButtonIsInAWaterfallScreensCurvedEdges() {
        useEmulatedCutout(WATERFALL) { display -> display.cutout?.waterfallInsets?.takeIf { it.left + it.top + it.right + it.bottom > 0 } }
        DisplaySettingsStore.update { it.copy(chartUnderCutout = true) }
        onTheRunningMonitor {
            for (upright in listOf(true, false)) {
                if (!upright) sideways()
                await("the sensor on the top bar") { findDescribed(FAKE_SENSOR) }
                assertClearOfTheCurvedEdges("live, ${side(upright)}")
                onMain { viewModel().jump(-JUMP_NS) }
                await("the banner") { findDescribed(context.getString(R.string.spoken_replay)) }
                assertClearOfTheCurvedEdges("in the past, ${side(upright)}")
                onMain { viewModel().goLive() }
            }
        }
        onTheViewer {
            await("Back") { findDescribed(context.getString(R.string.back)) }
            assertClearOfTheCurvedEdges("in the viewer, upright")
            sideways()
            await("Back") { findDescribed(context.getString(R.string.back)) }
            assertClearOfTheCurvedEdges("in the viewer, on its side")
        }
    }

    /**
     * That no node on screen that says something or takes a tap is in a curved edge of the screen, but the
     * chart's rows, whose traces may reach into them, and the banner's own surface, which a tap anywhere on goes
     * live. The edges, and that there are any, are printed in the message.
     */
    private fun assertClearOfTheCurvedEdges(case: String) {
        SystemClock.sleep(SETTLE_MS)
        val curved = onMain { activity().window.decorView.rootWindowInsets?.displayCutout?.waterfallInsets }
        val screen = onMain { activity().window.decorView.let { Rect(0, 0, it.width, it.height) } }
        assertTrue("$case: no curved edges, $curved", curved != null && curved.left + curved.top + curved.right + curved.bottom > 0)
        val edges = listOf(
            Rect(0, 0, curved!!.left, screen.bottom),
            Rect(0, 0, screen.right, curved.top),
            Rect(screen.right - curved.right, 0, screen.right, screen.bottom),
            Rect(0, screen.bottom - curved.bottom, screen.right, screen.bottom),
        ).filter { !it.isEmpty }
        val banner = findDescribed(context.getString(R.string.spoken_replay))?.let(::bounds)
        val rows = listOf(R.string.spoken_chart_ecg, R.string.spoken_chart_acc, R.string.spoken_chart_hr, R.string.spoken_chart_rr).map(context::getString)
        val marked = nodes().filter { node ->
            val says = !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty()
            val row = rows.any { node.contentDescription?.startsWith(it) == true }
            (says || node.isClickable) && !row && bounds(node) != banner && !bounds(node).isEmpty
        }
        assertTrue("$case: nothing on screen to check", marked.size > 5)
        for (node in marked) {
            val at = bounds(node)
            for (edge in edges) {
                assertFalse("$case: ${node.text ?: node.contentDescription} at $at is in the curved edge at $edge, of $curved", Rect.intersects(at, edge))
            }
        }
    }

    private fun side(upright: Boolean) = if (upright) "upright" else "on its side"

    private fun use(useSpace: Boolean) = if (useSpace) "using the space around the camera" else "keeping clear of it"

    /**
     * Whether the camera is in a corner of the screen held upright, as Android's emulated punch hole is on
     * API 37.0, near the top left; on API 36 it is near the middle (`dumpsys window displays`, 2026-12-10).
     */
    private fun cameraInACorner(): Boolean {
        val corner = TARGET_DP * context.resources.displayMetrics.density
        val width = context.resources.displayMetrics.widthPixels
        return cameraOnScreen().singleOrNull()?.let { it.left < corner || it.right > width - corner } == true
    }

    /**
     * That no node on screen that says something or takes a tap is under the camera, but the banner's own
     * surface, which a tap anywhere on goes live; and, where the bar at the top is to go [beside] the
     * camera, that something is beside it in the strip it sits in, where it is not, that nothing is, and
     * where either may be, null, neither.
     */
    private fun assertClearOfTheCamera(case: String, beside: Boolean?) {
        SystemClock.sleep(SETTLE_MS)
        val camera = cameraOnScreen()
        assertTrue("$case: no camera cut-out on screen", camera.isNotEmpty())
        // The banner is one clickable node, with what it says and its role as nodes of the same bounds under it.
        val banner = findDescribed(context.getString(R.string.spoken_replay))?.let(::bounds)
        // The chart's rows, named for a screen reader, are the traces, which may pass behind the camera.
        val rows = listOf(R.string.spoken_chart_ecg, R.string.spoken_chart_acc, R.string.spoken_chart_hr, R.string.spoken_chart_rr).map(context::getString)
        val marked = nodes().filter { node ->
            val says = !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty()
            val row = rows.any { node.contentDescription?.startsWith(it) == true }
            (says || node.isClickable) && !row && bounds(node) != banner
        }
        assertTrue("$case: nothing on screen to check", marked.size > 5)
        for (node in marked) {
            val at = bounds(node)
            for (hole in camera) {
                assertFalse("$case: $node at $at is under the camera at $hole", Rect.intersects(at, hole))
            }
        }
        // The strip the camera sits in, across the top of the screen held upright.
        val strip = camera.single().takeIf { it.top == 0 } ?: return
        val inStrip = marked.filter { node -> bounds(node).let { it.top < strip.bottom && it.bottom > strip.top } }
        // The banner's words and button are its own to a screen reader, so where it is tells instead: beside
        // the camera, it reaches no further down than the camera or its own height; below it, it starts there.
        val bannerHeight = (TARGET_DP * context.resources.displayMetrics.density).toInt()
        when {
            beside == null -> {}

            beside && banner != null ->
                assertTrue(
                    "$case: the banner at $banner is not beside the camera at $strip",
                    banner.top == 0 && banner.bottom <= maxOf(strip.bottom, bannerHeight) + 1,
                )

            beside -> assertTrue("$case: nothing beside the camera at $strip", inStrip.isNotEmpty())

            else -> {
                assertEquals("$case: ${inStrip.map { it.text ?: it.contentDescription }} in the camera's strip", 0, inStrip.size)
                if (banner != null) assertTrue("$case: the banner at $banner is in the camera's strip at $strip", banner.top >= strip.bottom)
            }
        }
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

    /** Has the device emulate Android's punch-hole camera, and waits until the display has it. */
    private fun punchHole() = useEmulatedCutout(PUNCH_HOLE) { display -> display.cutout?.boundingRects?.takeIf { it.isNotEmpty() } }

    /** Has the device emulate the cut-out [overlay], one of those Developer options offer, and waits until [onDisplay] finds it on the display. */
    private fun useEmulatedCutout(overlay: String, onDisplay: (Display) -> Any?) {
        overlayBefore = shell("cmd overlay list").lines().firstOrNull { it.startsWith("[x]") && CUTOUT_CATEGORY in it }?.substringAfter("] ")?.trim().orEmpty()
        overlayUsed = overlay
        shell("cmd overlay enable-exclusive --category $overlay")
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        await("$overlay on the display") { onDisplay(display) }
    }

    /** The emulated cut-out that was on before [useEmulatedCutout], to put back; "" for none, null where none was asked for. */
    private var overlayBefore: String? = null

    /** The emulated cut-out [useEmulatedCutout] turned on, to turn off. */
    private var overlayUsed = PUNCH_HOLE

    /** The camera cut-out's areas on screen, as the monitor's window has them. */
    private fun cameraOnScreen(): List<Rect> = onMain { activity().window.decorView.rootWindowInsets?.displayCutout?.boundingRects.orEmpty() }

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

    private fun sideways() {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
        await("the activity on its side") {
            resumedActivity()?.takeIf { onMain { it.resources.configuration.orientation } == Configuration.ORIENTATION_LANDSCAPE }
        }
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

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes().decodeToString().trim() }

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

        /** Every target on the monitor, the banner's height among them ([TARGET_SIZE]). */
        const val TARGET_DP = 48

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

        /** The emulated cut-outs, one at a time, and the punch hole among them. */
        const val CUTOUT_CATEGORY = "com.android.internal.display.cutout.emulation"
        const val PUNCH_HOLE = "$CUTOUT_CATEGORY.hole"
        const val WATERFALL = "$CUTOUT_CATEGORY.waterfall"
    }
}
