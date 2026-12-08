---
number: 0087
title: 'Kept derived output goes beside its segment, named after it'
status: Accepted
component: app
area: storage
date: 2026-12-08
---

# 0087 — Kept derived output goes beside its segment, named after it

## Context

Derived output is a separate, version-stamped overlay that references raw by time (`AGENTS.md`, "The
raw data"), and `docs/ideas.md` has detectors as such overlays ("Detectors, as derived overlays"), and a
file of notes about a recording, such as who it is of ("How recordings are stored and described").
None is written yet. What is derived and kept needs a place before the first one is.

What the app does today with files beside a segment:

- Main lists a file as a segment only if it is named `<segment>.jsonl` with no other dot, a segment's id
  holding none, so a file beside it such as `<segment>.rpeaks.jsonl` is never taken for a recording that
  cannot be read (`RecordingIndex`, `docs/raw-format.md`).
- A file named `<segment>.<kind>.<ext>` moves with its segment to the bin and back, as the ending note
  `<segment>.ending.json` does (`docs/raw-format.md`).
- A device-to-device transfer takes the whole of `files/raw/` (`data_extraction_rules.xml`, decision
  `0019`).
- The dropout counts are kept in the app's cache, since they can be worked out again from the raw files
  (decision `0064`).

## Decision

**Derived output that is kept goes beside the segment it was worked out from, as
`<segment>.<kind>.<ext>`**, in `files/raw/`, as the ending note does: `<segment>.rpeaks.jsonl`, for
instance. The detectors' overlays go there, and so does a notes file, if notes about a recording are kept
in a file of their own rather than in its header. What can be worked out again and is kept only to save
the work, as the dropout counts are, may stay in the cache.

## Rejected

**A folder of its own.** Moving a recording to the bin, deleting it permanently and a device-to-device
transfer would each leave the output behind unless each learnt about the folder.

**The app's cache.** The operating system may clear it, so it suits only what can be worked out again;
a notes file cannot be.

## Consequences

- The backlog's "Decide where a recording's kept derived output goes" is done. Whether who a recording
  is of goes in its header or in a notes file stays in `docs/ideas.md`, "How recordings are stored and
  described".
- `<kind>` must never be `ending`, which the ending note takes.

## Open

- Which segment output about a whole recording, such as its notes, sits beside: its first, by which the
  bin names a recording, or each.
- Whether a recording's size, on Main, its page and the bin, counts what lies beside its segments too,
  where it now counts their raw files alone.
