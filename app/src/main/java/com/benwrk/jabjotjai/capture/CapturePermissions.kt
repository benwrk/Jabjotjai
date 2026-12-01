package com.benwrk.jabjotjai.capture

import android.Manifest

/**
 * What capturing needs granted before its service starts: finding the sensor and connecting to it.
 * The service runs in the foreground as a connected device, which the operating system refuses
 * without them. On the test phone on 2026-12-01, with both revoked, Resume crashed the app with a
 * `SecurityException`, "Starting FGS with type connectedDevice ... requires permissions", and the
 * system's restart of the service crashed again. Android can take them back by itself from an app
 * left unused, so a start checks first and says what is missing.
 */
internal object CapturePermissions {
    val REQUIRED: List<String> = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

    /**
     * Runs [start] if [granted] holds for every permission in [REQUIRED], and otherwise [refuse] with
     * those it does not hold, in order, so a start without them is reported and never attempted.
     */
    inline fun ifPermitted(granted: (String) -> Boolean, start: () -> Unit, refuse: (missing: List<String>) -> Unit) {
        val missing = REQUIRED.filterNot(granted)
        if (missing.isEmpty()) start() else refuse(missing)
    }
}
