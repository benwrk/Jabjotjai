---
number: 0045
title: 'The watchdog is exact where allowed, and a resume is said only once it has started'
status: Accepted
component: app
area: capture
date: 2026-12-01
---

# 0045 — The watchdog is exact where allowed, and a resume is said only once it has started

Amends: `0044`

Amended by: `0058`

Corrected: the exact alarm does not let the app start the capture service from the background,
though `setExactAndAllowWhileIdle` says alarms set so "will be allowed to start a foreground service
even if the app is in the background". The app holds neither exact-alarm permission, so its alarm is
exact only through the power-save allowlist, and such an alarm is given no right to start one:
"We grant temporary allow-list to allow-while-idle alarms but without FGS capability. ... Note that
apps that are in either of the power-save allow-lists do not need it" (`AlarmManagerService`, the
binder's `set`, AOSP android16-release and android17-release, read 2026-12-09). Being on the
allowlist, which "The user turns off battery optimizations for your app" exempts (as `0044` cites),
is what allows the start; it is the condition decided below, so what was decided stands.

## Context

An independent review of decision `0044`'s watchdog and restart resume, on 2026-12-01, found facts
`0044` got wrong, corrected there, and faults in what was built, three of them seen on the test
phone the same day:

- A resume the watchdog or the boot receiver made posted "Recording resumed", and the capture
  service, starting, took every stopped notice away, that one with it: after a restart of the test
  phone the recording resumed and no notice was left.
- Resume in a notice could be taken again from an old intent, when the activity was recreated or
  reopened from Recents, and would then resume whatever recording was stopped, a force-stopped one
  among them.
- The restart resumed any recording whose last line came shortly before it, a force-stop or a crash
  included. On the test phone a restart left no record of the process's exit at all.
- An exact alarm, wrongly rejected, goes off "at a nearly precise time in the future, even if
  battery-saving measures are in effect" (developer.android.com/develop/background-work/services/
  alarms/schedule), alarms set so "will be allowed to start a foreground service even if the app is
  in the background" (`AlarmManager.setExactAndAllowWhileIdle`, SDK 37 source), and an app "on the
  device's power-save exemption list" may set them without `SCHEDULE_EXACT_ALARM`
  (`AlarmManager.canScheduleExactAlarms`, same), all read 2026-12-01.
- A force-stop cancels the alarm (developer.android.com/about/versions/15/behavior-changes-all; seen
  on the test phone), so the watchdog cannot say a force-stop, which `0044` had it do.

## Decision

- **The alarm is exact where the app may set one**, which it may once the user let it run
  unrestricted, and inexact otherwise. The watchdog resumes only where the app may: the same
  condition, with Bluetooth.
- **A resume is said by the capture service, once its new segment has started**; a resume the
  operating system refused, or one without Bluetooth, is said as stopped, with Resume.
- **Resume in a notice names the segment whose recording it resumes**, and does nothing for any
  other; it is taken only from the tap itself, not from an intent the activity is recreated with or
  reopened from Recents with. Resume that finds nothing to resume, and dismissing the offer to
  resume, take the notice away.
- **A restart resumes only a recording whose stop left no record of the process's exit**, its last
  line within 10 minutes before the device started up. Any other stop found new after a restart is
  said once, without resuming; one noticed before the restart is not said again.
- **Any end the capture service sees, other than Stop, is said**, a start that failed before its
  segment was made among them.
- **A force-stop is not said.** It cancels the alarm; the offer to resume says it when the app is
  next opened, as before `0044`.
- **The alarm is moved on by the capture loop**, under the same rule as the wake lock: never after
  the segment has started ending.

## Rejected

**Declaring `SCHEDULE_EXACT_ALARM` for every install.** It would add a setting the user has to grant
in "Alarms & reminders", and an app running unrestricted does not need it.
