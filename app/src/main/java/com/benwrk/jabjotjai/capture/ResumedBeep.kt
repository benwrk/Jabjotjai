package com.benwrk.jabjotjai.capture

import android.content.res.Resources
import android.os.Build
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings

/**
 * What the app says of the beat beep of a recording that resumed by itself: that it stays silent in the
 * background until the app has been opened (`docs/spec.md` 0.13 item 16, decisions `0056` and `0068`).
 *
 * So it is from Android 17, which silences what an app targeting it plays in the background unless its
 * foreground service was "started in response to a user-initated operation or while the app is visible
 * to the user" (developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-05), and such a
 * recording's service was started in the background. Before Android 17 there is no such rule, so nothing
 * is said.
 */
object ResumedBeep {
    /** Whether a resumed recording's beep waits for the app to be opened on a device running API [sdkInt]. */
    fun waitsForTheApp(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.CINNAMON_BUN

    /**
     * Whether the notice that a recording resumed says so: only while the user wants the beep in the
     * background too. With the beep off, or on only while the monitor shows, hearing it takes opening the
     * app anyway.
     */
    fun saidInNotice(sdkInt: Int, settings: DisplaySettings): Boolean = waitsForTheApp(sdkInt) && settings.beep && settings.beepInBackground

    /** The hint under "Keep beeping in the background" in the cog menu. */
    fun backgroundHint(resources: Resources, sdkInt: Int = Build.VERSION.SDK_INT): String =
        resources.getString(if (waitsForTheApp(sdkInt)) R.string.display_beep_background_hint_resumed else R.string.display_beep_background_hint)

    /** [text], the notice that a recording resumed, with what it says of the beep, if anything. */
    fun noticeText(resources: Resources, text: String, settings: DisplaySettings, sdkInt: Int = Build.VERSION.SDK_INT): String =
        if (saidInNotice(sdkInt, settings)) "$text ${resources.getString(R.string.stopped_resumed_beep_waits)}" else text
}
