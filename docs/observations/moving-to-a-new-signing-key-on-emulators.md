# Moving to a new signing key on emulators

Whether the app can move from the key that signs it today, the development machine's debug key
(decision `0010`), to a dedicated key without anyone uninstalling it, tried on 2026-12-09 with two
throwaway keys on emulators running Android 13, 14 and 17 (API 33, 34 and 37), and what Android's,
`apksigner`'s, the Android Gradle plugin's and Google Play's documentation say about it, read the same
day. The real keys were not used and the test phone was not touched. This note is the reference for
the backlog's "Replace the adopted debug key with a dedicated signing key".

In short:

- **It works, and keeps every byte of the app's data.** An APK signed with the new key and carrying a
  proof-of-rotation from the old one installed over the old-key app as an update with `adb install -r`
  on all three versions. The recording made before, the settings and 1 MiB of planted random bytes had
  the same SHA-256 after; the data stayed with the same Linux user id, and the granted permissions stayed
  granted.
- **Without the proof it is refused**, as Android's documentation says: `INSTALL_FAILED_UPDATE_INCOMPATIBLE`,
  data untouched.
- **After the move only the new key is needed.** An APK signed by the new key alone, with the lineage
  file, installs over both the old-key app and the moved app. The old key signs nothing again: it is
  used once, to make the lineage. This takes signing in v3 only, with v1 and v2 turned off.
- **After the move the old key is refused**, since the lineage gives it no rollback capability. A
  leaked copy of the debug keystore, whose passwords are Android's well-known defaults, can then no
  longer update a phone that has moved.
- **An update signed by the new key without the lineage is accepted once a phone has moved, and
  erases the phone's record of the old key**, which the next APK carrying the lineage puts back. So
  every APK after the move should carry it.
- **Gradle cannot add the lineage.** The Android Gradle plugin's signing configuration has no setting
  for it, and none of the plugin's code names one. Each APK has to be signed again after Gradle
  packages it, by `apksigner` or by the `apksig` library it is built on.

## What the documentation says

All read on 2026-12-09.

**Android accepts an update signed with another key only with a proof-of-rotation.**
developer.android.com/google/play/app-updates (last updated 2026-11-16): an update is accepted when
"The signing certificate of the update must be the same as the signing certificate of the installed
app, or it must contain a valid proof-of-rotation", and otherwise "a user must first uninstall the
currently installed version, which erases all app data from the device."

**Rotation arrived with APK Signature Scheme v3 in Android 9, and Android 13 is where it is
recommended.** source.android.com/docs/security/features/apksigning/v3 (last updated 2026-12-01):
"Android 9 supports APK key rotation, which gives apps the ability to change their signing key as part
of an APK update", and "APK key rotation is not recommended for Android 12 (API level 31) and earlier.
In Android 13 (API level 33) and higher, checkSignatures recognizes the proof-of-rotation and returns
the newest signature." The app's minimum is API 33, so every device it installs on is past that line.
The proof is a list of certificates, oldest first, "built by having the cert in each node sign the next
in the list"; each level holds a certificate, the previous certificate's signature over it and flags.
It holds no private key.

**v3.1 lets the rotation start at a chosen version.** source.android.com/docs/security/features/apksigning/v3-1
(last updated 2026-12-01): "Devices that run Android 13 or higher use the rotated signer in the v3.1
block. Devices that run older versions of Android ignore the rotated signer and instead use the
original signer in the v3 block", and "By default, the apksig library uses the v3.1 signing block
whenever a rotated key and lineage is provided in the signing config." Its table gives, for a lineage
and a `rotation-min-sdk-version` of 33 or more, a v3 block signed with the original signer for the
versions below and a v3.1 block signed with the rotated signer from that version up. The page does not
say what happens when the APK's own minimum is already that version, as the app's is; `apksigner`
36.0.0 then wrote a v3 block only, signed with the new key (below).

**`apksigner` makes the lineage and signs with it.** developer.android.com/tools/apksigner (last
updated 2026-03-05) gives `apksigner rotate --out <lineage> --old-signer --ks <old> --new-signer --ks
<new>`, and `apksigner sign --ks <old> --next-signer --ks <new> --lineage <lineage> app.apk` for "the
rotation targeting SDK version 33+". Of `--rotation-min-sdk-version`: "By default, rotated signing keys,
which are supported on devices that run Android 13 (API level 33) or higher, are used with the v3.1
signing block." The page does not describe the capabilities a lineage grants the old key; the tool's
own help does (`apksigner rotate --help`, build-tools 36.0.0): `--set-installed-data` "is required to
perform signing certificate rotation during an upgrade on-device. Without it, the platform will not
permit the app data from the old signing certificate to propogate to the new version"; `--set-rollback`
"Sets whether the platform should allow an app to be upgraded to a newer version signed with this
previous signing certificate. WARNING: This effectively removes any benefit of signing certificate
rotation". `rotate` made a lineage granting the old key installed data, shared user id, permission and
auth, and not rollback. `apksigner sign --help` on `--lineage`: "if v1 or v2 signing is enabled, the
first (oldest) entry in the lineage must have a signer provided, so that it can be used for those v1
and/or v2 signing."

**The Android Gradle plugin has no lineage setting.** Its DSL reference for `ApkSigningConfig`
(developer.android.com/reference/tools/gradle-api/com/android/build/api/dsl/ApkSigningConfig, last
updated 2025-07-21) lists `enableV1Signing` to `enableV4Signing` beside the store file, alias and
passwords, and nothing for a lineage or a rotation. No page read says the plugin cannot rotate, so its
code was searched (below).

**Google Play does not publish an app signed with a debug certificate.**
developer.android.com/studio/publish/app-signing (last updated 2026-03-06): "Because the debug
certificate is created by the build tools and is insecure by design, most app stores (including the
Google Play Store) do not accept apps signed with a debug certificate for publishing." The same page:
"Google Play supports APK Signature Scheme v3 for APKs that aren't already published with an existing
signing certificate lineage", and for a published app "you can upgrade the signing key for your
published app through the Play Console—your new key is used to sign installs and app updates on
Android 13 and higher, while your older app signing key is used to sign updates for users on earlier
versions of Android."

**Play signs with its own key unless given one.** Play Console Help, "Use Play App Signing"
(support.google.com/googleplay/android-developer/answer/9842756): "Custom keys must be RSA 2048-bit or
higher"; a new app is "automatically enrolled in quantum-ready, hybrid signing with Google-generated
keys"; "Advanced developers who want to manage their own key can change this default before a release
is rolled out in the open testing or production track", and one of the choices is to "Provide a copy
of your app signing key". A key upgrade is "an annual key upgrade for all installs on Android 17 (API
level 37) or higher", and "Android 13 (API level 33) to Android 16 (API level 36): The Android platform
strictly enforces the use of your latest classical key."

Not answered by any page read: whether Play would take the debug key as an app signing key given
through its encryption tool, and whether an APK Play signs can carry a lineage made outside Play, for a
phone still on the old key. The app is not on Play, so neither matters until it goes there; moving the
phones to the new key first, and giving Play that key if it ever publishes there, avoids both.

**Android 17 adds a post-quantum hybrid scheme, v3.2**, which needs new keys of its own:
source.android.com/docs/security/features/apksigning/v3-2 (last updated 2026-12-01), "Transitioning to
a hybrid block requires generating new classical and PQC keys. Don't reuse key material between hybrid
and non-hybrid configurations", and the platform "treats the hybrid block as an implicit key rotation".
A dedicated classical key chosen now does not stand in its way; moving to v3.2 would be a rotation of
its own.

## What was tried

**The keys**, made with `keytool` (JBR 25.0.4.1), PKCS12: key A shaped like the real debug key, RSA 2048,
`CN=Android Debug, O=Android, C=US`, alias `androiddebugkey`, password `android` (the real one's
certificate, read from a debug APK it signed, is RSA 2048 with the same name); key B, RSA 4096,
`CN=Jabjotjai throwaway B`. Certificate SHA-256: A `9a595f82…ae18d61`, B `74ea99a7…a897d59dd`.

**The old app**: the worktree at 0.12.0 (version code 12000), built with
`gradlew assembleDebug assembleDebugAndroidTest`, the four signing properties of decision `0010` given
with `-P` to name key A. Gradle (the Android Gradle plugin 9.5.3) signed the debug APK with scheme v2
only, as it signs the real builds: a debug APK signed with the stable key shows v2 only too.

**The lineage**, 2,376 bytes:

```
apksigner rotate --out lineage --old-signer --ks a.p12 --ks-pass pass:… --new-signer --ks b.p12 --ks-pass pass:…
```

**The APKs**, all made from that one debug APK with `apksigner` from build-tools 36.0.0, each with
`--v4-signing-enabled false`, and checked with `apksigner verify --print-certs --verbose` and
`apksigner lineage --in <apk> --print-certs`:

| APK | Command | What it carries |
| --- | --- | --- |
| B, no lineage | `sign --ks b.p12` | v3 by B; a JAR (v1) signature by B |
| Rotated, as documented | `sign --ks a.p12 --next-signer --ks b.p12 --lineage lineage` | v3 by B with the lineage A → B; a JAR signature by A; no v2, no v3.1 |
| B alone, with the lineage | `sign --ks b.p12 --lineage lineage --v1-signing-enabled false --v2-signing-enabled false` | v3 by B with the lineage A → B, nothing else |

`sign --ks b.p12 --lineage lineage` without turning v1 and v2 off was refused: "v1 signing enabled but
the oldest signer in the SigningCertificateLineage is missing. Please provide the oldest signer to
enable v1 signing". Every variant printed one signer, B, in `apksigner verify --print-certs`, the
documented one included: of the JAR signature by A it printed only "Verified using v1 scheme (JAR
signing): false". So for each, the check CI makes today ("signed by the stable key alone") would see B
only. The B-alone APK holds the same zip
entries, compared by name and CRC, as the APK Gradle made, and passes `zipalign -c -P 16 -v 4`.

**The emulators**: Android 13 (`google_apis`, TE1A.240213.009), Android 14 (`google_apis`,
UE1A.230829.050) and Android 17 (`default`, CE2A.260420.051.A3), all userdebug, emulator 37.3.10.

**The data**: the old app and its instrumented-test APK installed, then one test run with
`adb shell am instrument -w -e class com.benwrk.jabjotjai.capture.RecordingWithFakeSensorTest#everyFrameTheSensorSendsIsWrittenExactlyAsItArrived`,
not through Gradle, since a connected test run through Gradle uninstalls the app afterwards. It records
with the fake sensor (decision `0021`), leaving a segment file, `capture.xml`, `display.xml` and
`profileInstalled`. Beside those, `files/keyrot/random.bin` (1 MiB from `/dev/urandom`) and
`files/keyrot/planted.txt` were written through `run-as`. Before and after every step, every file in
the app's private storage was hashed: `run-as com.benwrk.jabjotjai sh -c 'find . -type f | sort | while read f; do sha256sum "$f"; done'`.
`dumpsys package com.benwrk.jabjotjai` gave the signers, which it prints as hash codes of the
certificates: `62a7e5ef` is A and `addf4067` is B (Java's `Arrays.hashCode` of each certificate's bytes,
as `Signature.hashCode` computes it, SDK 37 source).

## Results

The same on all three versions:

| Step, `adb install -r` of | Result | Signers in `dumpsys package` | Data |
| --- | --- | --- | --- |
| 1. The old app (A) | Installed | `version:2, signatures:[62a7e5ef], past signatures:[]` | Made |
| 2. B, no lineage | `INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package com.benwrk.jabjotjai signatures do not match newer version; ignoring!` | Unchanged | Identical |
| 3. Rotated, as documented | `Success` | `version:3, signatures:[addf4067], past signatures:[62a7e5ef flags: 17, addf4067 flags: 17]` | Identical |
| 4. B alone, with the lineage | `Success` | As after 3 | Identical but for the app's own writes (below) |
| 5. The old app (A) again | `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, as in 2 | As after 3 | As after 4 |
| 6. B, no lineage | `Success` | `version:3, signatures:[addf4067], past signatures:[]` | As after 4 |
| 7. B alone, with the lineage | `Success` | As after 3 | |
| 8. A fresh install of the old app, then B alone with the lineage | `Success` | As after 3 | Identical |

- **The segment file kept its SHA-256 throughout**, on Android 13 `5451c093…`, on 14 `024794fa…`, on
  17 `39d1e561…`, and so did both planted files and `display.xml`.
- **The data stayed with the same user id**: `run-as … id -u` gave the same one before and after (10174 on
  Android 13, 10192 on 14, 10156 on 17), `firstInstallTime` did not change, and Bluetooth and
  notification permissions stayed granted.
- **`flags: 17` is hexadecimal**: `PackageSignatures.toString` prints the flags with
  `Integer.toHexString` (the archived AOSP mirror of `frameworks/base`, main, read 2026-12-09), and
  0x17 is installed data (1), shared user id (2), permission (4) and auth (16) in
  `SigningDetails.CertCapabilities` (SDK 37 source), the capabilities the lineage grants. Rollback (8)
  is not among them, which is why step 5 is refused.
- **What changed was written by the app itself after an update.** Each update started the app for its
  `UpdateReceiver` (decision `0013`), and some seconds later AndroidX's profile installer logged
  `Installing profile for com.benwrk.jabjotjai` and `files/profileInstalled` changed, so the file
  differed at a later step and not at the step of the update itself. On Android 14 the test had failed,
  "waited 20000 ms for frames of every stream", on an emulator slowed by a busy machine, and left its
  recording unended; after the rotated update, the app, now signed by B, read the state the
  old app had left: "updated; recording to resume: 20261209T132437Z-aaff, by itself: false, stop said:
  false", and rewrote `capture.xml` and wrote the segment's `.ending.json`, the note it keeps for a
  segment it did not end. The segment file itself did not change.
- **The installed APK is the one sent**: on Android 17 the `base.apk` that `pm path` named, pulled back,
  had the same SHA-256 as the B-alone APK, and `apksigner` read from it a v3 signature by B and the
  lineage A (installed data: true, rollback: false) → B.
- **The debuggable build still opens its data to `run-as` after the move**, which is how the release's
  debug APK lets recordings be copied off a phone (decision `0075`).

**The Android Gradle plugin's code names no lineage.** The class files of `gradle`, `builder`,
`gradle-api` and `apkzlib` 9.5.3, from Gradle's cache, were searched for "lineage" and
"rotationMinSdk", case ignored: none in 6,193, 8,271, 464 and 125 classes. `apkzlib`'s
`SigningExtension`, which signs the APK, builds `apksig`'s `DefaultApkSignerEngine` and turns v3 on, and
gives it no lineage. The same search found "lineage" in 35 of the 267 classes of `apksig` 9.5.3, the
library the plugin ships, so the search could find it.

## Not tried

- **The real keys, and the test phone.** The lineage from the real debug key, and the test phone's
  update, are steps done by hand (`docs/backlog.md`).
- **A backup or a transfer across the move.** Whether settings backed up, or a transfer made, while the
  app was signed by the old key restore into the app signed by the new one (decision `0019`) is
  unchecked, and so is whether the restore consults the signing history that step 6 shows can be lost.
- **`apksigner` from build-tools 37**, whose output CI reads. Its wording differs from 36.0.0's (the
  workflow's comment), so CI's check has to be read again against a v3-only APK.
- **Re-signing inside the Gradle build**, with `apksig` in a task that replaces the packaged APK. Only
  re-signing afterwards with `apksigner` was tried.
- **Android Studio's Run**, which installs the APK Gradle made. If that APK carries no lineage, a phone
  still on the old key would refuse it as in step 2; what Android Studio offers then was not looked at.
