---
number: 0044
title: 'A watchdog alarm notices a recording stopped with nothing of the app running'
status: Accepted
component: app
area: capture
date: 2026-12-01
---

# 0044 — A watchdog alarm notices a recording stopped with nothing of the app running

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
- An exact alarm is no quicker in Doze, and needs `SCHEDULE_EXACT_ALARM`, "no longer being pre-granted
  to most newly installed apps" (developer.android.com/about/versions/14/changes/schedule-exact-alarms),
  "unless the app is exempt from battery restrictions" (`setExactAndAllowWhileIdle`, SDK 37 source).
- From the background, an app may start a foreground service when "The user turns off battery
  optimizations for your app" (developer.android.com/develop/background-work/services/fgs/
  restrictions-bg-start), which Main's suggestion asks for (decision `0040`). Otherwise the pages
  give no exemption a watchdog clearly meets, and a tap on a notification is one.
- "By default, all alarms are canceled when a device shuts down" (developer.android.com/develop/
  background-work/services/alarms/schedule). Whether an alarm outlives the app's process being
  killed, an update or a force-stop, the pages do not say.

## Decision

The owner's choices, 2026-12-01:

- While a segment is captured, the capture service keeps an inexact alarm allowed while idle 5
  minutes ahead, moving it every minute; any end the service sees cancels it. If it goes off, the
  process that kept moving it is gone. On the test phone the system gave it a window of 3m45s, so
  a stop is noticed 5 to about 9 minutes later awake, later in Doze.
- It acts on every stop but Stop. A stop the app would resume by itself, by the operating system or
  an update, it resumes, and says so, where the app runs unrestricted and has Bluetooth; otherwise,
  and for any other stop, it says "Recording stopped" with why and when, and Resume. A crash, Force
  stop or the task manager is said, never resumed: a crash resumed could crash again, and the rest
  was usually meant.
- An end the capture service sees itself, other than Stop, it says at once, the same way.
- The notice has a channel of its own, apart from the running recording's quiet one, so it is
  heard.

## Rejected

**An exact alarm.** No quicker in Doze, and it needs a permission a new install does not have.

**Only saying, never resuming.** Spec 0.3 item 2 has a stop nobody chose resume by itself where it
can; the watchdog keeps to that where the platform lets it.

**Resuming every stop.** A crash resumed every few minutes all night would repeat itself, and a
Force stop or a swipe from the task manager was usually meant.
