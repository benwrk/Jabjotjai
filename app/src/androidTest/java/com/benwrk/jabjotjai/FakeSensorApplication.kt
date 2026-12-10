package com.benwrk.jabjotjai

import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.capture.FakeSensor
import com.benwrk.jabjotjai.capture.ReferenceFrames
import com.benwrk.jabjotjai.capture.SensorApi

/**
 * The app's `Application` as tests start it: everything as shipped, except that the sensor is
 * [fakeSensor], replaying a reference file from the test APK's assets.
 */
class FakeSensorApplication : JabjotjaiApplication() {

    // Created on first use, by which time the test runner has registered the instrumentation that
    // holds the assets; the Application itself is created before that.
    val fakeSensor: FakeSensor by lazy { newFakeSensor() }

    override val sensorApi: SensorApi get() = fakeSensor

    companion object {
        /** About 35 s of ECG, accelerometer and heart rate from the test phone (schema 1.2). */
        private const val REFERENCE = "1.2/20261127T131715Z-5794.jsonl"

        /** A fake sensor replaying the reference, as the app's own is, for a test that needs one the app does not use. */
        fun newFakeSensor(): FakeSensor {
            val assets = InstrumentationRegistry.getInstrumentation().context.assets
            return FakeSensor(assets.open(REFERENCE).bufferedReader().useLines { ReferenceFrames.read(it) })
        }
    }
}
