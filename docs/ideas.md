# Ideas

What the app might do that has not been chosen: neither what the app does, which is in
`docs/spec.md`, nor work known to be outstanding, which is in `docs/backlog.md` (decision `0109`).
None is scheduled. **Curated, not accumulated**, as the backlog is: delete an idea that stops being
wanted (git keeps the history), so every idea here is still open.

Each idea says what it is; under **Settled**, what a decision has already settled about it, if
anything; under **Open**, what has to be decided or settled before it becomes work; and under
**Related**, the decisions, observations and backlog entries that bear on it. When one is chosen,
it leaves this file in the same change: to `docs/spec.md`, as a rule in its Next or, built in
the same change, in its section (decision `0145`), or to `docs/backlog.md` as work.

## Detectors, as derived overlays

Detectors, as derived overlays, each kept beside the segment it was worked out from (decision
`0087`). The monitor's beat beep and heart flash then follow the R-peak detector instead of the
sensor's reported beats (decision `0009`). Among them, marking the beats the sensor did not report:
an interval two or more times its neighbours with beats in the ECG between, as after movement or in
noise, checked against the recordings in `docs/observations/`.

**Settled**: kept output goes beside the segment it was worked out from, named
`<segment>.<kind>.<ext>` (decision `0087`), and the beep and the heart's flash move to the R-peak
detector once it exists (decision `0009`). It is stamped on its segment's monotonic clock, the
sample's sensor time beside it, and each overlay is worked out once per segment, from its first line,
by one writer (decision `0108`); the mappings between the clocks are in one module in `raw`, and
`0108`'s Consequences say what the first detector must still build.

**Open**: how the live beep plays an R-peak found after a delay, and the rest of decision `0108`'s
Open. Which detectors and measures come first: "What the app works out from the H10's own data
first", below.

**Related**: `docs/observations/four-r-peak-detectors-on-the-h10s-ecg.md`, four standard detectors
tried on the recordings, with Elgendi's two moving averages to try first;
`docs/observations/the-h10-misses-beats-after-movement-and-in-noise.md` and
`docs/observations/the-treadmill-run-of-28-november.md`, where the ECG shows each beat the sensor
missed; `docs/observations/five-on-time-beats-of-a-different-shape-in-a-treadmill-run.md`, five beats
of a different shape that none of those four detectors found; "A beat model", below.

## A beat model: each beat scored by its shape and its timing

A beat model, as derived output, works in three steps:

- **Several R-peak finders vote** on where each beat is.
- **A running median beat** is kept.
- **Each beat is scored against that median beat**:
  - by shape, such as its correlation with the median beat and the depth of its S wave as a share of
    the median's;
  - by timing, such as how early it comes against the beats around it, and whether a longer interval
    than usual follows it (a compensatory pause);
  - by the sensor's own intervals: whether one of them spans two beats found in the ECG, as one did
    across each of the observation's five beats (below).

A beat that differs is flagged, never removed. The model is a version-stamped overlay that references
raw by time, never written into raw, with one implementation of each finder and score (`AGENTS.md`).
Like any analysis, it would not cross a gap, and would leave out stretches without skin contact
(decision `0072`). Its first test case would be the five beats of
`docs/observations/five-on-time-beats-of-a-different-shape-in-a-treadmill-run.md`. They came on time
but in a different shape, and neither the sensor nor the four most used finders counted them.

Its benchmark would be the MIT-BIH Arrhythmia Database, scored to the beat classes of the ANSI/AAMI
EC57 standard. What has been checked of it:

- **The database**, from PhysioNet's page (physionet.org/content/mitdb/1.0.0/, read 2026-12-11):
  - 48 half-hour two-channel ambulatory recordings from 47 subjects, at 360 samples a second.
  - Licence: the Open Data Commons Attribution License v1.0.
  - Two citations asked for: Moody & Mark, PhysioNet 2005, doi:10.13026/C2F305; and Moody & Mark,
    IEEE Engineering in Medicine and Biology 20(3), 45–50, 2001, doi:10.1109/51.932724.
- **EC57's classes**, N, S, V, F and Q, as de Chazal et al. 2004 group the database's labels into
  them (doi:10.1109/tbme.2004.827359). The standard itself has not been read.

The observation above gives the class counts and what five published beat classifiers made of beats
like these.

**Settled**: kept output goes beside its segment, named `<segment>.<kind>.<ext>` (decision `0087`).
It is stamped on the segment's monotonic clock, and worked out once per segment, from its first line,
by one writer (decision `0108`).

**Open**:

- **Which finders vote, and how.** The four tried on these recordings fail in different places
  (`docs/observations/four-r-peak-detectors-on-the-h10s-ecg.md`), and the less common ones caught
  beats of a different shape at one sampling rate but not at another. Also open: whether the vote
  replaces the R-peak detector of "Detectors, as derived overlays" (above) or is built on it.
- **What the median beat is taken over**: how many beats, and whether it restarts after a gap or a
  change of posture or heart rate. "How the beat's shape changes over time" (below) bears on this.
- **The thresholds**, and how many false flags they give in movement and noise. One rule flagged 2 in
  1,839 ordinary beats in one run (the observation above).
- **What one chest lead at 130 Hz can say** beyond "differs". At 7.7 ms a sample, the QRS is a few
  samples wide.
- **What the app calls a flagged beat**, on screen and in files, without a clinical label. Decision
  `0014` and the README say the app is not a medical device and not for diagnosis. Whether flagging
  beats changes how it is regulated anywhere is a legal question, not answered
  (`docs/observations/the-battery-request-and-google-plays-policy.md`).
- **The benchmark's terms.** Whether parts of MIT-BIH are kept in the repository for tests, with the
  attribution its licence asks for. Its records are at 360 Hz and not from a chest strap, so they
  would be resampled to 130 Hz. Beats like the observation's five are rare in it, so it would not
  test those on its own. What EC57 itself asks is still to be read.

**Related**: "Detectors, as derived overlays", above; "How the beat's shape changes over time" and
"Events in a recording", below; decisions `0072`, `0087` and `0108`.

## How the beat's shape changes over time

The median beat's shape would be tracked through a recording and from one recording to the next,
with what else changes it:

- the wearer's position lying down;
- skin contact;
- heart rate;
- where the strap sits, which changes each time it is put on.

Without them, a change of shape over weeks could be read as the heart's when it is the strap's or
the posture's.

What the recordings show so far
(`docs/observations/the-h10s-ecg-shrinks-to-a-third-to-a-half-early-in-exercise.md`): heights do not
carry across sessions, since they fall by half early in exercise and move with lying position, while
timing and shape at a matched heart rate do. Candidates from that:

- **Timing against the wearer's own heart-rate curve.** R to T peak shortens 67 ms over 99 to 174 bpm
  in these recordings. A curve fitted to the wearer, and the residual from it at a matched rate, would
  be tracked rather than a textbook correction; so would how far timing lags a change of heart rate.
- **Shape with height scaled out**, each beat scaled to its own QRS before it is compared, so a
  strap's fall in height does not read as a change of shape.
- **A standard beat in standard conditions**, such as the first half hour asleep in one position, or a
  short seated check tagged as one, so that like is compared with like.
- **Flagged beats an hour** ("A beat model", above), against heart rate, time into exercise and time
  of day, as a trend.

**Open**:

- What is measured, among the candidates above and correlation with a reference beat. 130 Hz
  resolves widths only coarsely.
- What the reference beat is.
- Posture from the accelerometer, which "Sleep from the accelerometer" (below) also needs.
- How a change is shown.

**Related**: "A beat model", above; decision `0072`, by which time without skin contact is left out;
`docs/observations/five-on-time-beats-of-a-different-shape-in-a-treadmill-run.md`; the backlog's
"See whether a drenched strap shrinks the H10's ECG".

## Leaving out ECG too poor to use, where the contact flag stays on

Decision `0072` leaves out time the sensor reports without skin contact. The flag missed the
stretches that matter most in the recordings so far: the start of a run before the strap was wet,
with the sensor's own heart rate wrong, and minutes at night with the ECG at its limits
(`docs/observations/detector-agreement-finds-where-the-h10s-ecg-is-too-poor-to-use.md`). Agreement
between six R-peak finders told those from clean ECG, where a noise threshold did not. Uses:

- **Leaving the time out of analysis**, as a derived overlay, beside time without skin contact.
- **A strap check at the start of a recording**: if the finders disagree in the first minute, the
  app says so, such as to wet the strap.
- **A night's lost signal, said in the morning**, with how long and in which lying position, since
  waking the wearer for it would cost more than it gains.

**Open**:

- Which finders, as "A beat model" (above) also asks. The rule tried ran offline; a check at the start
  of a recording needs finders that work forward only.
- The threshold, chosen from one run's 16 poor windows.
- Whether it is one overlay with the beat model's vote, or separate.

**Related**: decisions `0072` and `0108`; "A beat model", above.

## The heartbeat in the accelerometer

While the wearer is still, each heartbeat shows in the sensor's accelerometer as a vibration of the
chest (a seismocardiogram), beat by beat
(`docs/observations/the-h10s-accelerometer-carries-the-heartbeat-when-still.md`). With the ECG it
would give:

- **A second source of beats at rest and asleep**: a heart rate through minutes when the ECG fails,
  marked as from the accelerometer; and a check on each source, since the two fail for different
  reasons.
- **Telling what failed**: the vibration as strong as usual with the ECG gone points at an
  electrode's contact; both gone, at the sensor itself.
- **Electrical against mechanical timing**: the time from R to the heart's ejection, and to the second
  complex about 340 to 400 ms after R at rest, tracked within a session, such as through recovery.
- **Whether a flagged beat moved the heart as the others did**, at rest.
- **Breathing**, from how the vibration's size swings with each breath, beside the chest's movement and
  the ECG ("What the app works out from the H10's own data first", below).

**Open**:

- **Movement.** Walking shows it only averaged over many beats, and running not beat by beat. Whether
  a filter recovers it in motion is not known.
- **Which wave is which.** The largest peak moves with posture, so the vibration's waves have to be
  identified before any timing is.
- **The delay between the two streams inside the sensor**, which Polar's page for the H10 does not
  document and which would put any electrical-to-mechanical time off by a constant: the backlog's
  "Measure the delay between the H10's ECG and its accelerometer".
- **Live as a reader of the raw file**: like a detector, worked out from what raw already holds.

**Related**: "A beat model" and "Leaving out ECG too poor to use", above; decisions `0072` and `0108`.

## Events in a recording: a list, strips at ECG scale, a beat against the median, and their context

Ideas to take together. They apply to what the beat model (above) or other detectors flag, and to the
wearer's own marks (below).

- **An events list for each recording.** Each event shows its time and opens playback at its moment;
  playback gains a "next event" control. An event could be a flagged beat, a long interval, a mark or
  a dropout.
- **Event strips at the scale of ECG paper**: 25 mm/s and 10 mm/mV on a 1 mm and 5 mm grid. Each
  interval and the rate are written on the strip. Where a watch's FIT file is with the recording, the
  watch's data for that second is written too. Strips could be exported, as an image or a PDF. That
  scale is ECG paper's usual one as remembered, not checked: a standard's wording is still to be cited.
- **A comparison view**: one beat drawn over the median beat at 50 to 100 mm/s. At 130 Hz a beat is
  a few samples, and straight lines between them cut off peaks that fall between samples. So the view
  would draw with band-limited interpolation, with the samples themselves marked. The interpolation
  is for drawing only and never stored.
- **Find more like this**: from one beat, such as one felt and marked, every beat of a similar shape
  in the recording and in others, by grouping beats into families by their shape with height scaled
  out.
- **Context for each event**: heart rate, pace, cadence, effort and minutes since the start, from the
  chest's accelerometer and a watch's FIT file.

**Open**:

- Where the list lives: the recording's page or the monitor's playback.
- Which events count, and whether a dropout or time without skin contact is one.
- A strip's millimetres: on a screen, from the density the device reports (not checked), and on paper.
- What is exported, and in what format ("Exporting a recording in standard formats", below).
- How interpolation's ringing near a sharp QRS is kept from reading as data.
- Context's pace and cadence wait on "Running dynamics from the sensor's accelerometer" and "A
  watch's record of the same workout on the recording's timeline" (below).

**Related**: "A beat model" and "Marking a symptom during a recording"; the monitor's playback in
`docs/spec.md`; `docs/observations/five-on-time-beats-of-a-different-shape-in-a-treadmill-run.md`,
whose five beats were drawn as such strips for the check.

## Marking a symptom during a recording

A way for the wearer to mark the moment they feel something, such as palpitations or dizziness. It
would do what a Holter recorder's symptom diary does. Three ways have been discussed:

- **A double tap on the strap**, recognised afterwards in its accelerometer.
- **A watch's lap button**, read afterwards from its FIT file.
- **A button on the recording's notification.**

**Open**:

- **Where a mark is kept.** A press of the notification's button is data as it arrives, so it could
  be a record in the raw file, written through like the rest, which changes the raw format
  (`docs/rules/raw-format.md`). A tap found in the accelerometer is derived output found afterwards,
  as a detector's is (decision `0087`), since raw already holds the accelerometer. A lap from a FIT
  file is a source brought in afterwards ("More sources than the H10", below).
- **Whether a double tap stands out** in the accelerometer the sensor sends, from running, lifting or
  turning over at night, and how many false marks a night would give. Not tried.
- **Laps from a FIT file.** Whether the file tells a lap pressed by hand from one the watch made by
  distance or time: its lap message has a trigger field, as remembered, not checked. Lining the
  watch's clock up with the recording works to the second
  (`docs/observations/the-gym-session-of-8-december-against-the-watch.md`).
- **A button on the notification.** Whether one fits the notification on Android's template, which
  decision `0065` keeps, and in the Live Update it asks to be. Not checked.
- **How wide a window to look in.** A mark comes seconds after what was felt, so it points at a
  window, not at a beat.
- **A note afterwards.** Whether the wearer can add a note, as a diary has room for.

**Related**: "Events in a recording", above; decision `0065`; "A watch's record of the same workout
on the recording's timeline", below.

## A distinct sound, live, on a pause or a beat of a different shape

Optionally, the live monitor would play a sound of its own when a long pause or a flagged beat is
detected, apart from the beat beep.

**Open**:

- **How late it would come**: by the detector's delay. Decision `0108` leaves open how the live beep
  plays a beat found late.
- **How often it would sound for nothing**: "A beat model" (above) has the false flags of one rule.
- **Whether a sound for a heart event alarms more than it helps**, and how it fits an app that is not
  a medical device (decision `0014`).
- **Live as a reader of the raw file** (`AGENTS.md`). The sound would come from the same detector as
  the written overlay, not from a separate live path.

**Related**: decision `0009`, by which the beep follows the sensor's beats until there is an R-peak
detector; "A beat model", above.

## What the app works out from the H10's own data first

Ideas, not decided: what the app could work out from what the H10 records alone, before any other
source (the detectors, DFA alpha1, heart-rate recovery, drift against pace and running dynamics are
ideas of their own here already). Our own beats from the ECG come first, since the sensor's own detection
misses beats in movement and noise (`docs/observations/the-h10-misses-beats-after-movement-and-in-noise.md`)
and every measure below is built on beats:

- **Measures of the night**: the lowest heart rate and heart-rate variability (RMSSD) through sleep, and
  their trend from night to night, leaving out time without skin contact.
- **Breathing rate** at rest and asleep, from the ECG and from the chest's movement.
- **Sleep from the accelerometer**: position and movement through the night.
- **Time in heart-rate zones and a training load** for each recording; how the zones' bounds are set is
  open.

**Open**: each is derived output, worked out as decision `0108` sets out, by the writer its
Consequences say the first detector must still build. Done when it is chosen which come first, and
each chosen one is specified in `docs/spec.md`.

**Related**: decision `0072`, by which analysis leaves out what the sensor reports without skin
contact; "Detectors, as derived overlays", above.

## Training measures from the beat-to-beat intervals

Training measures from the beat-to-beat intervals, as derived overlays: DFA alpha1 over time,
heart-rate recovery after stopping, and heart rate's drift against pace.

**Open**: not discussed beyond that line, but for what it shares with the others. As derived
overlays they wait on the writer of derived output, as the detectors do (above), and on whether
they are worked out from the sensor's intervals or from beats found in the ECG, which "What the app
works out from the H10's own data first" puts first (above). Drift against pace needs a pace: from a
watch's record, the phone's satellite position or the chest's accelerometer (below).

**Related**: `docs/observations/the-treadmill-run-of-28-november.md`, which gives DFA alpha1, heart
rate's fall after stopping and its drift at one pace for one run.

## Running dynamics from the sensor's accelerometer

Running dynamics from the sensor's accelerometer: cadence, vertical oscillation and ground
contact time, to an accuracy still to be decided (below), checked against the
treadmill run in `docs/observations/`.

**Open: how accurate running dynamics and distance must be before the app shows them.** This file
lists running dynamics from the sensor's accelerometer, and a watch's record of
a workout on the recording's timeline (below). Each needs a target for accuracy, and something to check
it against, before it is built. The treadmill run of 28 November
(`docs/observations/the-treadmill-run-of-28-november.md`) has no ground truth for either: Garmin's
running dynamics are off independent references in published work, and its treadmill distance is
off by enough that it is corrected by hand after every run, yet Garmin's numbers are widely
accepted by runners; the treadmill's own distance appears to be set speed times time, of unknown
calibration. Finer effects, such as a treadmill's speed ramps moving distance between an
interval's work and its recovery, are far smaller than these errors and not worth pursuing first.

The options, which may differ by measure (cadence may already meet any of them):

- **As good as Garmin's**: agree with a Garmin device about as well as Garmin's devices agree with
  each other and with published references. Cheapest to check; accepts Garmin's errors as the bar.
- **Against a true reference**: checked to a stated tolerance against something that measures the
  thing itself, such as slow-motion video of the feet, the belt's measured speed or a force plate.
- **Shown with its uncertainty**: shown as an estimate, its spread against a reference stated
  beside it, with no fixed threshold.
- **Not shown**: a measure no target can reach from a chest strap, such as ground contact time or
  its left and right balance, is left out.

Done when one is chosen per measure, before either is built.

**Related**: `docs/observations/running-form-from-the-h10-against-the-rd-pod.md`, each measure
worked out from the H10's accelerometer on four runs against the pod, with the published methods and
what each accuracy option would mean; `docs/observations/the-treadmill-run-of-28-november.md`, with a
first, rough try at each measure; `docs/observations/three-runs-of-4-to-7-december-against-the-watch.md`, whose cadence
from the H10 reads 0.3 to 0.8 steps a minute below the watch's and whose outdoor runs hold the
watch's satellite positions; `docs/observations/the-gym-session-of-8-december-against-the-watch.md`,
where cadence disagrees on a walk.

## A watch's record of the same workout on the recording's timeline

A watch's record of the same workout, such as a FIT file, shown on the recording's timeline as a
derived overlay: pace, distance, laps and running dynamics.

**Open**: not discussed beyond that line, but for the accuracy its distance must reach, which
"Running dynamics from the sensor's accelerometer" asks (above); how a file brought in afterwards is
kept and lined up with the recording, which "More sources than the H10" sketches (below); and the
writer of derived output, as for the detectors (above).

**Related**: decision `0108`, whose context finds a watch's FIT file lines up with a
recording's wall clock to the second; `docs/observations/the-gym-session-of-8-december-against-the-watch.md`,
where that was measured; `docs/observations/the-treadmill-run-of-28-november.md`, where the watch's
distance and pace were not ground truth.

## Whether the app logs the phone's satellite position during a recording

An idea to discuss before anything is built. While recording, the phone is with the wearer, since the
sensor reaches it only within Bluetooth range, so the phone's satellite position could give pace,
distance, elevation and the route outdoors, beside the heart in the same file: speed per heartbeat,
aerobic decoupling and the pace at the aerobic threshold without a watch. Indoors, as on a treadmill,
there is no fix, and pace would have to come from the chest's accelerometer, cadence times a step
length calibrated on runs outdoors, or from a treadmill speed typed in.

Of the options, logged whenever recording, chosen for each recording, or not at all, leaving pace to a
watch's file, the one wanted is chosen for each recording, as the first source beyond the H10 ("More
sources than the H10", below). The shape discussed so far:

- **Chosen in the sources menu** the sensor picker would become, off until chosen and then kept for
  the next recording, as the sensor is. New recording's label shows it beside the sensor, so a choice
  kept from a run is seen before a night is started with it. It could also be switched during a
  recording, from the monitor, each switch written into the file.
- **The location permission is asked when it is first switched on**, not at Start. Approximate
  location alone gives no pace, so it would stay off and say so.
- **No fix is a state of its own**, shown on its row and indicator, not a dropout: a run on a
  treadmill would otherwise be one long dropout. A notice after about 10 minutes without a fix could
  offer to switch it off, which also catches a night started with it on.
- **On the monitor**: a satellite indicator beside contact and battery, saying its accuracy or no fix;
  pace under the heart rate, with the distance; trend rows for pace, for elevation, and for heart rate
  and pace together, where drift at a steady pace shows as the two parting; the route's shape and the
  position on it, drawn without map tiles, so nothing goes to the network, the position following the
  playhead in replay; the last kilometre's time and mean heart rate. Main's row could add the distance
  and mean pace.
- **In the raw file**: each fix as delivered, the satellites' time and the fix's own clock beside the
  receive times, smoothed only when read. From the platform's own satellite provider rather than
  Google's fused one, whose processing of fixes has not been checked.

**Open**: the platform's current rules for location while recording in the background (the
permissions, including background location, and whether the foreground service needs a location type
beside its connected-device one), and what they mean for a recording resumed from the background,
read with receipts before designing; the battery it costs, which suits a run and not a night; that a
raw file holding where someone went is sensitive, which matters once recordings are shared or reach a
cloud, and for reference recordings kept in the repository, whose coordinates would need replacing as
the sensor's identifiers are (decision `0035`); the format, a stream of its own with each fix's own
time beside the receive times, in a file of its own or in the sensor's ("More sources than the H10",
below); what it is for beyond runs outdoors, such as walks and rides, which decides between pace and
speed and how much elevation matters; and whether a map is wanted beyond the route's shape. Done when
these are chosen.

**Related**: "More sources than the H10", which counts the phone's own satellite position among live
sources (below); schema 3.0 (`docs/spec.md` `header-zone-and-build`, decision `0079`), which a stream for
it would extend as a minor version;
`docs/observations/three-runs-of-4-to-7-december-against-the-watch.md`, whose outdoor runs hold the
watch's satellite positions.

## More sources than the H10, live and imported afterwards

An idea for the distant future, to discuss before anything is built: the H10 as one source among
several. Live sources, such as another strap, a power meter, a foot pod or the phone's own satellite
position and motion, would be further streams in the one capture path, each named with its device.
Sources brought in afterwards, such as a watch's FIT file, would be kept byte for byte as delivered,
beside the recording, with where they came from, when and a checksum, never converted in place; how
each lines up with the recording, the clock offset found, how and how surely, would be derived output,
versioned, so a better method later changes nothing kept. The gym session of 2026-12-08 was a small
case of it (`docs/observations/the-gym-session-of-8-december-against-the-watch.md`), and decision
`0108` gives the one mapping between clocks it needs.

Discussed further, for when it is taken up:

- **The sensor picker becomes a sources menu**: each device with what it records, and New recording
  starting with the sources last chosen and naming them. The H10's streams, heart rate with its RR
  intervals, which are one record, ECG and the accelerometer, would be listed but always on. Switching
  ECG or the accelerometer off would save some of the sensor's battery and some storage, but lose for
  good what the analyses lean on: from the ECG, missed beats confirmed and breathing; from the
  accelerometer, posture, stillness, breathing and cadence.
- **The phone's own sensors, weighed one by one**: location first; light, for when the lights went
  out, and air pressure, for elevation steadier than the satellites', both cheap, as they report only
  on a change; the phone's motion and rotation, which tell how the phone moved rather than the wearer,
  little the chest's accelerometer does not already; and a sound level, which needs the microphone,
  with Android's indicator showing all night, and a decision on what "as delivered" means for sound,
  since keeping only a level processes it at write time and keeping the audio is large and private.
  Each one's rules in the background are to be read with receipts.
- **Several sources of the same kind are all recorded in full**, each named with its device and its
  own clock, nothing chosen while recording. One of each kind is the main one, the dedicated sensor
  unless changed, for the big number, the notification and the beep; the others can be chosen for a
  trace. A comparison between them is derived output, and so is filling one's gap from another, drawn
  as another source, never joined into one line, which would be stitching across a gap.
- **A source is required or optional**: a required source's gaps are the recording's dropouts, today
  only the H10's; an optional source, such as location, has states of its own.
- **Stored as a file of its own per source per segment**, such as `<segment>.location.jsonl` beside
  the sensor's file, its header naming the segment and the source: every reader the app has keeps
  working, a stalled source cannot damage another's file, and the files line up on the device's
  monotonic clock, which each stamps. **Or as lines of one file, each naming its source**: simpler for
  one more source, but the first second source of the same kind would need a major version, since a
  reader that passes over the name would merge the two into one. The first takes a second ECG source
  without changing the format again.

**Open**: whether each device has a file of its own per segment or they share one; who a recording
is of ("How recordings are stored and described", below); and how imported files travel with a
recording to the bin, a backup or a cloud. Schema 3.0 keeps its single sensor in the header: the
shape is not known yet, and a new source can come as a new stream, an additive change, or a later
major once it is. Done when the first source beyond the H10 is chosen, and how it is stored.

**Related**: decision `0079` and `docs/spec.md` `header-zone-and-build`, which brought in schema 3.0 with
its single sensor in the header; "A watch's record of the same workout on the
recording's timeline" and "Whether the app logs the phone's satellite position during a recording",
above; "Several people recorded at once, live and replayed side by side", below.

## Several people recorded at once, live and replayed side by side

Two or more people recorded at the same time, each with their own sensor, watched live or replayed side
by side on one timeline: a coach and an athlete, or two nights compared. For now a recording is of one
person, and nothing is built for more. What is designed meanwhile should not tie the app to one person
or one recording at a time where keeping it open costs nothing, such as a person named in a raw file.

The shape discussed, in three layers:

- **Sources**: what each device sent, as delivered, named by the device, never by a person, as "More
  sources than the H10" has them (above).
- **A mapping from sources to people**, many to many and over time: an entry is a source, a person, and
  from when to when, since a strap can pass from one person to another and a person can change straps,
  and two people walking together can share the phone's location. Kept beside the raw files, not in
  them, so it can be corrected without touching what was recorded, and versioned as derived output is.
- **Views on top of the mapping**: the monitor, the viewer, Main's list and the analyses show a
  person's data, each kind resolved through the mapping to that person's main source at each moment.
  Dropouts, found from each file's events and frames (decision `0127`), would be found per source and
  then per person.

With one person, the mapping is every source to them for the whole of each recording, made by the app
and never shown, so nothing changes on screen.

**Open**: the word "recording", which `AGENTS.md` defines as what the user starts and stops and the
only unit the user sees, and which several people would make a person's view of what was started
(decision `0022`); who a recording is of, and where that is stored ("How recordings are stored and
described", below); capturing more than one person at once, where the app has one capture service, one
running card on Main, one notification and one beep; whether the sensor's SDK holds two connections at
once, not checked in its documentation; and a second H10 to test with. Done when it is chosen to be
built.

**Related**: "More sources than the H10", above; "How recordings are stored and described", below;
decisions `0022`, whose words would change, and `0127`, by which dropouts are found from the data.

## How recordings are stored and described, reach the user's own cloud, and stream live

Who a recording is of, and other notes about it; live sharing; and sync.

Not decided; taking shape in discussion. The aim is for recordings to reach cloud storage later, a
recording to be watchable live through a tunnel, rewindable the way a live video stream is, and
recordings to carry more about themselves, such as who they are of. The storage is
the user's own: users bring their own cloud and carry its risks, where a store the project ran
would make the project a provider holding health data. Whether that keeps the project clear of
those liabilities is a legal question not answered here. Space is at a premium.

The direction so far:

- **Writing stays as it is**: plain `.jsonl`, written through, so a crash costs seconds and the
  monitor reads the file being written (decision `0004`).
- **A segment is cut into one-minute chunks** (decision `0022`), which are not yet something the
  app knows. Today one file is one segment, and a boundary between files is an interruption, so
  chunks chained as a resumed recording's segments are would each count as one (review of
  2026-12-05): Main would count every boundary (`Recording.interruptions`), heart-rate and RR rows
  would break at each, a running recording's timeline would reach back only 200 files, each new
  running file would put a rewinding monitor back to live, and each new file's reader would read
  every earlier one again. Dropouts are found from each file's events and frames (decision `0127`):
  a connection dropped in a new file before its first frame would be no dropout, as no stream has
  delivered in it, and one going on at a boundary would end the old file inside it and leave the new
  one only a wait for each stream's first frame. The past reader does follow
  chained files, so a finished recording would play through. So a chunk would first need to be its
  own thing: the segment's id with a chunk number rather than `continues`, one reader that walks a
  segment's files as one, and the dropouts open carried across the boundary. The other way is to keep one `.jsonl` per
  segment and compress and upload closed ranges of it, which needs no change to the readers.
- **Each closed chunk is compressed** with zstd -19, checked to decompress to the same bytes, and
  only then is its `.jsonl` deleted.
- **Closed chunks upload to storage the user brings**, each a small file that can be retried on its
  own. Nothing is stored on anything the project runs.
- **Live is the device serving its own files** through the tunnel, with byte ranges: closed chunks
  are the pieces a viewer rewinds through, and the chunk being written is the live edge, seconds
  old. The cloud can serve closed chunks when the device cannot be reached, about a minute behind.
  A viewer reads the same bytes with the same reader as the app, so live stays a reader of the raw
  file.

Measured on the recording of 2026-11-28, 04:51 to 13:23 (313,226,102 bytes, schema 1.2; the
accelerometer records are 67.9% of the bytes, ECG 30.1%, heart rate 1.9%), on a desktop PC (Ubuntu
22.04 under WSL; gzip 1.10, zstd 1.4.8, bgzip from htslib 1.13, xz 5.2.5), not on the test phone:

| How                                     | Bytes      | Time on the PC                 |
| --------------------------------------- | ---------- | ------------------------------ |
| gzip -6, whole file                     | 87,649,046 | 14 s                           |
| gzip -6, independent 16 KB blocks       | 95,757,429 |                                |
| bgzip (64 KB blocks)                    | 84,151,702 |                                |
| xz -1, whole file                       | 78,009,104 |                                |
| zstd -3, whole file                     | 93,110,809 | 1.8 s, all cores               |
| zstd -19, whole file                    | 64,699,950 | 70 s, all cores                |
| gzip -6, 52 chunks of 10 minutes        | 87,688,500 | 0.18 s a chunk, one thread     |
| zstd -19, 52 chunks of 10 minutes       | 65,581,523 | 2.45 s a chunk, one thread     |
| gzip -6, 515 chunks of 1 minute         | 88,044,140 | 0.02 s a chunk, one thread     |
| zstd -19, 515 chunks of 1 minute        | 67,635,788 | 0.13 s a chunk, one thread     |

Ruled out so far:

- **WFDB as the raw format.** A record has one sampling frequency, and other signals only at whole
  multiples of it: "non-integer multiples of the base sampling frequency are not supported"
  (physionet.org/physiotools/wag/header-5.htm, read 2026-11-28). The sensor's 130 Hz ECG and
  200 Hz accelerometer cannot share a record, sample times follow from the frequency instead of
  being stored as delivered, a dropout becomes a separate WFDB segment, and signal files are binary
  (physionet.org/physiotools/wag/signal-5.htm). It may still be worth generating as an export.
- **bgzip or seekable zstd as the format written during a recording.** Data waits in the
  compressor until its block closes, so a crash loses the open block and a live reader sees only
  closed blocks; small blocks to avoid that cost compression (16 KB blocks above).
- **Compressing a whole recording only when it ends.** A night would upload only once it was over.
- **A store the project runs.** The project would become a provider holding health data.

Who a recording is of, and other notes about it, such as a tag for sleep or exercise (`AGENTS.md`:
the recording type is a tag, not a mode), can go in one of two places, and sharing a recording
with another user of the app will need it:

- **The header, written at Start.** The raw file stays self-describing, but what it says cannot be
  corrected, or added to recordings already made, without rewriting the file, which `AGENTS.md`
  rules out: one correction rewrites the whole file, 313 MB for one night, with that much space
  free while it is swapped in, and changes the file's checksum, so a copy already shared or
  uploaded can no longer be checked against it. With one-minute chunks, every chunk's header
  would repeat it.
- **A file of its own beside the recording**, only ever added to, the newest entry for each field
  counting. It can be corrected, and can describe recordings already on the device, but it has to
  travel with the raw files wherever they go. Named `<segment>.<kind>.<ext>` beside a segment, as
  kept derived output is (decision `0087`), it moves with the segment to the bin and in a transfer.

**Settled**: a notes file, if notes are kept in a file of their own, goes beside its segment as kept
derived output does (decision `0087`); recordings stay out of Android's cloud backup (decision
`0019`), and a device-to-device transfer is not relied on to move them (decision `0042`).

**Open**: who a recording is of, and where that is stored; zstd, which would bring a native
library into the app (whether Android's public API offers zstd has not been checked), or gzip,
which needs nothing added; where live comes from, and through what kind of tunnel; whether chunks
are one minute or ten, which would do if live always comes from the device, or whether there are
chunks at all; deleting a `.jsonl` once its compressed copy is verified, which `AGENTS.md`'s rule
that a written file is never changed should then allow in words; the internet permission and the
README's "No internet access"; and encrypting chunks before they leave the device. Done when these
are settled and a decision records them.

**Related**: decisions `0068` and `0075`, by which every release carries the debug APK that copies
recordings off a phone; `docs/observations/backup-and-transfer.md`; "Sharing a recording with
another user of the app" and "Exporting a recording in standard formats", below.

## Sharing a recording with another user of the app

Sharing a recording with another user of the app.

**Open**: not discussed beyond that line, but for who a recording is of, which it will need ("How
recordings are stored and described, reach the user's own cloud, and stream live", above).

**Related**: `docs/spec.md` `recording-page`, which has no sharing yet.

## Exporting a recording in standard formats

Exporting a recording in standard formats.

**Open**: not discussed beyond that line, but for which formats: WFDB, ruled out as the raw format,
"may still be worth generating as an export" ("How recordings are stored and described, reach the
user's own cloud, and stream live", above).

**Related**: `docs/observations/standard-formats-a-recording-could-be-exported-in.md`, what EDF+,
WFDB, CSV, FIT and the clinical formats each keep of a recording and who reads them; decisions `0068`
and `0075`, on the debug APK as the way to copy recordings off a phone before and after the app can
export; decision `0042`, which leaves keeping recordings past a change
of phone to export or sync; `docs/spec.md` `recording-page`, which has no exporting
yet.

## How the recording shows outside the app: a widget, picture-in-picture, or over other apps

Ideas to discuss together before anything is built.

**Picture-in-picture**: the live monitor shrunk to a small window that stays on top while other
apps are used, entered on leaving the app, the platform's own way for a screen that plays on. It
needs no permission; the window is small, takes few touches, and the monitor keeps drawing while
it shows. **Drawing over other apps** instead would let the app place its own floating view
anywhere, but needs the special "display over other apps" permission granted in Settings, and is
the more intrusive of the two. Neither has been tried.

**A home-screen widget**: the card at the top of Main as a widget. Not
recording, it would offer Start, opening the app's own start flow with its permission and
Bluetooth steps. Recording, it would show the heart rate, the connection and contact, how long it
has run and the dropouts, with a tap opening the live monitor. A live ECG trace is left out: a
widget is drawn by the launcher from what the app sends it, so a moving trace would mean several
updates a second, sent whether or not the widget is on screen; a heart-rate trend updated about
once a minute would give the glance instead. Starting a recording from the widget without opening
the app depends on whether a widget's tap lets an app start a foreground service from the
background, which has not been checked. On Android 16 and later the recording's Live Update
already shows the heart rate in the status bar and on the lock screen, so the widget's own gain is
Start and one tap to the monitor.

**Open**: which of them, if any: picture-in-picture and drawing over other apps have not been
tried, and whether a widget's tap can start the recording without opening the app has not been
checked. Done when that is chosen.

**Related**: `docs/spec.md` `recording-notification`, whose notification asks to be shown as a Live Update, and
decision `0065`, which keeps it on Android's template so that it can be one.
