# Three runs of 4 to 7 December against the watch

Three runs, each recorded by the app with the H10 and by the owner's Garmin watch with the RD Pod
worn, compared on 2026-12-08 as the treadmill run of 28 November was
(`the-treadmill-run-of-28-november.md`). The watch's FIT files are kept with the recordings,
outside the repository. Times are Bangkok's, UTC+7.

| Run                 | Recording               | Watch's session                         | Distance  |
| ------------------- | ----------------------- | --------------------------------------- | --------- |
| 4 Dec, outdoors     | `20261204T131706Z-59a5` | 20:18:38, 6,070 s, GPS                  | 21,115 m  |
| 5 Dec, outdoors     | `20261205T125914Z-e2cb` | 20:00:05, 4,313 s, GPS                  | 15,085 m  |
| 7 Dec, on treadmill | `20261207T155139Z-58e1` | 22:54:58, 5,637 s, sub-sport treadmill  | 21,210 m  |

How: the FIT files were read with a reader written for the purpose, which checks each file's CRC;
all four files passed. Run on the 28 November file, it gives the numbers in that observation again:
heart rate within 0.19 bpm, 64 doubled H10 intervals, about 70 more doubled in the watch's
intervals that the H10 has whole, the same running dynamics and 21,110 m. One difference: 63 of
the 64 are doubled in the watch's intervals too, not all 64.

- **Each recording covers its run whole.** Each is one segment, started 50 to 198 s before the
  watch's session and stopped after it, with no disconnection, no gap record and no sample missing
  by the sensor's timestamps. The H10's RR intervals inside each session add up to the session's
  length, 6,070, 4,315 and 5,640 s.
- **The watch took its heart rate from the same H10, over ANT+.** Its device information names a
  heart-rate sensor (device type 120) of manufacturer 123, which is Polar in the FIT profile as
  remembered, not checked. Second by second, the watch's heart rate minus the H10's is −0.01,
  −0.01 and −0.02 bpm on average, 0.18, 0.09 and 0.31 bpm apart in absolute terms. The clocks
  agree to the second on 4 and 5 December; on 7 December the best fit is 1 s apart, with
  0.15 bpm.
- **The H10 doubled few intervals**: 3, 0 and 7 about twice their neighbours, against 64 on
  28 November, and each of them is doubled in the watch's intervals too, so they come from the
  sensor's own beat detection. Whether each is a missed beat, as every one on 28 November was, has
  not been checked against the ECG.
- **The watch's intervals lose beats the app's have whole**: 58, 45 and 73 of its intervals are
  doubled where the H10's Bluetooth stream has two. Matched one to one, 16,828 of 16,965, 11,956
  of 12,050 and 15,585 of 15,746 intervals agree. Why the watch loses them over ANT+ is not known;
  mechanism unconfirmed. The watch also logs intervals for 154 to 246 s past each session's end,
  most likely after its timer stopped; not checked.
- **Cadence from the H10's accelerometer reads lower than the watch's** in every one of five
  one-minute windows per run, by 0.3 to 0.8 steps a minute: 190.9 to 194.5 against 191.4 to 194.9
  on 4 December, 192.5 to 195.0 against 193.1 to 195.8 on 5 December, 198.1 to 199.9 against
  198.7 to 200.3 on 7 December. The same comparison on 28 November gives 0.4 to 0.6 lower. The
  sensor's clock running 34 ppm fast would account for about 0.007; mechanism unconfirmed.
- **The accelerometer delivered more samples a second while running**, by the sensor's
  timestamps: 201.14, 201.17 and 201.26 over each whole run recording, against 200.77 and 200.95
  over the two nights recorded between them, `20261201T173953Z-eef7` and `20261204T202533Z-ca36`.
  ECG was 130.02 to 130.04 in all five. Why is not known; mechanism unconfirmed.
- **The RD Pod's running dynamics are in nearly every second** of all three:

| Run   | Vertical oscillation | Ground contact | Vertical ratio | Balance, left | Step length | Speed    |
| ----- | -------------------- | -------------- | -------------- | ------------- | ----------- | -------- |
| 4 Dec | 80.2 mm              | 222 ms         | 7.20%          | 50.3%         | 1.09 m      | 3.48 m/s |
| 5 Dec | 79.2 mm              | 221 ms         | 7.13%          | 49.6%         | 1.08 m      | 3.50 m/s |
| 7 Dec | 71.1 mm              | 217 ms         | 6.13%          | 48.2%         | 1.13 m      | 3.75 m/s |

The two outdoor runs also hold the watch's GPS positions, from which distance, and so step length,
could be worked out apart from the watch's own estimate, which the treadmill run of 28 November
could not offer.
