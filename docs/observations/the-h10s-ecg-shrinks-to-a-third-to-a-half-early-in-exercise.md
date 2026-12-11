# The H10's ECG shrinks to a third to a half early in exercise

In each of five runs and one gym session, the ECG's R and S waves fell to 30 to 50% of their level
over a few minutes, early in the exercise, and stayed there. The skin-contact flag stayed on
throughout. In the runs, heart rate and the chest's angle barely changed across the fall. The beat's
shape barely changed either: it shrank more than it changed. What causes it is not known; mechanism
unconfirmed.

Measured on 2026-12-11 on the median beat of each minute, from the raw files of five runs, one gym
session, four nights and a stretch at rest. The scripts are kept outside the repository.

## How it was measured

Beats were found in the ECG, and a median beat was taken for each minute, interpolated onto a finer
time grid than the 130 Hz samples. Each median beat was measured from its own baseline, the median of
its flattest 30 ms between 110 and 35 ms before the R wave:

- **R**: the highest point within 25 ms of the R wave.
- **S**: the lowest point in the 70 ms after it.
- **T**: the highest point from 110 ms after R to the end of the beat's window.
- **R to T peak**: the time between them.
- **The level after S**: the level 60 ms after the S wave's lowest point.
- **The main spike's width**: from where the slope first reaches 0.3 times its peak to where it last
  does, within 60 ms of R. It is about 48 ms here. It is a measure of the spike's shape, not a QRS
  duration as a clinical reading would give one.

The fall's start is counted from the start of the exercise. Its length is the time from 90% to 10%
of the way between the level before and the level after.

## The fall

| Session              | Starts, min in | Lasts, min | Level after | R     | S     | T     | Heart rate, bpm | Chest's angle | Median beats correlate |
| -------------------- | -------------- | ---------- | ----------- | ----- | ----- | ----- | --------------- | ------------- | ---------------------- |
| Run, treadmill       | 10.6           | 2.8        | 31%         | ×0.30 | ×0.29 | ×0.44 | 163 → 167       | 1.1°          | 0.996                  |
| Run, outdoors        | 12.9           | 4.8        | 44%         | ×0.42 | ×0.50 | ×0.90 | 159 → 166       | 0.7°          | 0.953                  |
| Run, outdoors        | 10.4           | 4.6        | 44%         | ×0.45 | ×0.48 | ×0.67 | 156 → 163       | 1.1°          | 0.992                  |
| Run, treadmill       | 13.5           | 4.6        | 36%         | ×0.37 | ×0.41 | ×0.47 | 160 → 165       | 0.8°          | 0.989                  |
| Run, treadmill       | 9.5            | 3.1        | 44%         | ×0.43 | ×0.50 | ×0.46 | 160 → 168       | 1.3°          | 0.991                  |
| Gym, strength        | 17.4           | 5.4        | 48%         | ×0.49 | ×0.34 | ×0.65 | 117 → 105       | 23.7°         | 0.979                  |

"Level after" is the beat's level after the fall as a share of its level before. R, S and T give each
wave's height after against before. "Chest's angle" is how far the chest's tilt, from the sensor's
accelerometer, moved across the fall. The last column is the correlation of the median beat before
the fall with the median beat after it.

- **Where it starts and how long it takes**: 9 to 14 minutes into the runs and 17 minutes into the gym
  session. The fall takes 2.8 to 5.4 minutes.
- **Heart rate and the chest's angle**: in the runs, heart rate rose 4 to 9 bpm across the fall, and
  the chest's angle moved 0.7 to 1.3°. In the gym session heart rate fell 12 bpm, and the angle moved
  24°.
- **Skin contact**: the sensor reported skin contact in every minute around each fall.
- **The QRS shrinks more than T**: R to 0.30 to 0.49 of its height, S to 0.29 to 0.50, T to 0.44 to
  0.90.
- **The shape barely changes**: the main spike's width changes by 1.3 ms or less, and the median beats
  before and after the fall correlate at 0.953 to 0.996.
- **It does not come back**: in none of the six had the level recovered by the end of the recording.

## What may cause it

Not known. Sweat, or a change in the electrodes' contact with the skin, would fit a fall in height
with little change of shape. Nothing recorded shows either: the sensor's contact flag stayed on, and
nothing else in what the app records measures the contact. Mechanism unconfirmed.

The likeliest explanation is the strap's fabric, drenched with sweat by then, conducting between the
two electrodes and shunting part of the signal. A later treadmill run fits it from both ends. Its ECG
was too poor to find beats for 2 min 39 s from just after the first steps, with noise at the step rate and the
QRS at full height, as a strap not yet wet would give; then its R wave fell by half about 11 minutes
in (`detector-agreement-finds-where-the-h10s-ecg-is-too-poor-to-use.md`). The backlog's "See whether
a drenched strap shrinks the H10's ECG" tests it.

## What else moves the beat

- **Lying position at night.** Within one night, changes of lying position move S by 27 to 54% and
  the level after S by 84 to 127 µV. From night to night, the standard deviations are 49 µV for S and
  7.5 µV for the level after S.
- **Heart rate.** After the fall, R to T peak shortens by 67 ms between 99 and 174 bpm. Heart rate
  alone accounts for 90% of its variation (R² 0.90).

## What it means for analysis

- **Amplitudes compare only within one phase of one session.** The fall changes a beat's height by
  half or more, and a change of lying position moves S and the level after S far more than they vary
  from night to night.
- **Timing and shape carry across sessions.** R to T peak, taken against heart rate, does. So does
  the median beat's shape, compared at a matched heart rate.

## Limits

- **One lead, one person, one sensor.**
- **130 Hz.**
- **The sensor's band**: about 0.7 to 40 Hz, as Polar's specification gives it, "with moistened
  ProStrap" (`the-h10s-ecg-and-rr-against-polars-specification.md`).
- **Not a clinical ST test.** The level after S here is a feature of one chest lead, not an ST
  measurement as a clinical exercise test would make one.
