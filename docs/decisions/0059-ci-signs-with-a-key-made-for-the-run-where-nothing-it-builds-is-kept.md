---
number: 0059
title: 'CI signs with a key made for the run where nothing it builds is kept'
status: Proposed
component: repo
area: tooling
date: 2026-12-05
---

# 0059 — CI signs with a key made for the run where nothing it builds is kept

Amends: `0010`, `0011`
Amended by: `0070`

## Context

Every run needs the signing secrets, and one without them fails before anything compiles (decisions
`0010`, `0011`). Dependabot's runs never have them: "Secrets are populated from Dependabot secrets.
GitHub Actions secrets are not available" (docs.github.com/en/code-security/reference/
supply-chain-security/dependabot-on-actions, read 2026-12-05). So its pull requests were always red,
and red said nothing about whether the update worked.

## Decision

It is in `.github/workflows/ci.yml` and takes effect once pushed. The owner has not accepted it yet.

- **A pull request whose run has no secrets is built, tested and linted with a key `keytool` makes
  for that run.** Its APKs are checked as others are, but for whose key signed them, and neither is
  kept. A push to master or a tag without the secrets still fails, so an APK signed with another key
  still never leaves CI.
- **The emulator job always signs with such a key**, since nothing it builds leaves it. The stable
  key is now only in the job that needs it.
- **The build itself is unchanged**: it still stops when one of the four signing properties is
  missing.
- **Dependabot's commits are not checked on its pull requests**, only on master. It always writes a
  body, which the check rejects, and the squash that merges the pull request can leave it out.

## Rejected

**Storing the key as Dependabot secrets too.** An updated library or plugin would then run beside the
stable key before anyone had read the update, which is what GitHub's separate secrets prevent.

**Letting Dependabot's commits keep their body on master.** Every commit message there is one line
(`AGENTS.md`).

**Stopping Dependabot's Gradle updates.** A security fix would then be proposed by nothing.

## Consequences

- An update to a library the app ships still fails at the check of `THIRD_PARTY_NOTICES.md`, now
  after the build and its tests, until the notices are regenerated.
- Decision `0048` turned down a third-party action to start the emulator because it would run builds
  that hold the signing secrets. They no longer do.
