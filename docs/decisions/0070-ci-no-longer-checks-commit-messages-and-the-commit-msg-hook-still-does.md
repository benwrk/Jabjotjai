---
number: 0070
title: 'CI no longer checks commit messages, and the commit-msg hook still does'
status: Accepted
component: repo
area: process
date: 2026-12-08
---

# 0070 — CI no longer checks commit messages, and the commit-msg hook still does

Amends: `0012`, `0059`

## Context

Commit messages are one line, `type(scope): description`, and the release notes are generated from
the subjects (`AGENTS.md`, decision `0012`). Two things held them to that: `.githooks/commit-msg`,
as each message is written, and a `commits` job in CI, over every commit a push or pull request
brought in, since a hook can be skipped or not installed.

What CI's check did in practice:

- **On master it could only report.** Commits are pushed straight to master, so a subject it found
  wrong was already pushed, and could be reworded only by rewriting history. Decision `0012`
  rejected checking in CI only for that reason.
- **On pull requests the only ones it met were Dependabot's**, whose commits always have a body. It
  failed them, so decision `0059` skipped it for Dependabot, which left their commits to be checked
  once merged, and every merge had to be a squash with the description deleted.
- **The release notes need no check.** `scripts/commits.sh notes` lists a subject not in the form
  under "Not in the usual form" rather than losing it, uses no body, and a draft can be edited
  before it is published.

## Decision

The owner's, 2026-12-08.

- **CI does not check commit messages.** The `commits` job is gone from `.github/workflows/ci.yml`.
- **Commit messages stay one line**, as `AGENTS.md` says.
- **The commit-msg hook stays**: it rejects a body and a subject not in the form, and strips
  attribution lines (decision `0002`), as each message is written, when it is cheap to fix.
- **`scripts/commits.sh check RANGE` stays** for checking a range by hand, such as before pushing.
- **A Dependabot pull request can be merged with any button.** "Squash and merge" with the
  description deleted keeps master's messages one line; merged any other way, its body stays, and
  nothing fails.

## Rejected

**Keeping CI's check.** It reported only after the fact on master, and on pull requests it caught
only Dependabot, which it had to be told to skip.

**Removing the hook too.** Coding agents append a body or an attribution line by habit whatever
`AGENTS.md` says, which is why decision `0002` added the hook: the written rule alone did not hold.

**Checking pull request titles instead**, as projects that squash every pull request do. Here commits
are pushed straight to master, and the only pull requests are Dependabot's.

## Consequences

- A commit made without the hook, from a clone where `git config core.hooksPath .githooks` was
  never run, in GitHub's web editor or by Dependabot, can reach master with a body or a subject not
  in the form. Its subject then appears in the release notes under "Not in the usual form".
- Decision `0012`'s consequence that a commit made in GitHub's web editor fails CI no longer holds.
