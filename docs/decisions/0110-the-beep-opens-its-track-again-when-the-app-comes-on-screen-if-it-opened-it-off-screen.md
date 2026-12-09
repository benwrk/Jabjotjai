---
number: 0110
title: 'The beep opens its track again when the app comes on screen, if it opened it off screen'
status: Proposed
component: app
area: capture
date: 2026-12-09
---

# 0110 — The beep opens its track again when the app comes on screen, if it opened it off screen

Amends: `0056`

Proposed, not accepted: written by an agent from the backlog's "Keep the beat beep heard in the
background as Android tightens it", with the change on its branch.

## Context

Android 17 silences what an app targeting it plays in the background unless its foreground service
has the while-in-use capabilities, which a service started in the background does not
(developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-09). Decision `0056` has the
app start its capture service again whenever it comes on screen during a recording, so a recording
that resumed by itself, after an update, a restart or the operating system ending the app, beeps in
the background from then on.

On Google's API 37.0 emulator image (`CE2A.260420.051.A3`) on 2026-12-09 that held after an update,
but not after a restart: the service gained the capabilities as the app came on screen, and the beep's
track, opened in the background, stayed silenced on screen and after, through two restarts and a cold
boot (`docs/observations/the-beep-in-the-background-on-android-17.md`). A track opened again with the
app on screen played, and went on playing once the app was left. Android's source explains it: the
audio server decides as a track starts, and is told of a later change only if the app has started that
app op since the device started (same file). Before the update a track had played on screen since the
device started; after a restart none had.

The API 37.2 image (`CP41.260831.015`) and Android's released source exempt an app holding
`BLUETOOTH_CONNECT`, as this one does while recording, from the while-in-use rule, leaving it needing
only a foreground service, and there the beep was never silenced (same file). So the case is the API 37.0 image's, and any later Android that drops
the exemption.

## Decision

- **The beep's track is opened again when the app comes on screen, if it was opened while the app was
  not**, once: `trackOpenings`, from the beep being wanted and `Capture.appVisible`, which the activity
  sets while it is started. A track opened on screen is never opened again for this.
- **Nothing else changes.** The service is still started again on coming on screen (`0056`), and the
  beep is as decisions `0009`, `0050` and `0096` have it.

## Rejected

**Leaving it.** On an image that enforces the rule, someone who opens the app after a restart to get
the beep back hears nothing, with the app showing it on, until they turn the beep off and on.

**Opening the track again every time the app comes on screen.** Each opening closes the playing track
and starts another, a gap in the beep (80 ms on the API 37.0 image, up to the 500 ms `BeatBeeper.close`
waits for its writer), and a track opened on screen is never silenced this way.

**Opening it again only on Android 17 and later.** Before Android 17 there is no such rule, so there
the one opening after a resume in the background gains nothing; but it costs only that gap, once, and a
branch by version would be one more thing to test.

**Asking Android whether the track is silenced.** `AudioPlaybackConfiguration.getMutedBy` is a system
API that needs `MODIFY_AUDIO_ROUTING` (android17-release source, read 2026-12-09), so the app cannot
read its own track's state.

## Consequences

- After a resume in the background, the first opening of the app costs that gap in the beep, on every
  version, whether the track was silenced or not.
- `TrackOpeningsTest` checks when a track is opened again; the silencing itself is seen only on a device
  or an emulator that enforces the rule, after a restart.
- On the API 37.0 image with the change, after a restart: silenced before the app was opened, as the
  documentation says it will be; opened, "opening the beep's track again, now that the app is on screen",
  and the new track unsilenced on screen, after Home and with the screen off (same file).

## Open

**Whether to say anything** while a resume in the background leaves the beep silenced until the app is
opened, as decision `0067` once did and `0074` undid: on the test phone and the API 37.2 image it is not
silenced at all.
