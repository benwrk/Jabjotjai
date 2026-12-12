---
number: 0109
title: 'Ideas not yet chosen have a file of their own, apart from the spec and the backlog'
status: Accepted
component: repo
area: process
date: 2026-12-09
---

# 0109 — Ideas not yet chosen have a file of their own, apart from the spec and the backlog

Amended by: `0145`

## Context

`docs/spec.md` says what the app must do, version by version, and `docs/backlog.md` holds work known
to be outstanding, curated so that every entry is still true. What the app might do but had not been
chosen sat in both. The spec's "Later" listed sharing, export, who a recording is of, detectors, a
watch's record on the timeline, training measures, running dynamics, live sharing and sync, a line
each, "Not scheduled". The backlog held others among its work, as "Decide …" and "Shape …" entries:
how the recording shows outside the app, logging the phone's satellite position, more sources than
the H10, what the app works out from the H10's own data first, how accurate running dynamics and
distance must be, and how recordings are stored, reach the user's own cloud and stream live.

So one idea was often split between the two: running dynamics was a line in "Later" and how accurate
it must be an entry in the backlog, and who a recording is of a line pointing at a backlog entry.
Measures added to "Later" were taken out of it again, not being decided, and written into the
backlog instead (commits `13c2f25`, `2ce24fe` and `a483851`). A line in the spec reads as something
the app will do, and an entry in the backlog as work ready to pick up; an idea is neither.

## Decision

**An idea, something the app might do that has not been chosen, goes in `docs/ideas.md`**, one entry
per idea: what it is, what a decision has already settled about it, what has to be decided or
settled before it becomes work, and the decisions, observations and backlog entries related to it.
It is curated as the backlog is, and read, like the backlog, when choosing what to do next. When an
idea is chosen, it moves in the same change to `docs/spec.md` as a version's item or to
`docs/backlog.md` as work.

- The spec has no "Later"; one line in its introduction points at the file.
- The backlog keeps known work, and "Decide …" questions about what the app does now or about work
  already known. A question about an idea stays with the idea, under its Open.
- The spec's "Later" and the backlog's ideas moved there, each idea's text as it was written, a
  spec line and a backlog entry merged where they were the same idea.

## Rejected

**A section of the backlog for ideas.** The backlog is work known to be outstanding, read when
choosing what to do next and kept so that every entry is true. An idea beside that work, under a
heading of its own or not, reads as work to pick up, and its "Done when" is a choice not yet made,
not work anyone can finish.

**The spec's "Later", each item grown to hold its options and evidence.** The spec says what the app
must do, and its items read as promised. Measures not decided had already been taken out of "Later"
for that reason, and an idea's options, measurements and open questions would make the spec a place
of discussion.

**Leaving each idea where it was.** One idea in two files, with pointers between them to keep true,
and nothing in either file to tell an idea from what is chosen.

**A file for each idea, in a folder, as `docs/observations/` has.** Ideas are read together when
choosing what to do next, and most are a few paragraphs, so one file is read at once, as the backlog
is.

**Issues on GitHub.** They are outside the tree, so an agent working from a clone does not read
them, against decision `0001`, which keeps project knowledge in files any tool or person can read.

## Consequences

- Judged an idea and moved: "Shape how recordings are stored and described, reach the user's own
  cloud, and stream live". Nothing in it is chosen, as it says itself, and it is the same idea as
  "Later"'s who a recording is of, live sharing and sync, with which it was merged.
- Judged known work and kept in the backlog: "Replace the placeholder launcher icon with a designed
  one". The app already ships a placeholder icon and still packages the template's bitmaps, their
  licence not checked; choosing the design is part of the work, not a question of whether to do it.
  "Choose the time base for derived output before the first detector" stays too: the detectors wait
  on it, but it is work on code already there, the mappings from a record to a time written in
  several places.
- `AGENTS.md`'s table of homes and its pointer to the open questions, `docs/rules/decisions.md` and
  the README name the file, and pointers to "Later" and to the moved entries name it instead.

## Open

- Whether an idea's text, the record of what was said about it, is reworded in place as the idea
  changes, as a backlog entry is, or only added to.
