# The capture service created again after a kill, on an API 36 emulator

When the app's process is killed during a recording, the operating system creates the capture service
again (`Service.START_STICKY`), and the service resumes the recording only if it is let into the
foreground from the background (decision `0013`, `docs/spec.md` `resumes-by-itself`). This is what
decided whether it was let in, on AOSP's "default" x86_64 API 36 image, build `BE2A.250530.026.D1`,
the image CI's emulator job runs. Decision `0013` found no documentation saying whether such a start is
allowed.

## A refusal on CI

On 2026-12-12, in the first attempt of CI run 48958763496, `scripts/interruptions.sh` pressed Home
1 s before killing the app's process. Its event log and logcat, kept with the run:

- 09:45:44.970, Home: `wm_pause_activity` for Main.
- 09:45:46.241: `wm_stop_activity` for Main. The launcher's transition had taken 1.19 s.
- 09:45:46.252: "Process com.benwrk.jabjotjai ... has died: fg +50 FGS", and "Scheduling restart of
  crashed service ... in 1000ms".
- 09:45:46.316: `am_foreground_service_stop` for the capture service, reason `STOP_FOREGROUND`, on
  the system's own thread.
- 09:45:48.032: the service created again called `startForeground` and was refused: "Background
  started FGS: Disallowed [...; uidState: SVC ; ...; code:DENIED ...]", `am_foreground_service_denied`,
  and the app's "could not start in the foreground". The app said the recording had stopped, with
  Resume, and nothing resumed it.

In the seven earlier runs of the script on CI whose logcat was kept, from 2026-12-08 and 2026-12-09,
the app died 0.45 to 0.70 s after Main's stop. None has a `STOP_FOREGROUND` after the death, nor a
"Background started FGS" line for the service created again, and in each it resumed the recording.

## What the source says

AOSP android16-release, `ActiveServices`, read 2026-12-12:

- `setServiceForegroundInnerLocked`, called by `startForeground` on a service that has been in the
  foreground before (`mStartForegroundCount >= 1`), calls `setFgsRestrictionLocked`, which works the
  right out again only where it was cleared. A service created again keeps the right its last start
  was given, such as the app's being at the top when Resume was tapped.
- `updateForegroundApps` looks over the apps with a foreground service each time one of them moves
  to or from the top (`foregroundServiceProcStateChangedLocked`, called from
  `OomAdjuster.updateUidsLSP`), and each time one starts its first. For an app not at the top it
  asks `isForegroundServiceAllowedInBackgroundRestricted(uid, packageName)`, which is false when the
  uid has no process in the package, and then calls `stopAllForegroundServicesLocked`. That takes
  the service out of the foreground and calls `resetFgsRestrictionLocked`, which clears its right to
  start in the foreground.

That fits the run: Main's stop moved the app from the top, the look it set off ran once the process
had gone, and the service created again had to earn the right anew, from the background, and could
not. The look could equally be set off by another app's foreground service during the second before
the service is created again. That is read from the source, not produced.

## On a local emulator

On the same image on 2026-12-12, with the recording started by the shell's start intent and Main
open:

- Killed with Main at the top (2); straight after Home, or as Home changed the process's
  `oom_score_adj` (9); as the uid's state from `cmd activity get-uid-state`, or the process's cpuset,
  showed it had left the top (12, six of them with `dumpsys activity` running in three loops to keep
  the system busy); a second after it had left (3); and crashed with `am crash` at the top and after
  leaving it (1 each): the service created again resumed the recording every time, and none of them
  logged the service taken out of the foreground.
- Restricted from running in the background (`cmd appops set ... RUN_ANY_IN_BACKGROUND ignore`) for
  0.3 s straight after the kill, which takes the service out of the foreground through the same
  `stopAllForegroundServicesLocked`: the service created again was refused three times in three,
  with CI's lines. The app said the recording had stopped, with Resume, and left no watchdog alarm
  set (`dumpsys alarm`). No new segment had started 100 s later.
- The same with the app on the power-save allowlist (`cmd deviceidle whitelist +...`): the service
  was let into the foreground, `SYSTEM_ALLOW_LISTED`, and resumed the recording, two times in two.

Mechanism of CI's exact timing unconfirmed on a local emulator, which did not lose the race. The
consequence was reproduced, and it is the one the spec gives: where the operating system refuses the
start, the app offers to resume.
