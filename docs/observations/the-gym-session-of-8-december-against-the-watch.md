# The gym session of 8 December against the watch

A strength session and the walk after it, recorded by the app with the H10 and by the watch,
compared on 2026-12-09 as the runs of `three-runs-of-4-to-7-december-against-the-watch.md` were.
The watch's FIT files are kept with the recordings, outside the repository. Times are Bangkok's,
UTC+7. Both sessions fall in one recording, `20261208T125309Z-5854`: two segments, 5 h 31 min.

| Activity | Watch's session                     | Distance |
| -------- | ----------------------------------- | -------- |
| Strength | 21:50:09, 10,274 s, sport 10 sub 20 | none     |
| Walk     | 00:46:44, 348 s, sport 11           | 376 m    |

Sport 10 with sub-sport 20 is training, strength, and sport 11 walking, in the FIT profile as
remembered, not checked. Both files passed their CRC.

- **The recording covers both sessions whole.** Its second segment, `20261208T133131Z-9db7`, runs
  from 20:31:31 to 01:24:15 with no gap record and no sensor-time jump; the first ended at 20:31:30
  when an update was installed (`updates-during-a-recording.md`). The sensor reported skin contact
  throughout. Its battery went from 100% to 90%.
- **The watch took its heart rate from the same H10 again.** Second by second, the watch's minus
  the H10's is +0.00 bpm on average and 0.05 bpm apart in absolute terms over the strength session,
  one second of 10,275 off by 3 bpm or more; −0.01 and 0.21 over the walk.
- **The two clocks agree to within a second, and the data cannot say closer.** Both files hold UTC:
  the FIT file in whole seconds, the raw file as the phone's receive time in milliseconds.
  Shifted in steps of 0.05 s over the strength session, the watch's heart rate at its second T
  matches the app's as received between T + 0.45 s and T + 1.45 s: 0.05 bpm apart on average and
  the same value in 94.7% of seconds, against 0.52 bpm and 55.5% with no shift. Every shift inside
  that second fits equally, as both update once a second. The figure adds the clocks' difference
  to the delivery's: ANT+ to the watch, Bluetooth to the phone, and a receive time that comes 1.5
  to 2.1 s after the beat (`the-h10-misses-beats-after-movement-and-in-noise.md`), so the two
  cannot be told apart here. Lining a FIT file up with a recording to the second needs no
  correction, or +1 s; finer needs the beats themselves.
- **The H10 doubled 28 intervals in the strength session**, each doubled in the watch's intervals
  too, so from the sensor's own beat detection; not checked against the ECG. None in the walk.
- **The watch's intervals lost 35 beats** that the H10's Bluetooth stream has whole; 19,140 of
  19,220 intervals match one to one. None in the walk, 653 of 655.
- **Cadence disagrees on the walk**: 135.7 to 135.8 steps a minute from the H10's accelerometer in
  each of five one-minute windows, against the watch's 107.4 to 111.2. On the runs the two were
  within 1. The walk had no foot pod, so the watch's cadence is its own; which is right is not
  known, and the comparison's step-period estimate has not been checked on walking. Mechanism
  unconfirmed.
