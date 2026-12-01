# The H10's RR intervals miss beats for seconds after movement

The heart-rate stream's RR intervals come from the sensor's own beat detection, and it stops
counting beats for a few seconds after movement disturbs the ECG. Each such stretch reads as one
long RR interval, which looks like a pause in the heart but is not one.

Seen in every case on the first night, segment `20261127T215128Z-68c3` (2026-11-28, 04:51 to
13:23, an H10 with firmware 5.0.0, the firmware revision its `device_info` events give). All five
RR intervals over 2 s were checked against the ECG and the accelerometer around them, on
2026-12-01:

| Time (UTC+7) | RR interval | What the raw file shows                                                                                   |
| ------------ | ----------- | --------------------------------------------------------------------------------------------------------- |
| 06:56:49     | 2,833 ms    | Movement, the ECG at its limits just before; inside, three R waves on the recovering baseline, uncounted |
| 07:36:01     | 3,489 ms    | Movement, the ECG at its limits just before; inside, five clear R waves, uncounted                       |
| 10:46:21     | 6,150 ms    | Turning over, the ECG at its limits for six seconds; R waves on the recovering baseline, uncounted       |
| 11:13:54     | 6,179 ms    | Movement, the ECG in large swings just before; inside, about ten regular R waves on a clean ECG, uncounted |
| 11:42:42     | 3,024 ms    | Movement, the ECG at both limits just before; inside, four R waves on the recovering baseline, uncounted  |

In each, R waves go on at the usual rate through the whole interval, and the sensor's beats line up
with them again once it counts. Why its detection takes 3 to 6 s to recover is not known: it is the
sensor's firmware, and Polar does not document its beat detection; mechanism unconfirmed.

Running, it misses single beats instead. In the treadmill run of 2026-11-28, recording
`20261128T151143Z-88c6`, 64 intervals were about twice their neighbours, and at every one the ECG
shows a beat in the middle, in a noisy stretch: 64 missed of about 16,400, 99.6% counted, close
to the 99.4% published for the H10 in hard exercise (read 2026-11-30; the backlog entry on keeping
that run as a reference has the details and sources).

So:

- Treat an RR interval of a few seconds next to movement as missed beats, never as a pause, until
  the ECG says otherwise.
- Anything derived from RR intervals (heart-rate variability, pauses, arrhythmia) should find beats
  in the ECG itself, or at least check long intervals against it; the ECG keeps the beats the
  sensor missed.
- How it was checked: the ECG and accelerometer magnitude cut from 6 s before to 4 s after each
  interval, placed by receive time (`mono_ns`), with the sensor's beats chained from the RR
  intervals; the ticks after each interval sat on the R waves to within about 50 ms. The strips
  were drawn for the check and not kept.
