---
number: 0075
title: 'Every release keeps its debug APK for good, not only until the app can export'
status: Accepted
component: repo
area: tooling
date: 2026-12-08
---

# 0075 — Every release keeps its debug APK for good, not only until the app can export

Amends: `0068`

## Context

Decision `0068` keeps `jabjotjai-<version>-debug.apk` on every release, and the same APK in CI's
artifacts, "while it is the only way to copy recordings off a phone", and its "To undo it" drops both
once the app can export. The debug build is debuggable, so anyone who has the phone unlocked, with USB
debugging on and a computer it accepts, can read the app's files with `adb shell run-as`, even where
only the release build is installed, since the debug build installs over it as an update.

## Decision

- **Every release keeps its debug APK for good**, whether or not the app can export, so the debug
  build of any version can always be pulled from Releases.
- **CI goes on keeping master's debug APK as an artifact** (decision `0073`).
- **The release notes and `README.md` say what the debug APK allows, as `0068` has them**, but no
  longer that it is there because the app cannot export.

`0068`'s "To undo it" no longer applies.

## Rejected

**Dropping it once the app can export**, as `0068` had it. A past version's debug build could no longer
be pulled. And once the app can export, the same unlocked phone gives the recordings away through the
app itself, so the debug APK adds little to what someone holding it can already do.

## Consequences

- The release notes that `.github/workflows/ci.yml` writes, and `README.md`'s install line, say that
  every release keeps its debug build, and that it is the only way to copy recordings to a computer
  until the app can export.
- Every debug APK published stays, and installs over any release whose version code is not higher than
  its own, as `0068` notes.
