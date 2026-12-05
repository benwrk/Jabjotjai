---
number: 0044
title: 'A watchdog alarm notices a recording stopped with nothing of the app running'
status: Accepted
component: app
area: capture
date: 2026-12-01
---

# 0044 — A watchdog alarm notices a recording stopped with nothing of the app running

Amended by: `0045`, `0058`

Corrected 2026-12-01: three things this entry said of the platform were wrong. An exact alarm is
quicker in Doze ("at a nearly precise time in the future, even if battery-saving measures are in
effect", developer.android.com/develop/background-work/services/alarms/schedule) and needs no
permission for an app exempt from battery restrictions. The platform does say what happens to an
alarm: it outlives the app's process ("even if its owning application's process is killed, the
PendingIntent itself will remain usable", `PendingIntent`, SDK 37 source), and a force-stop cancels
it ("the system also cancels all pending intents when the app enters the stopped state",
developer.android.com/about/versions/15/behavior-changes-all); only an update is not covered. And
"5 to about 9 minutes" was one window seen on the test phone, not a promise: counted from the stop
it was 4 to about 9 minutes, and the platform promises only "within one hour of the supplied
trigger time, unless any battery-saving restrictions are in effect". All read 2026-12-01; what
changed as a result is in `0045`.

## Context

A recording can stop with nothing of the app left to notice: the operating system ends the process
and does not restart the service, or an update with the app not in front is not followed by the
broadcast that resumes it (`docs/backlog.md`, "Find why an update sometimes leaves a recording
stopped with the app not in front"). Until the app is next opened, nobody knows; the offer to resume
waits for that.

What the platform offers, read 2026-12-01:

- An inexact alarm allowed while idle needs no permission and goes off in Doze, but the system
  "will not dispatch these alarms more than about every minute", and "when in low-power idle modes
  this duration may be significantly longer, such as 15 minutes" (`AlarmManager.setAndAllowWhileIdle`,
  SDK 37 source).
- An exact alarm needs `SCHEDULE_EXACT_ALARM`, "no longer being pre-granted
  to most newly installed apps" (developer.android.com/about/versions/14/changes/schedule-exact-alarms),
  "unless the app is exempt from battery restrictions" (`setExactAndAllowWhileIdle`, SDK 37 source).
- From the background, an app may start a foreground service when "The user turns off battery
  optimizations for your app" (developer.android.com/develop/background-work/services/fgs/
  restrictions-bg-start), which Main's suggestion asks for (decision `0040`). Otherwise the pages
  give no exemption a watchdog clearly meets, and a tap on a notification is one.
- "By default, all alarms are canceled when a device shuts down" (developer.android.com/develop/
  background-work/services/alarms/schedule). An alarm outlives the app's process being killed, and a
  force-stop cancels it; whether it outlives an update, the pages do not say.

## Decision

The owner's choices, 2026-12-01:

- While a segment is captured, the capture service keeps an inexact alarm allowed while idle 5
  minutes ahead, moving it every minute; any end the service sees cancels it. If it goes off, the
  process that kept moving it is gone. On the test phone the system gave it a window of 3m45s, so
  a stop was noticed 4 to about 9 minutes later awake, later in Doze.
- It acts on every stop but Stop. A stop the app would resume by itself, by the operating system or
  an update, it resumes, and says so, where the app runs unrestricted and has Bluetooth; otherwise,
  and for any other stop, it says "Recording stopped" with why and when, and Resume. A crash, Force
  stop or the task manager is said, never resumed: a crash resumed could crash again, and the rest
  was usually meant.
- An end the capture service sees itself, other than Stop, it says at once, the same way.
- A restart of the device cancels every alarm, so a receiver of the boot broadcast resumes a
  recording the restart stopped, and says so, or says it stopped where there is no Bluetooth: a
  restart, such as a system update installing itself at night, is rarely meant to end a recording.
  The broadcast comes only once the device is unlocked, where recordings are kept, and since
  Android 15 also on first opening the app after a force-stop; a recording counts as stopped by
  the restart only if its last line came before the device started up, within 10 minutes of it.
  Receiving it lets the app start its foreground service ("After the device reboots and receives
  the" `ACTION_BOOT_COMPLETED` intent, developer.android.com/develop/background-work/services/fgs/
  restrictions-bg-start, read 2026-12-01), and Android 15's types a boot receiver may not start do
  not include `connectedDevice` (developer.android.com/about/versions/15/behavior-changes-15).
- The notice has a channel of its own, apart from the running recording's quiet one, so it is
  heard, at the default importance, which Do Not Disturb holds back at night.

## Rejected

**An exact alarm.** Needs a permission a new install does not have, unless the app runs
unrestricted, where `0045` uses one.

**Only saying, never resuming.** Spec 0.3 item 2 has a stop nobody chose resume by itself where it
can; the watchdog keeps to that where the platform lets it.

**Resuming every stop.** A crash resumed every few minutes all night would repeat itself, and a
Force stop or a swipe from the task manager was usually meant.
