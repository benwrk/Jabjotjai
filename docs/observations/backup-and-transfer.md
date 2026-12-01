# Backup and transfer on emulators

What Android's backup and device-to-device transfer did with the app's data, tried on emulators
against decision `0019`: what a backup takes, what a transfer carries, and what to avoid when
testing either on a device that holds recordings. Moved here from the backlog on 2026-12-01; what
is written below was seen on the dates it gives.

Decision `0019` backs up the display settings, lets a device-to-device transfer take the
recordings, and keeps a backup from running while a recording does. Tried on 2026-11-28 on an
emulator (Android 17, API 37, Google Play image), with two real segment files, the display
settings and `capture.xml` planted through `run-as`:

- **Cloud backup and restore** (the local transport, as Android's testing guide does it, then an
  uninstall and a reinstall): only the display settings came back. No recordings, no
  `capture.xml`.
- **Transfer**: with the local transport reporting itself as a transfer
  (`backup_local_transport_parameters` set to `is_device_transfer=true`), the backup took both
  segment files and the settings, and a restore session (`bmgr restore`) wrote both segments back
  with the same SHA-256, the settings, and no `capture.xml`. Google's own transfer transport, in
  the guide's test mode, also took both segment files. An uninstall and reinstall on the same
  device restores under the cloud rules whatever the backup took, so the guide's own transfer
  script (`backup_enable_d2d_test_mode`) brought back only the settings: a restore at install uses
  the transfer rules only from the set a new device was set up from.
- **A backup waits for the app**: the emulator cannot record without a sensor, so the app stood
  in the foreground by being on screen. With it there and first in the scheduled backup's
  queue (its interval cut to 60 s through `backup_manager_constants`), a forced run of that job
  (`cmd jobscheduler run -f android 52418896`) left the app's process alone, backed up the next
  app instead, and put this one back in the queue 72 minutes ahead. Only the platform's branch for
  an app in the foreground queues an app ahead of now.
- **A recording counts as in the foreground**: on the test phone, with a recording running and the
  launcher in front, the app's process was in state 4, a foreground service, and the scheduled
  backup puts off any app in state 6 or below.

Three findings for anyone testing this, from the platform source:

- **`bmgr backupnow` ignores `backupInForeground`.** Only the scheduled backup checks it, so a
  forced backup during a recording would shut the app down. Never force one on a device that is
  recording.
- **A restore first clears all the app's data**, for an app without its own backup agent, as this
  one is. A new device has nothing to lose, but `bmgr restore` on the test phone would delete its
  recordings. The emulator's log showed it: "Clearing app data preparatory to full restore".
- **A stopped app is not backed up**: one never opened, or force-stopped. Its settings wait until
  it is opened again.

Receipts: the testing guide (developer.android.com/identity/data/testingbackup, read
2026-11-28); the platform source from the archived AOSP mirror of `frameworks/base`, last pushed
2025-11-12 and so older than Android 17 (`UserBackupManagerService.beginFullBackup`,
`requestBackup` and `getEligibilityRulesForRestoreAtInstall`, `FullRestoreEngine`,
`BackupEligibilityRules.appIsStopped`, `ActivityManagerService.isAppForeground`), read
2026-11-28.

**A transfer to a second device, on 2026-12-01**, on two emulators (Android 17, userdebug, rooted):
the local transport flagged as a transfer on the first; its backup set copied to the second, which
was set up from it with a whole-set restore before the app was installed, as a new device is
(`bmgr restore`, then `Ancestral: 2`); then the app installed there, its data arriving by the
restore at install. Both segment files arrived with the same SHA-256, `display.xml` too, and no
`capture.xml`; the app listed both recordings as on the first device. Controls, each a fresh
install from the same set: without the transfer flag at the whole-set restore, only `display.xml`
came; with it, both segments came whether or not the flag was set at install; and a reboot between
the setup and the install brought only `display.xml`. The platform keeps where the device was set
up from in memory only (`writeRestoreTokens` and `initPackageTracking` persist the token and
packages but not the destination, AOSP `frameworks/base` main, read 2026-12-01), so a reboot loses
it. Two more findings:

- **A transfer carries at most 2 GB of an app's data** (decision `0042`), about six nights, and the
  local transport refuses more than 25 MB for an app, so a real night, or the limit, could not be
  tried this way.
- **Restored files' modification times are wrong**: 1796115.809 s, in January 1970, for a file
  last modified at 1796115809 s. `FullBackup.restoreFile` passes the tar header's time, in seconds,
  to `setLastModified`, which takes milliseconds (same source). The contents are untouched, and
  the app reads a file's modification time only as the bin's fallback for when a recording was
  binned, which a transfer does not carry.
