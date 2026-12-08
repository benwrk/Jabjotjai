---
number: 0096
title: 'The beep follows the past on the screen in front, the viewer''s too, and the live beep waits while one is'
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0096 — The beep follows the past on the screen in front, the viewer's too, and the live beep waits while one is

## Context

The beat beep was the capture service's: one track (`BeatBeeper`, written by `beepAtBeats`), opened
while a recording ran and the beep was wanted, which sounded the running recording's beats as its
reader read them (`docs/spec.md` 0.7, 0.12 item 12). The running recording's monitor, in the past,
handed it the beats it played instead, moved onto the real clock at the playing speed, up to 2× and
none while paused or faster (0.2 item 3, `replayBeatsOnRealClock`). With the beep set to go on in the
background, that past went on being played and heard behind Main and with the app left (0.13 item
22's one exception).

The viewer of a finished recording (0.8 item 11) did not beep: the track lived in the capture service,
which runs only while a recording does; and while one did, with the beep set to go on in the
background, its live beats went on under the viewer, the past on the screen and the beep from now.

## Decision

- **The viewer beeps as the running recording's past does**: the beats it plays, up to 2×, silent
  while paused or faster, at the same setting and the same slider, which its playback bar now has, as
  do the volume keys while it shows. Only while it is on screen: never in the background.
- **While a screen showing the past is in front, the live recording's beep is silent**: the viewer, or
  the running recording's monitor in REPLAY, playing or paused, at any speed. It comes back on going
  live or on leaving that screen, behind another page of the app or with the app left, under its own
  rules: on the running recording's monitor, or anywhere with the beep set to go on in the background.
- **So the past is heard only while its screen is in front.** The running recording's past is no
  longer played behind Main or in the background for the beep, and nothing is read for the monitor
  while it is not on screen, with no exception (0.13 item 22).
- **One beep for the whole app** (`BeatBeep`): one track, opened while anything is to be heard and
  closed otherwise, as decision `0050` keeps it, that sounds the past on the screen in front where
  there is one, and otherwise the running recording. It lives in the process rather than in the
  capture service, so that it beeps for the viewer with nothing recording. The capture service keeps
  the process, and what it plays in the background, as before: Android 17's rule is the app's, unless
  "it runs a foreground service" started by the user or on screen
  (developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-05), and the track was never
  bound to the service as a component.

What follows from it, chosen in building it:

- **Each screen says what past it shows, under its own key.** Two pages can be composed at once while
  one gives way to another (decision `0055`); the newest to show a past is the one heard, and each
  takes its own back as it leaves.
- **The beep's warning, that it cannot play, shows on the viewer too**, as it now beeps there.

## Rejected

**A second track for the viewer**, opened by its view model. Two tracks would play at once wherever a
recording ran, each kept going through the silence between beeps (`0050`), and the live one would have
had to be silenced from outside all the same.

**Keeping the running recording's past heard in the background.** A past heard behind Main, or with
the app left, is a past nobody is looking at, which an ear takes for now. The past is heard while it is
seen.

**Silencing the live beep only while the past plays.** Paused, a screen that shows the past is still
not now, and a beep from now under it would be taken for the moment shown.

## Consequences

- `docs/spec.md` 0.13 gains the item this adds, and marks 0.8 item 11 and 0.13 item 22.
- `Capture` no longer carries the replay's beats nor the beep's error, which `BeatBeep` holds; the
  capture service no longer beeps.

## Open

- Heard on no device yet: in tests, the rules that choose what is heard; on the test phone, nothing.
