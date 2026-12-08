package com.benwrk.jabjotjai.ui.monitor

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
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
import com.benwrk.jabjotjai.monitor.JUMP_NS
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.paused
import com.benwrk.jabjotjai.monitor.positionNs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The running recording's monitor on a device, with the fake sensor: what becomes of its playback
 * when the device or the operating system interrupts it. How playback itself works is
 * `RecordingPlayerTest`'s.
 */
@RunWith(AndroidJUnit4::class)
class MonitorPlaybackTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation = instrumentation.uiAutomation
    private val context: Context = instrumentation.targetContext

    @Before
    fun grantPermissions() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            automation.grantRuntimePermission(context.packageName, permission)
        }
    }

    @After
    fun letTheScreenTurn() {
        automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    /**
     * Turning the device recreates the activity with the finger still on the timeline. The slider then
     * never said the drag had finished, and the monitor stayed paused in the past, where neither Play
     * nor LIVE could move it (the test phone, 2026-12-01).
     */
    @Test
    fun aDragCutShortByTurningTheDeviceEndsWhereTheFingerWas() = onTheMonitor {
        val timeline = await("the timeline") { timelineBounds() }
        val downAt = SystemClock.uptimeMillis()
        val y = timeline.exactCenterY()
        touch(MotionEvent.ACTION_DOWN, timeline.right - EDGE_CLEAR_PX, y, downAt)
        for (step in 1..DRAG_STEPS) touch(MotionEvent.ACTION_MOVE, timeline.right - EDGE_CLEAR_PX - step * timeline.width() / 2f / DRAG_STEPS, y, downAt)
        await("the past, held under the finger") { (playback() as? Playback.Past)?.takeIf { it.paused } }
        // Each moment dragged to shows once it has been read, the last of them once nothing new shows.
        val dragged = await("the moment under the finger") {
            val before = playback()
            SystemClock.sleep(SETTLE_MS)
            before.takeIf { it == playback() } as? Playback.Past
        }

        val before = activity()
        automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
        await("the activity recreated") { resumedActivity()?.takeIf { it !== before } }
        touch(MotionEvent.ACTION_UP, 10f, 10f, downAt)

        // Live before the drag, so playing on from the moment it ended at, as when the finger lifts: the
        // one shown, though the line has grown under the finger since.
        val playing = await("playing on") { (playback() as? Playback.Past)?.takeIf { !it.paused } }
        assertEquals(dragged.anchorNs, playing.anchorNs)
        await("what had been received by the playhead, on screen") {
            val shown = onMain { viewModel().shown.value }
            val latest = shown.past?.ecgTiming?.receivedMonoNs ?: return@await null
            (shown.playback.positionNs(SystemClock.elapsedRealtimeNanos()) - latest).takeIf { it in 0..2_000_000_000L }
        }
        click(await("LIVE") { find("LIVE") })
        assertEquals(Playback.Live, await("live") { playback() as? Playback.Live })
    }

    /**
     * The view model is kept for as long as the activity is. It once went on reading the running
     * recording for the monitor all that time, behind Main and overnight in the background.
     */
    @Test
    fun nothingIsReadForTheMonitorWhileItIsNotOnScreen() = onTheMonitor {
        val monitor = viewModel()
        // Without the beep set to go on in the background, which until decision 0096 kept the past played behind Main.
        onMain { monitor.updateDisplaySettings { it.copy(beepInBackground = false) } }
        fun assertNothingRead(where: String) {
            SystemClock.sleep(SETTLE_MS)
            val waves = monitor.snapshot.value
            val past = monitor.shown.value
            val recorded = Capture.live.value
            SystemClock.sleep(3 * SETTLE_MS)
            assertNotSame("the recording goes on $where", recorded, Capture.live.value)
            assertSame("read for the monitor $where", waves, monitor.snapshot.value)
            assertSame("the past played for the monitor $where", past, monitor.shown.value)
        }

        fun awaitWaves(whenever: String) = await("what has just arrived, $whenever") {
            monitor.snapshot.value.ecgTiming?.takeIf { SystemClock.elapsedRealtimeNanos() - it.receivedMonoNs < 2_000_000_000L }
        }

        // The live waveforms are read all the while, the past only while it is played.
        fun awaitPastPlayed(whenever: String) {
            val before = monitor.shown.value
            await("the past played, $whenever") {
                monitor.shown.value.takeIf { it !== before && it.past != null && it.playback is Playback.Past && !it.playback.paused }
            }
        }
        awaitWaves("on opening the monitor")
        onMain { monitor.jump(-JUMP_NS) }
        awaitPastPlayed("15 s back")

        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        // Main as it is now, the page made again on coming back (see nodes), so the checks below start
        // only once it shows.
        await("Main") { find(context.getString(R.string.main_live_mark)) }
        assertNothingRead("behind Main")
        click(await("the running recording's card") { find(context.getString(R.string.main_live_mark)) })
        awaitWaves("on opening it again")
        awaitPastPlayed("on opening it again")

        automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        await("the app to leave the screen") { inStage(Stage.STOPPED) }
        assertNothingRead("in the background")
        context.startActivity(Intent.makeMainActivity(ComponentName(context, MainActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        awaitWaves("on coming back to the app")
        awaitPastPlayed("on coming back to the app")
    }

    /**
     * In the past the monitor looked as it does at live but for a grey LIVE, and its clock gave the
     * time now. A banner across the chart says it is the past now, and a tap on it goes live; the clock
     * gives the moment shown (decision `0062`).
     */
    @Test
    fun inThePastABannerSaysSoAndATapOnItGoesLive() = onTheMonitor {
        val banner = context.getString(R.string.spoken_replay)
        val shownClock = context.getString(R.string.tip_clock_shown)
        fun startingWith(prefix: String) = nodes().firstOrNull { it.contentDescription?.startsWith(prefix) == true }
        await("the device's clock, at live") { startingWith(context.getString(R.string.tip_clock)) }
        assertEquals(null, startingWith(banner))

        onMain { viewModel().jump(-JUMP_NS) }
        await("the clock giving the moment shown") { startingWith(shownClock) }
        click(await("the banner") { startingWith(banner) })

        assertEquals(Playback.Live, await("live") { playback() as? Playback.Live })
        val clockBack = await("the banner gone, and the device's clock back") {
            startingWith(context.getString(R.string.tip_clock))?.takeIf { startingWith(banner) == null && startingWith(shownClock) == null }
        }
        assertEquals(context.getString(R.string.tip_clock), clockBack.contentDescription.toString().substringBefore(':'))
    }

    /** Starts a recording, opens its monitor, waits until there is something to rewind, and runs [test]. */
    private fun onTheMonitor(test: () -> Unit) {
        val sensor = (context.applicationContext as FakeSensorApplication).fakeSensor
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        ActivityScenario.launch(MainActivity::class.java).use {
            Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
            await("the recording to start") { Capture.state.value as? CaptureState.Running }
            click(await("the running recording's card") { find(context.getString(R.string.main_live_mark)) })
            await("enough to rewind") {
                val start = Capture.live.value.snapshot.header?.start?.monoNs ?: return@await null
                (SystemClock.elapsedRealtimeNanos() - start).takeIf { it > REWINDABLE_NS }
            }
            try {
                test()
            } finally {
                // Closing the scenario waits for the app to be idle, which the monitor never is: the
                // recording's end goes back to Main.
                Capture.stop(context)
                await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
            }
        }
    }

    private fun viewModel(): MonitorViewModel = ViewModelProvider(activity())[MonitorViewModel::class.java]

    private fun playback(): Playback = onMain { viewModel().playback.value }

    private fun activity(): MainActivity = checkNotNull(resumedActivity()) { "no activity on screen" }

    private fun resumedActivity(): MainActivity? = inStage(Stage.RESUMED)

    private fun inStage(stage: Stage): MainActivity? = onMain {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).filterIsInstance<MainActivity>().firstOrNull()
    }

    /** What [block] gives on the main thread, without waiting for the app to be idle first. */
    private fun <T> onMain(block: () -> T): T {
        if (android.os.Looper.getMainLooper().isCurrentThread) return block()
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return checkNotNull(result).getOrThrow()
    }

    private fun touch(action: Int, x: Float, y: Float, downAt: Long) {
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        automation.injectInputEvent(event, true)
        event.recycle()
    }

    /** The timeline: the widest slider, wider than the volume's. */
    private fun timelineBounds(): Rect? = nodes().filter {
        it.rangeInfo != null
    }.map { node -> Rect().also(node::getBoundsInScreen) }.maxByOrNull { it.width() }

    private fun find(text: String): AccessibilityNodeInfo? = nodes().firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }

    /**
     * Every node on screen, as the app has them now. UiAutomation keeps the nodes it reads in a cache,
     * which the accessibility events it receives correct (`UiAutomation` and `AccessibilityService` in
     * the API 37.0 sources, read 2026-12-09), and a walk of it can give nodes the app no longer has.
     * After Back from the monitor it gave Main's live mark from before the monitor opened, though Main's
     * page had been made again since, in 3 of 8 runs on an API 37 emulator, where `refresh` on it said it
     * was gone. On CI's API 36 emulator the live mark the walk gave 4 s after Back had no card that took
     * a click, and stood 128 px right of where it rests on a screen of that size, so it was most likely
     * such a node (run 48098364889). Why the cache kept them is unconfirmed. So the cache is emptied
     * first and the walk reads the app. UiAutomation can empty it from API 34 (`api-versions.xml`,
     * platform 37.2); the tests run on API 36 and 37.
     */
    private fun nodes(): List<AccessibilityNodeInfo> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo) {
            found += node
            for (i in 0 until node.childCount) node.getChild(i)?.let(::walk)
        }
        automation.rootInActiveWindow?.let(::walk)
        return found
    }

    /** Clicks [node], or the nearest of its parents that takes a click. */
    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
        check(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "could not click $node" }
    }

    /** Waits for [check] to give something, failing after [WAIT_MS] with what was awaited. */
    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            check()?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        throw AssertionError("waited $WAIT_MS ms for $what")
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L

        /** Long enough for a moment dragged to to have been read, or for something to have been recorded. */
        const val SETTLE_MS = 1_000L

        /** Long enough that half of the timeline is well behind live. */
        const val REWINDABLE_NS = 12_000_000_000L

        /**
         * How far in from the timeline's right end the drag starts. Under gesture navigation a swipe that
         * starts nearer the screen's edge is the back gesture (see `ReadmeScreenshots`).
         */
        const val EDGE_CLEAR_PX = 160f
        const val DRAG_STEPS = 10
    }
}
