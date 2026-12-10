# Five on-time beats of a different shape in a treadmill run

In one treadmill run, five beats came when a beat was due but had a different shape from the beats
around them. Neither the sensor's own beat detection nor the four most used R-peak finders found any
of them. The beat classifiers tried disagreed about them. What they are is not known. A single chest
lead at 130 Hz cannot settle it, and no clinical label is given to them here.

Analysed on 2026-12-11 from the raw file and a watch's FIT file of the same run. The recording, the
watch's file and the scripts are kept outside the repository. The three figures in `figures/` were
drawn from the raw file, at the scales each one states. Times are run minutes, counted from the start
of the watch's session.

## The run

- **The recording**: a 69-minute treadmill run at about 168 bpm, recorded with the 0.13.0 release on
  the test phone. It is one segment, with no gaps and no frames lost.
- **The ECG is continuous**: no step between consecutive samples' sensor times is over 20 ms, and the
  largest is 7.7 ms, one sample at 130 Hz.
- **The watch's session**: 4,147 s and 15.56 km by the watch's own estimate. Heart rate 170 on
  average and 176 at most.
- **Felt and seen at the time**: two or three skipped beats were felt about 13 minutes in, and were
  seen on the live ECG. Three of the five beats below fall between minutes 12.5 and 13.3. Whether
  the other two were felt is not recorded.

## The five beats

They fall at minutes 10.4, 12.5, 13.1, 13.3 and 25.8. Each is a complex at the moment a beat was due:

- **On time.** The RR intervals before and after each are within about 2% of the local median,
  about 355 ms (about 169 a minute), and together they make two cycles within 1%. None comes early,
  and none is followed by a longer wait.
- **Its shape.** The R wave is about half the usual height and has no deep S wave: its S depth is 18
  to 41% of the median beat's. A taller T-like wave follows, peaking earlier than the usual one.
- **Alike.** The five superimpose closely.
- **A dip before it.** In all five there is a dip of 0.2 to 0.35 mV about 55 ms before the R wave,
  which the normal beats do not have.
- **Raw values of the third, at minute 13.1.** The normal beat before it peaks at 739 µV and drops
  to −918 µV in one sample (7.69 ms). The odd beat peaks at 391 µV and reaches only −247 µV.

![The five beats, left, and the normal beat before each, right, every sample a dot at 130 Hz, in mV from each window's first sample against ms from the R wave. The five rise to 0.2 to 0.5 mV and fall only to about −0.3 mV, with a wave after them peaking about 130 ms after R. The beats before them rise to 0.6 to 0.85 mV and fall to about −0.8 mV within two samples.](figures/five-on-time-beats-against-the-beat-before.png)

The figure above sets the five, on the left, against the normal beat before each, on the right.
Every sample is a dot, and nothing was changed but subtracting each window's first sample. It shows
how the five differ: a lower R wave, no deep S wave, and a later wave that peaks earlier. It also
shows how closely the five agree with each other.

![Ten seconds of ECG on ECG paper at 25 mm/s and 10 mm/mV around beat 3, at run minute 13.1, with each RR interval in ms written above, 354 to 369, and the rate in bpm below, 163 to 170. The marked beat is smaller, with no deep S wave, and sits on time between its neighbours.](figures/five-on-time-beats-rhythm-strip-around-beat-3.png)

The strip above is 10 s around beat 3, at 25 mm/s and 10 mm/mV, with each RR interval and the rate
written on it. The marked beat comes 361 ms after the one before it and 354 ms before the next,
where the intervals around it run from 354 to 369 ms. It is on time, and differs only in its shape.

## How different their shape is

Each beat was compared with the median of the 60 beats before it, over −80 to +200 ms around its R
wave. Two scores were computed: the correlation with that median, and S depth, the depth of the
beat's S wave as a share of the median beat's. Beats were found by a simple finder written for the
check, at each QRS's steepest downstroke, with the R wave at the highest point in the 40 ms before
it. Where an interval was about twice those before it, the beat inside was placed at the highest
point within 60 ms of the interval's middle. That is how the five were found, as they have no steep
downstroke.

|                                                    | Correlation                         | S depth                              |
| -------------------------------------------------- | ----------------------------------- | ------------------------------------ |
| The five                                           | 0.52 to 0.74                        | 18 to 41%                            |
| The 1,839 other beats in the stretches around them | median 0.94, the lowest 1% under 0.80 | median 103%, the lowest 1% under 67% |

The rule "correlation under 0.8 and S depth under 50%" flags all five and 2 of the 1,839. Either
condition alone flags more of the other beats: S depth flags 3, and correlation flags 19.

## The sensor's and the watch's intervals

- **The H10's own RR intervals**: 7 are about twice their neighbours.
  - Five span these five beats. The sensor counted none of them, so its intervals show one long
    interval across each.
  - One, about 13.2 minutes in, spans a normal beat in the ECG that the sensor did not count.
  - One, about 48.3 minutes in, was not checked.

  So in the sensor's intervals a beat of a different shape looks the same as a beat it missed. An
  interval twice its neighbours is treated as missed beats until the ECG says otherwise
  (`the-h10-misses-beats-after-movement-and-in-noise.md`). Here the ECG says something else: a beat
  was there, of another shape.
- **The watch's RR intervals**: 57 are about twice their neighbours. In 49 of them the H10's own
  intervals have the beat in between: these are beats lost between the strap and the watch, as on
  the runs of `three-runs-of-4-to-7-december-against-the-watch.md`. The other 8 were not broken down.
- **The watch at those seconds**: about 168 bpm, 3.76 m/s, 198 steps a minute, and steady running
  dynamics.

## R-peak finders in NeuroKit2

Every R-peak method in NeuroKit2 0.3.0 was run on the minute around each of the five beats. Each was
run at 130 Hz, and again after band-limited (polyphase) resampling to 500 Hz. A method catches a beat
if it marks a beat within 40 ms of that beat's R wave. A catch 31 to 39 ms away, four or five samples
at 130 Hz, is doubtful.

| Method                                                                 | Caught at 130 Hz                                    | Caught at 500 Hz         |
| ---------------------------------------------------------------------- | --------------------------------------------------- | ------------------------ |
| `neurokit` (the default), `pantompkins1985`, `hamilton2002`, `elgendi2010` | none                                            | none                     |
| `engzee2012`                                                           | all 5, but finds 165 beats a minute where there are about 169 | 2              |
| `gamboa2008`                                                           | 4                                                   | 4, a different 4         |
| `manikandan2012`                                                       | 4, two of them 31 to 39 ms away                     | 2                        |
| `kalidas2017`                                                          | 3                                                   | none                     |
| `christov2004`                                                         | 2                                                   | 3, 33 to 36 ms away      |
| `zong2003`                                                             | 2, 39 ms away                                       | not noted                |
| `martinez2004`, `nabian2018`, `promac`                                 | far too few beats                                   | far too few beats        |
| `rodrigues2021`                                                        | does not work                                       | works; catches not noted |
| `emrich2023`                                                           | fails with an error                                 | fails with an error      |

The less common methods caught different beats at the two rates, so their catches cannot be relied
on. The four most used methods missed all five at both rates. They include Elgendi's, which
`four-r-peak-detectors-on-the-h10s-ecg.md` names as the one to try first. Each of the five comes about
355 ms after the beat before it. That is outside the 0.3 s in which those ports refuse a second beat
(same observation), so the refusal window does not explain the misses. Why each method missed them
was not looked into.

NeuroKit2's documentation for 0.3.1.dev4 also lists `elgendi2013` and `khamis2016` as R-peak methods
(neuropsychology.github.io/NeuroKit/functions/ecg.html, read 2026-12-11). They were not among the
methods run here.

## NeuroKit2's delineation, and no classifier in it

- **Delineation** (`dwt`, at 500 Hz, on R peaks already found): it gave QRS widths for only 9 to 12
  of the 40 neighbouring beats. Their median was 124 to 138 ms and their range 88 to 190 ms. These
  widths are not credible for the run's ordinary beats, so the method was judged unusable at 170 bpm,
  and its widths for the five are not relied on.
- **No beat-type classifier in NeuroKit2 0.3.0.** Its documentation of the ECG functions (for
  0.3.1.dev4, at the page above, read 2026-12-11) lists 16 functions, and none labels beats by type.
  The nearest is the `correct_artifacts` option of `ecg_peaks`, after Lipponen & Tarvainen 2019,
  which corrects artifacts from the intervals. Whether it would flag on-time beats like these was not
  tried.

## What beat classifiers made of them

**Inputs**: the five beats, plus the 30 beats either side of each (300 neighbours, 273 of them
unique). The H10's signal was resampled, band-limited, to each model's rate, so it holds nothing
above 65 Hz. In what follows, a label in quotes is the tool's own output name, not a reading of the
beat. Accuracy pairs are sensitivity / positive predictive value, in percent. Published figures are
as each tool's paper or repository gives them, read on 2026-12-11.

**The MIT-BIH Arrhythmia Database**, read 2026-12-11 at physionet.org/content/mitdb/1.0.0/:

- 48 half-hour two-channel ambulatory recordings from 47 subjects, at 360 samples a second.
- Licence: Open Data Commons Attribution License v1.0.
- Citations asked for: Moody & Mark, PhysioNet 2005, doi:10.13026/C2F305; and Moody & Mark, IEEE
  Engineering in Medicine and Biology 20(3), 45–50, 2001, doi:10.1109/51.932724.
- Its beat labels were grouped into the ANSI/AAMI EC57 classes as de Chazal et al. 2004 group them
  (IEEE Trans. Biomed. Eng., doi:10.1109/tbme.2004.827359): N = N, L, R, e, j; S = A, a, J, S;
  V = V, E; F = F; Q = /, f, Q. The standard itself was not read.
- The class counts match the database's own tables exactly: N 90,631, S 2,781, V 7,236, F 803,
  Q 8,043.
- DS1 and DS2 are de Chazal et al.'s two halves of the records, split by patient: trained on DS1,
  tested on DS2.

What each tool's published accuracy is, and what it said about the five beats and about their
neighbours:

- **OSEA**, Hamilton's open-source beat detector and classifier, whose outputs are "normal", "PVC"
  and "unknown" (LGPL).
  - Known accuracy: Hamilton, Computers in Cardiology 2002, gives its "PVC" class 93.91%
    sensitivity and 96.48% PPV on MIT-BIH. Rerun here through the strap's rate (360 to 130 to
    200 Hz): 94.1 / 89.1.
  - The five: "normal" all five times.
  - Neighbours: 2 "PVC", and 13 not detected.
- **Wang et al. 2020** (PeerJ Computer Science 6:e324; GitHub
  `JackAndCole/Deep-Neural-Network-For-Heartbeat-Classification`, MIT licence), a CNN with focal loss
  trained on DS1, with its published weights.
  - Known accuracy, DS2 reproduced here: N 93.67 / 98.20, S 81.37 / 68.34, V 93.72 / 91.12,
    F 5.41 / 1.06.
  - The five, in time order: N, N, V (0.53), V (0.49, N 0.36), N.
  - Neighbours: 1 V of 300.
- **HeartKit's beat-3 model** (Ambiq), whose outputs are "QRS", "PAC" and "PVC". Its code is BSD-3.
  Its weights were trained on Icentia11k, which is CC BY-NC-SA, and state no licence of their own.
  - Known accuracy: published Icentia11k recall 95.4 / 90.7 / 92.1. On MIT-BIH through 130 Hz:
    "PVC" 20.3 / 98.5, "PAC" 6.5 / 67.0.
  - The five: normal all five times.
  - Neighbours: 0 not normal.
  - Its probabilities are near-uniform for the five and the neighbours alike, so it tells nothing
    here.
- **ECGFounder**, its single-lead model (MIT licence), run on 10 s strips.
  - Known accuracy: its paper gives a single-lead AUROC above 0.8. On 528 MIT-BIH strips through
    130 Hz: "PVC" AUC 0.973.
  - The five: its "PVC" probability was 0.10 to 0.43 on strips centred on each beat. On the run's
    fixed strips holding them it was 0.09, 0.12, 0.66, 0.65 and 0.30. No strip without one of the
    five reaches 0.5 (median 0.08, highest 0.41).
  - Every strip of the run, with one of the five or not: it also gives "ventricular tachycardia"
    (median 0.83), "supraventricular tachycardia" (0.85) and "atrial flutter" (0.67). At about
    168 bpm it is outside the range it was validated on, so its labels here cannot be taken at face
    value.
- **Yardstick classifiers**, trained on DS1 and tested on DS2 at 130 Hz, on one lead. Their inputs
  are the beat window plus shape features and RR-ratio features.

  | Yardstick         | Known accuracy on DS2           | The five       | Neighbours not normal |
  | ----------------- | ------------------------------- | -------------- | --------------------- |
  | LDA               | S 80.4 / 36.2, V 75.6 / 89.2    | V, N, V, V, V  | 4                     |
  | Gradient boosting | S 25.5 / 24.1, V 96.1 / 88.6    | N all five     | 0                     |
  | Small 1D CNN      | S 44.7 / 22.3, V 95.2 / 83.1    | V, then S ×4   | 137                   |

**Where the five sit among MIT-BIH's beats**: only 3 of about 106,000 MIT-BIH beats fall in a box
around the five's correlation, S depth, R height and RR before and after, so every label above
extrapolates. Take the on-time beats (RR before within ±5% of the local median) with a correlation
under 0.8: they are 1.0% of N, 0.5% of S, 4.9% of V and 3.0% of F in MIT-BIH.

![MIT-BIH's beats in four panels, N, S, V and F, plotted by correlation with the median of the 60 beats before against R height as a share of that median's, with the five H10 beats in blue over each panel. The five lie at correlation 0.52 to 0.74 and R height about 0.35 to 0.7. That is away from where the N, S and F beats gather, near correlation 1 and R height 1, and among the more widely spread V beats.](figures/five-on-time-beats-among-mit-bih.png)

The figure above places the five among MIT-BIH's beats by two of those scores, class by class:

- **N, S and F beats** gather near a correlation of 1 and an R height of 1, and only a few lie near
  the five.
- **V beats** spread more widely, and some lie around them.

These are two scores only. With the timing and the S depth added, only 3 MIT-BIH beats lie near the
five (above). Each panel holds the beats that have 60 scored beats before them, so its count is below
the class's total above.

**So: the tools disagree, and their outputs do not settle what the five are.**

Not run:

- **DeepPSP**, CPSC2020's entry: running it means executing downloaded third-party code, which was
  not approved for this check.
- **Kachuee 2018 and Hannun 2019**: no weights published.
- **ECG-FM and HuBERT-ECG**: 12-lead only.

## How the beat's shape changes across the recordings, around the five

How much the beat's shape varies across the recordings, with heart rate, posture and skin contact and
from day to day, was measured on 2026-12-11 on the median beat of each minute. It is set out in
`the-h10s-ecg-shrinks-to-a-third-to-a-half-early-in-exercise.md`. What bears on the five:

- **The per-minute median beats around the five show nothing that sets those minutes apart.** The
  five fall in four minutes, two of them in the same minute. For each minute, the largest robust
  z-score across eight features of its median beat was 3.2, 3.5, 4.4 and 3.1. Among the run's 58
  steady minutes within 4 bpm, those rank 20th, 17th, 12th and 21st. The steady minutes' median is 2.2
  and their 90th percentile 5.0.
- **The beats around them hold steady.** The normal beats within 60 s either side of each stay at 95
  to 105% of their median R and S.
- **When they fall against the run's drop in amplitude.** In this run, as in every run measured, R
  and S fell to under half their height early on. Here the fall began about 9 minutes in. The first
  four of the five fall 1 to 4 minutes after it began, and the fifth, at 25.8, well after it. Whether
  that timing is related is not known.
- **The run after its fall.** Taken as a whole, the run has T at 300 to 400 µV after its fall. The
  other runs' median is 254 µV. It also has a level 60 ms after S of up to 100 µV, against 32 µV.

## What is uncertain

- **What the five are.** A single chest lead at 130 Hz cannot settle it. Mechanism unconfirmed.
- **The beats are the check's own.** They were found by a simple finder written for it, and no one
  labelled them by hand.
- **One person, one strap, one run.**

## So

- **A doubled interval can hide a beat of another shape.** An interval twice its neighbours in the
  sensor's own RR stream can hold a beat the sensor did not count because its shape differs, not
  only a beat lost in noise. The ECG tells the two apart.
- **A detector for the app needs these five as a test case.** None of the four most used finders
  found them, Elgendi's included, which is the one to try first. The beat model in `docs/ideas.md`
  takes them as its first test case.
