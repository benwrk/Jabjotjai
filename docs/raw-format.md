# Raw file format

The definition of every raw file schema this app has written. Raw files are never rewritten, so
every schema version below stays readable for as long as its files exist. A version's section
is never edited to change its meaning: a new version gets a new section. Why the format is shaped
this way is decision `0004`.

## Rules for every version

**A file is UTF-8 JSON Lines**: one JSON object per line, each line ended by `\n`. The first key
of every object is `type`, which names the record.

**The first line is a `header`.** A file that was closed deliberately ends with an `end` line. A
file without one was cut off by a crash or a power cut, and its last line may be torn, with no
trailing newline. A reader ignores a torn last line and treats the file as ending at the last
complete line.

**The header's `schema` is `"major.minor"`.** The minor number grows for additive changes: a new
record type, or a new optional field. The major number grows for anything a reader of the
previous version would misread: a field renamed, removed, or given a different meaning or unit.

**A reader** accepts any file whose major version it knows, whatever the minor; skips fields and
record types it does not know; and reports a malformed line as malformed rather than dropping it.
It reads the header's `schema` before anything else and refuses a major it does not know.

**Files are never migrated.** A file keeps the schema it was written in for good. A reader for a
newer major upgrades an older file's records as it reads them (decision `0006`).

**Integers are exact 64-bit values.** Sensor timestamps are about 8.5 × 10^17, above 2^53, so a
parser that turns every number into a double rounds them to a multiple of 128 ns. JavaScript's
`JSON.parse` is such a parser. A reader must parse integers exactly.

**Units are in the field names**: `_ms` milliseconds, `_ns` nanoseconds, `uV` microvolts, `_mG`
milli-g, `_1024` units of 1/1024 s, `_pct` percent, `bpm` beats per minute. A field without a
unit suffix is a count, a flag or a label.

**Three clocks:**

| Field     | Clock                                                                                                    |
| --------- | -------------------------------------------------------------------------------------------------------- |
| `wall_ms` | `System.currentTimeMillis()`: milliseconds since 1970-01-01 UTC. Can jump if the device's clock is set.  |
| `mono_ns` | `SystemClock.elapsedRealtimeNanos()`: nanoseconds since the device booted, including time asleep.        |
| `t_ns`    | The sensor's timestamp of each sample, as the SDK delivered it, in nanoseconds since `sensor_epoch`.     |

That `mono_ns` keeps counting while the device sleeps is from Android's documentation of elapsed
real time: "The elapsed time includes any time during which the device was asleep"
(developer.android.com/develop/background-work/services/alarms, read 2026-11-27).

What `t_ns` counts on an H10 is from Polar's documentation of the SDK's times
(github.com/polarofficial/polar-ble-sdk, `documentation/TimeSystemExplained.md`, read 2026-12-01,
when 9.0.0 was the latest release): "The sensor time is nanoseconds since epoch
2000-01-01T00:00:00Z", in UTC, unless the sensor's time has been set with the SDK's
`setLocalTime`, which this app never calls, though another app could. Unset, an H10 "resets back
to default time when the sensor shutdowns. Shutdown of sensor happen within in a minute, if sensor
is detach from the strap and it has no bluetooth connection", and its default is
2019-01-01T00:00:00Z, 599616000000000000 ns. So `t_ns` is not the time of day: it counts on from
that default since the sensor last started, and goes back whenever the sensor shuts down. Going by
those conditions, it does not shut down while the app is connected, so within a segment its time
can go back only across a dropout during which the sensor was also off the strap; the documentation
says shutdown follows "within" a minute, so a short dropout may be enough. The reference
recordings agree (read 2026-12-01): each starts within hours of the default, and across the one
reconnection among them the sensor's time ran on.

Back to its default is not always back from the last sample before the dropout, though: a sensor
that had been on for less time than it then takes to send again starts its new run later than the
old one had got to, so its time runs on across the dropout, by less than `mono_ns` does, and nothing
in it says that the sensor started again. That follows from the documentation and has not been
seen on a sensor; the fake sensor of the instrumented tests does it (`FakeSensor.restartClock`).

## Notes for a reader

What the files are seen to hold where a version's section below says less. These change no
version's meaning.

- **Only the last of a frame's `t_ns` is the sensor's own.** An `ecg` or `acc` frame comes from the
  sensor with one timestamp, which the SDK gives to the frame's last sample. It works out the others
  in `double` and rounds them to the nanosecond: spread evenly back to the timestamp of the last
  frame of the stream it parsed before on that connection, or, for a stream's first frame on a
  connection, back from this frame's own at the rate the stream was started with, its `settings`
  event's `rate_hz` (`PmdTimeStampUtils.getTimeStamps` and `BlePMDClient.processPmdData` in SDK
  9.0.0, read from its bytecode with `javap` on 2026-12-09; the header's `sdk` names the version).
  So every stamp but a frame's last is stored as a multiple of 128 ns, the step of a `double` near
  6 × 10^17. Polar's documentation (`TimeSystemExplained.md`, read 2026-12-09 for the observation
  below) does not say which sample the sensor's timestamp belongs to; the SDK takes it for the last.
  Spread from the frame before, the stamps are right only if no frame was lost between, and the H10
  loses whole frames while connected, with no record of it. After k frames lost, the SDK spreads the
  next one back over the hole, stamping sample j of its n, counted from 0, k × (n − 1 − j) sample
  periods early: its first nearly the hole's length early, its last on time.
  [The H10's ECG loses whole frames while connected](observations/the-h10s-ecg-loses-whole-frames-while-connected.md)
  shows this, and how to find such a frame from the file alone.
- **Whole frames lost while connected are found by readers; no record marks them** (decision
  `0126`), as schema 1.0's `gap` leaves "a jump in sensor timestamps while the stream stayed
  connected" to analysis of the file. The frame after a hole tells it alone: its step between
  samples, `(last t_ns - first t_ns) / (n - 1)`, is a whole number of the stream's sample periods, 2
  or more, where every other frame's is one, to within 5 % (none between 1.05 and 1.95 periods among
  the 572,108 ECG frames kept, read 2026-12-09). The hole runs from the stamp the frame was spread back
  to, its first stamp less one step, which in every hole seen was the last stamp of the stream's frame
  before it, to its first sample placed back from its own timestamp at its step divided by that whole
  number. The app's readers find each hole with `FrameHoles`, in the `raw` package, which learns the
  period from the stream's first frame in the segment, stamped at the rate it was started with, and
  `DropoutTracker` counts holes within 2 s of one another, in either stream, or whose frames after them
  came within 2 s of each other, as one dropout.
- **Every dropout is found from the events and frames, in every schema; the app reads no `dropout`
  record** (decision `0127`). The `dropout` records of schema 3.0, `gap` before it, and the `end`
  record's `open_dropouts`, `open_gaps` before 3.0, say what the events and frames before them say, by
  the rules in "Schema 4.0" below: in the 203 segments kept outside the repository on 2026-12-09
  (schemas 1.0 to 2.1) and in the reference recordings, every record and every open one was found, in
  every field and in the same order, and nothing was found that had no record. A reader of the records
  finds the same dropouts in those files, but for one whose opening event is damaged, which only its
  record would keep, and none in a 4.0 file.
- **A frame's `wall_ms` and `mono_ns` are when the app was handed it, and up to app 0.8.0 may be
  later than that.** From app 0.9.0, `ecg`, `acc` and `hr` frames are stamped as the SDK hands each
  over, on a thread that does nothing else. Their time in the sensor, on the radio and in the SDK
  before that is not measured, and has made frames arrive up to 29 s later than the quickest of the
  minute before (the same observation). Up to 0.8.0 a frame was stamped only when the thread that
  also writes and syncs the file took it, so one that arrived during a write or a sync is stamped
  when that ended, as are those queued behind it. How long a write and a sync take on the test
  phone, and so how late such a frame may be, is not yet measured. A header naming `0.7.0` or
  earlier was stamped so, and one naming `0.9.0` or later on arrival; one naming `0.8.0` may be
  either, as builds made while 0.9 was being built name the version before
  (`app/src/test/resources/raw-reference/README.md`). Events the SDK reports have been stamped on
  its thread as it reports them since app 0.1.0, but for a `stream_error` for a stream whose flow
  failed or ended: up to app 0.13.0 that was stamped only when the thread that writes the file came
  to write it, after the frames the stream had delivered before, so a hold-up of that thread made it
  late by as much. From 0.14.0 it is stamped on the thread that takes the frames, as the SDK reports
  it; builds made between the two name 0.13.0, and the header's `build` says which they are. A
  `stream_error` the app writes for a stream it takes for missing, silent while another delivers or
  its streaming unavailable, is stamped when the app decides so.
- **Lines are in the order they were written, which is not always `mono_ns` order.** A stream's
  frames are written in the order they arrived. Events the SDK reports are stamped first and written
  in turn, so they can follow a line stamped after them: in two of the reference recordings made
  with an H10, `feature_ready` events follow a `stream_started` stamped 0.5 to 1.4 ms after them
  (read 2026-12-09). Up to app 0.8.0, frames were stamped as they were written, so frames of
  different streams are in `mono_ns` order among themselves. From 0.9.0 each stream's frames wait in
  a queue of their own, emptied in turn, so after a hold-up of the writing thread one stream's
  frames can follow another's stamped after them, by up to that hold-up. A reader that needs one
  order across streams sorts by `mono_ns`. From app 0.14.0, frames a stream had taken from the SDK,
  stamped and waiting to be written, when a disconnection reached the thread that writes the file are
  written before the `disconnected` event, so its dropout starts after them, even any stamped after
  the event; up to 0.13.0 such frames were dropped, with nothing in the file to show it.
- **A file's first `ble_power` gives Bluetooth's state as the segment started**, not a switch. Each
  segment registers for the SDK's callbacks, and the SDK answers with the current state: the
  second line of every reference recording made with an H10 and kept from its start is `ble_power`
  `on`, 3 to 39 ms after the header (read 2026-12-05). Each later `ble_power` is a switch. The fake
  sensor of the instrumented tests stands in for the SDK and does not answer so: in the 3.0
  reference recording, which the app wrote with it on an emulator, the first `ble_power` is a switch.
- **Nothing marks the time from a segment's header to its first frame as not recorded.** A dropout of
  the connection or of a stream is one only of a stream that has delivered a frame in that segment
  ("Schema 4.0"), so the wait while a segment connects to the sensor is none, and up to 3.0 has no
  `dropout` record and no entry in `open_dropouts` (`gap` and `open_gaps` before 3.0), and neither is
  the whole of a segment whose sensor never sent anything: the file holds only the connection's events
  there.
  In the reference recordings made with an H10 and kept from their start, the first frame, a heart
  rate each time, came 4.7 to 6.8 s after the header (read 2026-12-05). The app counts a stream's
  wait from the header to its first frame, or to the segment's end, as a dropout of that stream once
  it has lasted a minute, and a shorter wait not at all (decision `0078`).
- **A value of the sensor's Device Information can end in a NUL character** (`\u0000`), as the H10
  sent it: in the reference recordings every one does but the system id, such as
  `"5.0.0\u0000"`. Strip it before comparing.
- **An ending note's `USER_REQUESTED` is not only Force stop.** Android also gives it when the user
  "removed the application away from Recents", and before Android 14 for an update
  (`ApplicationExitInfo`, SDK 37 source, read 2026-12-05).

## Where files live (not part of the schema)

`files/raw/<segment>.jsonl` in the app's private storage, one file per segment of a recording
(decision `0022`). Each Start or resume creates a new file and Stop closes it; a file is never
reopened. `<segment>` is the segment's start time in UTC plus a random suffix, such as
`20261127T091530Z-3f9a`, so a directory listing sorts by time; schema 1.x calls it `session`.

Each record is written through to the operating system as one write as soon as it exists, so a
reader tailing the file sees it at once. A sync to storage follows within about two seconds: at
most one a second, checked as each record is written and every second besides.

A segment the app did not end itself, because the operating system stopped its process, has no
`end` record. From schema 1.2, the next time the app starts it writes
`files/raw/<segment>.ending.json` beside such a file, saying how it ended (see "Schema 1.2"), and
the file itself stays as it was.

A segment the app ended itself, for any reason but Stop, whose `end` record it could not write, as on a
device that had filled up, has `files/raw/<segment>.unwritten-end.json` beside it from schema 4.1,
saying why (see "Schema 4.1").

Only `<segment>.jsonl` is a raw file, a segment's id holding no dot. A file beside a segment and
named after it, `<segment>.<kind>.<ext>` as its ending note is, is never listed as a segment of its
own, even if it ends in `.jsonl`, and moves with the segment to the bin and back.

A recording is resumed into a new segment, whose header names the one it continues. Up to app 0.12
that is always a segment without an `end` record; later apps also continue one whose `end` has the
reason `error` or `service_destroyed` (decision `0058`), never one with `user_stop`.

From app 0.8, a recording the user moves to the bin, the files of every segment it was resumed into
with their ending notes, is moved there unchanged, to `files/bin/<segment>/`, named by its first
segment, beside a `deleted.json` that says when; it is moved back if restored, and deleted for good
30 days later (decisions `0020`, `0022`).

## Schema 1.0

First written by app 0.1.0.

### `header`

The first line.

| Field          | Type   | Meaning                                                                                                |
|----------------|--------|--------------------------------------------------------------------------------------------------------|
| `schema`       | string | `"1.0"`                                                                                                |
| `session`      | string | The file's session id                                                                                  |
| `app`          | string | App version name and code, such as `"0.1.0 (1000)"`                                                    |
| `sdk`          | string | Polar BLE SDK version                                                                                  |
| `phone`        | object | `make`, `model`, `android` (release, as a string) and `api` (API level, an integer)                    |
| `start`        | object | `wall_ms` and `mono_ns` when the file was created                                                      |
| `sensor`       | object | `id`, the Polar device id, and `name`, its Bluetooth name                                              |
| `sensor_epoch` | string | `"2000-01-01"`: the SDK's epoch for sensor time, at midnight UTC (see "Three clocks" above)            |

### `event`

Something that happened to the connection or a stream. Every event has `wall_ms`, `mono_ns` and
`event`. Only the fields that apply to that event are present.

| `event`          | Fields                                                                                                  |
|------------------|---------------------------------------------------------------------------------------------------------|
| `connecting`     |                                                                                                         |
| `connected`      |                                                                                                         |
| `disconnected`   | `reason` and `recovery`, the SDK's names; `gatt_status` and `device_command` when the SDK provides them |
| `feature_ready`  | `feature`, the SDK's feature name                                                                       |
| `device_info`    | `key` and `value`, one Device Information item each                                                     |
| `battery`        | `level_pct`                                                                                             |
| `settings`       | `stream`; `available`, every value offered per setting; `selected`, the value requested per setting     |
| `stream_started` | `stream`                                                                                                |
| `stream_error`   | `stream`, `message`                                                                                     |
| `ble_power`      | `value`: `on` or `off`, when the phone's Bluetooth is switched                                          |

Setting names in `available` and `selected`: `rate_hz`, `bits`, `channels`, and `range_g` for the
accelerometer's range in g. A range on any other stream is written as `range`, because the SDK
does not document its unit.

### `ecg`

One ECG frame.

| Field     | Type          | Meaning                              |
|-----------|---------------|--------------------------------------|
| `wall_ms` | integer       | When the phone received the frame    |
| `mono_ns` | integer       | When the phone received the frame    |
| `t_ns`    | integer array | Sensor timestamp of each sample      |
| `uV`      | integer array | Each sample's voltage, in microvolts |

The two arrays have the same length.

### `acc`

One accelerometer frame: `wall_ms`, `mono_ns`, `t_ns`, and `x_mG`, `y_mG`, `z_mG`, the
acceleration on each axis in milli-g, including gravity. All four arrays have the same length.

### `hr`

One heart-rate notification. It carries no sensor timestamp: `wall_ms` and `mono_ns`, when the
phone received it, are the only time it has.

| Field               | Type          | Meaning                                                                  |
|---------------------|---------------|--------------------------------------------------------------------------|
| `bpm`               | integer       | Heart rate as the sensor reports it                                      |
| `rr_1024`           | integer array | R-R intervals in 1/1024 s, as the Bluetooth heart-rate service sent them |
| `rr_ms`             | integer array | The same intervals, as the SDK converted them to milliseconds            |
| `rr_available`      | boolean       | Whether the notification carried R-R intervals                           |
| `contact`           | boolean       | Whether the sensor reports skin contact                                  |
| `contact_supported` | boolean       | Whether the sensor reports contact at all                                |
| `corrected_bpm`     | integer       | The SDK's corrected heart rate; 0 when unavailable                       |
| `ppg_quality`       | integer       | The SDK's optical signal quality; 0 on a sensor without one              |

### `gap`

A stretch in which a stream delivered nothing because the connection dropped or the stream
failed. It is written when the stream resumes, so both ends are known.

| Field          | Type    | Meaning                                                              |
| -------------- | ------- | -------------------------------------------------------------------- |
| `stream`       | string  | `ecg`, `acc` or `hr`                                                 |
| `reason`       | string  | `disconnected` or `stream_error`                                     |
| `from_mono_ns` | integer | Receive time of the last frame before the gap                        |
| `to_mono_ns`   | integer | Receive time of the first frame after the gap                        |
| `from_t_ns`    | integer | Sensor time of the last sample before the gap; absent for `hr`       |
| `to_t_ns`      | integer | Sensor time of the first sample after the gap; absent for `hr`       |

A jump in sensor timestamps while the stream stayed connected is not recorded as a gap. Finding
those is analysis of the raw file, not something the writer decides.

### `end`

The last line of a file that was closed deliberately: `wall_ms`, `mono_ns`, `reason`, and
`open_gaps`, a list of `gap` objects for streams that had not resumed, without their `to_` fields.

| `reason`            | Written when                                                                              |
| ------------------- | ----------------------------------------------------------------------------------------- |
| `user_stop`         | The user stopped the recording                                                            |
| `error`             | A failure while capturing ended it                                                        |
| `service_destroyed` | The capture service was destroyed while the file was still open and not already ending    |

## Schema 1.1

First written by app 0.1.0. Everything in 1.0, plus:

- **`header.sensor.address`** (string): the Bluetooth address the capture connected to, as the scan
  saw the strap advertising. A phone can hold more than one bond for the same strap, at different
  addresses; this says which one the data came through. Absent in 1.0 files.

## Schema 1.2

First written by app 0.3.0. Everything in 1.1, plus:

- **`header.continues`** (string): the `session` of the capture this one resumes, when the app
  resumed a capture it did not end itself (decision `0013`). The time between the end of that
  file and the start of this one is a gap, never stitched across. Absent when a capture was
  started afresh, and in earlier files.

### The ending note: `<session>.ending.json`

Not a record of the raw file: a file of its own beside it, one line of JSON, written when the app
next starts after a capture it did not end. A raw file with an `end` record has none. Fields:

- **`type`**: `"ending"`.
- **`schema`**: the schema version of the app that wrote the note.
- **`session`**: the `session` of the raw file it describes.
- **`noted_wall_ms`**: when the note was written, on the phone's wall clock. Hours can pass
  between the capture stopping and the app starting again.
- **`last_line`** (`wall_ms`, `mono_ns`): the receive time of the raw file's last complete line,
  the last moment the capture is known to have been running. Absent if the file has no complete
  line after its header.
- **`exit`**: Android's record of why the app's process ended (`android.app.ApplicationExitInfo`):
  - **`reason`**: the reason's name without its `REASON_` prefix, such as `LOW_MEMORY`,
    `USER_REQUESTED` (Force stop), `USER_STOPPED`, `PACKAGE_UPDATED` or `CRASH`;
  - **`reason_code`**: its number, kept because a later Android may add a reason this app
    cannot name, in which case `reason` is `"UNKNOWN_<code>"`;
  - **`wall_ms`**: when the process ended;
  - **`description`**: anything Android added, if it added anything.

  Absent if Android kept no record of that process.

## Schema 2.0

First written by app 0.8.0. Everything in 1.2, with four fields renamed so that the format uses the
app's words (decision `0022`): a raw file is one **segment** of a recording, an uninterrupted
stretch of capturing; the **device** is the phone or tablet the app runs on; and the **sensor** is
the Polar H10. Nothing else changes: no field is added or removed, and every value keeps its
meaning and unit.

| Schema 1.x                        | Schema 2.0                        | Meaning                                                                             |
| --------------------------------- | --------------------------------- | ----------------------------------------------------------------------------------- |
| `header.session`                  | `header.segment`                  | The segment's id, which names its file: its start time in UTC plus a random suffix  |
| `header.phone`                    | `header.device`                   | The device: `make`, `model`, `android` (release, as a string) and `api` (API level) |
| `event` with `event: device_info` | `event` with `event: sensor_info` | One item of the sensor's Bluetooth Device Information, as `key` and `value`         |
| ending note `session`             | ending note `segment`             | The segment the note describes                                                      |

`header.continues` keeps its name: it is the `segment` of the segment this one continues, the time
between them an interruption, never stitched across. In a 1.x file it holds a 1.x `session`, which
is the same id.

A 1.x file keeps its schema: it is never rewritten, and a 2.0 reader renames its fields as it
reads it (decision `0006`). Its ending note, if it has one, keeps the schema of the app that wrote
the note, which may be 1.2 beside a 1.x file or 2.0 beside either.

## Schema 2.1

First written by app 0.9.0. Everything in 2.0, plus two events, for a stream that falls silent
while the sensor stays connected (decision `0028`):

| `event`         | Fields                                                                                           |
| --------------- | ------------------------------------------------------------------------------------------------ |
| `stream_silent` | `stream`; `since_mono_ns`, the receive time of its last frame, or of its `stream_started` if none |
| `stream_heard`  | `stream`                                                                                          |

`stream_silent` is written when a started stream has delivered nothing for 10 s while connected,
at the moment that runs out, so a silence that never ends is still in the file. `stream_heard` is
written just before the stream's next frame. Between them the stream delivered nothing; whether
any samples were lost is read from the sensor timestamps either side, as for any jump in them.
Neither is a gap: a silence can end with every sample arriving late. A disconnection or a
`stream_error` ends the watch on the streams it affects, whose gaps then say what happened, and a
stream is watched again from its next `stream_started`. From app 0.13 a stream can deliver again
after its `stream_error` on the same connection, as one written as failing for its silence while
another delivered can (decision `0080`); it is then watched again from that frame.

## Schema 3.0

First written by app 0.13.0. Everything in 2.1, with two fields added to the `header`, and the `gap`
record renamed `dropout` and the `end` record's `open_gaps` renamed `open_dropouts` (decision `0079`).

### `header`

Two fields are added: `build` after `app`, and `time_zone` after `start`.

| Field       | Type   | Meaning                                                                                                    |
| ----------- | ------ | ---------------------------------------------------------------------------------------------------------- |
| `build`     | object | The build of the app that wrote the segment, as git described the tree it was built from (decision `0104`): `commit`, the full hash of the commit, and `uncommitted_changes`, `true` when the tree had changes not committed, files git does not track and does not ignore among them, and `false` otherwise. Absent for a build made outside a git checkout |
| `time_zone` | string | The id of the time zone the device was in when the segment started, such as `"Asia/Bangkok"`, as `java.time.ZoneId.systemDefault()` gave it: the id only, with no offset (decisions `0069` and `0103`) |

`app` goes on naming the version, which moves only just before a release, so a segment written by a
build made between two releases names the earlier one there; `build` says which build it was.

Every time in the file stays UTC. With a time zone database, `time_zone` gives the offset from UTC at
any instant of the segment, across a switch to or from summer time too, as the reader's database has
it. A change of the device's zone during the segment is not recorded: the zone at its start stands for
all of it (decision `0103`).

A 3.0 header reads:

```
{"type":"header","schema":"3.0","segment":"20261127T091530Z-3f9a","app":"0.1.0 (1000)","build":{"commit":"0123456789abcdef0123456789abcdef01234567","uncommitted_changes":false},"sdk":"9.0.0","device":{"make":"samsung","model":"SM-S931B","android":"16","api":36},"start":{"wall_ms":1795766523219,"mono_ns":81234567890123},"time_zone":"Asia/Bangkok","sensor":{"id":"A1B2C3D4","name":"Polar H10 A1B2C3D4","address":"00:11:22:33:44:55"},"sensor_epoch":"2000-01-01"}
```

A 1.x or 2.x header has neither field; in one, a field of either name is one that schema did not have,
and is skipped like any other unknown field.

### `dropout`, and the `end` record's `open_dropouts`

Renamed so that the format calls a stream lost while capturing what the screens call it, a dropout,
and keeps "gap" for any time not recorded, a dropout or an interruption (decisions `0022` and `0079`).
Their fields keep their names, meanings and units.

| Schemas 1.x and 2.x | Schema 3.0              | Meaning                                                                                      |
| ------------------- | ----------------------- | -------------------------------------------------------------------------------------------- |
| `gap` record        | `dropout` record        | A stretch in which a stream delivered nothing because the connection dropped or the stream failed, written when the stream resumes, with the fields of schema 1.0's `gap` |
| `end.open_gaps`     | `end.open_dropouts`     | The dropouts of streams that had not resumed when the file was closed, each without its `to_` fields |

A 3.0 file reads, for one stream's dropout and an `end` with one still open:

```
{"type":"dropout","stream":"ecg","reason":"disconnected","from_mono_ns":100,"to_mono_ns":900,"from_t_ns":849043934117459201,"to_t_ns":849043934917459201}
{"type":"end","wall_ms":3,"mono_ns":4,"reason":"user_stop","open_dropouts":[{"stream":"hr","reason":"disconnected","from_mono_ns":100}]}
```

A 1.x or 2.x file keeps its schema: it is never rewritten, and a 3.0 reader renames its `gap` records
and its `end`'s `open_gaps` as it reads it (decision `0006`), as a 2.0 reader renames 1.x's fields. A
record type or a field is known by the names of the file's own schema: a `dropout` line in a 2.x
file, or an `open_dropouts` in its `end`, is one that schema did not have and is skipped like any
other unknown type or field, and so is a `gap` line, or an `open_gaps`, in a 3.0 file.

The ending note is as in 2.0; a 3.0 app writes it with `schema` `"3.0"`.

## Schema 4.0

First written by app 0.13.0, by builds after those that wrote 3.0, so a 3.0 and a 4.0 file can name the
same version; the header's `schema` tells them apart. Everything in 3.0, less the `dropout` record and
the `end` record's `open_dropouts` (decision `0127`). Capture writes no record of a dropout: the
`disconnected` and `stream_error` events and the frames, written exactly as before, say where every
dropout was, and every reader finds the dropouts from them by the rules below, in a file of any schema.
A 3.0 reader counts dropouts from the records, so it would read a 4.0 file as having none; hence a major
version.

An `end` record of 4.0 holds `wall_ms`, `mono_ns` and `reason` only:

```
{"type":"end","wall_ms":3,"mono_ns":4,"reason":"user_stop"}
```

### Finding the dropouts

Read the segment's lines in order from its header. Of each stream, `ecg`, `acc` and `hr`:

- **It has delivered** once a frame of it has been read since the header.
- **A `disconnected` event takes out every stream that has delivered and is not out**, each in a
  dropout of its own whose `reason` is `disconnected`. **A `stream_error` event takes out its own
  `stream`** if that has delivered and is not out, `reason` `stream_error`. A stream that has not
  delivered is not taken out, and one already out stays in the dropout it is in, with its reason.
- **A dropout begins at the stream's last frame before it**: `from_mono_ns`, that frame's `mono_ns`,
  and `from_t_ns`, its last `t_ns`, none for `hr`.
- **The stream's next frame brings it back**: `to_mono_ns`, that frame's `mono_ns`, and `to_t_ns`, its
  first `t_ns` as the SDK stamped it, none for `hr`.
- **A stream out at the segment's last line leaves the segment inside its dropout**, which has no `to_`
  side.

These are the fields, and the order, of the records up to 3.0: a 3.0 build wrote each stream's
`dropout` just before the frame that brought it back, so in the order the streams came back, and
listed in `open_dropouts` those still out at its `end`, in the order they went out. A `stream_silent`
starts no dropout (schema 2.1): only the `stream_error` that a silence taken for missing can end in
does (decision `0080`).

**Whole frames lost while connected** are a dropout too (decision `0126`), found from the frame after
them as the notes for a reader above say, by `FrameHoles` in the app: a frame of `ecg` or `acc` whose
step between samples is at least 1.5 times its stream's sample period follows a hole, the period learned
from the stream's first frame in the segment, and again from a frame whose step is two thirds of it or less
if the SDK spread that frame back to the stream's frame before it: its first `t_ns` less one step is that
frame's last, to within 1 µs.

How the app counts them (`DropoutTracker`, decisions `0064`, `0078` and `0126`), which is not part of
the format:

- streams out together are one dropout, from the first out to the last back;
- a stream that has not delivered a minute after the header is out from the header until its first
  frame, a dropout like any other;
- a hole while a stream is out is part of the dropout going on, and so is the hole before the frame
  that brings a stream back, which the SDK can spread back over the dropout;
- holes in either waveform stream within 2 s of one another on the sensor's clock, or whose frames
  after them came within 2 s of each other, are one dropout, placed on the device's clock from the
  receive time of the frame before the first hole;
- no dropout starts before the one before it ended.

A 1.x, 2.x or 3.0 file keeps its schema and every line it holds. A 4.0 reader passes over its
`dropout` lines (`gap` before 3.0) as retired, neither a type it does not know nor a damaged line, and
over its `end`'s `open_dropouts` (`open_gaps`), and finds its dropouts by the rules above. A record type
is known by the names of the file's own schema: a `dropout` or `gap` line in a 4.0 file is of a type 4.0
does not know, and is skipped as any other.

The ending note is as in 2.0; a 4.0 app writes it with `schema` `"4.0"`.

## Schema 4.1

First written by app 0.14.0. Everything in 4.0, plus a file beside a segment, for a segment the app
ended itself and could not write the `end` record of (decision `0140`). A 4.0 reader reads a 4.1 file
as it reads a 4.0 one, and the new file is not one of its raw files (see "Where files live").

### Why the app ended a segment: `<segment>.unwritten-end.json`

Not a record of the raw file: a file of its own beside it, one line of JSON, written when the app
ended the segment itself, for any reason but Stop, and could not write its `end` record, as on a
device that had filled up. A raw file with an `end` record has none. Fields:

- **`type`**: `"unwritten_end"`.
- **`schema`**: the schema version of the app that wrote it.
- **`segment`**: the `segment` of the raw file it describes.
- **`reason`**: why the app ended it, as the `end` record's `reason` would have said: `error` or
  `service_destroyed` (schema 1.0's `end`).
- **`ended`** (`wall_ms`, `mono_ns`): when the app ended it, the time the `end` record would have
  held. Absent where the app did not keep it, as for a reason kept by app 0.13 or earlier.
- **`noted_wall_ms`**: when this file was written, on the device's wall clock: as the segment ended,
  or, where even this file could not be written then, when the app next started and could.

A segment that has one may also have an ending note, written afterwards as for any segment without an
`end` record; that note's `exit` says how the app's process ended later, not how the segment did. A
reader takes the segment's reason from this file, before its ending note.

Up to app 0.13.0, the app kept the reason only in its private preferences (decision `0081`), which a
transfer to another device does not take. From 0.14.0 it keeps one there only while this file cannot
be written, and when it next starts it moves each one it kept, an earlier version's included, into
the file beside its segment, in the bin too; one kept by 0.13.0 or earlier has no `ended`.

A 4.1 header reads as 4.0's, with `"schema":"4.1"`. The ending note is as in 2.0; a 4.1 app writes it
with `schema` `"4.1"`.
