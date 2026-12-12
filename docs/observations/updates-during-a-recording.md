# Updates during a recording

What happened to a running recording when the app was updated on the test phone, and what the
operating system logged. The reference for the backlog's "Find why an update sometimes leaves a
recording stopped with the app not in front", from which it moved.

An update is meant to resume the recording by itself: the operating system sends the updated app
`ACTION_MY_PACKAGE_REPLACED`, and `UpdateReceiver` resumes it (decision `0013`). Read from
`adb shell dumpsys activity broadcasts history`, the event log (`logcat -b events`, the package's
`am_kill` and `am_proc_start`) and logcat, on the test phone (Galaxy S25, Android 17, One UI 9).

## The broadcast skipped with the app in front

Sometimes the broadcast history lists the broadcast to `UpdateReceiver` as SKIPPED, reason
`mBroadcastConsumerSkip`. On 2026-12-01, two installs over one recording compared: at 15:56, with
the app's task behind, the broadcast was delivered and started the app for `UpdateReceiver` 331 ms
after the kill; at 16:15, with Main in front, One UI's `CorePackageUpdate` handled the update
itself, started the app for `MainActivity` (`top-activity`) 288 ms after the kill, and the
broadcast was skipped. The app then took a cut-short start's exit, `OTHER` "[INVALID START]", for
the stop and offered to resume. Now the app (`docs/spec.md` `stop-named`) names the stop by the
capturing process's own exit and, opened, resumes a stop an update made: at 16:23:54 an install
with Main in front was skipped the same way and the recording resumed by itself within 15 s. The
cases on 2026-11-27 (twice), 2026-11-28 at 19:12:29 and 2026-12-01 at 02:22:28, each with the app
on screen, fit this.

## The broadcast missing with the app not in front

On 2026-11-28 at 00:54, after pressing Home, and at 21:01:42, with the launcher in front, the phone
unlocked and awake, the event log has `am_kill` for the update and no `am_proc_start` for the app
after it; the recording stayed stopped until the app was opened, 90 s and 71 s later. Mechanism
unconfirmed: what makes the operating system skip the broadcast is decided in its broadcast queue,
whose source is not among the SDK sources.

## Updates that resumed by themselves

Twenty-three installs resumed the recording by themselves, the broadcast delivered: 2026-11-28 at
19:45:59 and 20:56:49; on 2026-12-01 ten between 00:09 and 02:12, five between 04:08 and 04:37,
three between 15:56 and 16:23, and three at 18:28:24, 18:29:35 and 20:27:47.

Those last two reinstalled the installed build over itself (`adb install -r`), to try the state of
21:01:42 again: the phone unlocked and awake, with the launcher in front and Main's task behind it,
then with Settings in front. Each time the broadcast reached `UpdateReceiver` about 220 ms after it
was queued, and the new segment started within 0.8 s of the install finishing. So that state alone
does not skip the broadcast. One UI's `CorePackageUpdate` logged "Found activity ... MainActivity
for the process" and "Going ahead with stop and kill" the first time, and "no process with
activities in it" the second.

On 2026-12-08 at 20:31 an install of a newer build stopped a recording during a gym session.
Segment `20261208T125309Z-5854` has no end record; its ending note has the exit `PACKAGE_UPDATED`
and its last line at 20:31:30.290, and `20261208T133131Z-9db7` started at
20:31:31.310, continuing it. Its first connection, at 20:31:32.474, started heart rate, but at
20:31:33.318 the SDK found ECG and accelerometer streaming unavailable on it and the connection
dropped (`GATT_ERROR`, status 59). The second connection, at 20:31:35.845, started all three;
the first accelerometer frame came at 20:31:39.894 and the first ECG frame at 20:31:40.309, so
about 10 s went unrecorded. No gap record covers the disconnection, as no stream had delivered on
that connection. Why the first connection after an update refused ECG and accelerometer is not
known; mechanism unconfirmed.

## With the phone locked and its screen off

At 20:27 on 2026-12-01 the installed build (HEAD 5f9c8ef plus the deep-sleep warning) was
reinstalled over itself during a recording, the launcher sent to the back and the screen turned off
(`input keyevent SLEEP`) 12 s before. At 20:27:29 `isKeyguardShowing=true` and `mWakefulness`
Dozing, the capture service running in the background.

- The install took 19 s, to 20:27:48; `lastUpdateTime` became 20:27:47.
- One UI's `CorePackageUpdate`, at 20:27:47.777, logged "Found activity ... MainActivity for the
  process" and "Going ahead with stop and kill"; `am_kill` (`killDueToPackageUpdate`) followed at
  20:27:47.778.
- `MY_PACKAGE_REPLACED` was delivered: queued at 20:27:48.113, `am_proc_start` for it at
  20:27:48.236, dispatched to `UpdateReceiver` at 20:27:48.409.
- `UpdateReceiver` logged "updated; recording to resume: 20261201T132452Z-1d16, by itself: true",
  and segment `20261201T132748Z-2b22` started at 20:27:48.656, continuing 1d16, whose ending note
  has the exit `PACKAGE_UPDATED` and its last line at 20:27:47.675: about 1 s not recorded.
- At 20:28:18 the phone was still locked and dozing, the new capture service running.
