# The treadmill run of 28 November

A reference for the R-peak detector and the running dynamics in `docs/spec.md`'s later list: a long
run whose missed beats the ECG shows, with a watch's record of the same run to compare against.
Moved here from the backlog on 2026-12-01, where it was kept as work; what is written below was
seen on the dates it gives.


Recording `20261128T151143Z-88c6` holds a 21.1 km treadmill run at 1% incline, from 15:12:56 to
16:46:55 UTC, and a watch's FIT file of the same run, recorded with the RD Pod worn, is kept with
it outside the repository. Read together on 2026-11-30:

- The recording is whole: 787,378 ECG samples at 130.009 Hz and 1,218,060 accelerometer samples at
  201.135 Hz by the sensor's own timestamps, with no gaps. The sensor's clock ran 34 ppm fast
  against the phone's monotonic clock.
- The watch took its heart rate from the same H10 over ANT+: the two agree within 0.19 bpm on
  average, with no offset between the clocks.
- The H10 reported 64 intervals about twice their neighbours. Around every one the ECG has no two
  QRS more than 1.34 beats apart, so the heart did not skip and the H10 missed a beat. With its
  beats placed on its own clock, by fitting about 660 of them around each to the ECG's QRS, the
  beat it missed had one of the weakest QRS of its window at 55 of the 64 (the bottom quarter by
  steepest slope, against 16 by chance), and sat in the noisiest quarter at 29 (against 16).
  Checked again on 2026-12-01; "in a noisy stretch" at every one, written here before, did not
  reproduce. The watch's intervals have those 64 and about 70 more that the app's Bluetooth stream
  has whole.
- No interval showed an early beat followed by a pause.
- Through the steady run, DFA alpha1 over two-minute windows stayed between 0.22 and 0.35, with
  RMSSD 4 to 5 ms, at 163 to 170 bpm. Heart rate fell from 175 to 154 in the first minute after
  stopping. Its fall from about 170 to 164 from lap 12 on, at the same pace, was most likely the
  room's air conditioning getting colder, remembered rather than measured.
- The FIT holds the RD Pod's running dynamics every second: on average vertical oscillation 74 mm,
  ground contact time 208 ms, vertical ratio 5.9%, ground contact balance 47.3% left, step length
  1.21 m; cadence about 198 steps a minute, which the H10's accelerometer also gives.

So it serves two things the spec lists for later: an R-peak detector, with the 64 beats the H10
missed as ground truth, since the ECG shows each; and running dynamics from the H10's
accelerometer, with the RD Pod's measures to compare against, which are estimates too (below).

A first, rough try at the running dynamics, on one minute from each lap (2026-11-30):

- Cadence, from the step period in the vertical acceleration: within about half a step a minute
  of the watch's, lap by lap.
- Vertical oscillation, from the harmonics of the step frequency: 64 to 80 mm on most laps
  against the RD Pod's 70 to 77, but not following its rise from lap 14 (correlation about 0);
  two laps' windows failed outright.
- Ground contact time, from the time the total acceleration reads below 400 mG, as in free fall:
  257 to 269 ms against the RD Pod's 205 to 212, about 60 ms long, and not following it
  (correlation 0.2).
- Step length needs the running speed, which the sensor does not give: on a treadmill, the belt's
  speed, which its display may not give truly (below). Left and right balance needs left and right
  steps told apart.

The watch's own numbers are not ground truth either. Its session distance, 21.11 km, is the
treadmill's display, which the owner enters by hand at the end of every treadmill run; only the
session's total takes it. The treadmill was a Matrix commercial one, model not noted. Matrix's
service manuals, as found on 2026-11-30 in unofficial copies, describe an optical speed sensor on
the drive (https://www.manualslib.com/manual/953926/Matrix-C5x-05.html?page=35), an error for
"Speed Sensor Feedback Missing" (https://www.scribd.com/document/619220330/Matrix-T5x-Error-codes)
and an auto-calibration routine
(https://manualmachine.com/matrix/t7xi01/20867591-service-manual): its belt speed is measured and
controlled, not set open loop. Its displayed distance, though, appears to be the set speed times
the time: set to 4:00/km from a standstill, it reads 0.99 to 1.00 km after 4 minutes almost every
time, as the owner has seen, although the belt takes more than 15 s to reach speed, which would
cost about 30 m, a reading of about 0.97 km, if the distance followed the belt. Reading the
distance after exactly 60 s from a standstill at 15 km/h would tell: 0.25 km if it counts the set
speed, about 0.22 km if it follows the belt. Each start costs about 0.15% of a run this long, so
what matters is whether the belt's steady speed equals the set speed; whether this one was
calibrated lately is not known, and a sensor on the drive does not see a belt slipping. The owner
still takes its distance as the most reliable available, ahead of the watch's estimate from
strides. The
per-second records keep the watch's own estimate: their running distance ends at 22,481 m, and
their speed integrated over time gives 22,477 m, 6.5% more than the treadmill's. So the FIT's
1 km laps are the watch's kilometres, 22 of them and 481 m; its pace in the middle half of the run
reads 4:06 to 4:14/km, smooth from second to second, where the treadmill's distance gives 4:27/km
on average (21.11 km in 1:33:59); and its step length, 1.21 m on average, compares with about
1.13 m from the treadmill's distance over some 18,600 steps. Step length times cadence matching
its speed is the watch agreeing with itself.

Published work, from a web search on 2026-11-30 (read as the search summarised the papers, not in
full):

- Garmin's running dynamics against references: the RD Pod's ground contact time was 81.5 ms
  short of a force plate's, though while running in place rather than running
  (https://pmc.ncbi.nlm.nih.gov/articles/PMC10459607/); a Forerunner 735XT with an HRM-Run
  overstated vertical oscillation and understated ground contact time against inertial sensors,
  in a student thesis
  (https://projekter.aau.dk/projekter/files/259997625/Reliability_and_Validity_of_Garmin_Forerunner_735XT_for_Measuring_Running_Dynamics_In_field.pdf);
  the HRM-Pro was judged valid against video, a reference its reviewer disputed
  (https://pmc.ncbi.nlm.nih.gov/articles/PMC12431186). No study of loose clothing was found;
  sensor placement drifting is a known source of error
  (https://www.mdpi.com/1424-8220/24/2/656/review_report). So the RD Pod measures agreement, not
  accuracy: a true reference would be slow-motion video of the feet, 240 frames a second timing
  contact to about 4 ms, and, for step length, the belt's speed measured rather than read off its
  display: the belt's length, marked, times its turns in a timed minute at the set speed.
- Methods: foot strike and push-off from a low-back accelerometer, freely available and checked
  against force plates (Benson et al. 2019, https://pmc.ncbi.nlm.nih.gov/articles/PMC6480623);
  18 such methods compared for a shank or sacrum sensor (Kiernan et al. 2023,
  https://pmc.ncbi.nlm.nih.gov/articles/PMC10255839); a torso sensor tracks the torso's vertical
  oscillation but overstates the centre of mass's (https://www.pubmed.gov/26695636/). None is for
  a chest strap.
- Code: sensormotion (https://pypi.org/project/sensormotion/1.0.1) and GaitPy
  (https://joss.theoj.org/papers/10.21105/joss.01778.pdf, built for the low back) for gait from an
  accelerometer, neither tested on the H10; nothing was found doing running dynamics from the
  H10. FatMaxxer (https://github.com/IanPeake/FatMaxxer/) computes DFA alpha1 live from an H10,
  open source; its licence is to be checked before borrowing from it. NeuroKit's R-peak
  benchmark includes treadmill running
  (https://neuropsychology.github.io/NeuroKit/studies/ecg_benchmark.html).
- The H10 itself: 99.4% of its beat-to-beat intervals correct in high-intensity exercise, where a
  Holter recorder managed 89.8% (Gilgen-Ammann et al. 2019,
  https://pubmed.ncbi.nlm.nih.gov/31004219/), as this run's 64 missed of about 16,400, 99.6%,
  agrees; and close to a 12-lead ECG for linear heart-rate variability but less so for DFA alpha1
  at higher intensities (https://www.ncbi.nlm.nih.gov/pmc/articles/PMC9459793/), so this run's
  alpha1 of 0.22 to 0.35 is approximate.

A part of it, 40 s with 5 of the missed beats, is in `app/src/test/resources/raw-reference/2.0/`
for tests to read; more parts can be added the same way as tests need them (decision `0035`). The
detector and the running dynamics are to be checked against parts of it.
