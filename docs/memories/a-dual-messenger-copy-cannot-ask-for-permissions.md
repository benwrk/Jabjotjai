# A Dual Messenger copy of the app cannot ask for permissions

A copy of the app installed into a Samsung phone's Dual Messenger space shows the app as it is
before it was ever opened, with no recordings and no sensor known, without touching the copy that
holds the recordings. On the test phone (Galaxy S25, One UI 9.0, Android 17) that space is user 95,
of Android's own clone-profile type (`dumpsys user`: `android.os.usertype.profile.CLONE`, flags
`DUALAPP_PROFILE`).

Observed 2026-12-01: in that copy, Allow opened the operating system's permission dialog, which
closed about 150 ms later without asking and without recording an answer, so the copy never got
Bluetooth. Mechanism unconfirmed; nothing found documents it. Bluetooth itself works there:
granted by hand, the copy scanned and found the sensor.

So, for a look at the app's first run:

- Install it into the space with `adb shell pm install-existing --user 95 com.benwrk.jabjotjai`
  ("Installs an existing application for a new user", `pm help` on the test phone, 2026-12-01),
  and grant what it asks for with `adb shell pm grant --user 95 com.benwrk.jabjotjai
  android.permission.BLUETOOTH_SCAN` (and `BLUETOOTH_CONNECT`).
- Name the user in every command (`--user 95`); without it, `pm` and `am` act on the main space,
  where the recordings are.
