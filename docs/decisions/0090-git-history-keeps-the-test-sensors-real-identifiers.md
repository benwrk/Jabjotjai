---
number: 0090
title: "Git history keeps the test sensor's real identifiers"
status: Accepted
component: repo
area: process
date: 2026-12-08
---

# 0090 — Git history keeps the test sensor's real identifiers

## Context

The repository is public (decision `0014`). The tree now names the test sensor only by placeholders,
`A1B2C3D4` and `00:11:22:33:44:55` (`AGENTS.md`, "What committed artefacts may not contain"), and the
recordings kept as test references have its identifiers replaced (decision `0035`). Git history, the
release tags and every clone still hold its real id and Bluetooth addresses from before that, and an H10's
id gives its address away.

Taking them out means rewriting the history: every commit after the first that held them gets a new
hash, the branch is force-pushed, every release tag is moved to a commit that is not the one its release
was built from, and every clone has to be made again.

## Decision

**The history is left as it is.** The identifiers stay in commits made before the rule, and the rule
keeps them out of every commit from now on.

## Rejected

**Rewriting the history to take them out.** It would force every clone to be made again and move every
tag off the commit its release was built from, against `AGENTS.md`'s "fix forward rather than
force-pushing", as decision `0035` already holds for a reference recording. And copies made before the
rewrite would still hold the identifiers.

## Consequences

- The backlog's "Decide whether to rewrite history to take out the test sensor's real identifiers" is
  done.
