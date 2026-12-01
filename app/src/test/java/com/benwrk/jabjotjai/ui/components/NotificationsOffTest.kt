package com.benwrk.jabjotjai.ui.components

import android.app.NotificationManager.IMPORTANCE_DEFAULT
import android.app.NotificationManager.IMPORTANCE_LOW
import android.app.NotificationManager.IMPORTANCE_NONE
import com.benwrk.jabjotjai.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationsOffTest {

    @Test
    fun nothingIsOffWhenPermittedAndBothChannelsAreOnOrNotMadeYet() {
        assertNull(NotificationsOff.of(permitted = true, runningImportance = IMPORTANCE_LOW, stoppedImportance = IMPORTANCE_DEFAULT))
        // A channel is made with its first notification; until then it is on.
        assertNull(NotificationsOff.of(permitted = true, runningImportance = null, stoppedImportance = null))
    }

    @Test
    fun theRefusedPermissionHidesBothWhateverTheChannels() {
        val off = NotificationsOff.of(permitted = false, runningImportance = IMPORTANCE_LOW, stoppedImportance = null)
        assertEquals(NotificationsOff(permission = true, running = false, stopped = false), off)
        assertEquals(R.string.notifications_off_both, off?.loss)
    }

    @Test
    fun aChannelTurnedOffSaysWhatItAloneHides() {
        val running = NotificationsOff.of(permitted = true, runningImportance = IMPORTANCE_NONE, stoppedImportance = IMPORTANCE_DEFAULT)
        assertEquals(NotificationsOff(permission = false, running = true, stopped = false), running)
        assertEquals(R.string.notifications_off_running, running?.loss)

        val stopped = NotificationsOff.of(permitted = true, runningImportance = IMPORTANCE_LOW, stoppedImportance = IMPORTANCE_NONE)
        assertEquals(R.string.notifications_off_stopped, stopped?.loss)

        val both = NotificationsOff.of(permitted = true, runningImportance = IMPORTANCE_NONE, stoppedImportance = IMPORTANCE_NONE)
        assertEquals(R.string.notifications_off_both, both?.loss)
    }
}
