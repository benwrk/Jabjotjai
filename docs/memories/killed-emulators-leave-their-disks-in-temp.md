# Killed emulators leave their temporary disks in the temp folder

Observed 2026-12-09 on the Windows development machine, emulator 36 and 37 images run headless:

- **An emulator started with `-read-only` writes its changes to temporary disk files** in
  `%TEMP%\AndroidEmulator` (`TMPxxxx.tmp` and `TMPxxxx.tmp.qcow2`), so several can run from one
  image. One that is killed, by `Stop-Process`, a guard, a crash or the machine restarting, leaves
  its files there. They had grown to 27 GB in 97 files, some from four days earlier, and took the
  system drive from 110 GB free to 26 GB in an afternoon. Mechanism of the leaving unconfirmed;
  an emulator shut down with `adb emu kill` was not seen to leave any.
- **A file a running emulator uses is held open**, so Windows refuses to delete it. Deleting every
  file in that folder untouched for an hour freed 26 GB and refused the two in use.

So: shut emulators down with `adb -s <serial> emu kill`; after killing one, or before blaming
anything else for a filling drive, look in that folder; clear what has not been touched for an hour.
The other places emulator disk goes: an AVD's own folder (5 to 11 GB once used), Gradle's managed
devices under `~/.android/avd/gradle-managed`, and system images under the SDK's `system-images`.
