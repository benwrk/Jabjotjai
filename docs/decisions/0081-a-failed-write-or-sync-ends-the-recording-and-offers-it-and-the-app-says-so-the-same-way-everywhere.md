---
number: 0081
title: 'A failed write or sync ends the recording and offers it, and the app says so the same way everywhere'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0081 — A failed write or sync ends the recording and offers it, and the app says so the same way everywhere

Amended by: `0099`

Resolved by: `0140`, the second question under Open

## Context

A write or a sync of the raw file that fails ends the recording with the `end` reason `error`. It stays
remembered and is offered on Main and in its notice, and never resumes by itself (`docs/spec.md` 0.13
item 13, decision `0058`). The backlog asked whether it should, and listed three options: as now; keep
trying in the same file for a while, then end it; or end the segment and start one that continues it,
after a pause that grows.

It also recorded two faults that hold whichever is chosen:

- **A full device can keep the `end` record out of the file too.** The app then writes an ending note
  beside it, as for a segment it did not end, holding how the process ended later, if it did. The
  recording's row, read from the files, said "Stopped unexpectedly (cause unknown)", while the offer and
  the notice, read from what the app remembered, said that an error ended it. Such a note could also
  have Main suggest battery optimisation as the cause.
- **While the device is still full, the notice's Resume only dismissed it.** Recovery could not write the
  note, so it could not tell how the recording ended, and Main found nothing to resume.

## Decision

- **As now: a failed write or sync ends the recording, which is offered and never resumed by itself.** A
  full storage would fill again at once, so resuming by itself, or trying on in the same file, would end
  as the first did.
- **The app keeps its own reason for every segment whose `end` record it could not write**, by the
  segment's id, in its private preferences beside what it remembers of the running segment, and keeps it
  for good. The recording's row, the bin and its page read it before the ending note, as they read an
  `end` record: "Stopped unexpectedly (an error)", as the offer and the notice say it.
- **Resume waits for space while the device holds less than about an hour of recording**, when Main's
  warning says "less than 1h": the offer says "This device is too full to resume it. Free up space
  first.", and its Resume is shown unavailable, saying the same when tapped. The notice's Resume then
  opens Main, starts nothing and leaves the notice, where it dismissed it before.
- **Where the device is too full even for the ending note**, Main's card that the last recording could
  not be checked says so too: "This device is too full. Free up space, and the app can offer to resume
  it." The notice's Resume leaves the notice there as well. Coming back from the operating system's
  screen for freeing space, Main looks for the recording again, and offers it once the note can be
  written.

## Rejected

**Keeping trying in the same file for a while, then ending it.** A full storage fills again at once, and
every try costs a failed write; a failure that lasts ends the recording all the same, later.

**Ending the segment and starting one that continues it, after a pause that grows.** As above, and each
segment that cannot get its header written leaves a file to delete.

**A field of the ending note for the app's reason**, which the row already reads beside the file. It is a
change to the raw format, which decision `0079` holds back until schema 3.0, so the format changes once.
Built first as schema 2.2, and taken out for that reason.

**Keeping the reason only with what the app remembers of the running segment.** What is remembered goes
once the offer is answered, and the row would go back to "cause unknown".

**Resuming whenever any space is left.** A resume with minutes of space left ends the same way within
minutes, and is offered again.

## Consequences

- `docs/spec.md` 0.13 gains the item, and item 13 is marked.
- The reason is the app's knowledge, not the dataset's: lost with the app's data, or on a device too
  full to save the app's preferences too, the row says what the files say, as before.
- While the device is too full for the ending note, the row says "no record of how", Main's card says why
  and the notice says that an error ended it, until space is freed and the note is written.
- The hour is a threshold chosen in building it, the one Main's warning already words; whether a resume
  should be let through with less is the open question below.
- A write was never made to fail during a real recording; the fake sensor's test makes every write of
  the raw file fail, which keeps the `end` record out.

## Open

- Whether a resume should be allowed with less than an hour of recording left, such as whenever anything
  can be written.
- Whether schema 3.0 should carry the app's reason in the ending note, beside the file, in place of the
  app's preferences.
