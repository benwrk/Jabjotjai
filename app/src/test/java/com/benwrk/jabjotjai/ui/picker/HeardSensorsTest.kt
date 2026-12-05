package com.benwrk.jabjotjai.ui.picker

import org.junit.Assert.assertEquals
import org.junit.Test

class HeardSensorsTest {

    private fun sensor(id: String, rssi: Int) = FoundSensor(id = id, name = "Polar H10 $id", address = "00:11:22:33:44:$id", rssiDbm = rssi)

    @Test
    fun aSensorReportedOnceIsNotListed() {
        // Polar's search reports a paired sensor once as the scan starts, heard or not, at -100 dBm
        // if never heard: the H10 asleep on the test phone was listed so, as in range.
        assertEquals(emptyList<FoundSensor>(), HeardSensors().report(sensor("01", -100)))
    }

    @Test
    fun aSensorReportedOnceWithAnEarlierSignalIsNotListedEither() {
        // A paired sensor heard earlier in the same process keeps its last signal in that first report.
        assertEquals(emptyList<FoundSensor>(), HeardSensors().report(sensor("01", -64)))
    }

    @Test
    fun twoPairedEntriesOfOneSensorReportedOnceEachAreNotListed() {
        // The test phone had the same H10 paired at two addresses; counted by id, their one report
        // each as the scan began listed the sensor while it was asleep (2026-12-01).
        val heard = HeardSensors()
        heard.report(FoundSensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55", rssiDbm = -32))
        val listed = heard.report(FoundSensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:66", rssiDbm = -100))
        assertEquals(emptyList<FoundSensor>(), listed)
    }

    @Test
    fun aSensorHeardAtOneAddressIsListedOnceWhateverItsOtherEntrySays() {
        val heard = HeardSensors()
        val atSensor = FoundSensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55", rssiDbm = -40)
        heard.report(atSensor)
        heard.report(FoundSensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:66", rssiDbm = -100))
        assertEquals(listOf(atSensor), heard.report(atSensor))
    }

    @Test
    fun aSensorReportedAgainIsListedWithItsLatestSignal() {
        val heard = HeardSensors()
        heard.report(sensor("01", -100))
        assertEquals(listOf(sensor("01", -70)), heard.report(sensor("01", -70)))
        assertEquals(listOf(sensor("01", -66)), heard.report(sensor("01", -66)))
    }

    @Test
    fun sensorsAreListedStrongestFirstAndOnlyOnceHeard() {
        val heard = HeardSensors()
        heard.report(sensor("01", -80))
        heard.report(sensor("01", -80))
        heard.report(sensor("02", -60))
        assertEquals(listOf(sensor("01", -80)), heard.report(sensor("03", -50)))
        assertEquals(listOf(sensor("02", -60), sensor("01", -80)), heard.report(sensor("02", -60)))
    }
}
