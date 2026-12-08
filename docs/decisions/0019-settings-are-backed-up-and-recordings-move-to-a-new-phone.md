---
number: 0019
title: 'Settings are backed up, recordings move to a new phone, and a backup never stops a capture'
status: Accepted
component: app
area: storage
date: 2026-11-28
---

# 0019 — Settings are backed up, recordings move to a new phone, and a backup never stops a capture

Amends: `0008`
Resolves: `0008`
Amended by: `0042`

Corrected: a device-to-device transfer is limited to 2 GB of an app's data, about six
nights of recordings, where this entry said it had no stated limit (developer.android.com/identity/
data/testingbackup, read 2026-12-01). What that changes is in `0042`.

## Context

Decision `0008` turned Android's Auto Backup off, since the system shuts an app down while backing
it up, and left open whether recordings should move to a new phone in a device-to-device
transfer. The answer: Auto Backup may be allowed, at least for settings, as long as it
never gets the app killed; device-to-device transfer should be allowed.

Android's documentation, read 2026-11-28:

- "During Auto Backup, the system shuts down the app to make sure it is no longer writing to the
  file system" (developer.android.com/identity/data/autobackup).
- `android:backupInForeground`: "The default value is "false", which means that the OS avoids
  backing up the app while it's running in the foreground, such as a music app that is actively
  playing music using a service in the `startForeground(...)` state"
  (developer.android.com/guide/topics/manifest/application-element). A capture runs in such a
  service.
- Cloud backup: "Every app can allocate up to 25 MB of backup data per app user", and "If the
  amount of data is over 25 MB, the system calls onQuotaExceeded() and doesn't back up data to
  the cloud" (autobackup page). A night recorded is about 310 MB.
- Device-to-device transfer is limited to 2 GB of an app's data: "transfer has a much larger data
  size limit of 2 GB, compared with 2 MB for cloud backup" (developer.android.com/identity/data/
  testingbackup, last updated 2026-02-26, read 2026-12-01). The autobackup page describes the split
  between the two as useful for "files that are too large to back up to the cloud but can be
  transferred between devices without issue".
- "If you specify an `<include>` element, the system no longer includes any files by default and
  backs up only the files specified" (autobackup page).

## Decision

- **Backup is on** (`android:allowBackup="true"`), and `android:backupInForeground="false"` is
  stated in the manifest rather than left to the default, so a backup is not run while a capture's
  foreground service is running. A backup may still shut the app down when no capture runs, which
  loses nothing.
- **Cloud backup holds only the display settings** (`shared_prefs/display.xml`). Recordings stay
  out of it.
- **A device-to-device transfer moves the recordings** (`files/raw/`) **and the display
  settings.**
- **Neither holds the capture's own state** (`shared_prefs/capture.xml`), which names a capture to
  resume: restored on another phone, it would point at a capture that is not running there.
- `android:fullBackupContent` and the template's `backup_rules.xml` go: they apply only up to
  Android 11, and the app needs Android 13.

## Rejected

**Recordings in the cloud backup.** A night is over ten times the 25 MB a backup may hold, and it
goes only to the user's Google account at a time Android chooses. Recordings reaching the cloud is
being shaped separately, as an upload to storage the user chooses (`docs/ideas.md`, "How recordings
are stored and described, reach the user's own cloud, and stream live").

**`android:backupInForeground="true"`.** A backup could then shut the app down during a capture.

**Leaving device-to-device transfer to whatever the phone does by default**, as `0008` did. It
is allowed outright.

## Consequences

- Not yet seen on a phone: a backup put off during a capture, a restore of the settings, or a
  transfer of recordings.
- `README.md` says recordings stay on the phone and are excluded from Android's cloud backup; when
  this is released it should also say that a phone-to-phone transfer moves them.
