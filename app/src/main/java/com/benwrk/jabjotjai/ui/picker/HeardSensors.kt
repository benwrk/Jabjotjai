package com.benwrk.jabjotjai.ui.picker

/**
 * The sensors one scan has heard, told apart from those Polar's search only knows of (decision
 * `0051`). As a scan starts, the search reports once each device the phone is paired with or
 * connected to, heard or not, with the signal it last had or, never heard, -100 dBm; and it reports
 * a sensor again at every advertisement it hears (`BDDeviceListenerImpl` `search` and its scan
 * callback, polar-ble-sdk 9.0.0, read from its bytecode on 2026-12-01). So an address counts as
 * heard from its second report in a scan, the first being possibly only that.
 *
 * Reports are counted by address, not by the sensor's id: the test phone had two paired entries
 * named "Polar H10 600D732D", at two addresses, so counted by id the two reports as the scan began
 * listed the sensor asleep, at -32 dBm left from earlier in the process and, after a restart, at
 * -100 dBm (2026-12-01). The list keeps one row per id, the latest from an address heard.
 */
class HeardSensors {

    private val reportsByAddress = HashMap<String, Int>()
    private val heardById = LinkedHashMap<String, FoundSensor>()

    /** Records one report of [sensor], and returns the sensors heard so far, strongest first. */
    fun report(sensor: FoundSensor): List<FoundSensor> {
        val count = (reportsByAddress[sensor.address] ?: 0) + 1
        reportsByAddress[sensor.address] = count
        if (count >= REPORTS_TO_COUNT_AS_HEARD) heardById[sensor.id] = sensor
        return heardById.values.sortedByDescending { it.rssiDbm }
    }

    private companion object {
        const val REPORTS_TO_COUNT_AS_HEARD = 2
    }
}
