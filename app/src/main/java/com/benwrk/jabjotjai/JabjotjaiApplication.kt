package com.benwrk.jabjotjai

import android.app.Application
import com.benwrk.jabjotjai.capture.PolarApi
import com.benwrk.jabjotjai.capture.PolarSensorApi
import com.benwrk.jabjotjai.capture.SensorApi
import com.benwrk.jabjotjai.capture.SensorApiProvider
import com.benwrk.jabjotjai.monitor.BeatBeep

/**
 * The app's `Application`, which supplies the sensor the app talks to: the Polar SDK, created when
 * first asked for. A test starts the app with a subclass that supplies a fake sensor instead,
 * through its test runner; nothing in the app itself selects one (decision `0021`). It is open
 * only for that subclass.
 *
 * It starts the beat beep, which is the whole app's and not one screen's or the capture service's
 * (decision `0096`), and which opens its track only while something is to be heard.
 */
open class JabjotjaiApplication : Application(), SensorApiProvider {
    override val sensorApi: SensorApi by lazy { PolarSensorApi(PolarApi.get(this)) }

    override fun onCreate() {
        super.onCreate()
        BeatBeep.start(this)
    }
}
