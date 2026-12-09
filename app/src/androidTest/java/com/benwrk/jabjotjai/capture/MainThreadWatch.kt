package com.benwrk.jabjotjai.capture

import android.os.Looper
import android.os.SystemClock
import android.util.Printer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Watches the main thread while it is open: times every message the main looper handles, through the
 * looper's own logging (`Looper.loop` prints a line before and after each message, `android.os.Looper`,
 * SDK 37 source, read 2026-12-09), and samples the main thread's stack every [SAMPLE_EVERY_MS] while
 * one is being handled, so a test can say how long the main thread was held and what held it.
 *
 * The looper has one logger, so a watch replaces any other while open, and gives it back on [close].
 */
class MainThreadWatch : AutoCloseable {

    /** One message the main thread handled: what it was and how long it took. */
    data class Handled(val what: String, val startedNs: Long, val ns: Long)

    private val looper = Looper.getMainLooper()
    private val lock = Any()
    private val handled = mutableListOf<Handled>()

    /** How many stack samples fell in each place, named by the app's innermost frames. */
    private val samples = HashMap<String, Int>()
    private var sampled = 0

    /** When the message being handled began, on the elapsed-realtime clock; 0 while the main thread waits for one. */
    @Volatile
    private var handlingSinceNs = 0L

    @Volatile
    private var handling = ""

    @Volatile
    private var openedNs = SystemClock.elapsedRealtimeNanos()
    private val open = AtomicBoolean(true)

    private val printer = Printer { line ->
        val nowNs = SystemClock.elapsedRealtimeNanos()
        if (line.startsWith(">>>>> ")) {
            handling = line
            handlingSinceNs = nowNs
        } else if (handlingSinceNs != 0L) {
            val record = Handled(named(handling), handlingSinceNs, nowNs - handlingSinceNs)
            handlingSinceNs = 0L
            synchronized(lock) { handled += record }
        }
    }

    private val sampler = thread(name = "main-thread-watch") {
        while (open.get()) {
            SystemClock.sleep(SAMPLE_EVERY_MS)
            if (handlingSinceNs == 0L) continue
            val place = placeOf(looper.thread.stackTrace)
            synchronized(lock) {
                samples.merge(place, 1, Int::plus)
                sampled++
            }
        }
    }

    init {
        looper.setMessageLogging(printer)
    }

    override fun close() {
        looper.setMessageLogging(null)
        open.set(false)
        sampler.join()
    }

    /** Forgets what has been watched so far, and watches on from now, which it returns on the elapsed-realtime clock. */
    fun restart(): Long = synchronized(lock) {
        handled.clear()
        samples.clear()
        sampled = 0
        SystemClock.elapsedRealtimeNanos().also { openedNs = it }
    }

    /** Every message handled since the watch opened, or since [fromNs] on the elapsed-realtime clock. */
    fun handled(fromNs: Long = openedNs): List<Handled> = synchronized(lock) { handled.filter { it.startedNs >= fromNs } }

    /** The longest the main thread took over one message from [fromNs] on, in milliseconds; 0 for none. */
    fun longestMs(fromNs: Long = openedNs): Long = (handled(fromNs).maxOfOrNull { it.ns } ?: 0L) / 1_000_000

    /** A summary for the log: the time held, the longest messages, and where the samples fell. */
    fun summary(fromNs: Long = openedNs, longest: Int = 12, places: Int = 25): String {
        val all = handled(fromNs)
        val spanNs = SystemClock.elapsedRealtimeNanos() - fromNs
        val busyNs = all.sumOf { it.ns }
        val text = StringBuilder()
        text.appendLine(
            "main thread over ${spanNs / 1_000_000} ms: ${all.size} messages, busy ${busyNs / 1_000_000} ms " +
                "(${"%.1f".format(100.0 * busyNs / spanNs.coerceAtLeast(1))}%); over 16 ms ${all.count { it.ns > 16_000_000 }}, " +
                "over 100 ms ${all.count {
                    it.ns > 100_000_000
                }}, over 1 s ${all.count { it.ns > 1_000_000_000 }}, over 5 s ${all.count { it.ns > 5_000_000_000 }}",
        )
        for (record in all.sortedByDescending { it.ns }.take(longest)) {
            text.appendLine("  ${record.ns / 1_000_000} ms at +${(record.startedNs - fromNs) / 1_000_000} ms: ${record.what}")
        }
        val byWhat = all.groupBy { it.what }.mapValues { (_, records) -> records.sumOf { it.ns } }
        text.appendLine("  time by message:")
        for ((what, ns) in byWhat.entries.sortedByDescending { it.value }.take(places)) {
            text.appendLine("    ${ns / 1_000_000} ms in ${all.count { it.what == what }}: $what")
        }
        synchronized(lock) {
            text.appendLine("  stack samples while handling, every $SAMPLE_EVERY_MS ms: $sampled")
            for ((place, count) in samples.entries.sortedByDescending { it.value }.take(places)) {
                text.appendLine("    $count: $place")
            }
        }
        return text.toString()
    }

    private companion object {
        const val SAMPLE_EVERY_MS = 10L

        /** Frames of these packages are the app's own; the tests' are left out, and so is the watch. */
        const val APP = "com.benwrk.jabjotjai."

        /**
         * A message named by what it runs: a coroutine by where it resumes, `ActivityThread`'s own by its
         * code (113 a receiver, 114 a service created, 115 its start command, 116 its stop), anything
         * else by the class of what it runs, without the object's address.
         */
        fun named(line: String): String {
            val body = line.removePrefix(">>>>> Dispatching to ")
            Regex("""Continuation at ([^(]+)""").find(body)?.let { return "resumed ${it.groupValues[1]}" }
            if ("ActivityThread\$H" in body) return "ActivityThread.H ${body.substringAfterLast(": ").trim()}"
            return body.replace(Regex("""@[0-9a-f]+"""), "").replace(Regex("""\{[0-9a-f]+\}"""), "").take(160)
        }

        /** Where the main thread was: its three innermost frames of the app, or its innermost frame if none is the app's. */
        fun placeOf(stack: Array<StackTraceElement>): String {
            val own = stack.filter { it.className.startsWith(APP) && "Test" !in it.className && "MainThreadWatch" !in it.className }
            if (own.isEmpty()) return stack.firstOrNull()?.let { "${it.className}.${it.methodName}" } ?: "nothing"
            return own.take(3).joinToString(" < ") { "${it.className.removePrefix(APP)}.${it.methodName}:${it.lineNumber}" }
        }
    }
}
