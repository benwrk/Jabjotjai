# The H10's accelerometer carries the heartbeat when still

Each heartbeat shakes the chest, and the H10's accelerometer records that vibration (a
seismocardiogram, SCG) beat by beat while the wearer is still. It fades with movement: in walking
it shows only averaged over many beats, and in running not beat by beat at all. It went on through
two long stretches at night when the ECG sat at its limits and the sensor's own heart rate was
wrong, with the vibration as strong as after the ECG came back. Both stretches came in one lying
position.

Measured on 2026-12-12 from the raw files of seven nights, a rest session and three runs; the
scripts are kept outside the repository. The accelerometer ran at 200 Hz and 8 g, its values in
whole mG; the SCG is its front-to-back axis band-passed at 5 to 40 Hz.

## By activity

One-minute windows. SNR is the SCG averaged over the minute's beats, locked to R peaks found in the
ECG, against the same average locked to random times. "Per beat" is each beat's correlation with
its minute's average.

| Activity, SD of the acceleration's size | Minutes | SNR of a minute's average | Per beat | What shows |
| --- | --- | --- | --- | --- |
| Still, under 15 mG | 832 | 9 to 12 | 0.78 to 0.90 | Every beat |
| Light, 15 to 80 mG | 78 | 4 to 9 | 0.47 to 0.79 | Most beats |
| Walking, 80 to 400 mG | 32 | 4 to 6 | 0.39 to 0.57 | Only averaged over many beats |
| Running, over 400 mG | 244 | 3.5 to 4.3 | 0.16 to 0.18 | No single beat |

- **Its rate agrees with the ECG's while still**: within 3 bpm in 209 of 236 clean ten-second windows
  around the night stretches below.
- **In running, something beat-locked remains in a minute's average**: a sharp swing of about
  ±200 mG from R to 25 ms after it, ten times the resting SCG. The step rate, a median of 195 a minute,
  was never within 3 a minute of the heart rate, a median of 170, so steps average out of it. In a
  cool-down at 128 bpm the average was back to ±20 to 40 mG. Whether it is the heart's vibration,
  larger and earlier in exercise, or something else locked to the beat: mechanism unconfirmed.
- **The largest peak after R moves with posture**: about 40 ms after R lying down, 52 to 55 ms
  sitting, 95 to 100 ms standing. Which of the SCG's waves is largest changes, so it is not a timing
  measure as it stands. A second complex 340 to 400 ms after R shows at rest.
- **Timing between the two streams.** Both are stamped on the sensor's clock. Polar's page for the H10
  documents no filter, delay or shared clock for either (polar-ble-sdk
  `documentation/products/PolarH10.md`, read 2026-12-12), and the SDK's issue 674, which asks whether a
  sensor's streams share a clock, had no answer when read on 2026-12-12. So the delay from R to a wave of
  the SCG may be off by a constant; the backlog's "Measure the delay between the H10's ECG and its
  accelerometer" would find it.

## Through the ECG at its limits at night

On two nights, the ECG swung to or sat at its code limits for about 10 and 15 minutes while the
wearer lay still (6 to 7 mG). The sensor's beats were wrong throughout, with a median rate of 87 and
31 bpm, and on the second night its contact flag stayed on almost throughout.

| | Beat interval from the SCG, during | From the ECG, after it came back |
| --- | --- | --- |
| First night | 885 ms | 880 ms |
| Second night | 1,055 ms | 1,058 ms |

On the second night the wearer lay in the same position before and after the ECG came back. The
SCG beats, averaged the same way in both, were 5.2 mG peak to peak during and 5.0 mG after; single
beats 21.5 and 22.1 mG. The sensor stayed pressed to the chest as firmly as after. The first night is
less clear: the SCG was weaker and less regular in the first five minutes, and the position changed
afterwards.

**One lying position.** Grouping each night's still time by the chest's direction from gravity, 644
of the 655 seconds at the limits over seven nights came in one position on one side. The wearer spent
941 minutes in it, so it failed in about 1.6% of that time. Both long stretches began as the wearer
turned into it and ended without a turn. Which side it is was not worked out. Over the same nights
the ECG's spread was about 25% smaller lying on the other side, every night.

**What it points to**: contact lost at an electrode while the sensor itself stayed on the chest, as
an edge of the strap lifting in that position would give. Mechanism unconfirmed: two stretches, and
nothing measured the strap's pressure.

## Limits

- **One person, one sensor, one strap.**
- **Two failures at night.**
- **SCG beats found from the SCG itself**, as during the failures, depend on how well its envelope's
  peaks find beats: 45 to 89% of those intervals were within 15% of their median. Amplitudes compare
  only between averages made the same way.
- **Movement swamps it.** Everything here about single beats holds only while still.
