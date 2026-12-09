---
number: 0074
title: "The app says nothing of whether a resumed recording's beep waits for the app to be opened"
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0074 — The app says nothing of whether a resumed recording's beep waits for the app to be opened

Supersedes: `0067`

Corrected: what the levels mean is documented, full for a foreground service without the while-in-use
capabilities and partial for none at all, and Android's source exempts an app holding
`BLUETOOTH_CONNECT` from the full level, which accounts for the test phone
(developer.android.com/about/versions/17/changes/bg-audio and android17-release source, read
2026-12-09; `docs/observations/the-beep-in-the-background-on-android-17.md`).

## Context

Decision `0067` had the app say, on Android 17 and later, that the beat beep of a recording that
resumed by itself stays silent in the background until the app has been opened: in the hint under
"Keep beeping in the background", and in the notice "Recording resumed" while the beep was on in the
background too. It rested on Android 17's rule for audio played in the background, quoted there, and on
an API 37 emulator, where Android stopped muting the beep's track once the app had been opened
(decision `0056`).

On the test phone (Android 17, One UI 9) on 2026-12-08 the beep played in the background at once after
an update and after a restart, before the app was opened, through the phone's speaker and through
headphones. The beep's track read `mutedState:none` each time (`dumpsys audio`), while the audio service
logged "AudioHardening background playback would be muted … level: full" after the update and after the
restart (`docs/observations/the-0.13-build-on-the-test-phone.md`). What the levels mean is not
documented; mechanism unconfirmed. So the hint and the notice were untrue there.

## Decision

- **The app says nothing about it**, on every version. The hint reads "Go on beeping when the app is
  not on screen, with the screen off too, until the recording stops. Uses more battery.", and the
  notice "Recording resumed" says why and when the recording stopped and that it resumed.
- **The beep itself is unchanged**, as decisions `0009`, `0050` and `0056` have it: the app still
  starts the capture service again whenever it comes on screen during a recording.

The question `0067` left open, whether an update, or the operating system starting the service again,
should post a notice of its own while the beep is wanted in the background, goes with it: such a notice
was to say that the beep waits.

## Rejected

**Keeping the words.** They were untrue on the one phone they were tried on.

**Saying it only where it holds.** It held on Google's emulator image and not on the test phone, and
what the operating system logged there does not say which a device will do (Context).

## Consequences

- `ResumedBeep`, the strings `display_beep_background_hint_resumed` and `stopped_resumed_beep_waits`,
  and `ResumedBeepTest` are gone, as `0067`'s "To undo it" lists. `ResumedNoticeTest`, in place of
  `ResumedBeepWordsTest`, and `DisplaySheetTest` check on a device that the notice and the hint say
  nothing of it.
- `docs/spec.md` 0.13 item 53 is replaced by item 56.
- On a device that does mute the beep until the app is opened, someone who sleeps with the beep in
  their headphones hears silence after a resume with no word why, the case `0067` was written for.
