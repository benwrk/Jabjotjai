package com.benwrk.jabjotjai.capture

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A start goes ahead only with every permission capturing needs, and otherwise names those missing
 * and is never attempted: without them the operating system refuses the service and the app crashes
 * (seen on the test phone on 2026-12-01, `CapturePermissions`).
 */
class CapturePermissionsTest {

    private fun outcome(granted: Set<String>): String {
        var result = "neither"
        CapturePermissions.ifPermitted(
            granted = { it in granted },
            start = { result = "started" },
            refuse = { missing -> result = "refused: $missing" },
        )
        return result
    }

    @Test
    fun withBothItStarts() {
        assertEquals("started", outcome(setOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)))
    }

    @Test
    fun withNeitherItRefusesNamingBoth() {
        assertEquals("refused: [${Manifest.permission.BLUETOOTH_SCAN}, ${Manifest.permission.BLUETOOTH_CONNECT}]", outcome(emptySet()))
    }

    @Test
    fun withOnlyFindingItRefusesNamingConnecting() {
        assertEquals("refused: [${Manifest.permission.BLUETOOTH_CONNECT}]", outcome(setOf(Manifest.permission.BLUETOOTH_SCAN)))
    }
}
