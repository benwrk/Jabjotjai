---
number: 0097
title: 'The recording''s notification has Mute beep or Unmute beep beside Stop, doing what it says'
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0097 — The recording's notification has Mute beep or Unmute beep beside Stop, doing what it says

Corrected: this entry both rejected offering Unmute beep only while the beep would be heard and left
that open, under Open. It was rejected for what was built, which offers Unmute beep whenever the beep
is off, as the monitor's speaker unmutes it; whether to offer it only where it would be heard stays
open, to judge on the test phone.

## Context

The beat beep is switched on and off by the speaker on the monitor's playback bar, and set to go on
in the background in the cog menu (`docs/spec.md` 0.7, 0.13 item 56). Heard in the background, as
during a run with the phone in a pocket or at night, it could be silenced only by opening the app,
going to the monitor and tapping the speaker, or by turning the media volume down, which silences
everything else too.

The recording's notification has one action, Stop, which opens the app to ask first, so that a stray
tap in the shade cannot end a recording. It asks to be a Live Update
(`Notification.Builder.setRequestPromotedOngoing`); what makes it promotable is its request, being
ongoing, a title, no style or one of big text, call, metric and progress, no group summary, no custom
view and no colour asked for, and it "does not factor in other criteria such user preferences for the
app or channel" (`Notification.hasPromotableCharacteristics` and `hasPromotableStyle`, SDK 37 source,
read 2026-12-08). Actions are not among them.

## Decision

- **Beside Stop, the notification has Mute beep while the beep is on and Unmute beep while it is off.**
  It sets the same setting as the monitor's speaker, with the same rule: unmuting a volume left near
  nothing brings it back to full, so that it is heard.
- **It does what its label says**, not "toggle": a tap on a notification posted just before the beep
  was changed elsewhere sets what the tap read, never the opposite.
- **It acts at once, without opening the app**, unlike Stop: muting and unmuting can be undone at
  once, and nothing is lost by a stray tap.
- **The notification is posted again as soon as the setting changes**, from the notification or from
  the monitor, without a sound, as every update of it is (`setOnlyAlertOnce`, on its silent channel),
  so its label follows within a moment rather than at the next second's look.

Chosen in building it: a broadcast to a receiver of the app's own, not exported, rather than a start
of the capture service, so that nothing about starting a service from the background is involved.

## Rejected

**A toggle**, one action whatever the state. Its label could not say what a tap will do once the state
had changed since the notification was posted.

**Opening the app**, as Stop does. Stop asks first because it ends a recording; muting ends nothing.

**Showing it only while the beep would be heard**, for now: with the beep off, the monitor's speaker
unmutes it whether or not anything is heard at that moment, and the notification's does the same.
Whether to after all is open, below.

## Evidence

On Gradle's managed API 37 emulator (AOSP image) on 2026-12-08, the notification as posted with Stop
and Mute beep, or Unmute beep, carried `FLAG_PROMOTED_ONGOING`, which the system sets and "the posting
app" can read (`Notification.FLAG_PROMOTED_ONGOING`, SDK 37 source):
`RecordingWithFakeSensorTest.theNotificationCanBeALiveUpdate` now asks for it. Not yet seen on the
test phone, where One UI decides as well.

## Consequences

- `docs/spec.md` 0.13 gains the item this adds.
- `DisplaySettings.withBeep` holds the rule for both the speaker and the notification.

## Open

- Unmute beep from the notification, with the beep not set to go on in the background and the
  monitor not on screen, is heard only once the monitor is opened. Whether the notification should say
  so, or offer Unmute only where it would be heard, is to judge on the test phone.
