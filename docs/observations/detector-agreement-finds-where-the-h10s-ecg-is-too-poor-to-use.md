# Detector agreement finds where the H10's ECG is too poor to use

In a treadmill run, the ECG was too poor to find beats for 2 min 39 s from just after the first steps. The
sensor reported skin contact throughout, and its own heart rate was wrong: 97 to 102 bpm against
about 140 to 154 either side, which a watch fed by the sensor showed too. Six R-peak detectors
disagreeing told that stretch from clean ECG without a miss and without a false alarm. A rule built
on their agreement, applied to 21.6 hours of other recordings, left out 10.5 minutes, of which one
10 s window was clean ECG by eye.

Measured on 2026-12-12 from the raw files of six runs, a rest session and a night; the scripts are
kept outside the repository. The detectors are NeuroKit2 0.3.0's, run offline in 60 s chunks.

## The poor stretch

- **Where**: from 8 s after the first steps until 2 min 47 s in, about 12 m to 604 m by the watch.
  Each edge is good to about ±5 s. Beats could be found from then on, but the noise between them only
  fell to the level of clean running at about 984 m.
- **What it was**: noise locked to the steps. The ECG's power peaked at the step rate and its
  harmonics, and its coherence with the accelerometer was 0.81 at the step rate, against 0.46 in clean
  running. The QRS itself kept its full height, about 3.3 mV peak to peak.
- **What the sensor said**: contact in all 160 of its heart-rate records there. Its intervals left
  2.27 s of the stretch's 166.9 s unaccounted for, and 21 of them were over 800 ms.
- **No sample at the codes' limits** in the whole run.

## How the measures separate poor from clean

Ten-second windows sliding by 1 s; 16 poor windows against 353 clean ones from the same run, after the
first kilometre.

| Measure | Separation (AUC) | Notes |
| --- | --- | --- |
| Detectors' agreement: median pairwise F1, six detectors, beats matched within 40 ms | 1.000 | Poor 0.40-0.85, clean at least 0.929 |
| The same as a mean | 1.000 | Fails elsewhere, below |
| Noise between beats, 5-40 Hz | 1.000 | Its clean level depends on activity: 25-45 µV still, 60-118 µV running |
| QRS against noise | 1.000 | A gap of 12.0 against 12.7 |
| Intervals outside 0.7-1.3 times the window's median | not worked out | 15 of 16, no false alarm |
| Share of beats unlike the running median beat (correlation < 0.8) | 0.99 | 23 to 42 false alarms, from the fall in height later in the run |
| Share of power above 40 Hz | 0.006 | Falls in the stretch rather than rising |
| R amplitude | 0.012 | Useless |
| The accelerometer's activity | 0.38 | Running throughout |

NeuroKit2's own quality measures did less well: `averageQRS` scored 0.996 with 3 false alarms;
`zhao2018` called half of the clean running windows unacceptable in its simple form and every window
excellent in its fuzzy form; `ho2025` read 0 at rest.

## The rule

A 10 s window is too poor to use when the median pairwise F1 of six detectors is under 0.90: NeuroKit2's
`neurokit`, `hamilton2002`, `elgendi2010`, `kalidas2017`, `christov2004` and `elgendi2013`. A detector
that found no beat in the window abstains, and a window where fewer than four found any fails. The
median and the abstaining come from the other recordings: with a mean, clean ECG failed where one
detector's beats sat 130 to 160 ms off the others'; with no abstaining, it failed where two detectors
found nothing for 20 s after an artifact.

| Threshold | Poor windows flagged, of 16 | Clean windows flagged, of 353 |
| --- | --- | --- |
| 0.85 | 15 | 0 |
| 0.90 | 16 | 0 |
| 0.93 | 16 | 1 |
| 0.95 | 16 | 10 |

## What it leaves out elsewhere

Every flagged window was drawn and looked at.

| Recording | Flagged | What they hold |
| --- | --- | --- |
| Three runs | 0.2-0.5 min each, 0.19-0.44 % | Artifacts; one window after a run was clean ECG of small height, the only false alarm |
| The run with five beats of a different shape | none | Its minutes with those beats score 0.94-1.00 |
| A rest session | 9.0 min, 7.6 % | Bursts of artifact while sitting still, which a noise threshold missed |
| A night, less a known failure | 0.5 min, 0.06 % | Artifacts |

Inside that night's known failure, with the ECG at its limits for minutes
(`the-h10s-accelerometer-carries-the-heartbeat-when-still.md`), the rule flags 68 of 96 windows,
including all 65 with samples at the limits. One artifact it missed: a swing of up to 8 mV lasting
0.8 s, in a window that scored 0.94. Artifacts of about a second can pass a 10 s window.

## Limits

- **One lead, one person, one sensor, one strap.**
- **The thresholds come from 16 poor windows of one run**, and the six detectors, the median and the
  abstaining were chosen on the same recordings they were tested on.
- **No ground truth** beyond the ECG read by eye and a recollection that the first kilometre was poor.
- **Step-locked noise can fool every detector the same way**, which agreement cannot catch. Most likely
  when the heart rate nears the step rate; not seen here, not tested.
- **Offline.** `neurokit` is not a method that runs live, so a live rule would need detectors that work
  forward only.
- **The cause is unconfirmed.** A strap not yet wet at the start of a run would fit; its wetness was not
  measured.
