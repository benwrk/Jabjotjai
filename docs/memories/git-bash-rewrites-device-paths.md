# Git Bash rewrites a device's paths given to adb

Observed 2026-12-09 in the Git Bash that agents' shells run on Windows: an argument that looks like
a Unix path, such as `/sdcard/ui.xml` in `adb shell cat /sdcard/ui.xml` or the target of
`adb push`, is converted to a Windows path before adb sees it, and the device is asked for
`C:/Program Files/Git/sdcard/ui.xml`. The error reads like a missing file on the device, not like
a conversion.

So: run adb with `MSYS_NO_PATHCONV=1` exported in that shell, or quote the whole device command as
one string to `adb shell "…"`, where the paths sit inside the string. PowerShell does not convert.

Two more seen the same day while driving the test phone:

- **`uiautomator dump` fails on the open notification shade** ("could not get idle state"); a
  screenshot (`adb exec-out screencap -p`) shows it instead. Screenshots of the phone can hold
  private messages and notifications: keep them out of the repository, and delete them once read.
- **A file pushed to shared storage does not show in a file manager until it is scanned**, one
  broadcast per file:
  `adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/<path>`.
