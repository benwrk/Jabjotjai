package com.benwrk.jabjotjai.capture

import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * A single thread on which a delay passes [speed] times as fast, so that a test of what takes minutes
 * takes seconds. Coroutines dispatched to it wait on it too: `asCoroutineDispatcher` hands a delay to
 * an executor that can schedule.
 */
internal class SpedUpThread(name: String, private val speed: Long) :
    ScheduledThreadPoolExecutor(1, { Thread(it, name).apply { isDaemon = true } }) {

    private val startedNs = System.nanoTime()

    /** The device's clocks, running as fast as the delays do. */
    val clock = object : DeviceClock {
        override fun wallMs(): Long = monoNs() / 1_000_000
        override fun monoNs(): Long = (System.nanoTime() - startedNs) * speed
    }

    override fun schedule(command: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> =
        super.schedule(command, unit.toNanos(delay) / speed, TimeUnit.NANOSECONDS)
}
