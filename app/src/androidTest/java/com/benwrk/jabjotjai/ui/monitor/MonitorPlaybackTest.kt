package com.benwrk.jabjotjai.ui.monitor

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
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
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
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

    /** What UiAutomation reported before [reportWindows], put back after each test for the tests after it. */
    private var serviceFlags = 0

    /**
     * Has UiAutomation report the windows on screen, for [nodes] to take the root from. It reports them
     * only once asked to with this flag (`UiAutomation.getWindows` in the API 37.0 sources, read
     * 2026-12-09), and without it gave no active window on an API 36 emulator.
     */
    @Before
    fun reportWindows() {
        val info = automation.serviceInfo
        serviceFlags = info.flags
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
    }

    @After
    fun stopReportingWindows() {
        automation.serviceInfo = automation.serviceInfo.apply { flags = serviceFlags }
    }

    @After
    fun letTheScreenTurn() {
        automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    }

    /** The display settings before each test, which the app keeps, put back after it for the tests after it. */
    private lateinit var settingsBefore: DisplaySettings

    @Before
    fun keepTheDisplaySettings() {
        DisplaySettingsStore.init(context)
        settingsBefore = DisplaySettingsStore.settings.value
    }

    @After
    fun putBackTheDisplaySettings() {
        DisplaySettingsStore.update { settingsBefore }
    }

    /**
     * Turning the device recreates the activity with the finger still on the timeline. The slider then
     * never said the drag had finished, and the monitor stayed paused in the past, where neither Play
     * nor LIVE could move it (the test phone, 2026-12-01).
     */
    @Test
    fun aDragCutShortByTurningTheDeviceEndsWhereTheFingerWas() = onTheMonitor {
        val timeline = await("the timeline") { timelineBounds() }
        val y = timeline.exactCenterY()
        val dragged = withFingerDown(timeline.right - EDGE_CLEAR_PX, y) { downAt ->
            for (step in 1..DRAG_STEPS) touch(MotionEvent.ACTION_MOVE, timeline.right - EDGE_CLEAR_PX - step * timeline.width() / 2f / DRAG_STEPS, y, downAt)
            await("the past, held under the finger") { (playback() as? Playback.Past)?.takeIf { it.paused } }
            // Each moment dragged to shows once it has been read, the last of them once nothing new shows.
            val underTheFinger = await("the moment under the finger") {
                val before = playback()
                SystemClock.sleep(SETTLE_MS)
                before.takeIf { it == playback() } as? Playback.Past
            }

            val before = activity()
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            await("the activity recreated") { resumedActivity()?.takeIf { it !== before } }
            underTheFinger
        }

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
        // With the beep on and set to go on in the background, which until decision 0096 kept the past
        // played behind Main and in the background. With either off, as both are by default, a return of
        // that would read nothing here, and pass.
        onMain { monitor.updateDisplaySettings { it.copy(beep = true, beepInBackground = true) } }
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
        ActivityScenario.launch(MainActivity::class.java).use {
            upright()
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

    /**
     * Freezes the screen upright once the activity has started, and waits for the activity to show so.
     * Frozen before, the screen could be frozen sideways again as the activity started. The launcher
     * asks not to be turned by the sensor (`SCREEN_ORIENTATION_NOSENSOR` in `dumpsys activity`), and
     * when such an activity comes in front the system keeps the rotation the screen is frozen at, to
     * freeze it there again when another activity comes in front (`DisplayRotationReversionController`
     * in the platform's sources, tag android-16.0.0_r1 and main, read 2026-12-09). On an API 36 emulator
     * the drag test left the screen at 90° as the launcher came in front, and 43 ms before the next
     * test's activity was created the system froze the screen that test had frozen upright back at 90°
     * (`revertOverride` in `dumpsys window displays`); so it went for every test after it on that boot,
     * and the drag test failed in the next run, turning to 90° then recreating nothing. Those sources
     * freeze it again only while the screen is frozen, yet on that emulator it was frozen at 90° so 0.2 s
     * after [letTheScreenTurn] had unfrozen it; why is unconfirmed. The system settles the rotation
     * before it has the app start an activity (`realStartActivityLocked` in `ActivityTaskSupervisor`,
     * main), so a freeze once the activity has started stands: there it had the screen upright again
     * 1.4 s after it was frozen at 90°, and the test passed.
     */
    private fun upright() {
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        await("the activity upright") { resumedActivity()?.takeIf { onMain { it.resources.configuration.orientation } == Configuration.ORIENTATION_PORTRAIT } }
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

    /**
     * Puts a finger down at ([x], [y]), runs [whileDown] with the time it went down, and lifts the finger
     * there whatever [whileDown] does. The system checks that the touches injected into a display make
     * sense in sequence, and refuses a finger going down while one it was given has not come up
     * (`InputDispatcher::shouldRejectInjectedMotionLocked` and `input_verifier.rs` in the platform's
     * sources, tag android-16.0.0_r1 and main, read 2026-12-09). After the drag test failed with its
     * finger down on an API 36 emulator, the drag test in the next run on that boot failed with every
     * touch it injected refused ("Invalid DOWN event - pointers already down", in logcat).
     *
     * The lift is not checked. Where the window the finger went down in has gone, as after the device
     * has turned, it reaches no window and the injection reports a failure, but the system has counted
     * the finger lifted by then, since it checks an event before sending it on (those sources): on that
     * emulator, the next run's drag went down after such a lift.
     */
    private fun <T> withFingerDown(x: Float, y: Float, whileDown: (downAt: Long) -> T): T {
        val downAt = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, x, y, downAt)
        try {
            return whileDown(downAt)
        } finally {
            val _ = inject(MotionEvent.ACTION_UP, x, y, downAt)
        }
    }

    /** Injects a touch of the finger that went down at [downAt], failing if the system refuses it. */
    private fun touch(action: Int, x: Float, y: Float, downAt: Long) =
        check(inject(action, x, y, downAt)) { "${MotionEvent.actionToString(action)} at ($x, $y) not injected" }

    /** Injects a touch of the finger that went down at [downAt], giving whether the system took it. */
    private fun inject(action: Int, x: Float, y: Float, downAt: Long): Boolean {
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        return automation.injectInputEvent(event, true).also { event.recycle() }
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
     * such a node (run 48098364889). On an API 36 emulator a walk 0.2 s after Back gave Main's live mark
     * without asking the app for a single node, while the monitor was still being read. Why the cache
     * kept them is unconfirmed. So the cache is emptied first and the walk reads the app. UiAutomation
     * can empty it from API 34 (`api-versions.xml`, platform 37.2); the tests run on API 36 and 37.
     *
     * The app answers each request on its main thread, between frames. `getChild(i)` asks for one node;
     * the app then prefetches more under it but sends them apart, and the walk's next request, made as
     * soon as the node comes, cuts that short and leaves what came uncached
     * (`AccessibilityInteractionClient` and `AccessibilityInteractionController` in the API 37.0
     * sources, read 2026-12-09). With the cache emptied, a walk of Main's 61 nodes took 29 to 36
     * requests and 7 to 10 s on an API 36 emulator held to one host processor; with that processor
     * also shared with a busy loop, one took 32 s, three of its children came back empty, and the test
     * failed as on CI, whose emulator took up to 3 s for a frame of Main and found no card within the
     * 20 s in any of the three tests (run 48120781953). So each child is asked for with up to 50 of its
     * descendants (`AccessibilityNodeInfo.MAX_NUMBER_OF_PREFETCHED_NODES`), depth first as the walk
     * goes, in the same answer ([BRANCH_AT_ONCE]): on the emulator held to one processor, Main then took
     * 3 to 5 requests and at most 3.3 s.
     *
     * The root comes from the active window, which asks the app for it alone, without prefetching
     * (`AccessibilityWindowInfo.getRoot`); `rootInActiveWindow` prefetches. The app answers a request that
     * reaches it while it prefetches for another, and whose node it has among those, as one node, which
     * a request for a branch cannot take (`getSatisfiedRequestInPrefetch` in the controller): asked for
     * so under `rootInActiveWindow`'s root, a child came back so in every test on that emulator, which
     * [branch] takes as none.
     */
    private fun nodes(): List<AccessibilityNodeInfo> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo) {
            found += node
            for (i in 0 until node.childCount) branch(node, i)?.let(::walk)
        }
        automation.windows.firstOrNull { it.isActive }?.root?.let(::walk)
        return found
    }

    /**
     * [node]'s child at [index] with its descendants ([BRANCH_AT_ONCE]), or null if the app gives none.
     * On a debuggable build, as every emulator image is, the client checks each answer for a branch and
     * throws a NullPointerException where it holds no node: where the child was gone by the time the app
     * came to it, or where the app answered with a lone node (see [nodes]). A release build returns no
     * node for either (`findAccessibilityNodeInfoByAccessibilityId`, and
     * `checkFindAccessibilityNodeInfoResultIntegrity` run only `if (Build.IS_DEBUGGABLE)`, in
     * `AccessibilityInteractionClient` in the API 37.0 sources, read 2026-12-09), and so does this, as
     * a walk does for a child that has gone. It threw so in a walk just after Back, for children of the
     * page going away: in 1 of 3 tests on an API 37 emulator, and in 4 of 5 runs on an API 36 one.
     */
    private fun branch(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? = try {
        node.getChild(index, BRANCH_AT_ONCE)
    } catch (e: NullPointerException) {
        if (e.stackTrace.none { it.methodName == "checkFindAccessibilityNodeInfoResultIntegrity" }) throw e
        Log.w(TAG, "child $index of ${node.className} came back as none", e)
        null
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
        const val TAG = "MonitorPlaybackTest"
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

        /** How [nodes] asks for a child: with its descendants, depth first as the walk goes, in the same answer. */
        const val BRANCH_AT_ONCE = AccessibilityNodeInfo.FLAG_PREFETCH_DESCENDANTS_DEPTH_FIRST or AccessibilityNodeInfo.FLAG_PREFETCH_UNINTERRUPTIBLE
    }
}
