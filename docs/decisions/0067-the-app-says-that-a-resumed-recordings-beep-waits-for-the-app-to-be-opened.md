---
number: 0067
title: "The app says that a resumed recording's beep waits for the app to be opened"
status: Superseded
component: app
area: ui
date: 2026-12-05
---

# 0067 — The app says that a resumed recording's beep waits for the app to be opened

Superseded by: `0074`

## Context

"Starting in Android 17, the audio framework enforces restrictions on background audio interactions".
An app that targets it, as this one does, "must be running a foreground service that has while-in-use
(WIU) capabilities", which a service has "if it is started in response to a user-initated operation or
while the app is visible to the user"; otherwise playback "fail[s] silently"
(developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-05). Before Android 17 there is
no such rule.

A recording that resumed by itself, after an update, after the operating system ended the app, by the
watchdog or after a restart of the device, had its capture service started in the background. Since
decision `0056` the app starts the service again whenever it comes on screen, so the beep sounds in the
background from then on, but not before (`docs/spec.md` 0.13 item 16). Nothing said so. The setting's
hint said the beep goes on "until the recording stops".

Where the user would look:

- **The setting**, "Keep beeping in the background", in the cog menu, whose hint says what it does.
- **The notice "Recording resumed"**, posted when the watchdog or a restart of the device resumes a
  recording (decision `0045`). An update, and the operating system starting the service again, resume
  a recording with no notice.

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

On Android 17 and later only:

- **The setting's hint says it**: "After a recording resumes by itself, its beep stays silent until the
  app has been opened."
- **The notice "Recording resumed" says it, while the user has the beep on and kept going in the
  background**: "Its beep stays silent until the app has been opened." With the beep off, or only on
  while the monitor shows, opening the app is needed anyway, and the notice says nothing of it.

The beep itself is unchanged, as decisions `0009`, `0050` and `0056` have it.

## Left to the owner

**Whether an update, or the operating system starting the service again, posts a notice of its own**
while the beep is wanted in the background. Neither posts one today, and a new notice would be heard,
on the channel of the notices that a recording stopped.

## Rejected

**Leaving it as it is.** The hint promises what does not happen, and someone who sleeps with the beep in
their headphones hears silence with no word why.

**Playing the beep as an alarm**, which Android exempts when the app holds the exact-alarm permission
(same page). It would follow the alarm volume, not the media volume, and need a permission the app does
not ask for, which decisions `0009` and `0056` rule out.

**Saying it on every version.** The rule starts with Android 17, so before it the words would be
untrue.

## Not known

Whether a recording that resumed after a restart of the device beeps in the background once the app has
been opened. The page says that audio from a foreground service started at boot "will be suppressed", and
decision `0056` saw the extra start help only after an update and after the operating system ended the
app, on an emulator. The words assume it does, as `docs/spec.md` 0.1 item 2 does.

## To undo it

Take out `ResumedBeep`, the hint's second sentence (`display_beep_background_hint_resumed`) and the
notice's (`stopped_resumed_beep_waits`), and the tests that check them.
