package com.benwrk.jabjotjai.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * The monotonic clock, updated once a second while the screen is started, for an elapsed time and for
 * readings that go stale: the monitor's, and the running recording's panel on Main.
 */
@Composable
fun rememberSecondsClock(): State<Long> {
    val clock = remember { mutableLongStateOf(SystemClock.elapsedRealtimeNanos()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                clock.longValue = SystemClock.elapsedRealtimeNanos()
                delay(1_000.milliseconds)
            }
        }
    }
    return clock
}

/**
 * The monotonic clock, the one raw files' `mono_ns` are on, updated every display frame while the
 * screen is started, for what moves with time: the monitor's sweep, Main's strip, and the hearts
 * that light at each beat. Read it where drawing happens, as in a `graphicsLayer` or `Canvas`
 * block, so each frame is drawn again without composing anything again. `repeatOnLifecycle` stops
 * it while the app is in the background, where nothing it moves is on screen.
 */
@Composable
fun rememberFrameClock(): State<Long> {
    val clock = remember { mutableLongStateOf(SystemClock.elapsedRealtimeNanos()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) withFrameNanos { clock.longValue = SystemClock.elapsedRealtimeNanos() }
        }
    }
    return clock
}
