---
number: 0073
title: 'CI signs every pull request with a key made for its run, and the stable key signs only what is kept'
status: Accepted
component: repo
area: tooling
date: 2026-12-08
---

# 0073 — CI signs every pull request with a key made for its run, and the stable key signs only what is kept

Amends: `0011`, `0059`, `0068`
Amended by: `0115`

## Context

Decision `0059` has a pull request whose run cannot read the signing secrets, as Dependabot's and a
fork's cannot, built, tested and linted with a key `keytool` makes for that run, keeping none of its
APKs. A pull request whose run can read them, one from a branch of this repository, was still signed
with the stable key, and CI kept its debug APK as an artifact, as it keeps master's (decisions `0011`
and `0068`).

Such a pull request's build runs the branch's own build scripts and dependencies with the stable key
in hand, and the debug APK it kept installs over the app as an update (decision `0010`), from a change
that may never reach master.

## Decision

- **Every APK that is not kept is signed with a key made for its run.** The stable key signs only the
  builds of a push to master and of a version tag, whose APKs are kept: master's debug APK as an
  artifact, and a tag's two APKs on its release.
- **So every pull request is built with a key made for its run and keeps no APK**, one whose run could
  read the signing secrets included. None of its steps is given them.
- **Master and tags keep the check of the stable key**: each of their APKs must be signed by it alone.
  A pull request's APKs are checked not to be signed by it.

The rest of decision `0059` stands: the emulator job signs with a key made for its run, and a push to
master or a tag that cannot read the secrets fails.

## Rejected

**Signing a pull request with the stable key wherever its run can read it**, as `0059` left it. Its
build would hold the key while running code no one has merged, and the APK it kept would install over
the app.

## Consequences

- `.github/workflows/ci.yml` tells a pull request by its event, not by whether the secrets are empty,
  and hands its steps the key made for the run in place of the secrets.
- Decision `0068`'s context says CI keeps the debug APK "of every pull request given the signing
  secrets". That stops; master's is kept as before.
- A change can no longer be tried on a phone from a pull request's artifact. One signed with another
  key would not install over the app anyway.
- Not yet run on GitHub.
