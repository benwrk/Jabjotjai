# Scrubbing the monitor's timeline on the test phone

How the running recording's monitor behaved when a drag on its timeline was cut short, made with
the sensor disconnected, or let go quickly. These are the cases the backlog's "Make scrubbing hold
up when interrupted" found by reading `MonitorViewModel`.

Seen on 2026-12-01 at 20:08 to 20:15, on the test phone (Galaxy S25, Android 17, One UI 9), with
the build installed at 19:33:59 (HEAD 5f9c8ef plus the deep-sleep warning). The strap was worn
and a recording running. Drags were made with `adb shell input motionevent DOWN|MOVE|UP`, rotation
with `settings put system user_rotation` (auto-rotate off), and Bluetooth was turned off with
`cmd bluetooth_manager disable`. Each step was read from screenshots and `uiautomator dump`.

## A drag cut short by rotating the device

**This leaves the monitor stuck in the past until another drag finishes.**

1. The monitor was live, in portrait. A drag on the timeline from the live end to its middle was
   held, the knob at -0:02:38.
2. The device was turned to landscape while the finger was still down. The finger was then
   lifted in the new orientation.
3. The monitor came back in landscape, paused, 2:48 behind.
4. **LIVE did not go live.** At 20:09:24 it stayed paused at the same moment, now 3:13 behind,
   with LIVE grey and the same traces.
5. **Play did not play.** It showed Pause, but between 20:09:50 and 20:10:04 the moment did not
   move: it fell further behind, 3:38. The sweep's cursor moved over the same traces, and heart
   rate, contact and the last RR read "—".
6. **A whole drag mended it.** After a drag that started and finished (`input swipe`), LIVE went
   live at 20:10:35: red, 0:00:00 behind, values shown.

## Scrubbing near "now" with the sensor disconnected

**A held drag near now freezes the screen, and every later position waits until the finger
lifts.**

1. Bluetooth was turned off at about 20:13:00. In an earlier try that day, turned off at 20:10:53,
   the file's last lines were `ble_power`, three `stream_error` and `disconnected`, with nothing
   after them while it stayed off.
2. A drag from the live end to 15 s back, then held about 1 s from now: the screen showed a
   paused moment with "-0:00:00", LIVE grey, its traces and values unchanged for 6 s.
3. **The middle never showed.** Moved to the middle of the timeline (-4:54), still held, the
   traces, the heart rate (89), the RR (670) and the gap count (3) were the same picture as before
   for another 8 s.
4. On lifting the finger there, the middle moment showed within 5 s: -4:55, playing, 86 bpm, gap
   count 0.

The first try at 20:11 moved the knob only within its own touch area, so no drag began, and the
monitor stayed live. That try showed nothing.

## A quick drag from live

**Not seen as the backlog describes it.** A past moment (8:15 behind) was visited, then live
again, then a drag of 80 ms from the live end to 4:23 behind, captured at once with `screencap`.

- **At once:** the waveform rows were blank, the calibration pulse alone. The readouts were
  live's: 84 bpm, RR 706 and a gap count of 6, amber, the live segment's count after the two
  Bluetooth trials. The 4:23-behind moment had none.
- **0.4 s later:** the moment itself, 86 bpm, RR 716, gap count 0, traces drawn.

The earlier visit's picture did not appear, but for under 0.4 s the readouts were live's beside
empty traces.

Screenshots are not kept in the repository.
