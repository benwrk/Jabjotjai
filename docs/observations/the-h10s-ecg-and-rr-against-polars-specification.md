# The H10's ECG and RR against Polar's specification

What the H10's ECG and RR intervals are, as delivered, set beside the one Polar document found that
specifies the ECG. Prompted by a study-platform vendor's blog post about the H10 (weguide.health,
updated 2026-10-21, read 2026-12-09), whose figures for the ECG cite no source; they turn out to be
Polar's. Read on 2026-12-09 from every recording the owner keeps outside the repository: 202 segments
from 2026-11-27 to 2026-12-08, one H10 with firmware 5.0.0, SDK 9.0.0, schemas 1.0 to 2.1, 41.8 million
ECG samples, about 89 h; with the beats found by the analysis behind
`four-r-peak-detectors-on-the-h10s-ecg.md` and by a training analysis of the same recordings. The
scripts are kept with the recordings, not in the repository. Times are Bangkok's, UTC+7. Nothing here is
a medical reading, and nothing here is accuracy against an independent ECG: there was none.

## Polar's specification

Polar's SDK repository holds `technical_documentation/H10_ECG_Explained.docx` (polar-ble-sdk on GitHub,
master, read 2026-12-09; the file's own metadata says it was last modified 2019-03-05). Its "H10
Technical Specification":

- "ECG recording = single-lead"
- "Input impedance = 2 MΩ (with moistened ProStrap)"
- "Bandwidth = 0.7 - 40 Hz (with moistened ProStrap)"
- "Dynamic input range = +- 20 000 µV"
- "Sample rate = 130 Hz ± 2% (Tamb = +20 … +40 °C)", "130 Hz ± 5% (Tamb = -20 … +70 °C)"
- "Accurate timestamps of samples available"

So the H10's ECG range, which the notes before this one found no Polar document for, has one; the
files' extremes, below, are the limits of the values' representation, near that range. The SDK's page
for the sensor (`documentation/products/PolarH10.md`, read 2026-12-09) says its offline recording
"supports HR with one second sampletime", one recording at a time, and lists no ECG for it.

## Rate

Samples delivered per second by the sensor's own timestamps, over each stretch with no step back and no
step of more than four sample periods, in stretches of 10 minutes or more:

- **130.012 to 130.069 Hz in 47 of 49 segments**, +0.01% to +0.05%: far inside ±2%. The nights sit at
  130.041 to 130.048. Per 10 minutes, in each of the four runs the rate fell as the run went on, from
  130.03–130.06 to 130.00–130.02, while the accelerometer's rose, from about 200.9 to 201.2–201.4 Hz;
  through the nights the accelerometer's wandered between 200.55 and 201.27 Hz and the ECG's stayed
  between 130.02 and 130.07. The two rates moving in opposite directions means they are not paced by one
  clock. Polar ties the ECG's tolerance to ambient temperature, which was not measured; mechanism
  unconfirmed.
- **The other two lost samples without a record, as did a third.** In three segments the ECG's
  timestamps step by 2 to 10 sample periods inside a frame, with no record:
  `20261201T084344Z-5946` at 15:51 (584 samples, which makes it read 129.26 Hz),
  `20261128T121407Z-ea1f` at 19:36 (73), and `20261129T191645Z-e9b0` around its reconnections between
  09:27 and 09:35 (7,738). A reader looking for breaks at four periods misses the steps of 2 to 4
  periods, and counts each frame that steps by 5 to 10 as 73 breaks, one per sample. Corrected: this
  note first counted 4,453 samples, only the frames stepping by 2 to 4 periods; they are 8,395, whole
  frames lost while connected, which the SDK's stamps spread over the hole, as
  [the H10's ECG loses whole frames while connected](the-h10s-ecg-loses-whole-frames-while-connected.md)
  shows.
- **Every ECG frame holds 73 samples, every accelerometer frame 36**, in every segment.
- **In each frame all stamps but one are multiples of 128 ns** (72 of 73, 35 of 36). That fits the SDK
  working the in-between stamps out as doubles, whose step near 6 × 10^17 ns is 128 ns; not checked in
  its source. It is far below a sample period.

Over the ten segments with an hour or more of unbroken ECG, the sensor's clock ran 28.8 to 34.0 ppm fast
against the device's monotonic clock, as single recordings showed before
(`running-form-from-the-h10-against-the-rd-pod.md`).

## Values

- **Fourteen-bit codes.** Every `settings` event offers and selects `bits: 14` for the ECG (16 for the
  accelerometer). Every value in the files is trunc(k × FS / 8192) for an integer code k, rounded toward
  zero, so the values come in steps of 2 or 3 µV and never 1: near zero in `20261208T115402Z-9553`, for
  example, 0, 2, 4, 7, 9, 11, 14. A PMD frame carries each ECG sample in three bytes (Polar's PMD
  specification as a search result quoted it, "3B", "µV"; the document itself could not be fetched), so
  the values are 24-bit numbers holding 14 bits.
- **FS, the microvolts given for code 8192, is n × 100/3 µV and changes.** Found by testing, in each 15
  s of ECG, which n makes every value such a value. In these files it took 15 values from 19,133⅓ to
  21,600 µV, 19,300 for 3,521 of about 5,300 minutes. It differs between segments, and changed within a
  segment 8 times:

| Segment | Time | From, µV | To, µV | Scale | R waves, µV | R waves, codes |
| --- | --- | --- | --- | --- | --- | --- |
| `20261127T125612Z-0a20` | 27 Nov 19:58 | 21,600 | 19,300 | ×0.894 | ×0.880 | ×0.985 |
| `20261127T215128Z-68c3` | 28 Nov 05:04 | 19,466⅔ | 19,300 | ×0.991 | ×1.007 | ×1.016 |
| `20261128T151143Z-88c6` | 28 Nov 23:05, running | 19,300 | 19,133⅓ | ×0.991 | ×0.973 | ×0.981 |
| `20261129T191645Z-e9b0` | 30 Nov 04:16 | 20,000 | 19,300 | ×0.965 | ×0.961 | ×0.996 |
| `20261130T212756Z-2112` | 1 Dec 04:34 | 19,400 | 19,300 | ×0.995 | ×0.995 | ×1.000 |
| `20261201T173953Z-eef7` | 2 Dec 01:52 | 19,633⅓ | 19,300 | ×0.983 | ×0.966 | ×0.983 |
| `20261204T202533Z-ca36` | 5 Dec 08:04 | 19,666⅔ | 19,300 | ×0.981 | ×0.963 | ×0.981 |
| `20261208T133131Z-9db7` | 8 Dec 22:04, in a set | 19,600 | 19,300 | ×0.985 | ×0.785 | ×0.798 |

  The R waves are their median height in the minute before against the minute after. Where the change is
  large enough, or the ECG steady enough, to tell (the first, fourth and fifth), the codes run on and
  the microvolts jump by the scale's ratio: on 27 November the scale changed between one sample and the
  next at 19:58:05, and the R waves' median height went from 2,190 to 1,926 µV while in codes it held.
  So microvolt amplitudes from this sensor are not on one scale: across a change they step by up to 11%,
  which the body did not do. Seven of the eight changes end at 19,300. Nothing read documents why;
  mechanism unconfirmed.
- **The extremes are the codes' limits.** Each segment's most extreme values are codes −8192 and +8191
  at the scale in force: −21,600 and +21,597 µV at 21,600; −19,300 and +19,297 at 19,300; −19,600 and
  +19,597; −19,166 and +19,164; +19,664 and +19,797 µV. They are held flat for up to 1,503 samples (11.6
  s, `20261208T111642Z-d060` at 18:16). So the extremes that `four-r-peak-detectors-on-the-h10s-ecg.md`
  leaves out, 19 mV or more either way, run from ±19.1 to ±21.6 mV with the scale. Which stage
  saturates first is not known.
- **An offset.** The ECG's mean over still minutes is +86 to +92 µV in every recording and condition
  read.

## Passband

Medians of periodograms of stretches with skin contact and no value at 15 mV or more: asleep and still
(five nights, 1,568 one-minute windows), at rest, in lifting sets, and running (480 minutes).

- **A steep low-pass from about 35 Hz.** Against each source's level at 20 to 30 Hz:

| Hz | 30–35 | 35–40 | 40–45 | 45–50 | 50–55 | 55–60 | 60–65 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Asleep, dB | −4.0 | −7.2 | −12.5 | −21.1 | −31.2 | −43.5 | −50.1 |
| Running, dB | −1.2 | −3.4 | −8.2 | −16.1 | −25.7 | −36.2 | −42.9 |
| Lifting sets' excess over sleep, dB | +3.4 | +0.8 | −4.2 | −12.1 | −23.1 | −33.2 | −46.0 |

  The sets' excess is mostly the chest muscles' noise, which rises into 35 Hz and then falls by 40 dB in
  25 Hz, the same shape as the ECG asleep: that is the sensor's response, not the sources'. It fits
  Polar's 40 Hz. At 60 to 65 Hz the ECG asleep is within a factor of three of the noise of a 2.36 µV
  step.
- **The low end is not pinned down.** Asleep, under 0.1% of the power lies below 0.7 Hz, with breathing
  showing near 0.2 Hz some 20 dB under the heart rate's fundamental. In median beats of five nights
  (4,763 to 13,681 beats each) and of rest (240), the trace undershoots after the T wave and climbs
  back, still 16 to 31 µV below its level before the QRS 0.6 s after the R wave, as a high-pass makes
  it; a physiological negative tail of the T wave cannot be ruled out. Read as a first-order high-pass,
  with the input level in the PR segment and late in the TP segment taken to be equal, it gives a time
  constant of 0.22 to 0.60 s, a corner of 0.27 to 0.73 Hz; three microvolts' error in the trace's zero
  moves that by a factor of two, so this is a range consistent with Polar's 0.7 Hz, not a measurement of
  it. P and T waves show in every night's median beat.

## RR intervals

- **Timed at 1/1024 s or finer.** `rr_1024` takes every value from 500 to 1,300 but one, including the
  one in 42 that a beat timer counting whole milliseconds could never give. The SDK's `rr_ms` is it in
  milliseconds rounded to the nearest. Polar's white paper ("Polar H10 Heart Rate Sensor System",
  2019-11-11, read 2026-12-09) says the signal processing "has to detect QRS complex accurately with sub
  millisecond resolution".
- **One timing with the ECG.** Against the same intervals between R peaks found in the sensor's own ECG
  (the training analysis's detector, placed between samples by a parabola), the sensor's intervals
  differ by +0.00 to +0.02 ms on average in all 11 recordings compared; SD 0.37 to 0.41 ms asleep, 95%
  within ±0.7 ms; 0.98 to 1.65 ms running. A beat time rounded to 1/1024 s alone gives 0.28 to 0.40 ms,
  so asleep the two outputs agree as closely as the RR's step allows. This is consistency between two
  outputs of one sensor, not accuracy against a laboratory ECG.
- **DFA alpha1 from the ECG's beats reads lower in runs.** In 2-minute windows of four runs (heart rate
  median 168, alpha1 0.2 to 0.5), alpha1 from the sensor's RR exceeded alpha1 from the ECG's beats by
  11% on average, 95% limits −10 to +33%, with beats placed between samples; by 25%, limits −11 to +61%,
  with beats on whole samples (Elgendi's detector). Timing scatter in beat times makes successive
  intervals anti-correlated and lowers alpha1, so beats taken from the 130 Hz ECG for alpha1 need
  sub-sample timing, and even then read low. Schaffarczyk et al. (Sensors 2022;22(17):6536, read
  2026-12-09 through a summary) report the H10 against a 500 Hz ECG at high intensity as "8.6% (LoA:
  58.1 to −40.9%)".

## Dropouts

In all 15 dropouts in these files, 12.8 to 320.6 s long, the ECG resumed in the same segment at the
sensor's current time: where the sensor's clock ran on (8 of them), its jump across the dropout equals
the gap in receive time less one frame (0.54 to 0.84 s). Nothing from a dropout arrived later, so a
dropped link cost the seconds of the drop and no more.
