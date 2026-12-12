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

    /**
     * On a new install, before the permission has been refused when the app asked or seen given, and with no
     * channel turned off, notifications are a first ask, which Main shows as a neutral step rather than the
     * warning that they are off (decision `0142`); once answered, the warning.
     */
    @Test
    fun theFirstAskIsOnlyNotificationsNeverAnswered() {
        assertEquals(true, NotificationsOff.of(permitted = false, runningImportance = null, stoppedImportance = null, answeredBefore = false)?.firstAsk)
        assertEquals(false, NotificationsOff.of(permitted = false, runningImportance = null, stoppedImportance = null, answeredBefore = true)?.firstAsk)
        // A channel turned off is an answer, whatever else was.
        assertEquals(
            false,
            NotificationsOff.of(permitted = false, runningImportance = IMPORTANCE_NONE, stoppedImportance = null, answeredBefore = false)?.firstAsk,
        )
        assertEquals(
            false,
            NotificationsOff.of(permitted = true, runningImportance = IMPORTANCE_LOW, stoppedImportance = IMPORTANCE_NONE, answeredBefore = false)?.firstAsk,
        )
    }
}
