package com.benwrk.jabjotjai

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

/**
 * Starts the app under test with [FakeSensorApplication] in place of the manifest's
 * `Application`, so every test that needs a sensor gets the fake one (decision `0021`).
 */
class JabjotjaiTestRunner : AndroidJUnitRunner() {
    override fun newApplication(classLoader: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(classLoader, FakeSensorApplication::class.java.name, context)
}
