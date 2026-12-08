---
number: 0071
title: 'The notice that a recording receives nothing comes after a minute, not 5'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0071 — The notice that a recording receives nothing comes after a minute, not 5

Amends: `0052`
Amended by: `0072`, `0078`

## Context

Decision `0052` has the capture service say, heard, that a running recording receives nothing from
its sensor once that has gone on for 5 minutes, the owner's choice of 2026-12-01: both when nothing
has come since the recording started or resumed, and when a recording that had been receiving stops
receiving. The notice reads "Nothing recorded since" a time of day. It is said again only after
another such stretch with nothing, and taken back once a frame arrives or the recording ends.

The delay weighs two things. Until the notice comes, a strap that has slipped off, a sensor that never
woke or the device's Bluetooth turned off goes unsaid, and nothing is recorded meanwhile. A shorter
delay also says dropouts that the sensor comes back from by itself, and takes each back once frames
arrive again.

How long dropouts last, in every recording kept so far, about 45 hours of nights and runs from
2026-11-28 to 2026-12-08, as counted on 2026-12-08: the heart-rate stream dropped out 13 times. Two
lasted over a minute, one in a real recording, 64 s, in `20261129T191645Z-e9b0`, and one in testing,
66 s. None lasted 5 minutes. The notice waits until no stream, heart rate included, has sent anything,
so at a minute it could have been said at most twice in all of them, and in that night's recording
at most once, taken back seconds later.

## Decision

The owner's choice, 2026-12-08:

- **The notice comes after a minute with nothing received**, in place of 5 minutes, in both cases:
  nothing since the recording started or resumed, and nothing since a recording that had been
  receiving stopped.
- **It is said again only after another minute with nothing.**
- **It is not a setting.** Every recording has the same delay.

The rest of decision `0052` stands, as does decision `0061`'s wording of the notice while the device's
Bluetooth is off.

What follows from it:

- **A recording started before the strap is put on**, an order decision `0051` keeps usual, is said if
  the strap takes more than a minute to go on, and taken back once its first frame arrives.
- **A dropout of over a minute that the sensor comes back from is said**, and taken back once frames
  arrive again.

## Evidence

On the test phone on 2026-12-08, with the 5 minutes still in place: Bluetooth was turned off during a
recording at 17:57:22, the notice came at about 18:02:27, and it was taken back once Bluetooth was on
again and frames arrived. So the notice works on a phone as built; the minute has not been seen there
yet.

## Rejected

**Keeping 5 minutes.** It holds back the notice for a dropout of between one and 5 minutes, of which
the recordings kept had two, and in return leaves 4 more minutes unrecorded before a strap that has
slipped off, or Bluetooth turned off, is said.

**A setting for the delay.** The owner chose one delay for every recording. Nothing in the recordings
kept asks for another, and a setting would be one more thing to explain on screen and to test in each
of its states.

**A longer delay before the first frame than after one**, to leave time to put the strap on after
starting. The owner chose one delay for both cases; a start before the strap is on costs one notice,
taken back once the strap goes on.

## Consequences

- The delay is `NothingReceived.SAY_AFTER_NS`. `NothingReceivedTest` writes the minute out rather than
  reading the constant, so that a change to it fails there: with the constant at 5 minutes six of its
  tests failed, and at 59 s three (2026-12-08).
- `scripts/interruptions.sh`, which CI runs, records with no sensor, so the notice now shows in any of
  its segments that runs a minute, as the one waited on for the watchdog's alarm to move does. The
  script looks at the notices' channel only just after a force-stop, a few seconds into a segment.
