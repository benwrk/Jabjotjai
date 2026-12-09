---
number: 0120
title: "The app keeps Android's count of start-ups for each segment, and the battery suggestion and the offer tell a restart by it"
status: Proposed
component: app
area: capture
date: 2026-12-09
---

# 0120 — The app keeps Android's count of start-ups for each segment, and the battery suggestion and the offer tell a restart by it

Amends: `0058`

## Context

Main's suggestion to run unrestricted, and the offer to resume's line about battery optimisation,
follow a stop the operating system made or one of unknown cause, but not one a restart made
(decisions `0040` and `0041`, `docs/spec.md` 0.13 item 3). A restart leaves no record of the process's
exit, so they told it from the stop's ending note and the device's uptime: a note with no `exit`, for
a segment whose last line came before the device last started up, was the restart's
(`EndingNote.batteryMayBeWhy`).

When only Android's system process restarts, every app ends with no exit recorded, as when the device
restarts, but the uptime runs on (an API 37 emulator on 2026-12-05, with `am hang --allow-restart`,
decision `0058`). Resuming tells such a start-up by Android's count of them,
`Settings.Global.BOOT_COUNT`, which that restart moved on, kept beside the segment the app remembers
(`StartUp`, decision `0058`). The suggestion and the offer went on telling it by the uptime, so after
such a restart, whether the recording resumed by itself or was offered, Main said that battery
optimisation may have stopped the app. This was read from the code as `0058` was put together, and
kept in the backlog's "Walk the user through exempting the app from battery management".

What resuming keeps cannot serve them as it is:

- **The count is kept for the remembered segment only**, which a resume replaces as it starts, keeping
  the stopped one beside it only until the new segment's first minute (decision `0111`). The
  suggestion looks at every stop noted since it was last answered, and has nothing to go on for a stop
  that resumed by itself, the commonest kind (decision `0041`).
- **The boot receiver writes over the segment's own count** with the start-up it has acted on, so that
  the boot broadcast that follows a force-stop is told apart (`CaptureRecovery.actedOn`). Once it has
  said a restart's stop, the remembered segment no longer shows that a start-up came between, and the
  offer would read it as none.

The uptime also misreads a stop the other way: one noticed before a later restart of the device, its
last line older than the device's start, is taken for that restart's, so the suggestion does not
follow a stop battery optimisation may have made if the device restarts before Main is opened.

## Decision

- **The app keeps, for each segment it starts, Android's count of start-ups as the segment starts, and
  as its stop is noted**, in a store of its own beside its other preferences (`StartUpCounts`), by the
  segment's id. The capture service reads the count once as a segment starts, for the store and for what
  it remembers of the segment; recovery keeps the second count once the ending note it writes is whole.
  Neither goes in the raw files, and the store is apart from what the app remembers of the running
  segment, so a resume and the boot receiver leave it as it is. Neither a backup nor a device-to-device
  transfer takes it.
- **The suggestion and the offer tell a restart by the two**: a stop noted in a later start-up than the
  one its segment started in came after a start-up, and with no `exit` it is taken for the restart's,
  however many start-ups came since, as the uptime had it.
- **Where the store has no noted count for the segment, the uptime tells, as before**: a segment started
  before this was built, a stop an earlier version noted, a device that gives no count, and an entry
  that has gone.
- **An entry goes once nothing will ask for it**: when Stop or the app itself ends its segment, which is
  never put down to battery optimisation; when its recording goes to the bin; and, once its stop has
  been noted, when the battery suggestion is answered, since it suggests only about stops noted since.
  At most 64 are kept, the oldest going first, so that one nothing removes, as for a start that failed
  before its file was made, cannot pile up.
- **Resuming is unchanged**: `BootAction` goes on telling a start-up by what the app remembers, which
  also says whether the boot receiver has acted on it.

## Rejected

**The count in each segment's header and in its ending note, as raw schema 3.1.** Built first, and
rejected by the owner: the count says nothing about the recording, and it is not even a clean marker of
the monotonic clock's epoch, since it rises on a restart of only the system process while
`elapsedRealtime` runs on. It serves only the app's own battery suggestion, so the app should hold it
itself.

**Telling the suggestion and the offer by what resuming remembers.** It is kept for one segment, and
written over once acted on, as above.

**Keeping every entry for good**, as the app keeps why it ended a segment whose `end` record a full
device kept out (`UnwrittenEnds`, decision `0081`). That grows only with such ends; this would grow with
every segment, for a question that is settled once the stop has been answered.

## Open

Whether resuming should tell a start-up by this store too, in place of the counts kept beside the
remembered segment. It would still need to know which start-ups the boot receiver has acted on.

## Consequences

- `docs/spec.md` 0.13 items 90 and 91. The backlog entry keeps only its other open point, how long
  unused puts an app to sleep.
- A recording restored from the bin, or moved to another device, is told by the uptime again, as one
  made before this was built.

## Evidence

On an API 37 emulator (default image, no Play Store) on 2026-12-09, the app battery-optimised, its
first-run suggestion answered Not now, and a recording started from Main, waiting for a sensor that was
not there. The store held the segment's id with the count 1, as `settings get global boot_count` gave,
and its header, schema 3.0, no count. A minute later `am hang --allow-restart` restarted the system
process: the count went from 1 to 2 while `/proc/uptime` ran on, 196 s before and 295 s after, and
`dumpsys activity exit-info` held no record of the app's exit. The boot receiver logged "resuming ...,
stopped by a restart"; the ending note, in its usual form, had a last line about two minutes after the
device had started, and the store held `1,2` for the segment.

- **With the rule put back to the uptime alone**, Main showed "The app was stopped during a recording
  today at 8:50 PM, which battery optimisation may have caused", above the recording it had resumed by
  itself.
- **The build with this change**, installed over it with its data kept, showed no suggestion for the
  same files and store.

`BatterySuggestionTest`'s tests of the counts failed with the uptime's rule put back, and pass with the
counts. So did `StartUpCountTest`, on Gradle's managed API 37 emulator, at the offer's line about battery
optimisation; its check that recovery keeps the noted count passed either way.
