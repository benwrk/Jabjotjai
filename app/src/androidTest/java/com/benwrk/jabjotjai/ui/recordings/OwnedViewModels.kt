package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/**
 * The recordings view model a test shows a screen with, owned by the test and cleared once it ends, as
 * `BinUnreadableTest` owns its own. One left going after its test goes on collecting, for the rest of the run,
 * what the app posts to every view model, such as that the recording just stopped went to the bin, which the
 * first to collect it takes from the rest (`Capture.nothingRecorded`): a later test's activity then never
 * said it (`NothingRecordedNoticeTest`).
 */
class OwnedViewModels : ExternalResource() {
    private val store = ViewModelStore()

    /** The test's recordings view model: the same one each time it is asked for. */
    fun recordings(): RecordingsViewModel {
        val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        return ViewModelProvider.create(store, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[RecordingsViewModel::class]
    }

    override fun after() {
        store.clear()
    }
}
