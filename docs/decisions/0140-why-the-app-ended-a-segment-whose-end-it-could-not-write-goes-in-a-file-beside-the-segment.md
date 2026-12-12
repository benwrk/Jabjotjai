---
number: 0140
title: 'Why the app ended a segment whose end it could not write goes in a file beside the segment'
status: Accepted
component: app
area: storage
date: 2026-12-12
---

# 0140 — Why the app ended a segment whose end it could not write goes in a file beside the segment

Resolves: `0081`

## Context

When the app ends a segment itself, for a failed write or because the operating system stopped its
service, and cannot write the `end` record, as on a device that has filled up, it keeps why in its
private preferences, by the segment's id, and the recording's row reads it there before the ending
note (decision `0081`). `0081` asked, under Open, whether schema 3.0 should carry that reason in the
ending note, beside the file, in place of the preferences; 3.0 and 4.0 came without it.

Kept in preferences, the reason is the app's, not the dataset's. A transfer to another device takes the
raw files and leaves the reason behind, as anything that reads the files without the app does, and the
row then says the segment stopped with no record of how, where the app had known.

The ending note does not fit it well. It is written afterwards, when the app next looks at a segment
without its `end` record, holding how the app's process ended then, and an existing note is never
written over (decision `0013`). A segment the app ended itself usually gets one later too, saying how
the process ended, which is not how the segment ended. And a reason an earlier version kept in its
preferences belongs to a segment whose note was usually written long since.

## Decision

- **The reason goes in a file of its own beside the segment, `<segment>.unwritten-end.json`**, schema
  4.1: the segment, the reason the `end` record would have held, when the app ended it, and when the
  file was written (`docs/raw-format.md`, "Schema 4.1"). It is named after the segment, so it moves
  with it to the bin and back, and is never taken for a segment (decision `0022`).
- **It is written as the segment ends**, in place of the preferences, and a part written by a write that
  failed is deleted.
- **The preferences hold the reason only while that file cannot be written**, as on a device still
  full, with the time if known. When the app next starts, before it lists the recordings, it moves each
  reason held, an earlier version's included, into the file beside its segment, in the raw directory or
  in the bin, and forgets it once written, or once its segment is gone.
- **Readers take the reason from the file**, before the ending note, and from the preferences only for a
  reason not yet moved.

## Rejected

**A field of the ending note.** The note is written afterwards and never written over: a reason held
from an earlier version, or one held while the device was full, would find a note already there, and
could only be added by rewriting it. It also tells how the process ended, which for a segment the app
ended itself is a different question.

**Keeping the preferences as they were.** That leaves the open question as it was: a transfer, or any
reader without the app, loses why the segment ended.

**No holding place at all.** On a device full enough to keep the `end` record out, the file is likely
kept out too, and the reason would be lost where it is needed most; the preferences, a smaller write
elsewhere, may still take it, as before.

## Consequences

- The raw format moves to 4.1, an additive change: the header says `4.1`, and nothing else in a raw
  file changes.
- `docs/rules/raw-format.md` covers the notes beside a segment, and the code that writes this one, as it
  covers the records.
- A device too full for both the file and the preferences loses the reason, as before, and the row says
  what the files say.
