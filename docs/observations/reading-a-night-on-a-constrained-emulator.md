# Reading a night on a constrained emulator

How long the app takes to read a whole night to view it, measured on 2026-12-08 on an emulator held
to a small share of the host, as a stand-in for a budget phone (no real one will be tried,
`docs/wont-fix.md`). Decision `0089` and the backlog's "Read a running recording's earlier segments as
they are needed" rest on it.

The night: one segment of 494 MB (494,079,110 bytes), 13.55 h, copied into the emulator's app storage
with the 32 segments around it. The emulator: an API 37 image, AVD with 2,560 MB of RAM, its process
pinned to the host's cores the table names, at high priority,
with the page cache dropped before each run. Two ways of reading: a probe in an instrumented test that
runs the viewer's read of the segment and logs its time, and the release build's viewer opened by a
tap, timed by its own log line `MonitorViewModel: read 1 segments, 494 MB, in … ms`.

| Held to                                  | Read by          | Runs | Time to read the night |
| ---------------------------------------- | ---------------- | ---- | ---------------------- |
| Two performance cores                    | release viewer   | 3    | 20.6, 14.2, 14.5 s     |
| Two performance cores                    | probe            | 3    | 18.3, 15.5, 21.7 s     |
| Two efficiency cores, host also busy     | probe            | 2    | 56.6, 54.6 s           |
| One efficiency core                      | probe            | 3    | 227.7 s; two crashed   |

On two performance cores the probe also read the same night as a resume reads a running recording's
earlier segments, 25.4, 21.5 and 17.1 s, and counted its dropouts, 22.5 and 19.5 s; and 148 MB of
segments resumed into one another, 6.8, 5.9 and 10.3 s. The first release run's host was 83% loaded
before it, the others 20% and 51%. On one efficiency core the probe's process crashed in two of three runs before giving a result; why was not recorded.

From these, a phone with a budget chip of the kind sold today was estimated at about 72 to 99 s to open
that night, by scaling with published single-core benchmark scores, and rough by a factor of two either
way. The scores and their sources were not kept with the estimate, so it is a lead, not a measurement.

The logs are outside the repository, with the measurement's scripts.
