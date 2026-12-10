# Reference recordings

Real recordings, kept so every later reader is tested against the files earlier versions actually
wrote, and two the app wrote on an emulator, in schemas 3.0 and 4.0 (see below). Raw files are kept for good, so the app has to read every schema it has ever written
(`docs/raw-format.md`, `docs/rules/raw-format.md`).

Each is the whole file as the app wrote it, with one change: the sensor's identifiers are replaced
by values of the same length, so every byte offset is as it was.

| Replaced                                           | By                  |
| -------------------------------------------------- | ------------------- |
| The sensor's id, in its name and serial number     | `A1B2C3D4`          |
| The sensor's Bluetooth address                     | `00:11:22:33:44:55` |
| Its system id (`sensor_info` key `SYSTEM_ID_HEX`)  | `001122FFFE334455`  |

A longer recording is kept as a part of it: the stretch its tests need, cut at whole lines and
starting with its header (decision `0035`).

| File                                    | Schema | App   | What it shows                                                                                       |
| --------------------------------------- | ------ | ----- | --------------------------------------------------------------------------------------------------- |
| `1.0/20261127T100423Z-3cf1.jsonl`       | 1.0    | 0.1.0 | The first recording: a header and an end, the sensor never connected                                |
| `1.1/20261127T112124Z-4b29.jsonl`       | 1.1    | 0.1.0 | A short recording stopped from the app, ending with an `end` record                                 |
| `1.2/20261127T131351Z-3af1.jsonl`       | 1.2    | 0.3 * | A segment an update stopped: no `end` record, and an ending note with `PACKAGE_UPDATED`             |
| `1.2/20261127T131715Z-5794.jsonl`       | 1.2    | 0.3 * | The segment that resumed it, its header `continues` naming `3af1`; stopped by an update in turn     |
| `1.2/20261127T152036Z-31fd.jsonl`       | 1.2    | 0.3.0 | A segment force-stopped, note `USER_REQUESTED`; it continues a segment not kept here                |
| `1.2/20261128T121407Z-ea1f.jsonl`       | 1.2    | 0.8 * | A part: Bluetooth off for 6 s, ECG and motion failing first, a `gap` per stream                     |
| `lost-frames/1.2/20261128T121407Z-ea1f.jsonl` | 1.2 | 0.8 * | Another part of it: ECG lost one frame and motion 11 while connected, nothing marking it   |
| `2.0/20261128T140100Z-abc8.jsonl`       | 2.0    | 0.8 * | A segment an update stopped: no `end` record, and a 2.0 ending note, naming its `segment`           |
| `2.0/20261128T151143Z-88c6.jsonl`       | 2.0    | 0.8 * | A part of a run: 40 s in which the sensor missed 5 beats, each an RR interval twice its neighbours  |
| `2.1/20261130T160236Z-f075.jsonl`       | 2.1    | 0.9.0 | Bluetooth off for 6 s, a `gap` per stream; off again at Stop, an open gap per stream in `end`       |
| `3.0/20261209T012900Z-4171.jsonl`       | 3.0    | 0.13 *| On an emulator, the fake sensor: the header's `time_zone` and `build`; Bluetooth off for 3 s, a `dropout` per stream; off again at Stop, an open dropout per stream in `end` |
| `4.0/20261209T221503Z-9008.jsonl`       | 4.0    | 0.13 *| On an emulator, the fake sensor, as 3.0's: Bluetooth off for 3 s and off again at Stop, with no record of either dropout, which a reader finds from the events and frames |
| `4.0/20261210T092504Z-1ef0.jsonl`       | 4.0    | 0.13.0 | A part: the release build on the test phone, the sensor worn, from connecting to 23 s of every stream's frames |

* Written while that version was being built, before the version moved on, so their headers name
the one before: `0.2.0 (2000)` for 0.3, `0.7.0 (7000)` for 0.8, `0.12.0 (12000)` for 0.13, whose
header's `build` names the commit as well.

The 2.1 recording's gaps were made by switching the phone's Bluetooth off and on over `adb`
(`cmd bluetooth_manager disable` and `enable`), and tapping Stop while it was off. The first time, ECG and motion failed before the disconnection was
reported, so their gaps give `stream_error` and heart rate's `disconnected`; the second time the
disconnection came first, and every open gap gives `disconnected`.

The 1.2 part of `20261128T121407Z-ea1f` is its header and lines 4,620 to 4,700 of 15,917, around the
test phone's Bluetooth switched off for 6 s, kept as a 1.x file holding `gap` records, which schema 3.0
reads as dropouts. As in it, ECG and motion failed before the disconnection was reported. The first
line after its header is from 9 minutes after it, which a reader takes for a wait for the sensor, as
with 2.0's part of a run.

The part of the same recording in `lost-frames/1.2/` is its header and lines 11,170 to 11,272, about
28 November 19:36:43 to 19:36:48 in Bangkok, in which, with the sensor connected throughout, the
accelerometer lost 10 frames and then 1 and ECG lost 1, the frames after them on its lines 46, 60
and 48 stamped by the SDK across the holes (decision `0126`;
`docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`). It is in a folder of its own
since it has the other part's name, its segment's. Its first line after the header is from 22 minutes
after it, a wait for the sensor to a reader.

In 1.x the system id's event is `device_info`, not `sensor_info`.

The 3.0 recording is not of a sensor: the test phone was recording a night when 3.0 was built. The
app wrote it on an emulator (API 37, its zone `Asia/Bangkok`) in the instrumented test
`RecordingWithFakeSensorTest.theHeaderNamesTheZoneAndTheBuildAndBluetoothOffIsWrittenAsDropouts`, run
on its own from a tree with nothing not committed at commit `762c3d1`, which its header's `build`
names; the file was copied off with `adb exec-out run-as` and checked by its SHA-256. Its frames are
the fake sensor's replay of `1.2/20261127T131715Z-5794.jsonl`, Bluetooth switched off and on as the
fake reports it to the app rather than by the emulator's radio, and its sensor is the fake's, id
`0FA4E001` and address `02:00:00:00:00:01`, which name no real sensor, so nothing in it is replaced. It
shows the format as the app writes it, not what a sensor sends, nor how a segment starts with one,
which the notes for a reader in `docs/raw-format.md` give from the recordings made with an H10. The
fake tells the app nothing of Bluetooth's state when the app registers for its callbacks, so the
file's first `ble_power` is a switch, line 22's `off`. It connects 0.2 s after it is asked to, and
the file's first frame came 1.3 s after the header.

The 4.0 recording was made as the 3.0 one was, by the same test, renamed
`theHeaderNamesTheZoneAndTheBuildAndBluetoothOffIsFoundAsDropoutsWithNoRecordOfThem` (decision `0127`),
on an emulator of the same image (API 37, `CE2A.260420.051.A3`, its zone `Asia/Bangkok`), run on its own
from a tree with nothing not committed at commit `38a525d`, which its header's `build` names; copied off
the same way and checked by its SHA-256. It holds no `dropout` record and its `end` no
`open_dropouts`: Bluetooth switched off on line 21 and on again on line 23, and off again on line 70
before Stop, a dropout of every stream each time, which a reader finds from the `disconnected` events
and the frames, as the test checks against the rule a 3.0 build wrote its records by. Its first
`ble_power` is a switch, line 21's `off`; it connects 0.2 s after it is asked to, and its first frame
came 1.6 s after the header.

The other 4.0 recording is the first kept here that a sensor sent in 4.0: the release APK of 0.13.0
from GitHub (tag `v0.13.0`, built by CI, its libraries rewritten by R8), on the test phone (One UI 9,
Android 17), the H10 worn, on 2026-12-10. Its header's `build` names the tagged commit. The part is its
header and the 223 lines after it, its first 30 s of 3 min 31 s: connected 2.7 s after the header,
heart rate's first frame 5.7 s after it, motion's 6.2 s and ECG's 6.8 s, and no dropout in the part or in
the rest of the recording. Copied off with `adb exec-out run-as` once the debug APK of the same release,
signed with the same key, had been installed over the release one, and checked by its SHA-256; the
release APK was installed again after.

Add a recording here for every new schema version, from the first app version that writes it.
