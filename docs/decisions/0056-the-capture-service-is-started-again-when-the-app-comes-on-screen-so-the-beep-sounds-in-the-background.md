---
number: 0056
title: 'The capture service is started again when the app comes on screen, so the beep sounds in the background'
status: Accepted
component: app
area: capture
date: 2026-12-05
---

# 0056 — The capture service is started again when the app comes on screen, so the beep sounds in the background

Amended by: `0110`

## Context

Android 17 silences what an app plays in the background, with no error to the app, unless the app
runs a foreground service, and for an app targeting Android 17 one with while-in-use capabilities:
"A foreground service is granted WIU capabilities if it is started in response to a user-initated
operation or while the app is visible to the user"
(developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-05).

The capture service of a recording started or resumed from the app has them, whatever the service's
type, so its beep sounds in the background. One that resumed by itself, after an update, a restart
of the device or the operating system ending the app, was started in the background and does not.
Its beep was silent in the background until the recording ended, however often the app was opened.

## Decision

- **Whenever the app comes on screen during a recording, it starts the capture service again**
  (`Capture.appOnScreen`). The service does nothing with the start, but Android looks again at where
  the app is, and grants the capabilities from then on.
- **That start resumes a recording as Android's own re-creating of the service does**, if the
  process is killed before taking it: Android then delivers it in place of the null intent the
  resume relies on (decision `0013`).
- A recording that resumed by itself still beeps in the background only once the app has been
  opened. The beep's sound is otherwise as decisions `0009` and `0050` have it.

## Rejected

**A `mediaPlayback` service with a media session**, which the same page recommends for background
playback. The beep would appear as media playing, which decision `0009` rules out, and a service
started in the background would be silenced all the same.

**Playing the beep as an alarm.** The requirement "is waived if the app has been granted the exact
alarm permission, and it is making changes to audio streams that have the `USAGE_ALARM` attribute"
(same page), so it would sound without the app being opened. It would follow the alarm volume, not
the media volume as decision `0009` has it, and need a permission the app does not ask for.

**Calling `startForeground` again from the service** once the app is on screen. The platform's source
looks at the app anew there too, but the call can throw, in the process that is recording, and can
put back a notification being taken down.

## Evidence

On an API 37 emulator (Google's image, 17/CE2A.260420.051.A2), 2026-12-05, with the sensor absent and
the beep on in the background, so its track was playing silence; `dumpsys audio` gives a player's
`mutedState`, and `dumpsys activity services` whether the service has the capabilities.

- **Before the change.** Resumed from Main, then left with Home, and with the screen off:
  `mutedState:none`. After an update had resumed it in the background, and after its process was
  killed and Android re-created the service: `mutedState:opControlAudio`, and the log said
  `AudioHardening background playback muted for com.benwrk.jabjotjai`, `level: full`. Opening the app
  unmuted it, and leaving muted it again.
- **With the change.** Muted after the update as before; unmuted when the app was opened, and still
  unmuted 20 s after leaving it and with the screen off, `dumpsys activity services` now giving
  `PROC_STATE_TOP` as why the service has the capabilities.
- That starting a running service again counts is not documented. `ActiveServices.startServiceLocked`
  decides anew at each start, in `setFgsRestrictionLocked`, while the capabilities are denied
  (android17-release source, read 2026-12-05).
- The same source gives any type of foreground service the audio capability for now, with a note to
  revisit it "when it can be limited to specific FGS types" (`OomAdjusterImpl`). If a later Android
  does, this service's type, `connectedDevice`, may no longer be enough.
- **Killed before taking the extra start**: with the app's process suspended, that start sent as the
  app's own user and the process then killed, Android delivered the start to the new process, and the
  recording resumed. Killed with no start on its way, it resumed as before the change. An
  instrumented test (`RecordingWithFakeSensorTest`) checks that the start, reaching a capture service
  that is not running, resumes a recording the operating system stopped; the kill itself is not
  tested.

Not tried: the test phone, with a sound to hear; and a restart of the device, though the page says of
audio from a service started at boot that "it will be suppressed".
