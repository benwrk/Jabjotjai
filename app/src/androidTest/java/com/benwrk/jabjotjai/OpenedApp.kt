package com.benwrk.jabjotjai

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Opens, recreates and closes the app's activity for a test without waiting for the app to be idle, every
 * wait bounded by [OPENED_APP_WAIT_MS]. `ActivityScenario` waits for the app to be idle before and after each
 * step, in `Instrumentation.waitForIdleSync`, with no time limit, which the monitor, drawing a frame whenever
 * one is due while a recording runs, never is. Driven through the scenario, a test that opened the monitor
 * took 28 s to 100 s on a local API 36 emulator drawing in software on two host processors, where it took
 * under 4 s unslowed, its thread in `waitForIdleSync` under `ActivityScenario.recreate` while the main thread
 * drew the monitor's frames (2026-12-12), and the shard of CI's instrumented tests that held it gave no output
 * until the job's 45 minutes ran out (run 48893063221).
 */
object OpenedApp {

    /**
     * Opens the app with [intent] in a task of its own, as `ActivityScenario` did, and gives its activity once
     * resumed, by which time it has read the intent in `onCreate`.
     */
    fun open(context: Context, intent: Intent): MainActivity {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return await("the app's activity to be resumed") { onMain { inStage(Stage.RESUMED).singleOrNull() } }
    }

    /** Recreates [activity] in place, as the operating system does when the device is turned, and waits until the new one is resumed. */
    fun recreate(activity: MainActivity) {
        onMain { activity.recreate() }
        val _ = await("the app's activity to be recreated and resumed") { onMain { inStage(Stage.RESUMED).singleOrNull { it !== activity } } }
    }

    /** Finishes every activity of the app's not yet destroyed, and waits until they are. */
    fun close() {
        onMain { alive().forEach(MainActivity::finish) }
        await("the app's activities to be destroyed") { true.takeIf { onMain { alive().isEmpty() } } }
    }

    /**
     * What [block] gives, run on the main thread without waiting for the app to be idle, as
     * `Instrumentation.runOnMainSync` runs it, but failing rather than waiting on where the main thread has not
     * run it within [OPENED_APP_WAIT_MS].
     */
    fun <T> onMain(block: () -> T): T {
        val task = FutureTask(block)
        Handler(Looper.getMainLooper()).post(task)
        return try {
            task.get(OPENED_APP_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            throw AssertionError("the main thread did not run a task within $OPENED_APP_WAIT_MS ms", e)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    private fun alive(): List<MainActivity> = Stage.entries.filter { it != Stage.DESTROYED }.flatMap(::inStage)

    /** The app's activities in [stage]; asked on the main thread, as the registry requires. */
    private fun inStage(stage: Stage): List<MainActivity> =
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).filterIsInstance<MainActivity>()

    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + OPENED_APP_WAIT_MS
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) throw AssertionError("waited $OPENED_APP_WAIT_MS ms for $what")
            Thread.sleep(POLL_MS)
        }
    }

    private const val POLL_MS = 100L
}

/** The longest any step of [OpenedApp] waits. */
const val OPENED_APP_WAIT_MS = 20_000L
