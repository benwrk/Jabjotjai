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

## Whether the app can tell its track is silenced

It cannot, on any API level up to 37.2:

- The state Android keeps, `AudioPlaybackConfiguration.isMuted` and `getMutedBy`, is a system API that
  needs `MODIFY_AUDIO_ROUTING` (android17-release source, read 2026-12-09). The class's public methods
  are `describeContents`, `equals`, `getAudioAttributes`, `getAudioDeviceInfo` (deprecated in 36),
  `hashCode`, `toString` and `writeToParcel`
  (developer.android.com/reference/android/media/AudioPlaybackConfiguration, last updated 2026-12-04,
  read 2026-12-09). What `AudioManager.getActivePlaybackConfigurations` and an
  `AudioPlaybackCallback` give an app without that permission is a copy with neither the player's app
  nor its muted state (`anonymizedCopy`, "mutedState 0", same source), so its `toString` does not say
  either, and nothing documents what `toString` says.
- The API difference reports from 36 to 37 (generated 2026-03-25), 37 to 37.1 and 37.1 to 37.2
  (generated 2026-08-28) add nothing on muting to `AudioTrack`, `AudioManager` or
  `AudioPlaybackConfiguration` (developer.android.com/sdk/api_diff/37/changes and the 37.1 and 37.2
  reports, read 2026-12-09).
- Android 17's page says that playback "fail[s] silently without throwing an exception or providing a
  failure message", and to look in `dumpsys audio` or logcat; only its test switch `cmd audio
  set-enable-hardening throw` makes a write return an error
  (developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-09).

## Decision

- **The beep moves onto a new track when the app comes on screen, if its track was opened while the app
  was not**, once: `trackOpenings`, from the beep being wanted and `Capture.appVisible`, which the activity
  sets while it is started. A track opened on screen is never replaced. Silenced or not, as the app cannot
  tell.
- **The move cuts off nothing and leaves no gap** (`BeepWriter`, `BeatBeeper.renew`):
  - the new track is opened on a thread of its own while the old one plays on, as opening waits on the
    audio server;
  - it is filled with the hum alone (decision `0106`) "until the write() method returns a short transfer
    count", which "allows play() to start immediately" (`AudioTrack.play`,
    developer.android.com/reference/android/media/AudioTrack, read 2026-12-09), started, and kept full
    after each chunk written to the old one, so it is already playing;
  - the stream moves onto it at the first chunk boundary with no tone part-way through, so each tone is
    written whole to one track;
  - the old track is stopped, which in streaming mode stops "after the last buffer that was written has
    been played" (`AudioTrack.stop`, same page), and released once one chunk more than the new one held
    has been written, by when what it held has played.
- **On each track the hum starts where it is zero and runs on unbroken**, through what fills it, the
  stream's chunks and the move, so that no track steps, which would click: each write takes the hum on
  from where the track's last sample left it, and before the stream's first chunk on a track, the hum
  alone is written on to where that chunk starts in the hum, if the track is not there already. Every
  10 ms chunk is half a period of the hum and starts where it is zero, so the old track also ends on a
  zero.
- **A new track's hum starts in step with the old one's, where the new track allows**: where, once it
  holds as much as it says it holds ahead (its buffer size in frames), its last sample is the hum of the
  stream's last sample written, or the nearest zero of the hum before that.
  - In step, where the new track holds what it says and starts playing as soon as it is started, what is
    written across the move is, sample for sample, what one track would have been given; each beep
    sounds when it would have; and while both tracks play, the hum is heard twice over, in step, 6 dB
    up, -54 dBFS, for about as long as the old track holds, 60 ms.
  - Out of step, where the audio server starts the new track later or it holds other than it says, the
    writing thread waits at the move, for the track to start and for the hum written on, up to one
    period of it, 20 ms. A beep asked for meanwhile sounds later by up to that wait, and the beeps after
    it when they would have. While both tracks play, their hums add out of step, anywhere from doubling
    to cancelling; where they cancel, what is heard between beeps is near digital silence, which
    decision `0106` keeps from the beep, for as long as both play.
- **The first track is filled and started the same way**, in place of starting it empty, its hum
  starting where, full, it runs on into the stream's first chunk.
- **Nothing else changes.** The service is still started again on coming on screen (`0056`), and the
  beep is as decisions `0009`, `0050`, `0096` and `0106` have it.

## Rejected

**Leaving it.** On an image that enforces the rule, someone who opens the app after a restart to get
the beep back hears nothing, with the app showing it on, until they turn the beep off and on.

**Closing the track and opening another**, as this decision first had it: a gap in the beep, about 80 ms
between the request and the new track's first write on the API 37.0 image, and up to the 500 ms
`BeatBeeper.close` waits for its writer; a beep due then was lost.

**Moving only when the track is silenced.** The app cannot tell (above). Reading the muted state from
`AudioPlaybackConfiguration.toString` would rest on what is not documented and, by the source, is not
given to the app anyway.

**Moving every time the app comes on screen.** A track opened on screen is never silenced this way, and
each move is one more chance of something heard.

**Moving only on Android 17 and later.** Before Android 17 there is no such rule, so the one move after a
resume in the background gains nothing there; but it changes nothing heard either, and a branch by
version would be one more thing to test.

**Moving at the moment the new track is ready**, rather than between beeps. On the clock of chunks
`BeepWriterTest` plays out, a tone split across the two tracks is heard the same; on a device the two
tracks are mixed separately, and whether a tone split between them joins without a click is not known.

**Filling the new track with the constant of two steps** this decision first had, the keep-alive
decision `0106` has since replaced with the hum: the new track would play something other than what
the beep's track plays, and step by two where the stream's hum meets it.

**Filling the new track with digital silence**, and letting the stream's chunk start it where the hum
is zero. While both tracks played, what is heard would be the old track's alone, never the hum doubled
or cancelled, and however late the new track started, no hum would be written on. But the new track
would play digital silence for as long as it filled, which `0106` keeps the beep's track from, for a
reason it does not know: whether the old track's hum beside it does as well is not known either.

**Writing the stream's chunk straight after the fill, out of step**, rather than writing the hum on to
meet it: the new track's hum would jump there by as much as the hum written on would have taken, a
step of up to 33 steps where it lands near the hum's peak.

## Consequences

- After a resume in the background, the first opening of the app opens a second track for a moment,
  playing the hum beside the old one's until the old one has played out: in step, the hum twice as loud;
  out of step, anywhere from that to near silence.
- `TrackOpeningsTest` checks when the beep moves. `BeepWriterTest` plays the move out sample by sample,
  with the new track handed over at each of 40 ticks around five beeps (two overlapping, one asked for
  as the one before ends, each ending on a chunk boundary), on a new track in step and on five out of
  step (starting one or two ticks late, holding a sample less or three more than it says, saying it
  holds a sample more). In step, the stream's chunks across both tracks are, sample for sample, those
  one track gets, nothing is written on, and what is heard is what one track plays with the new track's
  hum added in step. On every track the hum starts at a zero and runs on unbroken; something plays at
  every sample; each tone is written whole to one track; and out of step, only a beep asked for as the
  stream moves sounds later, by no more than the late start and a period of the hum. Broken on purpose,
  one way at a time, each failed tests: the fill starting the hum again at each write (3 of 8), no hum
  written on to meet the stream (1), the new track's hum started where the stream is rather than where
  it is in step once full (2), moving part-way through a tone (2), releasing the old track at the move
  (7), filling with the constant of two steps (2), and not keeping the new track full (7).
- On the API 37.0 image after a restart, with the new track filled with the constant of two steps before
  `0106`'s hum (`docs/observations/the-beep-in-the-background-on-android-17.md`): silenced before the app
  was opened; opened, the new track playing 29 ms after it was asked for, the old one stopped 5 ms later
  and removed by the audio server 0.18 s after that with no frames left to play, no underrun on either,
  and the new one unsilenced on screen, after Home and with the screen off. Beeps themselves were not
  heard there, with no sensor.

## Open

**Whether to say anything** while a resume in the background leaves the beep silenced until the app is
opened, as decision `0067` once did and `0074` undid: on the test phone and the API 37.2 image it is not
silenced at all.
