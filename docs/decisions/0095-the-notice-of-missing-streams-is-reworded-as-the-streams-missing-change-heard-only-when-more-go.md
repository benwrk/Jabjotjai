---
number: 0095
title: 'The notice of missing streams is re-worded as the streams missing change, heard only when more go'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0095 — The notice of missing streams is re-worded as the streams missing change, heard only when more go

Amends: `0072`, `0078`

## Context

Decisions `0072` and `0078` say one heard notice at a time, on the channel of the notices that a
recording stopped: that nothing is received, that the sensor reports no skin contact, or that some
streams send nothing, whichever cause began first. Once posted, it kept its words until no cause held
(`NothingReceived`, which said it once and then only took it back).

Its words name the streams. "No ECG since 18:55" says over "Still recording motion and heart rate.
Check the sensor, or stop the recording." Kept as they were, they went false as soon as the streams
missing changed:

- ECG missing and then heart rate too: the notice still said heart rate was being recorded, and nothing
  was heard of the second loss.
- Nothing received, and then ECG back while heart rate stays missing: the notice still said nothing
  was recorded, and once ECG alone was back both its lines were false.
- A notice the user swiped away left it marked as said, so a later loss of every stream was never
  said at all until each stream had come back first.

`0078` left its words to judge on the test phone. A word that has stopped being true is not a matter of
judgement.

## Decision

- **The notice is re-worded whenever the set of streams missing changes**: a stream gone or a stream
  back. Nothing received counts as every stream missing, and no skin contact as none, so a stream
  missing once contact is back is a change too. The cause that began first is still the one said, so
  the strap off and then the connection lost still stays "No skin contact since …", with the same
  thing to do (`0072`).
- **Re-worded silently while a change only takes streams away**: posted again with
  `setOnlyAlertOnce`, which plays its sound "if the notification is not already showing" and not
  otherwise (`Notification.Builder.setOnlyAlertOnce`, SDK 37 source, read 2026-12-08). Since it would
  then be heard, one that is no longer showing, as after the user swiped it away, is not brought back
  for less being lost.
- **Heard again when a change adds a stream**, whatever else it takes away, as more is being lost: one
  still showing is posted again without `setOnlyAlertOnce`, so it is heard as an update, and one the
  user swiped away comes back, heard.

What follows from it, chosen in building it:

- **Whether the sensor is connected, and whether Bluetooth is on, still keep the words they were
  posted with** while nothing is received, as `docs/backlog.md` records: they are not streams, and
  saying them again in place is left to that entry.
- **Its time follows the words.** "Since" is when the streams now named were last all received, as
  `0078` dates them, so a stream back moves it earlier and one gone moves it later.

## Rejected

**Keeping the words until no cause holds**, as `0072` and `0078` built it. They were false for as long
as the change lasted, which can be the rest of the night.

**Re-wording every change heard.** A stream coming back is good news, and a notice that sounds for it
in the night would be learned to be ignored, as would the next one, which matters.

**Re-wording every change silently.** A second stream lost is a new loss; posted silently, it would be
seen only by someone already looking.

**Bringing back a swiped notice silently**, with `setSilent`. It was dismissed, and less is missing
than when it was; it comes back once more is.

## Consequences

- `docs/spec.md` 0.13 gains the item this adds, and marks items 55 and 59, whose notice kept its words
  until none held.
- `NothingReceived` keeps what it said, the streams it named, and says whether a step is to be heard.
