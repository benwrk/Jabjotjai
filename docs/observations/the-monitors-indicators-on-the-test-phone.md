# The monitor's indicators on the test phone

Whether the running recording's monitor follows what its indicators show while it stays open: the
clock's 12- or 24-hour format, the time zone, and a stop question left unanswered. These are the
cases the backlog's "Keep the monitor's indicators current" found by reading.

Seen on 2026-12-01 at 20:15 to 20:21, on the test phone (Galaxy S25, Android 17, One UI 9), with
the build installed at 19:33:59 (HEAD 5f9c8ef plus the deep-sleep warning). The screen was rebuilt
by turning the device (`settings put system user_rotation`, auto-rotate off), and the clock was
read with `uiautomator dump`. Every setting was put back afterwards.

## The clock's format and time zone

**Neither shows until the screen is rebuilt.**

- **The 12/24-hour setting:** set to 12-hour at 20:16 (`settings put system time_12_24 12`), the
  monitor still read "01/12/2026 20:16:12". Rebuilt by turning the device, it read "8:16:19 pm".
  Set back to 24-hour, it kept "8:16:26 pm" until rebuilt again, then "20:16:33".
- **The time zone:** set to Asia/Tokyo at 20:16 (auto time zone off, `cmd alarm set-timezone`),
  the monitor still read 20:16:49. Rebuilt, it read 22:16:57. Set back to Asia/Bangkok, it kept
  22:17:05 until rebuilt, then 20:17:12.

## A stop question left unanswered

**It greets the next recording's monitor.**

1. With a recording running and the app in the background, the notification's Stop opened the app
   at "Stop recording?" (20:18:2x).
2. Home was pressed, leaving it unanswered.
3. The recording then ended without the question: the app was set to Restricted, and the
   operating system stopped the idle capture service at 20:19:54. The `end` record,
   `service_destroyed`, was written at 20:20:04, and the process stayed alive (the same pid
   throughout).
4. The battery setting was put back to Optimised and the app opened at 20:20: Main showed no
   question.
5. **New recording at 20:21 opened straight onto "Stop recording?"**, the old question, over the
   new recording's monitor. "Keep recording" dismissed it, and the new recording went on.

Screenshots are not kept in the repository.
