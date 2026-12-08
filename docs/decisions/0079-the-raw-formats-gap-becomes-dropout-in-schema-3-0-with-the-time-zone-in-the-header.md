---
number: 0079
title: 'The raw format''s gap becomes dropout in schema 3.0, with the time zone in the header'
status: Accepted
component: app
area: storage
date: 2026-12-08
---

# 0079 — The raw format's gap becomes dropout in schema 3.0, with the time zone in the header

Amends: `0069`
Resolves: `0064`

## Context

The screens call the connection or a stream lost while capturing a dropout, and count "Dropouts"
(decision `0064`, whose words decision `0078` keeps). The raw format calls the same thing a gap: a
`gap` record for each stream's, and the `end` record's `open_gaps` for those that never closed
(`docs/raw-format.md`, schema 1.0). In the app's words a gap is any time not recorded, a dropout or an
interruption (`AGENTS.md`, "Words"; decision `0022`), so the format's name is the wider one, and code
that mirrors the schema's names says "gap" where it means a dropout.

Renaming a record type or a field is a change an older reader would misread, so it takes a major
version (decision `0004`, `docs/rules/raw-format.md`), as decision `0022` took 2.0 to name things by
what the user records. Decision `0069` will store the time zone in each segment's header as an
optional field, a minor change, and is not built yet.

## Decision

- **In schema 3.0, the `gap` record becomes `dropout`, and the `end` record's `open_gaps` becomes
  `open_dropouts`.** Nothing else about them changes: their fields keep their names, meaning and units.
- **The time zone of decision `0069` comes in the same version**, so the format changes once, as 3.0,
  rather than as 2.2 and then 3.0.
- **Not now.** Nothing in `raw/` or `docs/raw-format.md` changes until 3.0 is built. The backlog entry
  `0069` names, "Store the time zone in a segment's header", becomes the 3.0 format change and holds
  the work: "Move the raw format to schema 3.0: the time zone in the header, and gap renamed dropout".
- **Files already written keep their schema.** A 3.0 reader renames a 1.x or 2.x file's `gap` and
  `open_gaps` as it reads them, as a 2.0 reader renames 1.x fields, and nothing on disk is rewritten
  (decision `0006`).

## Rejected

**Keeping `gap` in the format.** The format's word would go on disagreeing with the screens' and with
the app's own definition of a gap.

**Renaming it now, apart from the time zone.** The zone would then follow as 3.1, or the rename as a
second major after 2.2: each version is a section of `docs/raw-format.md` and a decoder kept for as long
as files of it exist, so two changes where one will do.

**Calling the screens' count "Gaps" again**, to match the format as it is. `0064` rejected it: a gap is
any time not recorded, interruptions included, so "Gaps 0" on a recording interrupted six times reads
as nothing missing.

## Consequences

- `0069`'s time zone is no longer a minor change of its own: it is part of 3.0.
- When it is built, `GapRecord` and the other code that mirrors the schema's names take the new ones,
  and `RawCodecTest` and a 3.0 reference recording pin them (`docs/rules/raw-format.md`).
