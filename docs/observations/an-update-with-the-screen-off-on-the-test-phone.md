# An update during a recording with the screen off, on the test phone

Whether an update during a recording resumes it by itself when the phone is locked with its screen
off: one of the states the backlog's "Find why an update sometimes leaves a recording stopped with
the app not in front" asks to have recorded for each install.

Seen on 2026-12-01 at 20:27, on the test phone (Galaxy S25, Android 17, One UI 9.0). The
installed build (HEAD 5f9c8ef plus the deep-sleep warning, installed at 19:33:59) was reinstalled
over itself with `adb install -r` during a recording. Read from `dumpsys window`, `dumpsys power`,
`dumpsys activity broadcasts history`, the event log and logcat:

- **Before:** the launcher had been sent to the back and the screen turned off
  (`input keyevent SLEEP`) 12 s earlier. At 20:27:29: `isKeyguardShowing=true`, `mWakefulness`
  Dozing. The capture service ran in the background.
- **The install** took 19 s, from 20:27:29 to 20:27:48. `lastUpdateTime` became 20:27:47.
- **One UI's `CorePackageUpdate`**, at 20:27:47.777, logged "Found activity ... MainActivity for the
  process" and "Going ahead with stop and kill". `am_kill` came at 20:27:47.778
  (`killDueToPackageUpdate`).
- **`MY_PACKAGE_REPLACED` was delivered**, not skipped: queued 20:27:48.113, dispatched to
  `UpdateReceiver` at 20:27:48.409 (+297 ms). The event log has `am_proc_start` for that broadcast
  at 20:27:48.236.
- **The recording resumed by itself:**
  - `UpdateReceiver` logged "updated; recording to resume: 20261201T132452Z-1d16, by itself: true".
  - Segment `20261201T132748Z-2b22` started at 20:27:48.656 with `continues` 1d16.
  - 1d16's ending note has the exit `PACKAGE_UPDATED`, its last line at 20:27:47.675, so about
    1 s was not recorded.
- **After, at 20:28:18:** still locked and dozing, the new capture service running.

This adds a locked phone with its screen off to the states seen resuming; the cause of the skipped
broadcasts on 2026-11-28 is still not known.
