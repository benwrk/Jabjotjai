package com.benwrk.jabjotjai.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import com.benwrk.jabjotjai.monitor.withBeep

/**
 * Where the recording notification's Mute beep and Unmute beep arrive (decision `0097`): each sets the
 * beep as its label says, as the monitor's speaker does ([withBeep]), and the notification follows the
 * setting. Only the app's own pending intents reach it, since it is not exported.
 */
class BeepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val on = when (intent.action) {
            ACTION_UNMUTE -> true
            ACTION_MUTE -> false
            else -> return
        }
        Log.i(TAG, if (on) "the beep unmuted from the notification" else "the beep muted from the notification")
        DisplaySettingsStore.init(context)
        DisplaySettingsStore.update { it.withBeep(on) }
    }

    companion object {
        private const val TAG = "BeepReceiver"
        private const val ACTION_MUTE = "com.benwrk.jabjotjai.action.MUTE_BEEP"
        private const val ACTION_UNMUTE = "com.benwrk.jabjotjai.action.UNMUTE_BEEP"

        /** What turns the beep [on], or mutes it. Each its own action, so each its own pending intent. */
        fun intent(context: Context, on: Boolean): Intent = Intent(context, BeepReceiver::class.java).setAction(if (on) ACTION_UNMUTE else ACTION_MUTE)
    }
}
