# The H10's ECG starts far above its baseline on a new connection

After a reconnection, and at about half of the segments' starts, the first ECG samples the H10 sends
lie 1.5 to 6 mV above the baseline they settle onto, falling by about 20 to 30 % every quarter second
at first and reaching it over 2 to 6 s. The monitor draws that stretch clipped, as the owner saw on the test phone
with the 0.13 build (`docs/backlog.md`, "Decide how the monitor draws the ECG's first seconds after a
new connection"). The raw file holds the samples as sent: the app writes the SDK's microvolts and
changes none of them (`docs/raw-format.md`).

Read on 2026-12-09 from every recording the owner keeps outside the repository, 319 raw files from
2026-11-27 to 2026-12-08, all from one H10, with a probe of the raw files that is not kept.
For each start of the ECG, the baseline is the median of its samples 7 to 12 s on, and how far above
it the stream starts is the median of its first 0.25 s, so a QRS in either does not count; "settled"
is when the median of each half second from then on stays within 200 µV, or 100 µV, of the baseline.

## After a reconnection

Every gap in the ECG in those files ended in a reconnection: a `disconnected` event lies between its
ends each time. Of the 15, two, both in `20261129T191645Z-e9b0` at 09:28 and 09:31, had only 2.2 s of
ECG after them, too little to read a baseline from. Of the other 13, 11 started high:

| Time (UTC+7)     | Segment                 | Gap    | How the connection was lost       | First sample | First 0.25 s | Halved by | Within 200 µV | Within 100 µV |
| ---------------- | ----------------------- | ------ | --------------------------------- | ------------ | ------------ | --------- | ------------- | ------------- |
| 2026-11-28 19:23 | `20261128T121407Z-ea1f` | 12.8 s | Bluetooth switched off and on     | +5.58 mV     | +4.42 mV     | 0.30 s    | 2.10 s        | 4.60 s        |
| 2026-11-28 21:49 | `20261128T144257Z-65b0` | 21.2 s | lost                              | +0.01 mV     | −0.03 mV     |           |               |               |
| 2026-11-30 09:17 | `20261129T191645Z-e9b0` | 69.0 s | lost                              | +3.42 mV     | +3.00 mV     | 0.25 s    | 1.95 s        | 5.55 s        |
| 2026-11-30 09:28 | `20261129T191645Z-e9b0` | 50.3 s | lost                              | +2.35 mV     | +2.04 mV     | 0.30 s    | 1.40 s        | 4.40 s        |
| 2026-11-30 09:32 | `20261129T191645Z-e9b0` | 32.1 s | lost, the sensor's clock went back | +4.22 mV     | +3.41 mV     | 0.30 s    | 1.60 s        | 3.10 s        |
| 2026-11-30 09:34 | `20261129T191645Z-e9b0` | 26.9 s | lost, the sensor's clock went back | +6.67 mV     | +4.15 mV     | 0.30 s    | 1.60 s        | 4.65 s        |
| 2026-11-30 14:52 | `20261129T191645Z-e9b0` | 23.4 s | lost                              | −0.02 mV     | −0.02 mV     |           |               |               |
| 2026-11-30 22:19 | `20261130T151505Z-c696` | 28.3 s | lost, the sensor's clock went back | +3.16 mV     | +2.55 mV     | 0.30 s    | 1.55 s        | 2.80 s        |
| 2026-11-30 23:03 | `20261130T160236Z-f075` | 13.2 s | Bluetooth switched off and on     | +5.24 mV     | +3.93 mV     | 0.30 s    | 1.40 s        | 2.05 s        |
| 2026-12-01 20:11 | `20261201T130318Z-c361` | 67.0 s | Bluetooth switched off and on     | +5.03 mV     | +4.12 mV     | 0.35 s    | 2.35 s        | 3.15 s        |
| 2026-12-01 20:13 | `20261201T130318Z-c361` | 52.4 s | Bluetooth switched off and on     | +4.75 mV     | +3.96 mV     | 0.35 s    | 1.80 s        | 3.15 s        |
| 2026-12-08 18:02 | `20261208T105443Z-7da8` | 320.6 s | Bluetooth switched off and on    | +5.95 mV     | +4.73 mV     | 0.35 s    | 3.15 s        | 5.40 s        |
| 2026-12-08 19:17 | `20261208T115402Z-9553` | 27.7 s | Bluetooth switched off and on     | +6.91 mV     | +5.75 mV     | 0.40 s    | 4.60 s        | 6.25 s        |

Each value is against that start's own baseline, which lay between 0.03 and 0.20 mV. The fall is
steepest at first: in `20261208T115402Z-9553` the quarter seconds stood 5.75, 4.16, 2.95, 2.01, 1.52,
1.16, 0.96 and 0.69 mV above the baseline, 68 to 82 % of the one before each time, and slower after
that, 0.24 to 0.40 mV above it in its fourth second. All six reconnections after the phone's Bluetooth
had been switched off and on started high; of the seven after a connection lost otherwise, five did,
and the two that started on the baseline were both of those, after gaps of 21 and 23 s. The three
after which the sensor's clock had gone back, as it does when the sensor shuts down
(`docs/raw-format.md`, "Three clocks"), started high like the others.

## At a segment's start, and after a stream restarted

No ECG stream was started again on one connection in these files: none of the 308 connections has a
second `stream_started` for the ECG, and every start of the ECG follows a new connection, either a
reconnection above or a segment's start. So a restart on the same connection could not be told apart
from a reconnection here. The one silence of the ECG that ended by itself on the same connection, in
`20261201T130318Z-c361` at 20:20 (`stream_silent` after 10 s without a frame, and `stream_heard` at
once after it), went on at the baseline, with no such start.

A segment's start is a new connection too, and 94 of the 192 starts with 8 s of ECG after them
started high in the same way: 1.5 to 6.1 mV above the baseline in their first 0.25 s, halved within
0.1 to 0.45 s, within 100 µV after 1.3 to 6.6 s, 3.3 s in the middle one. Which of them did went with
how long before it the H10 had last sent ECG to the app: 94 of the 96 that came 15 s or more after the
previous segment's last ECG frame started high, and none of the 95 that came sooner, 9 to 15 s after
it and 85 of them within 9 to 11 s, as when the app restarted after an update during a recording on
2026-11-27. The reconnections above after gaps of 12.8 and 13.2 s started high all the same, so the
time alone does not tell it.

## What explains it

Mechanism unconfirmed. Polar documents nothing about the first samples of an ECG stream: neither the
SDK's known issues (`documentation/KnownIssues.md`, polar-ble-sdk on GitHub, read 2026-12-09) nor an
issue in its tracker found by a search on 2026-12-09; issue 424 there is about ECG arriving up to 30 s
late, not about its values. A start from well above the baseline that falls away exponentially looks
like a filter settling as it starts from rest, but nothing confirms that the H10 filters its ECG that
way. The known issues do say, for the H10, that "Streaming of ECG and ACC data shall always be
terminated by the phone application. If this is not done , H10 stays on until battery is removed or
empty": a stream the app did not stop, as when its process was killed for an update, may still have
been running when the next segment asked for one, which would fit the restarts within 15 s starting
on the baseline. Not checked.
