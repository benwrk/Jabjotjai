---
number: 0125
title: 'The app moves off the debug key by a proof-of-rotation, and every APK after is signed by the new key alone, carrying it'
status: Proposed
component: app
area: tooling
date: 2026-12-09
---

# 0125 — The app moves off the debug key by a proof-of-rotation, and every APK after is signed by the new key alone, carrying it

Proposed, not accepted: written by an agent from the backlog's "Replace the adopted debug key with a
dedicated signing key", tried with throwaway keys on emulators, with nothing in the build or CI
changed. What is still to be chosen is under Open.

## Context

Every build is signed with one stable key, for now the development machine's debug key, with
Android's default debug keystore passwords; "A dedicated key is to replace it later" (decision
`0010`). The keystore's passwords are public, so the key is protected only by keeping the file
private, and Google Play does not take an app signed with a debug certificate: "most app stores
(including the Google Play Store) do not accept apps signed with a debug certificate for publishing"
(developer.android.com/studio/publish/app-signing, read 2026-12-09).

Android accepts an update signed with another key only if it carries "a valid proof-of-rotation";
otherwise the app must be uninstalled first, "which erases all app data from the device"
(developer.android.com/google/play/app-updates, read 2026-12-09). Decision `0010` rejected a new key
because the proof "has not been tried yet". Releases are installed from GitHub by hand, so a phone
can skip any number of them.

## Evidence

`docs/observations/moving-to-a-new-signing-key-on-emulators.md`, tried on 2026-12-09 on Android 13, 14
and 17 emulators with two throwaway keys, the old one shaped like the real debug key:

- An APK signed by the new key with a lineage from the old one, made by `apksigner rotate`, installed
  over the old-key app with `adb install -r`; the recording, the settings and planted files kept their
  SHA-256, their user id and the app's permissions. Without the lineage the same APK was refused with
  `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
- An APK signed by the new key alone, in v3 only (`--v1-signing-enabled false
  --v2-signing-enabled false`), with the lineage, installed as well, over the old-key app and over the
  moved one. `apksigner` refuses the new key alone with the lineage while v1 or v2 is on.
- After the move, an APK signed by the old key was refused, since the lineage's defaults give the old
  key no rollback capability. An APK signed by the new key without the lineage was accepted, and the
  phone's record of the old key was gone until an APK with the lineage was installed again.
- The Android Gradle plugin 9.5.3 has no setting for a lineage, and its code names none.

## Decision

- **A dedicated key replaces the debug key**: RSA 4096, the size Google generates, above Play's floor
  of "RSA 2048-bit or higher" for a key one provides (Play Console Help, answer 9842756, read
  2026-12-09). The owner generates it, and keeps it and its password as decision `0010` keeps the
  stable key's, with a backup that survives losing the machine.
- **A lineage from the old key to the new one is made once**, with `apksigner rotate`, keeping its
  defaults: the old key keeps the installed-data capability, which the move needs, and is not given
  rollback.
- **Every APK the project keeps is signed by the new key alone, in scheme v3, carrying the lineage**:
  `apksigner sign --ks <new keystore> --lineage <lineage> --v1-signing-enabled false
  --v2-signing-enabled false`. The app's minimum is API 33, and Android verifies v3 from Android 9,
  falling back to v2 only when no v3 block is present (source.android.com/docs/security/features/apksigning/v3,
  read 2026-12-09); such an APK installed on all three versions tried. The old key signs nothing once
  the lineage exists.
- **Every APK keeps carrying the lineage, with no end date.** A phone that skips releases still holds
  the old-key build, and an update without the lineage erases a moved phone's record of the old key.
- **The lineage lives in the repository.** It holds certificates and the old key's signature over the
  new certificate, no private key, and every APK published carries a copy of it.
- **Gradle signs with the new key and each APK is signed again after packaging**, since the plugin
  cannot add the lineage. Where that runs is under Open.
- **CI's secrets and `SIGNING_CERT_SHA256` name the new key**, and every APK master or a tag keeps must
  carry the lineage from `325a1e6688323ec147ea2eeb2dcd2c44d900b1e4301d2c996735863fcb5b4799` to it.
  The check that the stable key alone signs it stays: `apksigner verify --print-certs` (build-tools
  36.0.0) printed one signer, the new key, for such an APK. Pull requests stay as decision `0073` has
  them, signed with a key made for the run.

## Rejected

**Keeping the debug key.** Its passwords are public, Play does not publish an app signed with it, and
decision `0010` adopted it only to avoid an uninstall.

**A new key without a lineage.** Refused as an update on every version tried; installing it means
uninstalling, which erases the recordings.

**The documented two-signer form**, `apksigner sign --ks <old> --next-signer --ks <new> --lineage
<lineage>`. For an app whose minimum is API 33 it wrote the same v3 signature by the new key, plus a
JAR signature by the old key, which Android 9 and later do not read while a v3 block is present, and it
needs the old key at every signing: the debug key, with its public passwords, in CI's secrets for good.

**Giving the old key rollback.** Anyone holding the debug keystore could then sign an update that a
moved phone accepts, which is what the move takes away. `apksigner`'s help warns that it "effectively
removes any benefit of signing certificate rotation".

**The lineage only in the first release after the move.** A phone that skips that release would need
an uninstall, and every later update without it erases the moved phone's record of the old key.

**Rotating through Play's key upgrade.** The app is not on Play.

## Open

- **Where the second signing runs.**
  - **In the Gradle build**: a task, using the `apksig` library the plugin already ships, that signs
    each packaged APK again with the lineage and puts it in the APK's place. Every APK the build makes
    then carries the lineage, a local build and Android Studio's Run included, and CI's check reads
    what the build made. Not tried.
  - **After the build**, in CI and in a script for local builds: simple, and tried here. A local build
    or Android Studio's Run installs an APK without the lineage, which a phone still on the old key
    refuses, and which erases a moved phone's record of the old key.

  The first keeps "every build is signed with the stable key" in one place, as decision `0010` has it.
- **Whether a backup or a transfer made under the old key restores after the move** (decision
  `0019`). Not tried; worth an emulator run before the real switch.
- **CI's check under build-tools 37**, whose `apksigner` words its output differently from 36.0.0's.

## Consequences

- Once accepted and built, this amends `0010` (the stable key becomes the dedicated key) and `0011`
  (the check of each kept APK adds the lineage), and adds `Amended by: 0125` to both.
- No APK signed by the old key installs over a phone that has moved, an older release's debug APK
  included. A release's own debug APK still installs over its release build, both being signed the
  same way (decision `0075`).
- The old keystore signs nothing after the switch. It is kept, with its backup: making the lineage
  again, with other capabilities, needs it.
- The release notes' and the README's words on the signing key, and the backlog's entry on backing up
  the keystore, name the new key's digest.
- Moving later to Android 17's hybrid post-quantum scheme, v3.2, takes new keys and is a rotation of
  its own, extending this lineage (source.android.com/docs/security/features/apksigning/v3-2, read
  2026-12-09).
