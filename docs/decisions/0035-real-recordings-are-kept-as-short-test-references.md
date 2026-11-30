---
number: 0035
title: "Real recordings are kept as short test references, the sensor's identifiers replaced"
status: Accepted
component: repo
area: process
date: 2026-12-01
---

# 0035 — Real recordings are kept as short test references, the sensor's identifiers replaced

## Context

Raw files are kept for good, so the app has to read every schema it has ever written
(`docs/raw-format.md`). Its readers are tested against real recordings in
`app/src/test/resources/raw-reference/`, which the unit tests read in every build. The repository
is public (decision `0014`), and `AGENTS.md` keeps anything personal out of committed files.

A whole recording is large, about 36 MB an hour, and GitHub "blocks files larger than 100 MiB"
(docs.github.com/en/repositories/working-with-files/managing-large-files/about-large-files-on-github,
read 2026-12-01).

## Decision

- **Test references are real recordings, or parts of them**, at the owner's choice: one for every
  new schema version, and a part of any recording a test needs real data from.
- **Each is kept short**: a part holds only the stretch its tests need, cut at whole lines and
  starting with the recording's header.
- **The sensor's identifiers are replaced**, by values of the same length so no byte moves.
  Everything else stays as recorded.
- **A reference already published is corrected forward**, never by rewriting the history.
- **`AGENTS.md` names the folder** as an exception to its rule against anything personal in
  committed files.

## Rejected

**Synthetic files.** They would test the readers against what someone believes the app wrote, not
against what it wrote.

**Keeping the recordings out of the repository.** The tests could then run only where the files
are, not in CI.

**Whole long recordings.** Too large for the repository, and a file once committed stays in its
history.

**Moving every date and time by one offset.** The owner chose to keep them as recorded.
