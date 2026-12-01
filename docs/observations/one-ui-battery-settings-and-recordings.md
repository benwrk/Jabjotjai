# One UI's battery settings and what they do to a recording

What each of One UI 9's battery settings that touch the app did to a recording on the test phone,
and how the app gets out of each. The reference for decision `0047` and for the backlog's "Walk
the user through exempting the app from battery management", from which it moved on 2026-12-01.

All of it was seen on the test phone (Galaxy S25, Android 17, One UI 9.0) on 2026-12-01, with app
0.11.0, read from the event log (`logcat -b events`), logcat, `cmd appops get com.benwrk.jabjotjai
RUN_ANY_IN_BACKGROUND`, `dumpsys activity services`, `dumpsys activity exit-info`, the raw files,
and Settings through `uiautomator dump` and screenshots. Times are UTC+7.

## Where the settings are

- **Settings > Apps > Jabjotjai > Battery**: Unrestricted, Optimised or Restricted. Optimised as
  installed. While the app is in Sleeping apps or Deep sleeping apps, this page shows Restricted.
- **Settings > Battery > Background usage limits**: Put unused apps to sleep (on), Never auto
  sleeping apps, Sleeping apps ("will run in the background only occasionally. Updates and
  notifications may be delayed."), and Deep sleeping apps ("inactive in the background and may not
  receive updates or notifications. They will become active when opened."), 150 of them, all
  "Automatically added".
- **Adaptive battery**, on: that page's More options menu.
- **Settings > Apps > Jabjotjai > Manage app if unused > Remove permissions if app is unused**, on.
  `cmd app_hibernation get-state` gave false.
- **Settings > Battery, "App issue detected"**: offers "Put app in deep sleep" for an app it finds
  using much CPU; that day Files by Google, for "High CPU usage".

Each of Restricted, Sleeping apps and Deep sleeping apps set `RUN_ANY_IN_BACKGROUND` to `ignore`,
which is what made the app's foreground service lose its standing. `ActivityManager` says of such
an app that "jobs and alarms will not execute and foreground services cannot be started unless an
app activity is in the foreground" (`isBackgroundRestricted`, SDK 37 source, read 2026-12-01).

## Set during a recording, with the app in the background

**Deep sleeping apps, 18:38:19.** Within 0.4 s: `RUN_ANY_IN_BACKGROUND` `ignore`, AppStateTracker
"toggled into fg service restriction", `am_foreground_service_stop`, and `am_kill` "change
com.benwrk.jabjotjai". The exit record: reason 15, `PACKAGE_STATE_CHANGE`, "change
com.benwrk.jabjotjai", importance 300. No `end` record was written, and the recording's
notification was cancelled with nothing in its place. The watchdog's alarm stayed pending, 3
minutes past its time at 18:45:42. About 10 s after the app was taken out of the list, at
18:50:03.9, it went off: the ending note was written with that exit, and "Recording stopped",
"Stopped unexpectedly (cause unknown) today at 18:38" was posted. Main's offer, opened at 18:50,
said "stopped today at 18:38: the app was stopped". Again at 19:38:07, on the build that names this
reason: the notice, once the alarm was due at 19:44:57, read "Stopped unexpectedly (put to sleep or
disabled) today at 19:38."

**Restricted, 19:03:07.** At once: `RUN_ANY_IN_BACKGROUND` `ignore`, `am_foreground_service_stop`,
the process alive (state 10, a plain service) and still recording, its notification updating
without the foreground flag; the file grew from 922 kB to 1.25 MB over 19:03:25 to 19:03:57. At
19:04:07.004 `am_stop_idle_service`: the app wrote its `end` record, `service_destroyed`, at
19:04:07.015, and posted "Stopped unexpectedly (the app's service ended)". No exit record; the
process was frozen at 19:05:17, not killed.

**Sleeping apps, 19:49:12.** At once: `RUN_ANY_IN_BACKGROUND` `ignore`, standby bucket 45, the
foreground service demoted. At 19:49:22.94 "ActivityManager: freezing 12722 com.benwrk.jabjotjai";
the last frames were written at 19:49:22. `am_stop_idle_service` came at 19:50:12.9, but the
process stayed frozen until 19:50:49.6, when One UI thawed it ("FreecessController: buffer full.
try google freezer ufz"). The app then wrote `stream_silent` for all three streams, the `end`
record, `service_destroyed`, at 19:50:49.661, and posted "the app's service ended". The 87 s
between are in the file only as that silence, and the recording's end is the thaw's time. The
process was frozen again at 19:51:00.

## Set beforehand, with the app in front

A recording started from Main under Restricted (19:06:44) and under deep sleep (19:18:26): the
system logged "Background started FGS: Allowed [... uidState: TOP ...]". Opening the app did not
take it out of Deep sleeping apps, where it had been added by hand. Leaving the app, or turning the
screen off with it in front (the keyguard showing 5 s later), took away the foreground service
within 2 s, and the operating system stopped the service as idle 60 s after that, each time with
the `end` record `service_destroyed` and no exit record:

| From                 | Setting    | Service demoted | Stopped as idle |
| -------------------- | ---------- | --------------- | --------------- |
| Home, 19:07:05       | Restricted | 19:07:06.8      | 19:08:06.8      |
| Screen off, 19:09:20 | Restricted | 19:09:21.4      | 19:10:21.4      |
| Home, 19:18:52       | Deep sleep | 19:18:53.6      | 19:19:53.6      |
| Screen off, 19:21:09 | Deep sleep | 19:21:09.9      | 19:22:09.9      |

Deep sleep also killed the process 5 s after it left the screen (19:19:58.6, reason 15), and on
being set without a recording (19:18:04.6). Behind the keyguard the process stayed alive.

## The ways out

Each of these set `RUN_ANY_IN_BACKGROUND` to `allow` and took the app out of the list:

- the operating system's request to stop battery optimisation (decision `0017`), from deep sleep
  at 19:25 and from Sleeping apps at 20:00:44 through Main's warning. It asked "Stop optimising
  battery usage?", "Jabjotjai will be able to run in the background. Its battery usage won't be
  restricted.", and put the app on the power-save exemption list (`user,com.benwrk.jabjotjai`);
- Unrestricted on the app's Battery page, from deep sleep (19:27:34);
- Optimised on that page, from deep sleep (19:29:50) and from Sleeping apps.

Opening an app took it out of Deep sleeping apps when One UI had put it there itself: AfterShip,
"Automatically added", went from `ignore` and standby bucket 45 to `allow` and bucket 10 when
launched at 19:31:07, AfterShip logging "toggled out of fg service restriction", and the list went
from 150 to 149. Jabjotjai, added by hand, stayed in it when opened at 19:18. One app of each kind.

## Not tried

How long an unused app takes to be put to sleep or deep sleep by itself, and whether a restart's
resume can start the capture service for an app in either list.
