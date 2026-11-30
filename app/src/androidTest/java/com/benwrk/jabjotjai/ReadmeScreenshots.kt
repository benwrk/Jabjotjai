package com.benwrk.jabjotjai

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.FakeSensor
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.capture.RunningCaptureStore
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.SweepSpeed
import com.benwrk.jabjotjai.monitor.TrendSpan
import com.benwrk.jabjotjai.raw.RawFiles
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Takes the README's screenshots, driven by `scripts/readme-screenshots.sh`, which seeds the
 * recordings, sets the emulator's clock and turns the clips into GIFs. Skipped unless the
 * instrumentation argument `readmeScreenshots` is `true`, so an ordinary test run passes over it.
 *
 * The script leaves a recording cut short at `night` and nothing to say how it ended; this test
 * remembers it as the one being captured, as the app would have, so Main offers to resume it, and
 * resumes it with the fake sensor. Its heart-rate and RR rows then reach back into the real night
 * before the break, so the pictures that show them are taken first.
 *
 * The app is driven through the accessibility tree, as UI Automator does: the monitor draws every
 * frame, so the Compose test rule would never find it idle. Taps and drags go through the shell's
 * `input`, which moved the timeline on the API 37 emulator on 2026-11-30 where a drag injected
 * from here did not (why is unconfirmed); a held finger is injected, since `input` cannot hold.
 *
 * Each picture is a PNG in the app's `files/readme-screenshots`, each clip an MP4 in
 * `/sdcard/readme-screenshots`, named as the README uses it.
 */
@RunWith(AndroidJUnit4::class)
class ReadmeScreenshots {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation = instrumentation.uiAutomation
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor
    private val out = File(context.filesDir, "readme-screenshots")

    @Test
    fun takeReadmeScreenshots() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("not asked for: run through scripts/readme-screenshots.sh", arguments.getString("readmeScreenshots") == "true")
        val night = checkNotNull(arguments.getString("night")) { "no night segment named" }
        val viewed = checkNotNull(arguments.getString("viewedStart")) { "no viewed recording's start time" }
        out.mkdirs()
        // Lets the app's own window be found when another, such as the status bar, is the active one.
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            automation.grantRuntimePermission(context.packageName, permission)
        }
        RunningCaptureStore.save(
            context,
            RunningCapture(night, File(File(context.filesDir, "raw"), night + RawFiles.SUFFIX), sensor.deviceId, sensor.name, sensor.address),
        )
        DisplaySettingsStore.init(context)
        portrait()
        ActivityScenario.launch(MainActivity::class.java).use {
            await("the offer to resume") { find("Resume") }
            click("Another sensor")
            await("the sensor in the scan") { find(sensor.name) }
            shot("strap-picker")
            back()

            click(await("the offer to resume") { find("Resume") })
            await("a recording running") { Capture.state.value as? CaptureState.Running }
            // Long enough for the heart-rate and RR rows to show the live side of the break, short
            // enough that they still show minutes of the night before it.
            SystemClock.sleep(LIVE_BEFORE_SHOTS_MS)

            showTraces(PORTRAIT_TRACES)
            shotClearOfLoopPause("monitor-portrait", sweepSeconds = 12.0, toEdges = false)
            landscape()
            showTraces(HERO_TRACES)
            clipClearOfLoopPause("monitor-landscape", seconds = 8)
            readoutShot("chart-readout")
            showTraces(FAST_SLOW_TRACES)
            shotClearOfLoopPause("monitor-fast-slow", sweepSeconds = 24.0, toEdges = true)

            showTraces(HERO_TRACES)
            click(await("the cog") { find("Display settings") })
            shot("chart-rows", toEdges = true)
            back()
            showTraces(CASCADED_TRACES)
            shotClearOfLoopPause("cascaded-ecg", sweepSeconds = 30.0, toEdges = true)
            showTraces(HERO_TRACES)
            rewindingClip()

            portrait()
            back()
            await("Main with the running recording") { find("Open the monitor") }
            shot("main")

            click(await("the viewed recording") { find(viewed) })
            await("its page") { find("View") }
            shot("recording-page")
            click("View")
            landscape()
            showTraces(FAST_SLOW_TRACES)
            await("its segments read") { find("Play") ?: find("Pause") }
            SystemClock.sleep(VIEWER_SETTLE_MS)
            seek(VIEWED_AT)
            find("Pause")?.let(::click)
            shot("viewing", toEdges = true)
            back()
            back()

            click(await("the running recording") { find("Open the monitor") })
            showTraces(HERO_TRACES)
            // Back to live from where the rewinding clip left the timeline, then long enough for
            // the sweeps to fill again before the time locking and its reveal take.
            find("LIVE")?.let(::click)
            SystemClock.sleep(REFILL_MS)
            awaitClearOfLoopPause(sweepSeconds = 12.0, thenSeconds = 7.0)
            click(await("Lock") { find("Lock the screen against stray touches") })
            SystemClock.sleep(REVEAL_GONE_MS)
            tap(screenCentre())
            SystemClock.sleep(SETTLE_MS)
            shot("monitor-lock", toEdges = true)
        }
        automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    /** A held finger read in every row, at three fifths of the way across. */
    private fun readoutShot(name: String) {
        val screen = screenSize()
        val at = Pair(screen.first * 3 / 5f, screen.second * 0.45f)
        awaitClearOfLoopPause(sweepSeconds = 12.0, thenSeconds = 4.0)
        val downAt = SystemClock.uptimeMillis()
        inject(MotionEvent.ACTION_DOWN, at, downAt)
        SystemClock.sleep(HOLD_MS)
        shot(name, toEdges = true)
        inject(MotionEvent.ACTION_UP, at, downAt)
    }

    /** Pausing, dragging the timeline back across the break, and playing on, as a clip. */
    private fun rewindingClip() {
        awaitClearOfLoopPause(sweepSeconds = 12.0, thenSeconds = 3.0)
        val bounds = timelineBounds()
        val y = bounds.centerY()
        requireChartToBothEdges("rewinding", checkNotNull(automation.takeScreenshot()) { "no screenshot for rewinding" })
        record("rewinding", seconds = 12) {
            SystemClock.sleep(1_000)
            val pause = await("pause") { find("Pause") }
            val button = bounds(pause)
            click(pause)
            SystemClock.sleep(700)
            shell("input swipe ${bounds.right - EDGE_CLEAR_PX} $y ${bounds.left + (bounds.width() * REWIND_TO).toInt()} $y 2500")
            SystemClock.sleep(700)
            // Where Pause was, now Play. Found by place: after the drag, no node said "Play" for
            // 30 s on the API 37 emulator on 2026-11-30, though the button showed it; why is
            // unconfirmed.
            tap(Pair(button.exactCenterX(), button.exactCenterY()))
        }
    }

    /**
     * Shows [traces], reaching under the camera cut-out: the emulator has one, at the left in
     * landscape, and a chart that stops short of it leaves a black strip along that side.
     */
    private fun showTraces(traces: List<ChartTrace>) {
        DisplaySettingsStore.update { it.copy(traces = traces, chartUnderCutout = true) }
        SystemClock.sleep(SETTLE_MS)
    }

    private fun shotClearOfLoopPause(name: String, sweepSeconds: Double, toEdges: Boolean) {
        awaitClearOfLoopPause(sweepSeconds, thenSeconds = 2.0)
        shot(name, toEdges)
    }

    private fun clipClearOfLoopPause(name: String, seconds: Int) {
        awaitClearOfLoopPause(sweepSeconds = 12.0, thenSeconds = seconds + 2.0)
        requireChartToBothEdges(name, checkNotNull(automation.takeScreenshot()) { "no screenshot for $name" })
        record(name, seconds) { SystemClock.sleep(seconds * 1_000L) }
    }

    /**
     * Fails unless something is drawn in the outermost [EDGE_PX] columns on both sides. A chart
     * that stops short of the camera cut-out leaves a black strip along that side: every landscape
     * picture of the first run did, 128 px wide on the API 37 emulator on 2026-11-30, and the README
     * was published with them before anyone noticed.
     */
    private fun requireChartToBothEdges(name: String, bitmap: Bitmap) {
        for ((side, columns) in listOf("left" to (0 until EDGE_PX), "right" to (bitmap.width - EDGE_PX until bitmap.width))) {
            val drawn = columns.any { x ->
                (0 until bitmap.height step 4).any { y -> bitmap.getPixel(x, y).let { maxOf(Color.red(it), Color.green(it), Color.blue(it)) } > LIT }
            }
            check(drawn) { "$name: nothing drawn in the $side $EDGE_PX px, so the chart stops short of that edge" }
        }
    }

    /**
     * Waits until the last [sweepSeconds] hold none of the fake sensor's silence between passes,
     * which a sweep would show as a hole, and the next silence is more than [thenSeconds] away, the
     * time the picture still takes.
     */
    private fun awaitClearOfLoopPause(sweepSeconds: Double, thenSeconds: Double = 0.0) {
        val sweepNs = (sweepSeconds * 1e9).toLong() + MARGIN_NS
        val latestNs = sensor.passNs - PAUSE_NS - MARGIN_NS - (thenSeconds * 1e9).toLong()
        check(sweepNs < latestNs) { "a ${sweepSeconds}s sweep and ${thenSeconds}s after it cannot miss the fake's pause" }
        while (true) {
            val since = sensor.sinceLoopPauseNs()
            if (since in sweepNs..latestNs) return
            val waitNs = if (since < sweepNs) sweepNs - since else sensor.passNs - since + sweepNs
            SystemClock.sleep(waitNs / 1_000_000 + 1)
        }
    }

    /** Saves the screen as [name]; [toEdges] for a landscape picture of the monitor, whose chart must fill the width. */
    private fun shot(name: String, toEdges: Boolean = false) {
        SystemClock.sleep(SETTLE_MS)
        val bitmap = checkNotNull(automation.takeScreenshot()) { "no screenshot for $name" }
        if (toEdges) requireChartToBothEdges(name, bitmap)
        File(out, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "$name not written" } }
    }

    /** Records the screen while [actions] run, as `screenrecord` does from the shell. */
    private fun record(name: String, seconds: Int, actions: () -> Unit) {
        shell("mkdir -p $CLIP_DIR")
        val recording = automation.executeShellCommand("screenrecord --time-limit $seconds --bit-rate 12000000 $CLIP_DIR/$name.mp4")
        SystemClock.sleep(RECORD_START_MS)
        val startedAt = SystemClock.uptimeMillis()
        actions()
        SystemClock.sleep(maxOf(0L, seconds * 1_000L - (SystemClock.uptimeMillis() - startedAt)) + RECORD_START_MS)
        recording.close()
    }

    /** Runs [command] in the device's shell and waits for it to finish. */
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** Taps the timeline at [fraction] of the way along, which plays from there. */
    private fun seek(fraction: Float) {
        val bounds = timelineBounds()
        shell("input tap ${bounds.left + (bounds.width() * fraction).toInt()} ${bounds.centerY()}")
        SystemClock.sleep(SETTLE_MS)
    }

    /** The timeline: the widest slider, wider than the volume's. */
    private fun timelineBounds(): Rect {
        val timeline = await("the timeline") { all().filter { it.rangeInfo != null }.maxByOrNull { bounds(it).width() } }
        return bounds(timeline)
    }

    /**
     * The first node whose text or description is [text], or failing that holds it, walking the
     * tree as UI Automator does. Asking the screen to search itself
     * (`findAccessibilityNodeInfosByText`) found no "Resume" on Main for 30 s on the API 37
     * emulator on 2026-11-30, while the app had written the note that offers it; why is unconfirmed.
     * An exact match comes first, so a button is found before a sentence that mentions it.
     */
    private fun find(text: String): AccessibilityNodeInfo? {
        val nodes = all()
        fun AccessibilityNodeInfo.says(): List<String> = listOfNotNull(this.text?.toString(), contentDescription?.toString())
        return nodes.firstOrNull { node -> node.says().any { it == text } } ?: nodes.firstOrNull { node -> node.says().any { text in it } }
    }

    /** Every node in the app's own window, whichever window is active. */
    private fun all(): List<AccessibilityNodeInfo> {
        val root = automation.rootInActiveWindow?.takeIf { it.packageName == context.packageName }
            ?: automation.windows.mapNotNull { it.root }.firstOrNull { it.packageName == context.packageName }
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            nodes += node
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return nodes
    }

    private fun click(text: String) = click(await(text) { find(text) })

    /** Clicks [node], or the nearest of its parents that takes a click. */
    private fun click(node: AccessibilityNodeInfo) {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        check(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "could not click ${node.text ?: node.contentDescription}" }
        SystemClock.sleep(SETTLE_MS)
    }

    private fun back() {
        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        SystemClock.sleep(SETTLE_MS)
    }

    private fun tap(at: Pair<Float, Float>) = shell("input tap ${at.first.toInt()} ${at.second.toInt()}")

    private fun inject(action: Int, at: Pair<Float, Float>, downAt: Long) {
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, at.first, at.second, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        check(automation.injectInputEvent(event, true)) { "touch not injected" }
        event.recycle()
    }

    private fun bounds(node: AccessibilityNodeInfo): Rect = Rect().also { node.getBoundsInScreen(it) }

    private fun screenSize(): Pair<Int, Int> = bounds(checkNotNull(all().firstOrNull()) { "no window" }).let { Pair(it.width(), it.height()) }

    private fun screenCentre(): Pair<Float, Float> = screenSize().let { Pair(it.first / 2f, it.second / 2f) }

    private fun portrait() {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        SystemClock.sleep(ROTATE_MS)
    }

    private fun landscape() {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
        SystemClock.sleep(ROTATE_MS)
    }

    private fun <T : Any> await(what: String, timeoutMs: Long = 30_000, probe: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            probe()?.let { return it }
            SystemClock.sleep(200)
        }
        throw AssertionError("waited ${timeoutMs / 1000}s for $what")
    }

    private companion object {
        const val CLIP_DIR = "/sdcard/readme-screenshots"
        const val LIVE_BEFORE_SHOTS_MS = 75_000L
        const val SETTLE_MS = 1_500L
        const val VIEWER_SETTLE_MS = 6_000L
        const val REFILL_MS = 15_000L
        const val ROTATE_MS = 3_000L
        const val HOLD_MS = 1_500L
        const val REVEAL_GONE_MS = 4_000L
        const val RECORD_START_MS = 1_000L
        const val MARGIN_NS = 500_000_000L
        const val PAUSE_NS = 1_500_000_000L

        /**
         * How far in from the timeline's right end a drag along it starts. Under gesture navigation
         * a swipe that starts that near the screen's edge is the back gesture: one from the end
         * itself closed the monitor on the API 37 emulator on 2026-11-30.
         */
        const val EDGE_CLEAR_PX = 160

        /** How many columns at each side [requireChartToBothEdges] looks in, and how bright a pixel counts as drawn. */
        const val EDGE_PX = 48
        const val LIT = 40

        /** Where the rewinding clip drags the timeline back to: before the break, in the night. */
        const val REWIND_TO = 0.85f

        /** Where the viewed recording is shown: past its interruption, with it in the trend rows. */
        const val VIEWED_AT = 0.4f

        val PORTRAIT_TRACES = listOf(
            ChartTrace(TraceSignal.ECG, speed = SweepSpeed.MM_25),
            ChartTrace(TraceSignal.ECG, speed = SweepSpeed.MM_6_25),
            ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_15),
            ChartTrace(TraceSignal.RR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_15),
        )
        val HERO_TRACES = listOf(
            ChartTrace(TraceSignal.ECG, rows = 2, speed = SweepSpeed.MM_25),
            ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_15),
            ChartTrace(TraceSignal.RR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_15),
            ChartTrace(TraceSignal.ACC_Z, speed = SweepSpeed.MM_25),
        )
        val FAST_SLOW_TRACES = PORTRAIT_TRACES
        val CASCADED_TRACES = listOf(ChartTrace(TraceSignal.ECG, rows = 5, speed = SweepSpeed.MM_25))
    }
}
