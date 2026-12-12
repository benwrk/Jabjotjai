---
number: 0145
title: 'The spec describes the app as it is now, by feature, edited in place, each rule with an id of its own'
status: Accepted
component: repo
area: process
date: 2026-12-12
---

# 0145 — The spec describes the app as it is now, by feature, edited in place, each rule with an id of its own

Amends: `0005`, `0109`

## Context

`docs/spec.md` named each milestone by the version that delivered it (decision `0005`): a section per
version, 0.1 to 0.14, each a numbered list of what that version added or changed. A later item that
changed an earlier one said so in the later item ("in place of 0.9 item 11's …"), and the earlier
item gained a note in brackets ("since 0.13 item 60"). By 0.14 the file was about 1,800 lines, and no
part of it said what the app does now:

- To know how a duration is written, a reader had to start at 0.9 item 11 and follow its notes to
  0.10 item 6 and 0.13 item 60; to know what the playback bar holds, 0.2 item 1, 0.3 items 7 and 8,
  0.7 item 7, 0.8 item 1, 0.13 items 23 and 46, and 0.14 items 4 and 5. Some items carried four
  such notes, and a note could itself be amended.
- Items replaced whole stayed, marked "Replaced by", so the file held the app's history as well as
  its behaviour, and the history was the larger part.
- Each version's section opened with what had been seen working, on which device and when, and many
  items closed with the same, so evidence and behaviour were interleaved.
- About 100 places in the code, tests and docs cited "0.N item M". An item's number said which
  version brought it, not what it was about, and a citation of a replaced item pointed at behaviour
  the app no longer had.

The history the version sections kept is kept elsewhere already. Each release is a tag, `v0.N.0`,
which holds the spec as it stood then, and its notes are generated from the commit subjects since
the tag before (decisions `0011`, `0012`). `git log -p docs/spec.md` shows every change to a rule.

## Decision

**`docs/spec.md` is one description of what the app does now, organised by feature, and edited in
place.**

- **By feature, not by version.** Sections are the app's parts: starting and stopping, the sensor,
  capture, dropouts, recovery, notifications, Main, a recording's page, the bin, the monitor, the
  chart, replay and playback, the beep, settings, window sizes, words and accessibility, storage.
  They are chosen from the content and may be split or joined as the app grows.
- **Every rule states current behaviour.** A change to what the app does changes its rule in the
  same commit, and a rule that no longer holds is removed, with no "replaced by" or "since" note. The
  spec names no version as the one that brought a rule.
- **Each rule has an id**: a few lowercase words joined by hyphens that name its subject, such as
  `bin-kept-30-days`, written in brackets at the start of the rule, `[bin-kept-30-days]`. Everything
  else cites a rule by its id, in the spec in backticks, and elsewhere after the file's path:
  "`docs/spec.md` `bin-kept-30-days`". An id stays with its rule when the rule is reworded or moved to
  another section. When a rule is split, the id stays with the part its citations mean. A rule removed
  takes its id with it, and the id is never given to another rule, so an old citation either finds
  its rule or finds nothing.
- **A short "Next" section** holds behaviour chosen for the next version but not yet built, each a
  rule with its id. When it is built, the rule moves into its feature's section in the same commit,
  keeping its id.
- **Evidence leaves the rules.** What was seen working, where and when, is one line under the rule,
  "Verified: …", replaced when the behaviour changes. A finding that takes more than a line goes to
  `docs/observations/`, as any other finding does.
- **The version sections' history stays where it is**: in git, at each release's tag, and in the
  release notes. A citation of "0.N item M" in a decision refers to the spec at `v0.N.0`; for 0.14,
  never tagged with the old form, to the spec before this change, at commit `74183443`. Decisions keep
  such citations, as an archive does. Every other file cites the ids.
- An idea chosen from `docs/ideas.md` moves into the spec's Next, or into its feature's section if it
  is built in the same change (amending `0109`, which moved it in "as a version's item").

This amends the line of decision `0005` that "the specification names milestones by the version that
delivers them". The rest of `0005`, the semantic version and the `versionCode` derived from it,
stands.

## Rejected

**Keeping the version sections and adding a summary of current behaviour above them.** Two
descriptions of the same behaviour, one of which drifts. The summary would be the part read, and
every change would have to be written twice.

**A `CHANGELOG.md` holding the version sections as they were.** Decision `0012` rejected a committed
changelog: the release notes are generated, and the tags keep the spec as it was at each release.

**An HTML anchor before each rule, `<a id="bin-kept-30-days"></a>`**, which GitHub would make a link
target. It is invisible where the spec is rendered, so a reader cannot see what to cite without
reading the source, and it adds markup to every rule in the source, which is how the spec is mostly
read. A bracketed id is seen in both, and searching for it in brackets finds the rule alone.

**Numbering rules by section, "7.3".** A rule moved or a rule inserted above renumbers the rest, and
every citation of them goes stale silently, as "0.N item M" citations of replaced items did.

**Leaving "seen working" evidence beside each rule.** It was most of the text of the newer items,
and it is about a build on a day, not about what the app does; a one-line note keeps where to look.

## Consequences

- `docs/spec.md` rewritten from its version sections, each rule checked against the code as it was
  rewritten; where the two disagreed, the spec follows the code where the code was clearly intended
  and marks the rule for a decision otherwise.
- The version sections' "seen working" paragraphs that hold findings, rather than a line about a
  rule, moved to `docs/observations/`.
- Every "0.N item M" citation outside `docs/decisions/` now cites an id.
- `AGENTS.md`, `README.md` and `docs/ideas.md` describe the spec as what the app does, not version by
  version.
- `0005` and `0109` gain `Amended by: 0145`.
