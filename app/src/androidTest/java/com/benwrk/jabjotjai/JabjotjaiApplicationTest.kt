package com.benwrk.jabjotjai

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.capture.SensorApiProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The shipped app's `Application` is never the one tests run with, so its wiring is checked here
 * instead: the manifest names it, and it supplies the sensor.
 */
@RunWith(AndroidJUnit4::class)
class JabjotjaiApplicationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theManifestNamesTheApplicationThatSuppliesTheSensor() {
        val className = context.applicationInfo.className
        assertEquals(JabjotjaiApplication::class.java.name, className)
        assertTrue(SensorApiProvider::class.java.isAssignableFrom(Class.forName(className)))
    }

    @Test
    fun testsRunWithTheApplicationThatSuppliesTheFakeSensor() {
        assertTrue(context.applicationContext is FakeSensorApplication)
    }
}
