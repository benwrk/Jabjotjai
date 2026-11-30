# Reference recordings

Real recordings from the test phone (Galaxy S25, One UI 9) and a Polar H10, made from 2026-11-27
on, kept so every later reader is tested against the files earlier versions actually wrote. Raw
files are kept for good, so the app has to read every schema it has ever written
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
| `2.0/20261128T140100Z-abc8.jsonl`       | 2.0    | 0.8 * | A segment an update stopped: no `end` record, and a 2.0 ending note, naming its `segment`           |
| `2.0/20261128T151143Z-88c6.jsonl`       | 2.0    | 0.8 * | A part of a run: 40 s in which the sensor missed 5 beats, each an RR interval twice its neighbours  |
| `2.1/20261130T160236Z-f075.jsonl`       | 2.1    | 0.9.0 | Bluetooth off for 6 s, a `gap` per stream; off again at Stop, an open gap per stream in `end`       |

* Written while that version was being built, before the version moved on, so their headers name
the one before: `0.2.0 (2000)` for 0.3, `0.7.0 (7000)` for 0.8.

The 2.1 recording was made for this folder on 2026-11-30, with the strap worn, by switching the
phone's Bluetooth off and on over `adb` (`cmd bluetooth_manager disable` and `enable`) and tapping
Stop while it was off. The first time, ECG and motion failed before the disconnection was
reported, so their gaps give `stream_error` and heart rate's `disconnected`; the second time the
disconnection came first, and every open gap gives `disconnected`.

In 1.x the system id's event is `device_info`, not `sensor_info`.

Add a recording here for every new schema version, from the first app version that writes it.
