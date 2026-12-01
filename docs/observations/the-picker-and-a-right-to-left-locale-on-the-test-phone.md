# The picker, the permission gate and a right-to-left locale on the test phone

How the sensor picker, its Bluetooth permission gate and the monitor behaved in three cases the
backlog's "Smaller fixes on the picker and resume screens" found by reading: Bluetooth granted in
Settings, the device turned with the picker open, and a locale with other digits and right-to-left
text.

Seen on 2026-12-01 at 20:22 to 20:26, on the test phone (Galaxy S25, Android 17, One UI 9), with
the build installed at 19:33:59 (HEAD 5f9c8ef plus the deep-sleep warning). Read from screenshots,
`uiautomator dump` and logcat. Every permission and setting was put back afterwards, the permission
flags included (`USER_SET`, as before).

## Bluetooth granted in Settings

**The gate stays after returning.**

1. Bluetooth was revoked (`pm revoke` of `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`), and the
   picker opened from Main's "Use another sensor". It showed the gate: "Bluetooth access", Allow,
   and "Open app settings".
2. "Open app settings" opened the app's page in Settings. There both were granted (`pm grant`, in
   the same process, pid 19508).
3. Back to the app: the gate still showed "Bluetooth access" and Allow.
4. Allow then passed straight to the picker's scan, the permissions already granted.

## Turning the device with the picker open

**The scan restarts.**

- Turned from portrait to landscape at 20:23:05 while scanning: logcat has `BluetoothLeScanner`
  "Stop Scan with callback" at 20:23:05.625 and "Register and Start Scan with callback" 48 ms later.
- The list was not seen empty: a screenshot about 0.3 s after the turn already listed the H10,
  -64 dBm. Whether it emptied for less than that was not told.

## Arabic (Egypt) as the app's locale

**Both effects the backlog expected show.** Set with `cmd locale set-app-locales --locales ar-EG`,
during a recording, at 20:25:

- **Other digits:** the top bar's date and time, the device's battery, the sensor's battery and the
  playback bar's two times showed Eastern Arabic digits ("٢٠:٢٥:١٢ ٢٠٢٦/١٢/١", "%٨٧", "٠:٠٠:١٩").
  They were drawn smaller and not in the monospaced font. The heart rate, the RR, "OK" and the gap
  count stayed in Western digits.
- **Mirroring:**
  - The top bar was mirrored, Stop and the lock on the left.
  - The playback bar was mirrored: jump back on the right, display settings on the left, the
    volume slider's knob at its right.
  - The timeline's knob, at live, stood at its left end.
  - The waveforms still ran left to right, their labels moved to the right.
  - The heart-rate row's label read "١٥m · HR · bpm" with a stray mark after "bpm".

Screenshots are not kept in the repository.
