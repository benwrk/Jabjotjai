package com.benwrk.jabjotjai.ui.monitor

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How the monitor's device battery reads the battery broadcast: a charger shows whether or not the
 * level is going up, which `BatteryManager.isCharging`, read before, did not.
 */
class DevicePowerTest {

    @Test
    fun unpluggedIsOnBatteryWhateverTheStatusSays() {
        assertEquals(DevicePower.BATTERY, devicePower(plugged = 0, status = BatteryManager.BATTERY_STATUS_DISCHARGING))
        assertEquals(DevicePower.BATTERY, devicePower(plugged = 0, status = BatteryManager.BATTERY_STATUS_CHARGING))
    }

    @Test
    fun pluggedInAndChargingIsCharging() {
        assertEquals(DevicePower.CHARGING, devicePower(plugged = BatteryManager.BATTERY_PLUGGED_AC, status = BatteryManager.BATTERY_STATUS_CHARGING))
        assertEquals(DevicePower.CHARGING, devicePower(plugged = BatteryManager.BATTERY_PLUGGED_USB, status = BatteryManager.BATTERY_STATUS_CHARGING))
    }

    @Test
    fun pluggedInWithoutChargingStillShowsTheCharger() {
        // Full, or held at a level by battery protection: isCharging said false to both.
        assertEquals(DevicePower.PLUGGED, devicePower(plugged = BatteryManager.BATTERY_PLUGGED_AC, status = BatteryManager.BATTERY_STATUS_FULL))
        assertEquals(DevicePower.PLUGGED, devicePower(plugged = BatteryManager.BATTERY_PLUGGED_AC, status = BatteryManager.BATTERY_STATUS_NOT_CHARGING))
        assertEquals(DevicePower.PLUGGED, devicePower(plugged = BatteryManager.BATTERY_PLUGGED_WIRELESS, status = BatteryManager.BATTERY_STATUS_UNKNOWN))
    }
}
