# The H10's RR intervals miss beats after movement and in noise

The heart-rate stream's RR intervals come from the sensor's own beat detection, and it stops
counting beats for a few seconds after movement disturbs the ECG. Each such stretch reads as one
long RR interval, which looks like a pause in the heart but is not one.

Seen in every case on the first night, segment `20261127T215128Z-68c3` (2026-11-28, 04:51 to
13:23, an H10 with firmware 5.0.0, the firmware revision its `device_info` events give). All five
RR intervals over 2 s were checked against the ECG and the accelerometer around them, on
2026-12-01, with the sensor's beats aligned to the ECG as below:

| Time (UTC+7) | RR interval | Fit of the beats after it | QRS uncounted inside | What the ECG shows                                   |
| ------------ | ----------- | ------------------------- | -------------------- | ---------------------------------------------------- |
| 06:56:49     | 2,833 ms    | 14 of 14, next best 10    | 4, 3 expected        | Movement, the ECG at its limits just before          |
| 07:36:01     | 3,489 ms    | 12 of 16, next best 11    | 4, 4 expected        | Movement, the ECG at its limits just before          |
| 10:46:21     | 6,150 ms    | 13 of 13, next best 6     | 8, 8 expected        | Turning over, the ECG at its limits for six seconds  |
| 11:13:54     | 6,179 ms    | 12 of 13, next best 5     | 9, 9 expected        | Movement, then a clean ECG through the whole interval |
| 11:42:42     | 3,024 ms    | 15 of 16, next best 9     | 5, 4 expected        | Movement, the ECG at both limits just before         |

Each starts at the movement and ends on a QRS, with R waves at the usual rate between. The fit at
07:36 does not tell one placement from the next a beat away, and the one extra QRS at 06:56 and at
11:42 is likely an artifact counted as one. Why the sensor's detection takes 3 to 6 s to recover
is not known: it is the sensor's firmware, and Polar does not document its beat detection;
mechanism unconfirmed.

Lifting, it misses single beats in the heaviest sets. In the strength session of 2026-12-08,
recording `20261208T125309Z-5854`, 29 intervals were over 1.6 times the median of the five on each
side, every one inside a set or within 10 s of its end, none in the rests: 16 in the five sets of
bench press at 109 kg, 7 in two at 49 kg, the other 6 in five other sets. Each is twice its neighbours
but one, three times. In the ECG, 10 s around each, a simple peak detection finds QRS a median 0.42
to 0.55 s apart, none over 1.1 times the median: the heart did not skip. The ECG stayed far from
the extremes the files reach elsewhere, the limits of its 14-bit codes at ±19.1 to ±21.6 mV as their
scale changes (`the-h10s-ecg-and-rr-against-polars-specification.md`), running from −3.6 to +3.4 mV
over the session; during sets it carried noise, median 10 µV against 3.7 µV at rest between 35 and
60 Hz, and baseline dips as deep as −3.5 mV, through which the QRS stay visible. The sets come from the
watch's FIT file. That the noise is the chest muscles' own is the usual explanation for a chest strap,
not checked here; mechanism unconfirmed.

Running, it misses single beats instead. In the treadmill run of 2026-11-28, recording
`20261128T151143Z-88c6`, 64 intervals were 2.0 times the median of the five on each side, and the
ECG around each, 8 s either side with 38 to 41 QRS, has no two QRS more than 1.34 beats apart: the
heart did not skip, so each is a beat the sensor missed. Placed by receive time, the run's rhythm
was too regular to say which beat: about 45 beats fit the placement one beat away nearly as well.
Placed on the sensor's own clock instead, the ECG by its `t_ns` and the sensor's beats chained from
`rr_1024`, about 660 beats around each fit the QRS to 3 to 4 ms, and the beat it missed had one of
the weakest QRS of its window at 55 of the 64 (the bottom quarter by steepest slope, against 16 by
chance), which a wrong placement could not give; it sat in the noisiest quarter at 29 (against
16). Only 8 of the 64 placements are decisive on their own, the next beat's fit 1.5 times worse.
64 missed of about 16,400 is 99.6% counted, close to the 99.4% published for the H10 in hard
exercise (read 2026-11-30; `the-treadmill-run-of-28-november.md` has the details and sources). The
misses grew through the run: 2 in its first 20 minutes, 62 after.

So:

- Treat an RR interval of a few seconds next to movement as missed beats, never as a pause, until
  the ECG says otherwise.
- Anything derived from RR intervals (heart-rate variability, pauses, arrhythmia) should find beats
  in the ECG itself, or at least check long intervals against it; the ECG keeps the beats the
  sensor missed.
- The heart-rate frames carry no sensor time, and arrive on the sensor's own schedule, so beats
  chained from their RR intervals and placed by a frame's receive time (`mono_ns`) are off from
  the ECG, placed the same way, by an unknown shift: 1.5 to 2.1 s in these five. A first look at
  the strips placed that way put the sensor's beats far from the R waves. Here the shift was
  found per interval by sliding the chain of beats after it, up to 11 s, to fit the steepest slope
  of each QRS found in the ECG, counting the beats that land within 30 ms of one. The strips were
  drawn for the check and not kept.
