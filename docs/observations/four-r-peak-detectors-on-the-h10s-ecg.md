# Four R-peak detectors on the H10's ECG

Four established R-peak detectors were run over the recordings kept outside the repository on
2026-12-09, to inform which one the app should find its own beats with (`docs/ideas.md`, "Detectors,
as derived overlays"). The
sensor's own beat detection misses beats in movement and noise while the ECG keeps them
(`the-h10-misses-beats-after-movement-and-in-noise.md`), and every measure planned from beats needs
them found in the ECG. Nothing in the app was changed. The recordings are kept outside the
repository; the scripts and the figures named below were made for this check and are not kept in it.
Times are Bangkok's, UTC+7.

## The detectors

Each was run as NeuroKit2 0.3.0 implements it (Python 3.10.12, NumPy 2.2.6, SciPy 1.15.3), with the
cleaning NeuroKit2 pairs with it (`nk.ecg_clean(method=…)`, then `nk.ecg_findpeaks(method=…)`), at
130 Hz, over each stretch of ECG between breaks from the stretch's first sample. The papers are cited
as NeuroKit2's docstrings give them and were not read; the three ports other than NeuroKit's own say
they were taken from py-ecg-detectors. What each does was read in the installed source, as the
documentation does not describe the thresholds.

| Name here | Algorithm | Cleaning in NeuroKit2 | Where it puts the beat |
| --- | --- | --- | --- |
| NeuroKit | NeuroKit2's default; "The method is unpublished" (its `ecg_peaks` docstring, 0.3.0, read 2026-12-09): QRS as stretches of steep slope against a 0.75 s average, the R wave as the most prominent maximum in each | 0.5 Hz high-pass, 5th order, run forward and back; then a "power line" moving average of `int(130 / 50)` = 2 samples | On the R wave |
| Pan–Tompkins | Pan & Tompkins, IEEE Trans. Biomed. Eng. 32(3), 230–236, 1985: derivative, square, 0.12 s moving integral, adaptive thresholds with a search back | 5–15 Hz band-pass, 1st order, forward only | On the integral's peak, 62 to 85 ms after the R wave by segment |
| Elgendi | Elgendi, Jonkman & De Boer, BIOSIGNALS 2010, 428–431: two moving averages, 0.12 s and 0.6 s, of the band-passed signal's magnitude; a block where the first exceeds the second is a QRS | 8–20 Hz band-pass, 2nd order, forward only | On the band-passed signal's maximum, 62 to 69 ms after the R wave |
| EngZee | Engelse & Zeelenberg, Computers in Cardiology 6, 37–42, 1979, as modified by Lourenço et al., BIOSIGNALS 2012, 49–54: a 4-sample difference, a 5-tap low-pass, a threshold from the last five QRS | 48–52 Hz band-stop, 4th order, forward only | On the R wave |

Why these: NeuroKit's own benchmark ranks its default first, "neurokit is the best R-peak detection
method, followed by kalidas2017", on five databases including the Glasgow University Database (GUDB),
which holds treadmill running (neuropsychology.github.io/NeuroKit/studies/ecg_benchmark.html, read
2026-12-09). Porr & Macfarlane (PLOS ONE 19(11), e0309739, 2024; read 2026-12-09 through a summary of
the article page, not in full) benchmark eight detectors on GUDB, which has a chest strap with its
electrodes "approximately in the same location as V1 and V2" at 250 Hz while sitting, walking and
jogging. They conclude "EngZee, Elgendi and the WQRS are the best detectors available", "The EngZee
detector is the clear winner for noisy ECGs", and call Pan & Tompkins "the worst performer" in noise.
Pan–Tompkins is the classic real-time design. Hamilton was not taken: Porr & Macfarlane report its
sensitivity sitting as "just 82.3 ± 35.8%". The wavelet detector of Kalidas & Tamil was not taken: its
thresholds are Pan & Tompkins' (NeuroKit2's docstring; Porr & Macfarlane), behind a wavelet transform.

All four ports refuse a beat within 0.3 s of the last, so none can follow a heart rate above 200 bpm;
the fastest here was about 175.

## Method

There is no hand-labelled truth, so the detectors were measured against each other, against the
sensor's own beats where those can be trusted, against the beats the sensor is known to miss, for
plausibility, and by eye on a few stretches.

- **Lag.** The beats of Pan–Tompkins and Elgendi were moved back by their median lag behind
  NeuroKit's in each segment, so all four mark the same QRS.
- **Consensus.** A beat found by three or four of the four, within 80 ms of each other.
- **The sensor's beats.** Its RR intervals (`rr_1024`) were chained and placed on the ECG's time by
  fitting each 30 s of them to the consensus, the shift kept within 0.15 s of the neighbouring
  window's so that it never slips by a beat, and accepted where 60% or more land within 40 ms of a
  consensus beat. All but 3 of 201 windows were placed in the treadmill run (its first 2 minutes
  could not be), and all but 3 of 1,288 in a night. The chain moves against the ECG's sensor time by
  up to about a quarter of a second over a run or a night, not at a steady rate, so it has to be
  fitted locally; mechanism unconfirmed.
- **Trusted.** A 10 s window whose sensor beats were all placed and none of whose intervals lies
  outside 0.7 to 1.3 times the median of its five neighbours each side. Sensitivity below is the share
  of those beats a detector has within 80 ms.
- **The sensor's missed beats.** An interval of 1.6 times that median or more holds round(ratio) − 1
  missed beats, as in `the-h10-misses-beats-after-movement-and-in-noise.md`. A detector recovers
  those it places inside, at least a quarter of the median from either end, and not within 0.3 s of
  ECG at the extremes the files reach (19 mV or more either way), where no beat can be checked. Those
  extremes are the limits of the 14-bit codes the sensor sends its ECG in, from ±19.1 to ±21.6 mV as
  the codes' scale changes, near the ±20,000 µV input range Polar's specification of the H10 gives;
  which stage saturates first is not known (`the-h10s-ecg-and-rr-against-polars-specification.md`).
- **Likely false.** A beat only that detector found, with no sensor beat within 80 ms.
- **Plausibility.** Each detector's own intervals below 0.6 or above 1.6 times the median of the 11
  around them, and outside 270 to 2,000 ms.
- **Conditions**, by the second: running, the watch's session less its first 2 minutes and last 30 s;
  lifting, each active set from the watch's FIT file and 10 s after it, the five sets of bench press at
  109 kg apart; between sets; rest, the still seconds before the gym session (the accelerometer's three
  axes' standard deviations under 15 mG together); sleep, still, the nights' still seconds; movement at
  night, seconds over 60 mG and the 10 s after each. Time without skin contact was left out
  (decision `0072`); there was almost none, one heart-rate record in each of these segments and 16 in
  one night.

| Condition | Segments | Hours | Sensor's trusted beats |
| --- | --- | --- | --- |
| Rest | `20261208T125309Z-5854`, `20261208T133131Z-9db7` | 0.95 | 4,161 |
| Running | `20261128T151143Z-88c6`, `20261204T131706Z-59a5`, `20261205T125914Z-e2cb`, `20261207T155139Z-58e1` | 5.85 | 57,067 |
| Bench press, 109 kg | `20261208T133131Z-9db7` | 0.10 | 496 |
| Other sets | `20261208T133131Z-9db7` | 0.75 | 5,303 |
| Between sets | `20261208T133131Z-9db7` | 1.66 | 10,595 |
| Sleep, still | `20261127T215128Z-68c3`, `20261204T202533Z-ca36` | 17.06 | 67,242 |
| Movement at night | `20261127T215128Z-68c3`, `20261204T202533Z-ca36` | 1.39 | 6,357 |

## What each found

The sensor's trusted beats each found:

| Condition | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- |
| Rest | 99.86% | 99.86% | 99.88% | 99.86% |
| Running | 97.91% | **99.97%** | 99.17% | 93.90% |
| Bench press, 109 kg | 98.59% | **99.60%** | 99.40% | 96.37% |
| Other sets | 99.87% | 99.81% | 99.87% | 98.28% |
| Between sets | 100.00% | 99.99% | 100.00% | 99.98% |
| Sleep, still | 100.00% | 6.59% | 99.99% | 99.99% |
| Movement at night | 99.50% | 15.07% | 99.23% | 99.18% |

The 0.14% at rest that none found is nearly the same for all four, which points at the sensor's
placing rather than the detectors; not checked further. NeuroKit's shortfall in running is the
treadmill run of 28 November, 93.9%, and 5 December, 97.3%, against 99.8% and more on 4 and
7 December. Pan–Tompkins at night is not a weakness of its detection but a lock-out, below.

The beats the sensor missed, recovered:

| Condition | Missed by the sensor | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- | --- |
| Running | 72 (63 in the treadmill run) | 66 | **72** | 69 | 71, and 17 extra |
| Bench press, 109 kg | 17 in 16 intervals | 16 | **17** | 16 | 14, and 2 extra |
| Other sets | 13 | 9 | **13** | **13** | 7, and 2 extra |
| Movement at night | 37, 28 of them in 5 intervals with ECG at its limits | 23 | 0 | 23 | 21, and 1 extra |

At night, 28 of the 37 lie in intervals that hold ECG at its limits, where only the beats before and
after the limits can be found. While the ECG was at its limits every detector placed beats that cannot
be checked: 19, 23, 29 and 24, in the order of the table.

False beats and implausible intervals:

| Condition | | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- | --- |
| Running | likely false | 1 | 7 | 31 | 1,205 |
| | short / long per 1,000 | 0.1 / 22.6 | 0.0 / 0.1 | 0.0 / 8.0 | 12.6 / 47.7 |
| | outside 270–2,000 ms | 0 | 12 | 0 | 1,493 |
| Bench press, 109 kg | likely false | 1 | 5 | 3 | 40 |
| | short / long per 1,000 | 0.0 / 13.9 | 1.4 / 0.0 | 1.4 / 8.2 | 46.1 / 51.7 |
| Other sets | likely false | 0 | 11 | 3 | 45 |
| Movement at night | likely false | 7 | 3 | 53 | 49 |
| | short / long per 1,000 | 4.2 / 2.2 | 15.2 / 12.1 | 8.9 / 2.1 | 13.1 / 4.9 |

At rest, between sets and in still sleep every detector had 4 likely false beats or fewer, and 0.2
implausible intervals per 1,000 or fewer. Pan–Tompkins' few likely false beats are mostly its own
timing: in noise its beat jumps by about 80 ms from the R wave, so one QRS splits into a beat only it
has and a consensus beat it lacks, as seen in the bench press strips.

How far each detector's beats lie from the sensor's, matched, as a robust standard deviation: 2.8 to
3.9 ms for NeuroKit, Elgendi and EngZee in every condition; Pan–Tompkins 2.9 to 5.3 ms at rest, at
night, between sets and in the heaviest sets, but 10.7 ms in the other sets and 13.6 ms in running, as
it marks the integral's peak rather than the R wave. A sample is 7.7 ms at 130 Hz, and the R wave is 1
to 3 samples wide.

### Checked by eye

Nine strips were drawn and every disagreement in them looked at; each figure shows the ECG in mV with
every sample marked, above it a row of ticks for each detector's beats and one for the sensor's, and
below it the accelerometer's three axes. The beats taken as true are the sensor's placed beats and,
inside the intervals it doubled, the beats at least two detectors agree on away from ECG at its
limits; each sits on a visible QRS, and no visible QRS was left out.

| Strip | True beats | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- | --- |
| Rest, 8 Dec 20:03, 10 s | 15 | all | all | all | all |
| Bench press 109 kg, three 12 s strips of the first two sets | 79 | 6 missed | all | 3 missed | 23 missed, 13 false |
| Treadmill run, 22:29 and 22:53 on 28 Nov, 8 s each | 46 | 6 missed | all | 1 missed | 12 missed, 8 false |
| Night, turning over, 28 Nov 10:46, 14 s | 13 | 2 false | 12 missed | 1 missed, 3 false | 2 missed, 5 false |
| Night, movement, 5 Dec 12:58, 8 s | 10 | 1 missed, 2 false | 10 missed | 1 missed, 5 false | 1 missed, 3 false |
| Night, an artifact, 5 Dec 04:22, 14 s | 19 | all | 18 missed | 1 missed, 1 false | 1 false |

Beats placed while the ECG was at its limits are not counted as false above: 4, 1, 6 and 1 while
turning over, and EngZee's 1 at the artifact.

What the strips show:

- **Running and lifting**: the QRS stays visible as a sharp spike, about 0.5 mV high in running
  against 1 to 2 mV at rest, on muscle noise and on baseline dips as deep as −3 mV, and the beats the
  sensor missed sit on such spikes where the rhythm puts them. NeuroKit misses some of the smaller
  ones; EngZee takes T waves and noise for beats as the belt starts and in the sets.
- **Turning over**: the ECG stood at its limits for about 4 s, then came back along a slow curve on
  which the QRS show again 2 s before the sensor's beats resume. A beat placed while the ECG is at its
  limits, as all four did, is a guess.
- **Movement at night**: Elgendi, and less often the others, put beats on slow motion waves between
  the QRS.

## Pan–Tompkins and EngZee lock out after an artifact

As NeuroKit2 implements it, Pan–Tompkins stopped finding beats after an artifact many times a QRS and
did not start again for hours. In the night of 5 December it fell silent at 04:04 for 18 minutes and
at 04:22, after a spike past ±10 mV lasting about 0.1 s (strip above), for the remaining 9 h 55 min,
finding one beat in them. In the first night it stopped at 05:54 with brief returns. In
`20261208T115402Z-9553`, after ECG at its limits at 18:59, Pan–Tompkins and EngZee both fell silent for
18 minutes, while NeuroKit and Elgendi were silent for no more than 29 s anywhere in that segment.
Read in the source (`_ecg_findpeaks_peakdetect`): the level of a signal peak is updated only when a
peak passes the threshold, which is a quarter of the way from the noise level to it, so an artifact
that raises it far above every QRS keeps the threshold there, with nothing to lower it without a
detection. EngZee's threshold too is updated only at a detection, from the last five QRS. Whether the
1985 paper's own rules would recover was not checked. NeuroKit and Elgendi compare the signal against a
moving average of itself, so each found the next beat after the same artifacts.

## The first seconds of a stream

The ECG's first samples after a new connection stand 1.5 to 6 mV above its baseline and fall onto it
over 2 to 6 s (`the-h10s-ecg-starts-far-above-its-baseline-on-a-new-connection.md`). Over 27 starts of
the ECG with 20 s or more after them in 16 segments, 16 at a segment's start and 11 after a dropout,
23 of them 1.48 to 5.78 mV high in their first 0.25 s, each detector's beats in the first 8 s against
the sensor's placed beats there, where it had 6 or more (22 starts):

| | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- |
| Same count | 14 | 13 | 11 | 1 |
| One fewer | 8 | 6 | 11 | 17 |
| Two or three fewer | 0 | 0 | 0 | 4 |
| One more | 0 | 3 | 0 | 0 |

The strips of three starts show why. The QRS stands clearly on the falling start, and no detector is
thrown by the height: their filters take out the slow fall. A QRS cut by the stream's first sample is
lost to all four, the one fewer for NeuroKit; Elgendi also loses the first whole QRS at some starts;
Pan–Tompkins at some starts places a beat on the start's slope about 0.25 s in, where there is no QRS;
EngZee as implemented discards its first detection ("removing the 1st detection as it 1st needs the
QRS complex amplitude for the threshold", its code's comment), and its threshold for the first 5 s is
0.6 times the largest value so far. NeuroKit2 starts the forward-only filters' state from the mean of
the whole stretch, which a writer from the first line cannot know; starting them from rest instead
changed none of the three detectors' counts in the first 30 s of 12 starts.

## Cost, and working from the first line

Time taken over 48.5 h of ECG in 16 segments, NeuroKit2's cleaning and detection together, one segment
per core of a laptop's Intel Core i9-13900H:

| | NeuroKit | Pan–Tompkins | Elgendi | EngZee |
| --- | --- | --- | --- | --- |
| Per sample | 0.84 µs | 0.23 µs | 4.4 µs | 13.2 µs |
| Per second of ECG | 0.11 ms | 0.03 ms | 0.57 ms | 1.7 ms |

Elgendi and EngZee run a Python loop per block and per sample; the others are mostly vectorised. As a
bound, not a device's figure: counted as operations, each is a few filter sections and running sums per
sample, about 15 for Pan–Tompkins, 25 for Elgendi, 30 for EngZee and 40 for NeuroKit with its high-pass
run once, so under 6,500 a second of ECG; even at a deliberately slow 1 µs an operation that is under
1% of one core. Each keeps at most about a second of samples. Cost does not choose between them.

Working from the first line: each detector was run on the stretch up to 20 cut points, in 20 minutes of
the treadmill run and 20 minutes of the first night (where Pan–Tompkins was locked out), and its beats
before each cut compared with those from the whole stretch. Pan–Tompkins, Elgendi and EngZee gave the
same beats, to the sample, up to 0.25 s before every cut, in all 40: apart from their filters'
starting state, above, they look ahead no more than that, and a writer reading from the first line
gets what the whole file gives. NeuroKit did not: in the run, 5 of 20 cuts changed up to 2 beats even
30 s before the cut. In its source the shortest QRS it accepts is 0.4 times the mean width of all QRS
in the stretch, and its high-pass runs over the whole stretch forward and back; the first is the likely
cause, not isolated. Made to run from the first line it would need both replaced by running versions,
and would no longer be the method its benchmark ranked. Its look-ahead is otherwise about 0.43 s, from
its centred 0.75 s and 0.1 s averages.

For the live beep (decision `0108`, Open), each of the three forward-only detectors decides a beat
within 0.25 s of it; an ECG frame holds about 0.56 s, so how late a beat is known is set mostly by the
frames.

## What is uncertain

- **No hand-labelled truth.** The sensor's beats are the reference where trusted, which leaves the
  hardest stretches out by construction and favours whatever agrees with its own detection, which
  Polar does not document (`the-h10-misses-beats-after-movement-and-in-noise.md`). The consensus
  is three of these four, so where two fail together, as NeuroKit and EngZee did in the treadmill
  run, it lacks beats the sensor has.
- **One person, one H10, one strap position.** Heart rate up to about 175; no arrhythmia was seen.
- **The implementations are NeuroKit2's ports.** How closely each follows its paper was not checked;
  the lock-outs above are of the ports.
- **NeuroKit at 130 Hz.** Its power-line step is a 2-sample average here. Without it, NeuroKit found
  97.2% of the sensor's placed beats in the treadmill run instead of 93.8%, 98.7% instead of 97.7% on
  5 December, and 99.8% instead of 99.9% in the gym, so it explains part of the shortfall, not all.
- **The sensor's chain moving against the ECG's time**, above, is not understood.

## Trade-offs

- **Pan–Tompkins** found the most in movement, every beat the sensor missed while awake, and is the
  cheapest and forward-only. As implemented it locks out after one artifact, which rules it out for a
  night unless its thresholds can fall without a detection, and its beat time scatters by 10 to 14 ms
  around the R wave in movement, too coarse for variability until moved onto the R wave. Porr &
  Macfarlane rank it worst in noise; here it was best awake.
- **Elgendi** found 99.2% or more of the trusted beats in every condition, most of the sensor's missed
  beats, and marks within 3 to 4 ms of the sensor. It is forward-only, never locked out, and cheap. It
  adds the most false beats in movement at night, 53 in 1.4 h, with 8.9 intervals per 1,000 under 0.6
  times their neighbours, and missed 0.8% in running.
- **NeuroKit** adds the fewest false beats and times beats as well as Elgendi, but missed 2% in
  running, 6% in the treadmill run, and as built it is an offline method whose past beats change as
  the file grows.
- **EngZee**, the winner in noise on GUDB, was the worst here in running and lifting, with over a
  thousand false beats in running, and it locks out too.

Whichever is chosen, these recordings show it also needs: a threshold that recovers without a
detection; no beat placed while the ECG is at its limits, the stretch marked unreadable instead, as a
dropout is; a beat time on the R wave; and the stretches without skin contact left out.

To try first: Elgendi's two moving averages. Of the four, as implemented, it is the only one that
works from the first line, never lost lock, and stayed at 99.2% or more of the sensor's trusted beats
in every condition with the sensor's timing; Porr & Macfarlane rank it among their three best, and
above 90% on their score with a chest strap while sitting. Its two weaknesses here, beats missed in
running and false beats in movement at night, are counted against these recordings, so a change to it
can be measured. Pan–Tompkins with a threshold that falls on its own and its beat moved onto the
R wave is the one to measure it against, as it caught more beats awake.
