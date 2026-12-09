# Running form from the H10's accelerometer against the RD Pod

The four runs of `the-treadmill-run-of-28-november.md` and
`three-runs-of-4-to-7-december-against-the-watch.md`, each recorded by the app with the H10 and by
the owner's Garmin watch with the RD Pod worn, compared again on 2026-12-09 for running form:
cadence, vertical oscillation, ground contact time, its left and right balance, step length, and
distance on a treadmill. This is evidence for the question open in `docs/ideas.md`, under "Running
dynamics from the sensor's accelerometer": how accurate each must be before the app shows it. The
pod is not a true reference (below), so every number here is agreement with it, not accuracy. The
scripts and figures were kept outside the repository; the method below is enough to redo them.

| Run                 | Recording               | Running minutes | Speed     | Cadence (H10) |
| ------------------- | ----------------------- | --------------- | --------- | ------------- |
| 28 Nov, treadmill   | `20261128T151143Z-88c6` | 92              | 3.74 m/s  | 198.2         |
| 4 Dec, outdoors     | `20261204T131706Z-59a5` | 101             | 3.48 m/s  | 192.2         |
| 5 Dec, outdoors     | `20261205T125914Z-e2cb` | 71              | 3.50 m/s  | 193.9         |
| 7 Dec, treadmill    | `20261207T155139Z-58e1` | 92              | 3.76 m/s  | 199.0         |

Speed is the session's distance over its time: the watch's GPS outdoors, the treadmill's display
on the treadmill. Running minutes are the whole minutes compared (below).

## In short

Per minute, within each run: the H10's value minus the pod's on average (bias), the spread of that
difference (standard deviation), and their correlation.

| Measure               | H10 method                            | Bias per run          | Spread        | Correlation      |
| --------------------- | ------------------------------------- | --------------------- | ------------- | ---------------- |
| Cadence               | steps in the vertical acceleration    | −0.39 to −0.48 /min   | 0.21–0.32     | 0.94 to 0.99     |
| Vertical oscillation  | double integration, outdoors          | +3.6, +3.4 mm         | 1.1, 1.4 mm   | 0.90, 0.58       |
| Vertical oscillation  | the same, on the treadmill            | +7.1, +8.9 mm         | 2.4, 2.2 mm   | 0.25, 0.41       |
| Ground contact time   | Patoz et al.'s sacral method          | +1.3 to −7.9 ms       | 1.9–2.9 ms    | −0.07 to 0.64    |
| Balance               | step time, left against right         | +0.2 to +2.4 points   | 0.3–1.4       | −0.17 to 0.66    |
| Step length, distance | steps times a step length from GPS    | see below             |               |                  |

- **Cadence agrees** to within half a step a minute in every minute compared, with a constant 0.2%
  the H10 reads lower that is not explained.
- **Vertical oscillation agrees outdoors** and follows the pod's changes, a few millimetres higher;
  **on the treadmill it does not**: the pod reads 7 mm lower there than outdoors and drifts within
  the run, the H10 neither.
- **Ground contact time's level is set by the method**, from 125 to 217 ms by the definitions
  tried; a published one lands within 8 ms of the pod. Within a run the pod varies by only 2 to
  3 ms a minute, too little for either to follow the other.
- **Balance does not agree**: the pod's moves by 3 to 4 points on the treadmill and not outdoors,
  and the H10 shows no such move.
- **Distance on a treadmill** from steps times a step length calibrated outdoors falls 1.3 to 4.5%
  short of the treadmill's display, depending on the model; the outdoor runs, at one steady pace,
  hold too few minutes at the treadmill's pace to say which.

## How

- **Data.** The `acc` frames of each recording (`docs/raw-format.md`): three axes in mG including
  gravity, 200 Hz and ±8 g as selected, 201.1 to 201.3 Hz by the sensor's timestamps. Each run is
  one segment with no gap. From the FIT files, read with the CRC-checking reader of the earlier
  observation, the per-second records: cadence (field 4 plus fractional field 53, in strides a
  minute, doubled to steps), vertical oscillation (39), stance time (41), stance time balance (84),
  step length (85), speed (73), distance (5) and positions (0, 1).
- **Clocks.** Sensor time was mapped to the phone's monotonic clock by a straight line through the
  lowest receive time minus sample time in each minute (the receive delay is never negative); the
  sensor ran 32 to 34 ppm fast. The monotonic clock was mapped to wall time by their median offset.
  The FIT file holds whole UTC seconds, which agree with the phone's clock to within a second
  (`the-gym-session-of-8-december-against-the-watch.md`). The pod's records lag the H10: shifting
  5 s means of cadence by −10 to +10 s, the watch's record at second T matches the H10's steps at
  T − 3 s on both outdoor runs (correlation 0.96), T − 4 s on 28 November (0.94) and T − 6 s on
  7 December (0.95). As the heart rates of the same files line up within a second, the lag is most
  likely the pod's or the watch's own averaging; mechanism unconfirmed. The shift found for each
  run was applied before every comparison.
- **Directions.** The samples were resampled to a uniform 200 Hz in sensor time. Gravity's
  direction was the three axes low-passed at 0.25 Hz (about 4 s, zero phase); vertical is the
  projection onto it, a specific force reading +1 g at rest. Of the rest, sideways is the
  horizontal direction with most power at half the step frequency, where the trunk sways left and
  right, and forward is perpendicular to both. On all four runs the sensor's x axis lay along
  gravity, pointing down, y sideways and z forward, each within 8°: the sensor sat the same way
  each time. Over whole steps the vertical force must average 1 g; it read 1.007 to 1.012 g, so the
  sensor's vertical scale is within about 1%.
- **Steps.** The vertical force band-passed at 1 to 6 Hz has one peak a step; peaks at least
  0.2 s apart were taken. 99.5 to 100% of steps alternate side by the sign of the sideways
  acceleration at the peak. A step 0.24 to 0.40 s long with a peak above 2 g counts as running;
  0 to 7 steps a run fall outside that, at starts and stops.
- **Per second and per minute.** Per second, the mean of the steps whose peak falls in that second
  (about three), as is or averaged over 5 s. Per minute, whole minutes from the session's start in
  which the pod reads running every second and every H10 step counts as running.

The figures, kept with the scripts: the average step of each run (vertical, forward and sideways
acceleration, ten minutes mid-run, aligned on the vertical peak); every measure minute by minute
for both, one column a run; the difference against speed, minute by minute; and step length
against cadence. What they show is in the text below.

## Cadence

60 s over the mean step time, which is the steps counted over their time.

- **Per minute** the H10 reads 0.41, 0.44, 0.48 and 0.39 steps a minute below the pod (28 November,
  4, 5 and 7 December), 0.20 to 0.25% of 192 to 199: the spread of the difference is 0.21 to 0.32
  and the correlation 0.98, 0.99, 0.94 and 0.98. The two lines in the figure run parallel through
  every change of pace, including the fast finishes.
- **Per second**, with the H10's steps in each second alone, the spread is 1.4 to 1.8 (correlation
  0.73 to 0.78); averaged over 5 s, 0.7 to 0.85 (0.89 to 0.93).
- **The 0.2% is not explained.** It is not the H10's clock, 32 to 34 ppm fast, which would make
  0.007 steps a minute. It is not missed steps: no compared minute has a step longer than 0.40 s.
  It is not that a rate averaged step by step exceeds one from the mean step time: here by only
  0.06 to 0.11 steps a minute. Summed over each session, the pod's per-second cadence comes to
  0.08 to 0.30% more steps than the H10 counted, and the session's total of cycles in the same FIT
  file, doubled, to 0.36 to 0.62% fewer; the watch's two figures differ from each other by more
  than either differs from the H10. Counting steps another way, on video for a few minutes, would
  tell. Mechanism unconfirmed.
- **Speed and setting.** Within runs the difference does not move with speed one way: −0.31 to
  +0.18 steps a minute per 0.1 m/s. It is −0.46 outdoors and −0.40 on the treadmill.

Published: a chest-worn Movesense accelerometer, at 208 Hz, found every foot strike against force
plates, with step time 0 ± 6 ms (correlation 0.97; Martín Gómez et al. 2025, J Biomech 190:112873,
abstract only, read 2026-12-09). No study of the H10 itself in running was found; one checked its
accelerometer standing still, 2.6 to 4.3% off (Lam et al. 2022, Eng Proc 27(1):71, full text, read
2026-12-09).

The comparison of `three-runs-of-4-to-7-december-against-the-watch.md`, by autocorrelation of
five single minutes, gave the same 0.3 to 0.8 steps a minute lower. The walk of 8 December, where
the two disagree by 25 steps a minute, was not part of this; nothing here was tried on walking.

## Vertical oscillation

The vertical force minus its 4 s mean, in m/s², high-passed at 0.5 Hz (second-order Butterworth,
zero phase), integrated, high-passed, integrated and high-passed again; for each step, the highest
point between the lowest near this step's peak and the lowest near the next, less the mean of the
two lows. This is double integration as compared by Gullstrand et al. 2009 (Gait Posture 30:71,
abstract only, read 2026-12-09), whose accelerometer on the sacrum came within 1.5 mm of the centre
of mass systematically and 7 mm at random.

- **Run means**: H10 80.9, 83.8, 82.5 and 80.0 mm; the pod 73.8, 80.3, 79.2 and 71.1.
- **Outdoors** the H10 reads 3.6 and 3.4 mm higher, spread 1.1 and 1.4 mm, correlation 0.90 and
  0.58, and follows the pod's changes, its fall in the last 15 minutes of 4 December among them.
- **On the treadmill** the H10 reads 7.1 and 8.9 mm higher, spread 2.4 and 2.2 mm, correlation 0.25
  and 0.41. The pod's value drifts within each treadmill run, from 75 to 69 mm over the first
  25 minutes and back up to 78 on 28 November, from 77 to 69 mm over the first 30 minutes on
  7 December, while the H10's stays within 79 to 82 mm. The pod reads 7.3 mm lower on the
  treadmill than outdoors on average, the H10 2.7 mm.
- **Which is right on the treadmill is not known.** A meta-analysis found the centre of mass or
  pelvis moving 1.5 cm less on a treadmill than overground at the same speed (95% interval 0.8 to
  2.7 cm, low certainty, in the abstract, where its results give 0.2 to 2.7 cm; Van Hooren et al.
  2020, Sports Med 50(4):785, https://pmc.ncbi.nlm.nih.gov/articles/PMC7069922/, read 2026-12-09),
  and the treadmill runs here were also faster at a higher cadence. That makes the pod's drop the
  more expected direction, but it does not explain its drift within a run, and the H10 measures the
  chest, not the waist: Garmin's manual has vertical oscillation's ranges "slightly different
  depending on the sensor and whether it is positioned at the chest ... or at the waist" (Forerunner
  945, "Vertical Oscillation and Vertical Ratio Data",
  https://www8.garmin.com/manuals/webhelp/forerunner945/EN-US/GUID-E2728EFE-C7BC-418E-A31D-D44FD12D1A4C.html,
  read 2026-12-09).
- **The filter sets the level, not the agreement.** High-passed at 0.3 or 1.0 Hz instead, the run
  means move by 0.1 to 2.2 mm and the correlations by 0.03 at most; at 1.5 Hz, as Eriksson et al.
  used (ISBS 2011, full text, read 2026-12-09), they fall by 9 to 11 mm, since that cuts into the
  stride frequency at about 1.6 Hz.
- **Speed.** Within the outdoor runs the H10's excess grows by 0.8 and 1.7 mm per 0.1 m/s
  (correlation 0.56 and 0.66); on the treadmill +3.3 and −0.6, over a narrower range of speed.

The rough try of `the-treadmill-run-of-28-november.md`, from the step frequency's harmonics, did not
follow the pod (correlation about 0); integrating step by step on 28 November does not either, at
0.25, while on the outdoor runs it does.

## Ground contact time

The pod's ground contact time varies within a run by only 2.2 to 2.7 ms a minute (standard
deviation), from 207.7 ms on 28 November to 222.3 ms on 4 December on average. Several definitions
were tried, all on the vertical force around each step's peak:

| Definition                                                        | H10 minus pod, ms, per run |
| ----------------------------------------------------------------- | -------------------------- |
| Low-passed at 5 Hz, contact while above 30 mG (Patoz et al. 2022) | +1.3, −5.3, −6.4, −7.9     |
| Low-passed at 20 Hz, contact while above 0 g                      | −7.4, −15.7, −10.3, −7.0   |
| Spring–mass sine model (Morin et al. 2005), from the 5 Hz peak    | −36, −44, −44, −44         |
| Low-passed at 20 Hz, above 0.4 g                                  | −43, −53, −53, −50         |
| Low-passed at 20 Hz, above 1 g                                    | −82, −93, −96, −92         |

The sine model takes contact as (π/2) × step time × 1 g over the peak vertical force, from Morin et
al.'s relation of peak force to contact and flight time (J Appl Biomech 21(2):167, 2005). The relation
is as a web search reported it on 2026-12-09; neither the paper nor its abstract was read, so it is a
lead, not a receipt.

So the level is whatever the definition makes it, between 125 and 217 ms, and any one could be
offset to match the pod. The rough try of 28 November, the time not below 400 mG, gave 257 to
269 ms.

- **Patoz et al.'s method**, published for a Movesense accelerometer on the sacrum and applied
  unchanged to the chest: the vertical acceleration low-passed to 5 Hz taken as a force, contact
  while it is above 20 N (here 30 mG, 20 N for about 70 kg; the runner's mass was not used). The
  5 Hz filter here was a fourth-order Butterworth, zero phase, where they truncated a Fourier
  series. Against a force-plate
  treadmill in 100 runners at 9 to 13 km/h it gave a root-mean-square error of 20 ms, a bias of
  −10 to +20 ms by speed and limits of agreement about ±32 ms (Sensors 22(3):784,
  https://www.mdpi.com/1424-8220/22/3/784, full text through a summarising fetch, read
  2026-12-09). Here: run means 209.1, 217.0, 215.1 and 209.0 ms against the pod's 207.7, 222.3,
  221.5 and 216.9; spread 1.9 to 2.9 ms a minute; correlation within runs 0.00, 0.64, −0.07 and
  0.57, and 0.82 across the four run means, both shorter on the faster treadmill runs. Per second,
  averaged over 5 s, the spread is 3.5 to 4.3 ms.
- **The chest's waveform changes within a run.** Above 0 g at 20 Hz, the estimate rose from 200 to
  218 ms through 7 December while the pod's stayed level; the 5 Hz version did not drift. In the
  average step the vertical force rises from below 0 g about 85 ms before its peak of 3.9 to 4.0 g,
  falls through 1 g about 75 ms after it and below 0 g about 110 ms after; between steps it reads
  −0.4 to −0.6 g, not the 0 g of a body in flight, so the sensor on its strap does not move with
  the trunk as one rigid body. Mechanism unconfirmed.
- **Speed.** Within runs the difference moves with speed by −2.9 to +3.2 ms per 0.1 m/s, in no
  consistent direction. Outdoors −5.7 ms, on the treadmill −3.3 ms.

## Balance

Steps were labelled by side from the sign of the sideways acceleration at each step's peak. Which
sign is the left foot was not worked out from the sensor's axes, which were not checked against
Polar's documentation: it was chosen so that the step-time balance agrees with the pod on
28 November, and kept for the others.

- **Contact-time balance** from the Patoz estimate of each step, left over left plus right: run
  means 50.0, 49.7, 49.8 and 50.2% against the pod's 47.3, 50.3, 49.6 and 48.2, unrelated; per minute
  correlation 0.52, 0.55, −0.02 and −0.02, over a spread of only 0.10 to 0.15 points, a tenth of
  the pod's or less. It does not follow the pod.
- **Step-time balance**, each step's time to the next by the side it starts on: run means 49.7,
  50.5, 50.3 and 49.9%, in the same order as the pod's but spread over 0.9 points against its 3.0;
  0.2 to 2.4 points above the pod, spread 0.3 to 1.4 a minute, correlation 0.54, 0.51, −0.17 and
  0.66, with the sign chosen as above.
- **The pod's balance moves on the treadmill**: from about 50% to 46 to 47% after 20 to 30
  minutes on both treadmill runs, while outdoors it stays within 48.8 to 51.2%. The H10's
  step-time balance stays within 49.3 to 50.4% on the treadmill. Mechanism unconfirmed.

Published: Lee et al. 2010 looked for step symmetry with one accelerometer on the sacrum (J Sci
Med Sport 13:559, abstract only, read 2026-12-09); no study validating Garmin's balance against a
reference was found.

## Step length and distance

- **The pod's step length is the watch's speed over cadence**: step length times cadence over speed
  has a median of 1.000 to 1.004 in every second of all four runs, 0.97 to 1.04 for nine in ten. It
  adds nothing to speed. Garmin's "stride length" is a step: "Stride length is the length of your
  stride from one footfall to the next" (the pod's manual, "Running Dynamics",
  https://www8.garmin.com/manuals/webhelp/runningdynamicspod/EN-US/GUID-62A09512-518A-424A-8491-FE2B80CD2091.html,
  read 2026-12-09).
- **Outdoors**, step length is the watch's GPS distance over the H10's steps: 1.0859 m on
  4 December and 1.0822 m on 5 December. The watch's positions summed second by second come to
  0.56 to 0.58% more than its own distance, which smooths them. GPS is not exact either: watches
  were 3.2 to 6.1% off on average, and up to 9% short, in Gilgen-Ammann et al. 2020 (JMIR mHealth
  uHealth 8(6):e17118, abstract only, read 2026-12-09).
- **Outdoors to outdoors**, a constant step length calibrated on one run gives the other's distance
  to −0.41% and +0.32%, and each minute's speed to 0.05 m/s (1.4%). Step length as a line in
  cadence, in the vertical force's spread, in contact time, or in two of these, does no better
  (−0.9 to +1.5%).
- **Outdoors to the treadmill.** The treadmill's displayed distance, 21,110 m and 21,210 m, gives
  1.1329 and 1.1346 m a step, 4.3 to 4.5% longer than outdoors, at 198 to 199 steps a minute
  against 192 to 194 and 3.74 to 3.76 m/s against 3.48 to 3.50. From the outdoor calibration:

| Step length from the outdoor runs            | 28 Nov  | 7 Dec   |
| -------------------------------------------- | ------- | ------- |
| Constant                                     | −4.33%  | −4.47%  |
| A line in cadence                            | −2.72%  | −2.64%  |
| Cadence and the vertical force's spread      | −2.16%  | −2.48%  |
| The 4 outdoor minutes at 196.5 steps or more | −1.27%  | −1.41%  |
| The watch's own distance                     | +6.49%  | −0.30%  |
| 28 November's display per step, on 7 Dec     |         | −0.15%  |

  Outdoors, step length rises with cadence, slowly at first and faster at the top: 1.078 m at 188
  to 192 steps a minute, 1.091 m at 192 to 194, 1.114 m at 196 to 198, and 1.133 m in the one
  minute above 198, the fast finish of 4 December, which matches the treadmill's display. So the
  display is consistent with the outdoor runs' fastest minutes, and the models fall short because
  two runs at one steady pace give a line that does not reach the treadmill's pace. A treadmill's
  belt running slower than its display, or treadmill running differing from overground, would
  also show this way; these runs cannot tell them apart.
- **The watch's own** treadmill distance was 6.5% over the display on 28 November and 0.3% under
  on 7 December. Garmin's manual for the HRM-Pro says its pace calibrates "each time you run
  outside", not indoors, and offers "Calibrate & Save" after a treadmill run
  (https://www8.garmin.com/manuals/webhelp/forerunner945/EN-US/GUID-60BF550F-9C03-4935-AC5C-14A5F59C3E85.html,
  read 2026-12-09); both outdoor runs came between the two treadmill runs. Whether the RD Pod
  calibrates the same way, and whether the correction typed in on 28 November was saved as one, is
  not known.
- **So, could the H10's steps replace GPS on a treadmill?** Calibrated outdoors at the same pace,
  about as closely as two GPS runs agree, 0.3 to 0.4%; at another pace, 1 to 5% off, which these
  runs cannot narrow. Calibrated on a treadmill's display, to the display, 0.15% here, whatever the
  belt's own error.

## What the pod is known to get wrong

From published work found by a web search on 2026-12-09. Read again that day, in the abstract or
the text at the link given: Drobnič et al., Watari et al., Adams et al., Smith et al., and
Yongpraderm et al.'s intraclass correlations. The rest are as the search reported them, leads rather
than receipts: Yongpraderm et al.'s other values, and which device they tested, since the abstract
names only "fitness watches synced with an accelerometer", and Gouttebarge et al. and Gindre et al.

- **Ground contact time**: the RD Pod 81.5 ms short of a force plate at the fastest step rate, and
  about 120 ms at the slowest, while running in place (Drobnič et al. 2023, Sensors,
  https://pmc.ncbi.nlm.nih.gov/articles/PMC10459607/); 0.24 against 0.23 s on an instrumented
  treadmill (Yongpraderm et al. 2024, Thai J Phys Ther 46(2):64); "less than 6 ms of mean bias at
  higher speeds" on a treadmill for "a commercially-available, torso-mounted accelerometer", which
  the abstract does not name (Watari et al. 2016, J Appl Biomech 32(3):306); against motion capture,
  intraclass correlation 0.749, the weakest of "a fitness watch"'s three measures, which reports of
  the study name as a Fenix 2 (Adams et al. 2016, J Orthop Sports Phys Ther 46(6):471). Waist-worn
  accelerometers of other makes read contact time about a third short (Gouttebarge et al. 2015;
  Gindre et al. 2016).
- **Vertical oscillation**: 16.3 to 17.6 mm above that from force plates (Watari et al. 2016); 3.2 cm
  above an instrumented treadmill's (Yongpraderm et al. 2024); on a treadmill, 10.7 cm from the pod
  and 10.8 cm from the HRM-Pro chest strap, not different from each other, against 9.4 cm from video
  of a marker at the base of the neck, C7 (Smith et al. 2022, PLoS One 17(11):e0277810,
  https://journals.plos.org/plosone/article?id=10.1371/journal.pone.0277810). So Garmin's chest strap
  and pod agree with each other better than either agrees with a reference.
- **Step length**: 1.10 m against 1.01 m on an instrumented treadmill (Yongpraderm et al. 2024).
  Here it is the watch's speed over cadence, so as good as the speed: GPS outdoors, and indoors an
  estimate that was 6.5% over on 28 November.
- **Cadence**: intraclass correlation 0.931 against motion capture (Adams et al. 2016) and 0.99
  against an instrumented treadmill (Yongpraderm et al. 2024). Here 0.2% above the H10's count,
  unexplained (above).
- **Balance**: nothing found.
- **Here, on the treadmill**: its vertical oscillation and balance drift within each run, by 6 to
  8 mm and 3 to 4 points, and do not outdoors; the H10 shows neither. Mechanism unconfirmed.

## What four runs cannot say

- One runner, one pod, one strap, about one pace: run means 3.48 to 3.76 m/s, minutes 3.24 to
  3.88. Nothing here says how any measure behaves at an easy pace, in intervals, uphill or when
  tired beyond what these runs held, or for anyone else.
- Two settings, two runs each. The treadmill of 28 November was at 1% incline; the incline and the
  treadmill of 7 December were not noted. The outdoor route was flat.
- The pod is the only comparison, and published work puts Garmin's vertical oscillation 1.3 to
  3.2 cm above references and its contact time from 80 ms short to 10 ms long. Agreement with it
  is agreement with those errors.
- The pod's lag, 3 to 6 s, was found by correlating cadence; how the watch averages its records is
  not documented in what was read.
- The left foot's sign was chosen from the pod, not from the sensor's axes.
- Within a run, ground contact time and balance hardly vary, so a correlation near zero there says
  little about either method; the run means, four points, carry the comparison.
- Only four outdoor minutes reached the treadmill's cadence, so step length at that pace rests on
  them.

## What each option would mean in practice

The options of `docs/ideas.md`, measure by measure, as these runs bear on them.

- **As good as Garmin's.** Cadence meets it now. Ground contact time meets it in level with a
  published method applied unchanged, within 8 ms a run, but no method here follows the pod's
  small changes within a run. Vertical oscillation meets it outdoors and not on the treadmill.
  Balance does not. Step length outdoors is GPS's; on a treadmill, from outdoor calibration, 1.3 to
  4.5% short of the display, against the watch's +6.5% and −0.3%. Cheap to keep checking, since
  every run with the pod is a test; but the bar includes the pod's treadmill drift and its
  unexplained 0.2% in cadence, and the H10 would be tuned to them.
- **Against a true reference.** Per measure: steps counted on video for cadence; slow-motion video
  of the feet at 240 frames a second for contact, to about 4 ms; video of a marker on the chest and
  one on the sacrum, against a scale, for vertical oscillation, which would also show what the pod
  measures; the belt's length times its turns in a timed minute for distance. One session on a
  treadmill at three or four speeds would cover all four. Published methods bound what is
  reachable: contact time from the sacrum came within 20 ms (Patoz et al.), and from the chest is
  unlikely to do better; vertical displacement from the sacrum within 1.5 mm systematic and 7 mm at
  random (Gullstrand et al.).
- **Shown with its uncertainty.** Possible now with these numbers: cadence ±0.3 steps a minute over
  a minute, ±0.8 over 5 s; vertical oscillation ±1 to 1.5 mm outdoors against the pod, plus an
  offset of a few millimetres between the H10 and the pod and up to 3 cm between Garmin's and a
  reference's; ground
  contact time about ±20 to 30 ms in level, a few milliseconds from run to run; treadmill distance
  ±5% from outdoor calibration at another pace. For contact time and vertical oscillation that
  uncertainty is wider than the changes a runner looks for, so the number shown would be mostly
  the method's choice.
- **Not shown.** Balance is the clearest case: the H10's contact-time balance does not follow the
  pod, its step-time balance shows a third of the pod's spread, and nothing was found validating
  the pod's own. Ground contact time is the next: its level is set by a threshold, not by the data.
