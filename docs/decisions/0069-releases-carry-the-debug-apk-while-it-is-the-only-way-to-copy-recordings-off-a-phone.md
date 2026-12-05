---
number: 0069
title: 'Releases carry the debug APK while it is the only way to copy recordings off a phone, and say so'
status: Proposed
component: repo
area: tooling
date: 2026-12-05
---

# 0069 — Releases carry the debug APK while it is the only way to copy recordings off a phone, and say so

Amends: `0011`

## Context

Each release carries `jabjotjai-<version>-debug.apk` beside the release build, and CI keeps the same
debug APK as an artifact of every run on master, and of every pull request given the signing secrets
(`.github/workflows/ci.yml`, decision `0011`). Both builds have the same application id and are signed
with the same key (decision `0010`), so the debug build installs over the release build as an update and
keeps its recordings, as long as its version code is not lower: Android prevents "users from installing
an APK with a lower `versionCode` than the version currently installed on their device"
(developer.android.com/studio/publish/versioning, read 2026-12-05).

The debug build is debuggable, which is what lets its private files be read over USB:

- `adb shell run-as` works only for a debuggable package: "Reject any non-debuggable package"
  (AOSP `system/core/run-as/run-as.cpp`, main, read 2026-12-05). That is how recordings have been copied
  off the test phone so far (`docs/memories/instrumented-tests-run-on-the-emulator.md`).
- It needs the phone unlocked, USB debugging on and the computer accepted: Android "ensures that USB
  debugging and other adb commands cannot be executed unless you're able to unlock the device and
  acknowledge the dialog" (developer.android.com/tools/adb, read 2026-12-05).
- `adb backup` is no way out: with `android:allowBackup="false"` (decision `0008`) "no backup or restore
  of the application is ever performed ... even by a full-system backup that otherwise causes all
  application data to save using adb"
  (developer.android.com/guide/topics/manifest/application-element, read 2026-12-05).

The app cannot export a recording yet, so the debug build is the only way a recording leaves a phone
(`README.md`, "Not there yet"). The release notes said only that it is "the debug build of the same
commit".

A review of the app on 2026-12-05 added that dropping the debug APK from releases alone would close
nothing: CI's artifact is the same APK, signed with the same key.

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

- **The debug APK stays on every release, and in CI's artifacts, while it is the only way to copy
  recordings off a phone.** Both places are kept or dropped together.
- **Each release's notes say why it is there and what it allows**: installed over the release build
  it keeps the recordings, and lets them be copied off over USB with `adb shell run-as`; the same goes
  for anyone who has the phone unlocked with USB debugging on and a computer it accepts; a tester who
  does not need that installs the release build. `README.md` says the same in short.

## Rejected

**Dropping it from releases only.** CI's artifact of every push to master is the same APK and installs
the same way.

**Dropping it from both now.** Recordings could then not leave the phone at all until the app can export
them (`docs/backlog.md`, "Shape how recordings are stored and described, reach the user's own cloud, and
stream live").

**Leaving the notes as they were.** A tester picking between two APKs was not told that one of them
opens the recordings to a computer.

## To undo it

Once the app can export, or move recordings by any other way, stop copying the debug APK into `dist/`
and take its line out of the notes, stop the step "Keep the debug APK" or keep the release APK there
instead, and change `README.md`'s install line. A copy already published still installs over any
release whose version code is not higher than its own.
