# Many emulators at once can freeze the machine

Observed 2026-12-09 on the Windows development machine (48 GB of RAM, page file managed by
Windows):

- **The machine froze, and had to be forced off,** about five minutes after a storage load test had
  started on a constrained emulator (its run's log says 14:53:18; the clock stood at 14:58) while
  several other emulators and Gradle builds ran, with the system drive nearly full. Nothing was
  logged after the freeze began, and no crash dump was made. Mechanism unconfirmed: memory
  exhaustion with a page file unable to grow fits what was seen.
- **A storage load inside an emulator takes the host's drive.** A loop writing 200 MB to `/data` with
  `fsync` and deleting it writes each pass to new space in the emulator's disk image, which the
  deletions do not give back: the image grew from 0.46 to 5.76 GB in 66 s, up to the 6 GB of the
  emulator's data partition, and the drive lost as much (2026-12-09). It shrinks only when the
  emulator starts again with `-wipe-data`.
- **Each running emulator committed 4 to 6 GB.** Seven at once took committed memory to 93% of the
  limit with 3.4 GB of RAM free, and Windows had grown the page file on the system drive to 31 GB.
  When they closed, the page file shrank and the limit with it, so a high share of a shrunken
  limit, with RAM free and the drive roomy, is no danger: Windows grows the file again.

What held since:

- **One emulator per task at a time**, started only with at least 8 GB of RAM free and committed
  memory below 85% of the limit (`Win32_OperatingSystem`: `TotalVirtualMemorySize` against
  `FreeVirtualMemory`), and shut down as soon as it is no longer needed.
- **A load test runs only with a guard** that stops it, and its emulator, when the drive or free
  memory runs low.
- **Keep the system drive roomy** (see
  [killed emulators leave their disks in temp](killed-emulators-leave-their-disks-in-temp.md)), since
  a page file that cannot grow is what turns memory pressure into a freeze.
