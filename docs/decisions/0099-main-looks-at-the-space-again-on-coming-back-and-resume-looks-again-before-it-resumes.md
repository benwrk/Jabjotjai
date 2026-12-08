---
number: 0099
title: 'Main looks at the space again on coming back, and Resume looks again before it resumes'
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0099 — Main looks at the space again on coming back, and Resume looks again before it resumes

Amends: `0081`

## Context

Decision `0081` has the offer to resume wait for space: while the device holds less than about an hour
of recording, its Resume is unavailable and says why. Main looked at the space when it was composed, as
the list was read again, and on coming back from the operating system's screen for freeing space.

A review found two faults in that:

- **Space freed anywhere else was not seen.** Nothing looked again when the app came back to the
  front, so after space was freed in another app, Resume stayed unavailable as too full until the list
  was read again, the app's own button to free space was used, or the offer was dismissed. The card
  that the last recording could not be checked, for a device too full even to note how it ended, stayed
  too, where coming back from the app's own button brings the offer.
- **Resume went by a look the tap could come before.** Until the first look answers, which takes a call
  into the operating system, the space is not known, and Resume shows as available, so a tap then on a
  full device resumed. Main is composed afresh each time it is opened, from the monitor among others.

## Decision

- **Main looks at the space again each time it comes back to the front**, from any app or screen, as
  it looks again at whether notifications are off. Where the last recording could not be checked, it
  looks for it again too, so space freed anywhere brings the offer to resume it. The app's own button
  to free space needs nothing of its own now: coming back from it is coming back to the front.
- **A tap on Resume looks at the space again before it resumes**, as the notice's Resume already did.
  On a device too full to resume in, it says so, as the unavailable Resume does, and the offer then
  shows it. Resume is still drawn by the last look, and as available until the first answers.

## Rejected

**Resume unavailable until the first look answers.** It would turn grey for a moment and back each time
Main opened with the offer on it, and its tap would need a reason of its own, though the look takes
only a moment. Looking again on the tap gives the same safety without either.

**Holding back the offer, and New recording with it, until the first look answers.** Everything under
them would jump down a moment after Main opened.

**Reading the list again on every return to the front.** It reads every recording's first and last
lines; only the space and the recording that could not be checked can have changed while the app was
away.

## Consequences

- `docs/spec.md` 0.13 item 64 says so.
- Space used up while Main stays on screen is still not seen until something looks again; a tap on
  Resume then finds it, and says so rather than resuming.
- `SpaceLeftTest` checks the look on coming back on an API 37 emulator, and `ResumeIfRoomTest` that a
  tap before the first look answers does not resume on a full device.
