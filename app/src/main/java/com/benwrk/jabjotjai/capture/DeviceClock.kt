package com.benwrk.jabjotjai.capture

import android.os.SystemClock
import com.benwrk.jabjotjai.raw.Stamp

/** The device's two clocks (`docs/raw-format.md`, "Three clocks"). */
interface DeviceClock {
    fun wallMs(): Long
    fun monoNs(): Long
    fun stamp(): Stamp = Stamp(wallMs = wallMs(), monoNs = monoNs())
}

object SystemDeviceClock : DeviceClock {
    override fun wallMs(): Long = System.currentTimeMillis()
    override fun monoNs(): Long = SystemClock.elapsedRealtimeNanos()

    /** When the device last started up, on the wall clock: now, less the time it has been up. */
    fun bootWallMs(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()
}
