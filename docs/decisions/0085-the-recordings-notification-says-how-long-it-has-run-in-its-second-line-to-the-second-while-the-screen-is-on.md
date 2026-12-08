---
number: 0085
title: "The recording's notification says how long it has run in its second line, to the second while the screen is on"
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0085 — The recording's notification says how long it has run in its second line, to the second while the screen is on

## Context

`docs/spec.md` 0.1 item 4 lists the time since the start among what the recording's notification
shows, but 0.3 item 9 set out its two lines without it, and the code left it out: the first line is the
heart rate, the last RR interval and the connection, the second the dropouts, the sensor's battery and
skin contact. Only with the heart rate hidden on the lock screen (0.13 item 2) did the notification say
how long the recording had run, as "Recording for 2h15m" in whole minutes, and only while the device
was locked or its screen off.

The platform has a chronometer for this, and it keeps the notification promotable to a Live Update:
`Notification.hasPromotableCharacteristics` looks at neither it nor `when`, only at the request, being
ongoing, a title, the style, a group summary, custom views and colour (SDK 37 source, `android-37.0`,
read 2026-12-08). But it counts from `when`, and two things seen on the test phone (Galaxy S25, One UI 9)
on 2026-11-27 go against setting `when` to the start: One UI drew the chronometer against the end of
the title, as "HR 72 bpm06:52", and with `when` at the start, One UI's default "Sort notifications: By
time" put every later notification ahead of this one, until its icon fell out of the three the status
bar shows. Both are in `CaptureService`'s comments.

The capture service looks at what the notification should say every second, and posts only when the
words change (`CaptureService.keepNotificationCurrent`). While the screen is off it leaves out the heart
rate and the RR interval, which change at every beat, so as not to post every second all night for
nobody (`NotificationContent.of`).

## Decision

- **The notification's second line says how long the recording has run**, written by the app in the
  duration form of `docs/rules/ui.md`, not drawn by the platform's chronometer. It comes after what most
  needs doing, the space running out and a stream missing, and before the readings: "2h15m08s · Dropouts
  2 · Battery 90% · Contact OK". It runs from the start of the recording's first segment, on the wall
  clock, as Main's card for the running recording counts it.
- **To the second while the device's screen is on**, in the form that keeps the zeros at its end,
  "2h15m00s", so it does not shorten for a second at each whole minute.
- **In whole minutes while the screen is off**, "2h15m", and nothing in the first minute, so it is posted
  at most once a minute, as the lock-screen words were.
- **The lock-screen words follow the same rule**: "Recording for 2h15m08s" while the lock screen shows
  with the screen on, "Recording for 2h15m" while the screen is off.
- **Not while the readings give way** to the recording waiting for its sensor, or to the device's
  Bluetooth being off, as the lock-screen words already did: nothing is being recorded then.

Chosen in building it: the loop waits until just after the length's next whole second, rather than a
plain second after its last look, so that the time its own work takes does not add up to a second the
notification never shows.

## Rejected

**Leaving it out**, and correcting 0.1 item 4.

**The platform's chronometer from the start.** It stays promotable, but it counts from `when`, which
would have to be the start again, against both things seen on the test phone.

**`MetricStyle` with a stopwatch metric, on Android 17 only.** Its start does not depend on `when` and it
stays promotable, but the notification's template changes, which decision `0065` keeps, and nobody has
seen it drawn on One UI.

**Whole minutes with the screen on too**, the backlog's option, one post a minute. With the screen on,
the notification is already posted about once a second, as the heart rate and the last RR interval
change.

## Consequences

- `docs/spec.md` 0.1 item 4, 0.3 item 9 and 0.13 item 2 change, and the spec says that the heart rate
  and the RR interval leave the notification while the screen is off.
- `NotificationContent.of` takes the recording's length, and the backlog's "Decide whether the
  notification shows the time since the start" is done.
- Not yet seen on a device: how One UI draws a second line that changes every second, and whether a
  promoted notification keeps it.
