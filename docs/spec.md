# Specification

What the app must do, version by version, named by the app version that delivers it (decision
`0005`). Why each choice was made, and what was rejected, is in `docs/decisions/`; the principles
that hold for every version are in `AGENTS.md`; the raw file format is in `docs/raw-format.md`.

What the app might do but has not been chosen is in `docs/ideas.md`, until it comes here as a
version's item.

An item that a later version replaced, in whole or in part, says so where it stands, naming the
item that replaced it, so one with no such note still holds. A version that replaces an item adds
that note in the same change.

## Everywhere

- **Anyone can use it.** No account, and no sensor is built in: the user finds and picks their
  own.
- **Data stays on the device** for now. Nothing is uploaded or synced (but for the display
  settings, which Android's backup keeps since 0.8 item 2).
- **No battery budget** for now.

## 0.1: live monitor

Built and seen working on the test phone. Staying connected through 30 minutes on battery with the
screen off (item 4) was seen last, on 2026-12-01: a recording of 7h01m, from 06:30 to 13:32
(`20261130T233058Z-88a1`), with the phone unplugged, still and its screen off, battery optimisation
at its default, and the app's process the same one throughout. Doze reached its deepest state,
`IDLE`, for about 3h20m of it. The raw file holds one connection and no gap or silent stream; ECG
came at 130.047 Hz and motion at 200.956 Hz, and no step between frames was longer than one sample.

1. **Connect to a Polar H10** that the user picks from a scan of nearby sensors.
2. **Show live, in the style of a bedside patient monitor:**
   - the ECG waveform;
   - heart rate as a large numeric, as the sensor reports it, beside a heart that flashes at
     each beat the sensor reports (a dash, and no flash, while it reports no skin contact since
     0.13 item 55);
   - the accelerometer as three raw traces, X, Y and Z, in one band on one shared scale and
     centre, so each axis keeps its true level, with nothing derived from them, requested at
     200 Hz and 8 G.

   The user can change how it is drawn, and the choices are kept between runs:
   - the sweep speed: 6.25, 12.5, 25 or 50 mm/s (set for each row since 0.5 item 2);
   - the ECG gain, from ×0.25 to ×4 of 10 mm/mV, and the accelerometer scale, from 1.25 to
     40 mm/g, each doubling at each step (about √2 at each since 0.13 item 84), and each either
     fixed or automatic. Automatic is the default: it picks one of the same
     steps from the last few seconds of the trace (as received by the moment shown, by the sensor's
     clock, since 0.13 item 77), ignoring a second or two of outliers, and moves the band to keep
     the trace in its middle (fitting everything the screen shows whenever the view's content is
     replaced all at once since 0.13 item 86). The label always states the step in use, and the 1 mV calibration
     pulse follows the gain and the speed, rising from the line where the trace draws 0 mV over the
     left of the trace; it is shown by default and can be hidden;
   - a beep at each beat the sensor reports, off by default (none while it reports no skin contact
     since 0.13 item 55). It sounds while the monitor is on
     screen and, if the user also turns that on, in the background until the recording stops
     (after a recording resumed by itself, on some devices only once the app has been opened: 0.13
     item 16). It follows the media volume, never interrupts other audio and never appears as media
     playing (decision `0009`).

   A stretch of trace beyond the edge of its band is drawn on the edge and marked as clipped, so
   a peak the display cut off cannot pass for the shape of the wave.
3. **The display reads the raw file.** The connection writes everything the sensor sends to an
   append-only raw file (schema 1.0, `docs/raw-format.md`), and the monitor draws by tailing that
   file, so what is shown is exactly what is stored (`AGENTS.md`, "Live is a reader tailing the
   raw file"). The waveforms are read from near the end of the file, so a sweep fills at once;
   connection, heart rate, battery, gaps and beats come from one reader that starts at the file's
   first line, shared by the monitor, the notification and the beep, so all three agree whenever
   they start looking. The files are kept. There is no list of recordings yet (Main lists them
   since 0.8 item 3), and no export.
4. **The connection stays up when the app is in the background**, in a foreground service, until
   the user stops it. Its notification shows the sensor's heart rate (a dash while the sensor
   reports no skin contact since 0.13 item 55), the connection, the gap
   count (the recording's dropouts since 0.13 item 49), the sensor's battery and the time since the
   start, read by tailing the raw file like the monitor. It shows all of that on the lock screen
   (unless the heart rate is hidden there, 0.13 item 2), and while the heart rate is current its
   status-bar icon is a heart with the heart rate in it. Its channel makes no sound (decision
   `0066`), so on a device that lets the user hide silent notifications' icons, hiding them can hide
   this one too. It asks to be shown as a Live Update, with the heart rate as the status-bar chip
   where the device draws one. (The time since the start was left out by 0.3 item 9's lines, and is
   written in the second line again since 0.13 item 61. Since 0.13 item 95 its channel is no longer a
   silent one, so hiding silent notifications does not hide it.)
5. **The layout adapts to orientation.** Landscape is the monitor layout, with waveforms on the
   left and numerics on the right; portrait stacks the numerics above the waveforms. 0.3 replaces
   this layout (0.3, item 8).

## 0.2: rewinding the running recording

Built and seen working on the test phone: the monitor can go back through the recording that is
running, the way a live video stream can be rewound.

1. **A timeline under the monitor** runs from the recording's start to now. Releasing it after a
   drag moves the playhead to that moment; within a second of now counts as live. A LIVE button,
   lit at live, goes back to live. (Since 0.14 item 4 the playback bar has no LIVE button: its time
   shows LIVE at live, and the REPLAY banner goes live.)
2. **Play, pause and speed.** Pausing at live holds that moment. Speeds are 0.5×, 1×, 2×, 4× and
   8×; faster than 1× is offered only in the past and becomes live once it catches up, and slower
   than 1× at live falls behind it.
3. **The monitor shows the playhead's moment**: waveforms, heart rate, heart flash, contact,
   battery and gaps, as they were then. The beep follows it up to 2× and is silent faster than
   that or while paused. The status bar and the notification always show the recording as it is
   now. (In the running recording's past the connection and the top bar's clock show the playhead's
   moment too since 0.13 item 46, and the gaps are the recording's dropouts since 0.13 item 49.)
4. **The past is read from the raw file**, like the live view: starting a little before the
   playhead, at a point the capture service's reader noted while reading the file from its first
   line, and never further than the playhead has reached, so the screen holds exactly what had
   been received by then.

## 0.3: recordings that outlast the app being stopped

Built and seen working on the test phone, except that an update does not always resume the
recording by itself, even with the app off screen (item 2; `docs/backlog.md`, "Find why an update
sometimes leaves a recording stopped with the app not in front"). 0.3 was released before this was
settled.

When the operating system stops the app, nothing of it runs, so a segment cannot end itself
properly; it is noted and the recording resumed afterwards instead (decision `0013`).

1. **A segment that has no `end` record is noted afterwards**, in a separate ending note beside
   its file, which is never reopened: why it ended, from the operating system's record of why the
   app's process died, and the last moment the file received.
2. **It resumes by itself when nobody chose the stop**: after the operating system stops the app
   to free memory, and after the app is updated (only within an hour of the update's stop since
   0.13 item 11). If the operating system refuses the restart, which battery optimisation may
   cause, the app offers to resume instead, as below. While battery optimisation is on, the monitor
   says so during a recording, so the user can turn it off before an overnight recording (replaced
   by 0.11 item 5).
3. **The app offers to resume when someone did**: after Force stop, a stop from the task manager,
   or a crash, when the app is next opened (a crash is also said at once since 0.13 item 12, and a
   first crash resumes by itself since 0.14 item 19).
4. **A resumed recording goes on in a new segment**, a new file whose header names the segment it
   continues, connecting to the same sensor without a scan. The time between the two segments is
   a gap, an interruption, never stitched across.
5. **Swiping the app away from recent apps does not stop a recording.**
6. **Scrubbing the timeline** (also in 0.3): while the timeline is dragged, the monitor shows the
   moment under the finger, paused; letting go moves the playhead there and plays on, or stays
   paused, as before the drag.
7. **The timeline is laid out like a video player's** (also in 0.3), quiet so the waveforms keep
   the eye: a thin line across the full width over a row of small grey controls. Arrows either
   side of play jump 15 seconds back or forward, playing or paused as before; forward is off at
   live, and a jump to within a second of now goes live. The time counts back from live or forward
   from the recording's start, and a tap switches between the two. A speaker mutes or unmutes the
   beat beep, and a slider beside it sets the beep's own volume, under the media volume, which it
   still follows; dragging it to nothing mutes. A cog opens the display settings. The choices are
   kept between runs.
8. **The monitor fills the screen** (also in 0.3). The status bar is hidden while it is shown, and
   the waveforms take the full width under one bar that holds, from the left: the sensor's id and
   its connection as an icon; the device's date and time to the second, as the device is set to
   show them, and its battery, with a bolt while charging; an amber icon while battery
   optimisation is on (replaced by 0.11 item 5), and one if the beep cannot play; skin contact as
   an icon of the strap with OK, OFF when the sensor reports none, or a dash while unknown; the
   sensor's battery, marked with the sensor's icon, the gap count and the last RR interval; heart
   rate and the beat heart; and a stop icon, which asks before stopping. Every icon says what it is
   when tapped or held.
   Numbers are in a monospaced font that ships with the app, so the monitor looks the same on
   every device, and each keeps a fixed width, so nothing moves as values change. On a narrow
   screen the bar takes two rows. How long the recording has run is shown under the timeline's
   time, aligned to it. (The bar takes as many rows as it needs, up to four, since 0.13 item 23, and
   up to six since 0.14 items 1 and 5, the device's battery stands at the bar's end, apart from the rest,
   since 0.13 item 46, the gap count is the recording's dropouts since 0.13 item 49, and the heart
   rate and the last RR interval are a dash while the sensor reports no skin contact since 0.13 item
   55.)
9. **The notification** (also in 0.3): its first line is the heart rate, the last RR interval
   and the connection, its second the gap count, the sensor's battery and its skin contact. Its
   Stop opens the app and asks first, as the monitor's stop does. While the device's screen is off,
   the heart rate and the RR interval are left out, since following them would mean posting the
   notification at every beat for nobody. (The gap count is the recording's dropouts since 0.13 item
   49; while the sensor reports no skin contact the heart rate is a dash and the RR interval is left
   out since 0.13 item 55; and how long the recording has run comes before the gap count in the second
   line since 0.13 item 61.)

## 0.4: chart rows

Built and seen working on the test phone: rows of one signal joined into one graph, cascaded
across rows with one cursor, and up to five ECG rows cascaded. 0.9 item 1 replaced these rows with
a list of traces.

1. **The chart is a column of rows**, set from the cog menu: how many, from one to six, and what
   each shows: ECG, the accelerometer with X, Y and Z together, or one accelerometer axis.
2. **Neighbouring rows of the same signal are joined or cascaded.** Joined rows are one graph as
   tall as the rows together. Cascaded rows are one sweep folded across them, as a bedside
   monitor's cascaded ECG is: the trace runs across the top row and on into the next, with one
   cursor, so two ECG rows show twice as many seconds. A cascade's label and calibration pulse are
   shown once, on its top row.
3. **Each signal has one scale** across all its rows, which its automatic scale fits to its
   shortest graph; a single accelerometer axis is centred on its own level.
4. **The choices are kept between runs.** The default is the layout 0.3 has: one ECG row above one
   accelerometer row (replaced by 0.7 item 2).

## 0.5: rows with their own speeds, and heart-rate and RR rows

Built and seen working on the test phone. 0.9 item 1 replaced rows that are separate, cascaded or
joined with a list of traces.

1. **Each row is separate, cascaded or joined** with the row above. A separate row is a graph of
   its own, which may show the same signal as the row above at another speed; cascaded and joined
   rows are as in 0.4.
2. **Speed is set per row.** A separate row has its own sweep speed; a cascaded or joined row has
   the speed of the row it continues or joins, since a cascade at two speeds would break its trace.
   A new row starts at the speed of the row above it, and the single sweep speed setting goes. Each
   row's label gives its own speed.
3. **Heart-rate and RR rows** plot the values the sensor reported. Their speed is the time across
   the row, set per row: 1, 5, 15, 30 or 60 minutes. Each sweeps by default, like the waveforms,
   or scrolls with the newest value at its right edge, set per row. Their history comes from the
   capture service's reader, which reads the whole file, so going back in time does not need
   minutes of the file read again.
4. **Gain stays one per signal**, so every ECG row is drawn at the same millivolts per millimetre
   and rows can be compared directly.

## 0.6: trends across a resumed recording

Built and seen working on the test phone, except moving an earlier segment's times after a restart
(item 2), which is covered by a unit test only; the test phone was not restarted during a
recording.

1. **Heart-rate and RR rows reach back through a resumed recording.** A recording resumed after
   the operating system stopped the app, an update or the offer to resume goes on in a new segment
   whose header names the one it continues (0.3); its heart-rate and RR rows show those earlier
   segments' values too, oldest first, following each header back, with the time between segments
   left as a break and never joined.
2. **Earlier segments are placed on the current segment's clock.** If the device restarted between
   two segments, its monotonic clock started again, so an earlier segment's times are moved by the
   difference between the wall-clock and monotonic times both headers record; otherwise they are
   used as they are. A restart is taken to have come between them where that difference is more than
   60 s (decision `0089`).
3. **The earlier segments are read in the background**, while the capture service's own reading,
   the monitor and the notification carry on. Each heart-rate and RR row shows how far that reading
   has got, as a bar and a percentage, and afterwards how many earlier segments could not be read,
   if any; one that cannot be read is skipped and the rest still read, and a line that cannot be is
   passed over.
4. **The timeline spans the whole resumed recording**, from the start of its first segment to now,
   and the time under it counts from there. Seeking, jumping or playing into an earlier segment
   reads that segment, and playing on carries across into the next; the time between segments
   shows as a gap, never joined. Until the earlier segments have been read, the timeline starts at
   the current segment. While the recording runs, the timeline and the heart-rate and RR rows (item 1)
   reach back only as far as the first earlier segment that started more than 6 hours before the
   running one, or 200 segments, since each resume reads them again; a recording viewed once it has
   finished is read whole (decision `0089`).

## 0.7: the chart under the camera, steadier heart-rate and RR rows, and a value under the finger

Built and seen working on the test phone (Galaxy S25, camera hole in the middle of the top edge).
The screens before a recording, which now keep clear of the system bars and the camera
themselves, were seen on an emulator instead (Android 37, with a centre hole and a corner cut-out
emulated, 2026-11-28), where the app-wide font was also checked. Not seen anywhere: the monitor
with a camera in a corner, which unit tests cover, and the fixes only a failure shows, such as
the message when the last recording cannot be checked and a failed stream starting again on the
sensor (`docs/backlog.md`).

1. **The chart can use the whole display**, the camera cut-out included: an option in the cog menu
   lets the monitor reach the screen's edges under the cut-out instead of stopping short of it. A
   bar above or below the chart keeps in only from a side the camera overlaps, and a label or
   calibration pulse the camera would cover moves clear of it; the rest stay at the edge. Off by
   default. (Named "Use the space around the camera" since 0.14 item 3, which has it lay the bar at
   the top beside the camera too.)
2. **A fresh install shows two cascaded ECG rows, then heart-rate and RR rows**: two ECG rows
   cascaded into one sweep at 25 mm/s, then heart-rate and RR rows of 15 minutes each that sweep,
   in place of 0.3's ECG above the accelerometer. Rows kept by an earlier version stay as they were.
3. **The amber battery icon takes the user to turning battery optimisation off**: a tap opens
   the operating system's request to let the app run unrestricted (decision `0017`), and the icon
   goes once that is allowed (replaced by 0.11 item 5).
4. **Holding a finger on a heart-rate or RR row reads the value under it**: a line under the finger
   and the nearest value with the time it was received, in the device's time format, following the
   finger as it moves and gone when it lifts; where no value is near, only the time shows (replaced
   by 0.8 item 9).

5. **Artifacts no longer flatten the heart-rate and RR rows.** Three settings in the cog menu, all
   on by default, change only what is drawn; the raw file keeps every value:
   - the scale fits the middle 98% of the values, and a value beyond it is marked at its edge (for
     heart rate, replaced by 0.9 item 7);
   - values the sensor sent without skin contact are left out; switched off, they are drawn dimmed,
     and either way they do not set the scale;
   - an RR interval longer than a chosen limit (none, 1,500, 2,000 or 3,000 ms; 2,000 by default)
     does not set the scale either, and is marked at its top edge.

   Holding a finger on a marked value reads its real value.
6. **The cog menu can restore every display setting to its default**, after asking, since one tap
   would otherwise lose a layout of rows built up over time. The recording is not affected.
7. **The playback bar carries the app's version and its credit**, faintly, in one line between LIVE
   and the volume, only where it fits whole: "Jabjotjai 0.7.0 by benwrk · Made with ♥ in Bangkok"
   (decision `0018`). (Between the time and the volume, or the volume and the speed, since 0.14
   item 4.)
8. **The whole app is set in the monospaced font that ships with it**, the monitor's, so its start
   screens, sheets and dialogs look the same on every device too.

## 0.8: a list of recordings to view and delete, a monitor lock, and every row read under the finger

Built and seen working on the test phone (Galaxy S25) between 2026-11-28 and 2026-11-30, much of
it on an emulator (Android 37) too, except:

- the display settings in Android's backup and the recordings in a transfer, seen only on an
  emulator through Android's local test transport; a transfer to a second device is not yet tried
  (`docs/backlog.md`);
- the lock: unlocking and its reveal were seen as now built, and the rest (Stop, the cog, Back and
  the edge gestures held off, and dimming) with its first design, which the rework did not change,
  and through an instrumented test; it is not yet tried through a session of exercise;
- not seen anywhere: the volume slider giving way to the speaker alone at a large text size;
  Bluetooth permission asked at Start; recorded data that cannot be read, on Main and in a viewed
  recording; and deleting a day's short recordings at once, deleting for good, the 30-day purge and
  withdrawing an offer to resume, which unit tests cover.

1. **The playback bar fits a portrait screen.** It is lifted clear of the gesture handle, which no
   longer covers the time, and every button keeps its full size:
   where the row is short of room the volume slider narrows, and below 32 dp gives way to the
   speaker alone. Landscape is unchanged.
2. **Display settings follow the user to a new device, and so can recordings.** Android's backup
   keeps the display settings, never a recording, and is not run while a recording is; a
   device-to-device transfer moves the recordings and the display settings (decision `0019`). This
   replaces 0.1's "Nothing is uploaded or synced" for settings.
3. **The app opens on Main, the list of recordings, when nothing is recording.** Start, at its top,
   connects without a scan to the sensor of the newest recording, which it names; "Another sensor"
   opens the scan, which is also what Start does before there is any recording. Bluetooth
   permission is asked for when Start is tapped, so the list can be read without it. The offer to
   resume (0.3 item 3) shows above the list. (Start and Another sensor replaced by 0.10 item 15,
   then by 0.11 items 2 and 3.)
4. **A recording is everything from Start to Stop**: its first segment and every segment it was
   resumed into (0.3 item 4), listed as one row, newest first, under the day it started. A row
   gives its start time in the device's time format; how long it ran, from its first segment's
   start to its last segment's last line; the sensor; how many times it was interrupted and the
   time not recorded between its segments; and how it ended: stopped, stopped by an error, or how
   the operating system's record says the app was stopped (0.3 item 1), or not known. A recording
   whose first segment continues one that is not on the device says that its beginning is not on
   this device. Recordings shorter than two minutes are gathered into one row per day, such as
   "11 short recordings", which opens to list them; none is left out (replaced by 0.9 item 5).
   Recorded data that cannot be read is said to be so under the list, and the files it is in are
   named only once that is tapped. Files are never otherwise shown in the list (decision `0022`).
   (A row says its dropouts too since 0.13 item 50, and a resumed segment's wait for its sensor
   counts among them once it has lasted a minute since 0.13 item 59.)
5. **While a recording runs, the app opens on the monitor**, as before, and Back goes to Main, where
   the running recording is a row at the top that opens the monitor again. The other recordings
   stay listed and can be opened while it runs. (Opening on the monitor replaced by 0.11 item 1.)
6. **Tapping a recording opens its page**: when it started and ended, the sensor, its
   interruptions and the time they lost, and how it ended. Its files, each with its size and how it
   ended, are listed only in a section that stays closed until opened. View opens it in the
   monitor (item 11); sharing it and exporting it are later (`docs/ideas.md`). (A tap on Main opens the
   monitor since 0.10 item 8, View and Delete are icons since 0.10 item 9, and the page says its
   dropouts too since 0.13 item 50.)
7. **A recording can be deleted, into a bin that keeps it for 30 days** (decisions `0020`, `0022`).
   Delete, on a recording's page or by holding its row, moves the whole recording, every segment it
   was resumed into with their ending notes, to the bin, and Main says so, with Undo. Holding a row
   of short recordings offers to delete them all (replaced by 0.9 item 5). The bin, reached from
   Main, lists what it holds with the day each goes for good, and restores a recording or deletes it
   for good, after asking (its buttons replaced by 0.10 item 1, and its words by 0.10 item 4).
   A recording is deleted for good when the app is opened 30 days or more after it went to the
   bin. The recording being captured cannot be deleted, and deleting one that is offered for
   resuming withdraws the offer. Until it is deleted for good, a recording in the bin takes the
   device's space as before.
8. **A recording in which nothing was recorded goes to the bin when it stops**: one whose segments
   hold no ECG, accelerometer or heart-rate frame, such as one whose sensor never connected. Main
   says so, with Restore.
9. **Holding a finger on the chart reads every row under it**, in place of 0.7's reading on
   heart-rate and RR rows only: a line in each row at the finger's place across the glass, and
   beside it that row's value nearest the finger with its time, following the finger and the trace
   under it, and gone when it lifts. Each row reads its own time at that place, so rows at
   different speeds, and the rows of a cascade, show different moments; rows of one kind at one
   speed show the same moment.
   - ECG reads the sample's exact value in µV; the accelerometer reads X, Y and Z in mG, or its
     one axis; heart rate and RR read as in 0.7, a marked value its real value.
   - ECG and accelerometer times are given to the millisecond, heart-rate and RR times to the
     second. A waveform sample's time is the sensor's clock placed on the device's by the frame
     that arrived soonest after its sample, as the sweep places it.
   - A value is read only within a fingertip's reach of the finger. Where there is none, the row
     says "gap", with the time, if the recording is broken there, and otherwise shows only the
     time. A heart-rate or RR row is broken from a dropout, a disconnection or the end of an
     earlier segment until its next value. A waveform's gap is recorded when its stream resumes,
     so while one is still under way only the time shows. (Over an interruption every row says
     "interruption" since 0.13 item 62.)
10. **The monitor can be locked against stray touches**, for exercise or any recording in which the
    device is handled. Lock, beside Stop on the top bar, locks with a tap. Locked, the whole monitor
    takes no touch, Stop and the back gesture included, and a screen reader cannot reach its
    controls. The operating system's navigation is hidden while locked, as in a game, so a slide in
    from the bottom edge only brings it back for a moment. Nothing floats over the chart: the closed
    lock stays in Lock's place, and a touch anywhere darkens the monitor for three seconds and shows
    the way out, a track straight down from the lock to a ring and the hint "Slide the lock down to
    unlock". This also shows once on locking. Sliding the lock down into the ring unlocks, and
    letting go short puts it back. A screen reader is offered Unlock directly. A choice in the cog
    menu, off by default, dims the screen to a tenth of full brightness while locked.
11. **A recording can be viewed.** View, on a recording's page, opens it in the monitor, played back
    the way the running recording's past is (0.2, 0.3 items 6 and 7, 0.6): the chart rows as set in
    the cog menu, the waveforms and the heart-rate and RR rows as they were, and the playback bar's
    play, pause, speeds, jumps and scrubbing, across all its segments, each interruption shown as a
    gap and never joined. Its timeline runs from the recording's start to its end, and playing to
    the end pauses there. There is no LIVE and no Stop, and a bar across the top names the
    recording ("Viewing 28 Nov 2026, 04:51"), so it is never taken for live. Until its segments have
    been read, which takes a few seconds for a night, the monitor shows how far that has got. Back
    returns to the recording's page. A recording can be viewed while another is being recorded;
    the beat beep does not follow a viewed recording. (It does since 0.13 item 67. The bar names the
    day the recording started, "Viewing Sat, 28/11/2026 22:11", since 0.14 item 1, and its Back is an
    arrow and it says PLAYBACK before the day, without "Viewing", since 0.14 item 2.)

## 0.9: the chart as a list of traces, a row for every recording, and one design around the monitor

Built and seen working on the test phone (Galaxy S25, at a font scale of 0.8) and on an emulator
(Android 37) on 2026-11-30, except:

- a stream falling silent (item 8), seen only with the fake sensor on an emulator, since no stream
  has fallen silent on the test phone since it was built;
- the steadier heart-rate and RR scales (item 7), checked by replaying two real
  recordings through them (decision `0027`), not watched on a device;
- seen only on an emulator: the orientation held while locked (item 4), through an instrumented
  test; the offer to resume in the design system, with the day it names and the sensor's icon; and,
  at the default text size, the monitor's top bar keeping Stop and the lock whole;
- not seen anywhere: the sensor picker's rows with the sensor's icon.

1. **The chart is a list of traces**, top to bottom, set in the cog menu, where a trace is added,
   removed, or moved up or down (decision `0023`). This replaces 0.4's and 0.5's rows that were
   separate, cascaded or joined with the row above. Each trace has its own:
   - **signal**: ECG; the accelerometer with X, Y and Z together; one accelerometer axis; heart
     rate; or RR. A signal may be added more than once, such as ECG at two speeds;
   - **rows**, 1 to 5: with two or more, the trace folds across them as one sweep with one cursor,
     as a bedside monitor's cascade does, its label and calibration pulse shown once, on its first
     row;
   - **display**, sweep or scroll, for every signal: sweeping draws over the trace with a moving
     cursor, scrolling keeps the newest moment at the right edge;
   - **height** of each of its rows, as a share of the chart: 1, 2, 3 or 4. A trace of two rows at
     height 1 takes as much of the chart as a trace of one row at height 2;
   - **speed**: 6.25, 12.5, 25 or 50 mm/s for ECG and the accelerometer; the time across a row, 1, 5,
     15, 30 or 60 minutes, for heart rate and RR;
   - **gain**, never shared with another trace: ECG ×0.25 to ×4 of 10 mm/mV, the accelerometer 1.25
     to 40 mm/g, each fixed or automatic as in 0.1 item 2 (a fixed gain's band following the trace
     or at zero, as set, since 0.13 item 85); heart rate and RR automatic as in 0.7 item 5, or a fixed
     range, its low and high set in steps of 10 bpm or 100 ms.

   The chart holds at most 10 rows in all. Nothing the rows did before is lost: the automatic
   scales, the calibration pulse and its setting, 0.7 item 5's handling of values that are out of
   scale or sent without skin contact, the readout under a finger (0.8 item 9), the chart under the
   camera (0.7 item 1), and Restore defaults (0.7 item 6).
2. **A layout kept by 0.8 converts** into traces that look the same: a cascade becomes one trace
   of that many rows, a joined block one trace of one row as tall as the rows it joined, and a
   separate row a trace of its own, each with the gain its signal had. A fresh install shows two ECG
   rows at 25 mm/s, then heart rate and RR at 15 minutes, as 0.7 item 2 sets.

   Three layouts 0.8 could hold have no trace that looks the same, since a trace's rows are all one
   height, at most four times another row's, and it folds across at most five rows. Each comes as
   close as it can: a block of five or six joined rows is four rows tall, a cascade of six rows
   becomes one of five, and a cascade holding a joined block takes the average height of its graphs,
   rounded.

3. **The screen stays on while the monitor shows**, the running recording's or a finished one's,
   past the device's own screen timeout. A choice in the cog menu, on by default, can let it go off
   at the timeout as any other screen does.
4. **Locking the monitor holds its orientation** (0.8 item 10): a choice in the cog menu, on by
   default, keeps the screen upright or sideways, as it was, however the device is turned, until the
   monitor is unlocked. On a display 600 dp wide or more, the operating system may turn it anyway.

5. **Every recording on Main has its details, View and Delete on its row**, in place of 0.8
   item 4's one row per day of recordings shorter than two minutes, and of holding that row to
   delete them all: each recording is a row of its own, however short. Its details button opens its
   page, as tapping the row does (0.8 item 6); View opens it in the monitor (0.8 item 11), and Back
   from there returns to Main; Delete moves it to the bin, with Undo (0.8 item 7). A recording in
   which nothing was recorded (0.8 item 8) is marked "nothing recorded" in amber after its size,
   and its View is greyed out: tapped on Main, it says why, and on its page the reason is under it.
   One that cannot be read to tell is not marked. The running recording keeps its own row, which
   opens the monitor (0.8 item 5). (Details, View and Delete on the row replaced by 0.10 item 8.)
6. **Every screen but the monitor follows one design system** (decision `0026`): Main, a
   recording's page, the bin, the sensor picker, the resume offer, the permission dialogs and the
   cog menu. The monitor itself is unchanged.
   - They sit on black, with lists, sheets and dialogs on raised dark grey panels.
   - Controls are a neutral steel blue. A signal's colour shows only on its data and where a
     control names it. Red, amber and light blue show only for alarms, warnings and technical
     faults, and red also for a destructive action such as Delete. (Light blue replaced by amber,
     0.12 item 5.)
   - Back is an arrow in a top app bar. Each screen's main action is its one filled button, such
     as Start on Main or View on a recording's page.
   - In the cog menu, a setting with two to five choices is a segmented button row and one with
     more is a menu. An on/off setting is a switch.
   - Anything unavailable stays in view, greyed, and says why when tapped (as 0.9 item 5's View
     does).
   - The app is dark from launch whatever the device is set to.
7. **The heart-rate and RR scales hold steady** (decision `0027`). An automatic scale stays as it is
   while every value it counts still fits within it and it is less than two steps wider than they
   need: a value beyond it widens it at once, and values settled two steps narrower narrow it. So a
   value moving by one at the edge no longer moves the whole scale. Heart rate counts every value
   with skin contact, in place of 0.7 item 5's middle 98%, so a real rise, such as getting up in
   the night, is never drawn flat at the edge. RR keeps the middle 98% and its limit on long
   intervals, and the cog menu's switch for the 98% says it is RR's. (Whenever the view's content is
   replaced all at once, an automatic scale lets go of the one held and fits the values in view
   exactly since 0.13 item 86.)

8. **A stream that falls silent while the sensor stays connected is recorded** (decision `0028`),
   where before only the empty reading on the monitor showed it. A started stream that delivers
   nothing for 10 s gets a `stream_silent` record as soon as that runs out, and a `stream_heard`
   record just before its next frame (raw schema 2.1). It is not a gap, since a silence can end
   with every sample arriving late; a disconnection or a stream error is still a gap. Nothing on
   screen shows a silence yet. (Since 0.13 item 8, a stream silent while the others deliver is
   started again after 20 s.)

9. **Each recording's row on Main shows when it ended as well as when it started**, before its
   length: "17:44–17:46  1m 50s", both times in the device's 12- or 24-hour format, the end
   being its last moment, as on its page. One that ends on a later day than it started, counted
   in the device's time zone as Main's days are, has a small raised "+1", or however many days
   later, after the end, as a flight's arrival does: "23:50–01:10⁺¹". A screen reader hears
   "23:50 to 01:10 the next day", or so many days later. The running recording's row is unchanged.
10. **Main's list has a fast scroller**, as a phone's gallery does. While the list moves, and for a
    moment and a half after, a thumb shows at its right edge, as far down as the list is through its
    recordings. Dragging it moves the list to the same place, and a bubble beside it names the day
    reached: "Today", "Yesterday", or the date in the device's form, such as "28 Nov 2026". Only the
    thumb takes touches, and only while it shows, so each row's buttons at the same edge stay
    reachable. A list that fits on the screen has none. A screen reader scrolls the list itself. (The
    bubble names the day as its heading does, "Sat, 28/11/2026", since 0.14 item 1.)
11. **Every duration is written the same way**, in d, h, m and s: its two largest units, the second
    with two digits and left out when zero, and below a second, tenths after a point. This covers a
    recording's length and the time an interruption lost, on Main, its page and the bin, the heart-rate
    and RR rows' spans on the monitor, and the cog menu's choices for them. For example, "1d 02h",
    "14h 04m", "1m 05s", "39s", "1h", "0.4s", and "interrupted 31 times, 2m 46s not recorded" in
    place of "2 min 46 s". (The space between the two units dropped by 0.10 item 6, and three units in
    place of two since 0.13 item 60.)
    - A screen reader hears each in words: "14 hours 4 minutes".
    - The playback bar's position stays a timecode, "0:00:14", as a point on a timeline.
    - An RR interval stays in ms, its clinical unit.
12. **The sensor is named by its icon and its id**, a dot sending waves out to the right followed by
    "A1B2C3D4", in place of "Polar H10 A1B2C3D4" on every line:
    - on Main's Start ("Start with ⦿ A1B2C3D4"), the running recording and each row's details;
    - in the offer to resume, and on the monitor's top bar and inside its sensor battery.
    The picker, where a sensor is chosen, adds its model small after the icon ("⦿ H10 A1B2C3D4"),
    and a recording's page still gives the whole name once. A screen reader hears the whole name
    wherever the icon stands. On Main, Another sensor sits beside Start, or below it where the line
    is too narrow for both, as in portrait at the default font size.
13. **The monitor shows the device's charger whenever it is plugged in**: a bolt in its battery
    while charging, and a plug while plugged in but not charging, as when full or when battery
    protection holds the level. Before, it showed the bolt only while the level was going up, so a
    device just plugged in, or held by protection, looked unplugged.

## 0.10: Material 3's guidelines throughout, a bin worked like Main, and the recording live on Main

The screens follow Material 3's guidelines for icons, list items, selecting several and asking
first (`docs/rules/ui.md`, decision `0037`). Items 1 to 8 seen working on the test phone on
2026-12-01: the bin's icons, a tooltip, the select-all
checkbox's dash, Restore with Undo, which put the recording back with its first deletion date, the
dialogs, which were cancelled, the bin's icon on Main, durations on Main, and Main's rows: a tap
opening the monitor, the ⋮ menu, and selecting by holding, ended by unticking the last one.

Items 10 to 17 seen working on the test phone the same day: the running recording's card with the
strap on, its strip, heart rate and heart, readings and size, through a recording interrupted six
times by a force-stop and five installs; the sizes and interruptions on Main's rows; the title; the
card to start, Main with nothing listed and the bin's icon hidden while empty, in a copy of the app
never opened before; the picker, its Bluetooth card in that copy and a scan finding the sensor; and
a recording of 2m12s, opened from Main, playing from its start with no tap. Not seen on a device:

- a three-digit heart rate leaving the card still (item 11), which follows from the room kept for
  it, not from watching one;
- the strip's reading stopping while the app is in the background (item 11);
- "No H10 found" (item 17), the sensor having been in range;
- a recording's page (item 9), not looked at again after its rework.

1. **A recording in the bin has icons, as on Main**: Restore, and Delete permanently in red, at the
   end of its row, in place of 0.8 item 7's Restore and Delete for good buttons under it.
2. **Selecting several follows Material 3 exactly** (decision `0037`): holding a recording chooses
   it and starts selecting, and a tap anywhere on another chooses or unchooses it. While selecting,
   the top bar shows a cross in place of Back, a checkbox that chooses every recording and shows a
   dash when only some are, how many are chosen, and Restore and Delete permanently for them. Each
   recording shows a checkbox, and its own icons are hidden. Unchoosing the last one, the cross,
   Back or an action ends selecting. Nothing on the screen moves when it starts. Empty the bin is an
   icon on the bin's top bar, greyed when the bin is empty.
3. **Only what cannot be undone asks first**: deleting one or more permanently, and emptying the
   bin. Restoring, one or several, happens at once and says "Recording restored" or "3 recordings
   restored" with Undo, which puts them back in the bin with the date each first went there, so
   its 30 days run on.
4. **The words are "move to bin", "binned", "kept until" and "deleted permanently"**, in place of
   "delete", "deleted", "goes for good" and "deleted for good", so "delete" only ever means deleting
   permanently: Main's action reads "Move to bin", and a recording in the bin reads "Binned 1 Dec
   02:22 · kept until 31 Dec 02:22".
5. **Main opens the bin from its icon**, a bin on Main's top bar with how many recordings it holds
   as a badge, in place of the words "Bin · 2", and shown only while the bin holds any. A screen
   reader hears "Bin, 2 recordings".
6. **A duration's two units are written together**, "1m05s", "14h04m" and "1d02h", in place of
   0.9 item 11's "1m 05s", everywhere a duration is shown, so one never breaks across two lines. A
   screen reader still hears it in words. (Three units, written together, since 0.13 item 60.)
7. **Every icon button says what it does when held**, in Material's tooltip, as the monitor's
   icons did, and icons are Material's filled ones throughout, the monitor's included. On a row,
   the tooltip names only the action, since the finger is already on the row; a screen reader
   still hears which recording it acts on.
8. **A tap on a recording on Main opens it in the monitor**, in place of its page, so watching one
   takes one step. A ⋮ menu at the end of its row holds Details, which opens its page, and Move to
   bin, in place of 0.9 item 5's Details, View and Delete buttons. A recording in which nothing was
   recorded opens its page instead, as there is nothing to watch. Holding a recording starts
   selecting, as in the bin, with Move to bin for the selected, which says so with Undo.
9. **A recording's page has Open in the monitor and Move to bin as icons on its top bar**, in place
   of 0.8 item 6's View and Delete buttons under its facts. Each is greyed, and says why when
   tapped, where it cannot be used: nothing was recorded to watch, or the recording is still
   running. Its files' section opens and closes with Material's expand icon at its end.
10. **What a recording lost is in amber**, on Main and on its page: its interruptions and the time
    they lost, a missing beginning, and nothing recorded, where only nothing recorded was before.
    (Its dropouts and the time they lost too since 0.13 item 50.)
11. **Main shows the running recording live**, on a panel in place of the words "Recording since
    02:51" and an Open the monitor button. A strip of the last four seconds of ECG runs from edge to
    edge across its top (moved under its first lines by 0.12 item 1). Under it the panel is laid
    out as a list row. Its title is the row's, when it started and for how long, with a red dot that
    flashes before it, as LIVE has on the monitor's playback bar (in its time since 0.14 item 4, and
    not flashing there); at its end are the heart rate, its number alone, and the monitor's heart that
    lights at each beat, as the monitor lays them out. Its details are the row's but for how it
    ended, with the size growing as it records. Under them are the connection, the gap count (the
    recording's dropouts since 0.13 item 49), the sensor's battery and skin contact, with the
    monitor's icons. A value that changes keeps the room
    of its widest, so nothing beside it moves. A tap opens the monitor, as a row's does. It is for a
    glance: a heart rate gone stale is a dash, and the strip breaks where samples are missing and is
    left empty when frames stop, never drawn flat. It reads the raw file only while the app is on
    screen. (The heart rate is a dash, and the heart does not light, while the sensor reports no
    skin contact since 0.13 item 55.)
12. **A recording's size comes before what it lost**, on Main's rows, its card and the bin: its
    sensor, how it ended, its size, then its interruptions in amber.
13. **Main is titled "Jabjotjai"**, with the version running above "by benwrk" small and in grey
    beside it (decision `0038`), and its list is headed "Past recordings", under the running
    recording's card.
14. **A past recording plays once it is opened** in the monitor: it waits paused at its start while
    it is read, then plays from there, as a video does once it has loaded, where it stayed paused.
15. **While nothing records, Main's card is the size of the running one's**, in place of the Start
    and Another sensor buttons. "New recording with ⦿ A1B2C3D4" fills the strip's place, as tall as
    the strip, so pressing it turns that place into the live ECG; with no recording yet it reads "New
    recording" and finds a sensor. Under it, centred, is "Use another sensor". (Replaced by 0.11
    item 2.)
16. **With nothing to list, Main's card stands in the middle of the screen**, and in the middle of
    the space under it a subtle "No recordings yet", or "No recordings" when every one is in the bin,
    in place of a sentence on how to start under the card.
17. **The picker is laid out as Main is.** Asking for Bluetooth, it is one card in the middle of the
    screen: what is asked and why, Allow across it, and Open app settings under it, centred. Scanning,
    a card at the top holds the scan: a spinner with "Scanning…" where its main action goes, then
    Scan again there, and how to wake a sensor under it; under the card, "Sensors in range" heads a
    row for each, and with none a quiet "No H10 found" stands in the middle of the space left.

## 0.11: the app as it was left, one way to start, and battery optimisation suggested, not warned of

Seen working on the test phone on 2026-12-01: New recording and Resume staying on Main, the card
coming in with "Recording started", a tap on it opening the monitor, Stop there returning to Main,
and, during a recording, the app reopened from the launcher on the monitor or on Main as it was
left, Back from the monitor going to Main and Back from Main leaving the app (item 1); the button
group in its colours, with New recording alone in a copy of the app never opened before (item 2);
the picker choosing a sensor and returning to Main, the choice kept (item 3); Resume asking for
Bluetooth, twice, and Bluetooth revoked during a recording, twice, ending it with the stop named
and no crash (item 4); the first-run suggestion, Not now, the suggestion again after the app was
stopped and resumed the recording by itself, and Let it run unrestricted opening the operating
system's request from it (item 5); and New recording unavailable while the offer showed, saying
why when tapped (item 6). Not seen on a device:

- the app reopened on Main after the operating system had let the monitor's screen go (item 1);
- the request opened from the offer to resume (item 5);
- the offer's line about battery optimisation after a stop the operating system made and did not
  resume (item 5), seen only on a stop wrongly counted as one, before item 4's fix;
- the capture service declining to start without Bluetooth when it is re-created to resume (item
  4), which nothing seen today reached.

1. **The app comes back as it was left, and the monitor opens only when asked for**, in place of
   0.8 item 5's opening on the monitor whenever a recording runs (decision `0039`). Starting a
   recording stays on Main, where the start becomes the running recording's card; a tap on that
   card opens the monitor, and Back from it goes to Main, never to the page it was opened over.
   Opening the app, however it is opened, shows the screen it was left on, or Main when the
   operating system had let that go; the notification's Stop still asks on the monitor.
2. **The start is one large button group, not a card**: two buttons joined as Material 3's
   connected button group, in place of 0.10 item 15's card, with the app's button corners outside
   and tighter ones where they meet. Its wide part, "New recording with ⦿ A1B2C3D4", starts a
   recording, filled as Main's main action and unavailable while the offer to resume shows (item
   6); its narrow part, always tonal, the sensor's mark with a cog, named "Use another sensor"
   when held, opens the picker. With no sensor known, "New recording" alone opens it. Once a
   recording has started, its card comes in where the start was, growing down from the top, and
   "Recording started" shows, as it does after Resume; a recording already running when Main opens
   is simply there. (After Resume, "Recording resumed" by 0.14 item 21.)
3. **New recording is the one way to start**: the picker only chooses the sensor, kept between
   runs, and returns to Main, whose New recording then names it, where a tap in the picker started
   a recording before.
4. **Resume asks for Bluetooth when the app no longer has it**, as New recording does. Without it
   the capture service could not start, and the app crashed (seen on the test phone, 2026-12-01).
   Taking Bluetooth away during a recording ends it: the operating system stops the app, and the
   offer to resume says one of its permissions changed, rather than that the cause is unknown, and
   does not blame battery optimisation. The capture service, when the operating system re-creates
   it, does not start without Bluetooth.
5. **Battery optimisation is suggested once, and again after the app is stopped during a
   recording**, in place of 0.3 item 2's warning during every recording and 0.7 item 3's amber
   icon on the monitor (decisions `0040` and `0041`). While battery optimisation is on, Main
   suggests letting the app run unrestricted, with the operating system's request (decision
   `0017`) or Not now, the first time it opens, after this version is installed too. It suggests
   it again, saying when, after the operating system stops the app during a recording, or the app
   is stopped for a cause unknown (but for a restart of the device, 0.13 item 3, or of only its
   system process, 0.13 item 90), whether or not the app resumed the recording by itself. The offer
   to resume (0.3 item 3), for such a stop, says it in place of the panel. Nothing shows once the
   app runs unrestricted.
6. **The offer to resume is answered before a new recording starts**: while it shows, New
   recording is shown unavailable, and a tap on it says to resume or dismiss the stopped recording
   first. Before, it started a new recording and withdrew the offer without saying so. Use another
   sensor stays available, since choosing one starts nothing.

## 0.12: a stop said even with the app gone, warnings before a recording is lost, and an even beep

Seen working on the test phone on 2026-12-01: the running recording's card with its start and
length over its sensor and size and its readings (item 1); a row's details a line each, an end
other than Stop in amber on a line of its own (item 4); an install over a recording with Main in
front, resumed by itself (item 3); a stop said with nothing of the app running, by the watchdog
after Bluetooth was revoked and after deep sleep, and a recording a restart stopped resumed once the
phone was unlocked, saying "Recording resumed" (item 7); the battery suggestion's new sentence (item
9); and items 11 to 13 as each says. Seen only on an emulator (API 37): the card's sensor and size on
one line (item 2), a stop named "force-stopped or removed from recent apps" (item 8), and
notifications asked for on their own, with Main's panel while they are off (item 10). Not seen on a
device:

- the card's ECG strip and its chevron (item 1), and what it shows once a recording has lost
  something (item 2);
- amber for a technical fault, such as a scan that failed (item 5);
- the warnings before the device runs out of space (item 6);
- the page for the stopped recordings' notification channel (item 10).

1. **The running recording's card reads from the top down**, in place of 0.10 item 11's strip
   across its top: its start time after the live mark, its length, and its sensor, size and what it
   lost come first, with a chevron at the top right for the monitor a tap opens; then the strip of
   its ECG from edge to edge; then the sensor's readings, with the heart rate and the monitor's
   heart at the end of their row.
2. **The card holds still as the recording grows**: its sensor and size on one line, and what it
   lost, in amber, on a line of its own under it, where the three shared one line that wrapped or
   not as the size grew, moving the card and the list under it. The card now changes height only
   when the recording first loses something.
3. **An update resumes the recording even when the app is not told it was updated**, as 0.3 item 2
   says it does. The stop is named by how the process that was capturing ended, where the newest
   of the app's exits was taken, which after an update can be a start the update cut short, named
   "cause unknown"; and the app, once opened, resumes a recording an update stopped, where it
   offered to (only within an hour of the stop since 0.13 item 11). On the test phone on
   2026-12-01, One UI handled an update of the app while it was in front itself and skipped telling
   the updated app, and the recording stayed stopped.
4. **A row's details take a line each**, as the running recording's card has them: its sensor and
   size; how it ended, only when it did not end by Stop, as a recording usually does, worded as
   "Stopped unexpectedly (an update)" with the reason in brackets, in amber; and what it lost, in
   amber, when it lost anything. In place of one line that ran them together, a usual "Stopped"
   among them, and wrapped wherever it reached the edge. On Main and in the bin; a recording's page
   words its ends the same way.
5. **Amber marks a technical fault as it marks a warning** (decision `0043`), in place of 0.9's
   light blue, which no one could be expected to read as a fault: a scan or a start that failed, a
   file or an ending note that cannot be read, and the recovery failure's title.
6. **The app warns before the device runs out of space**, a warning that stops nothing, with its
   thresholds wide because the device writes other things meanwhile. The space is what
   the app can still write, which stops short of a full disk: "attempts to allocate disk space
   beyond the returned value will fail" (`StorageManager.getAllocatableBytes`); on the emulator it
   was 866 MB where `df` showed 1.5 GB. With under 2 GB left, Main says how much, about how many
   hours of recording that holds, at about 37 MB an hour, and what emptying the bin would free,
   with Free up space opening the operating system's own screen for it. During a recording, under
   1 GB left is said in amber on the running recording's card and first in its notification,
   looked at once a minute. Before, running out of space ended a recording with an error.
7. **A recording that stops is said, even with nothing of the app running** (decisions `0044` and
   `0045`). A watchdog alarm, kept 5 minutes ahead while a recording runs, goes off only once the
   app has gone: exact where the app runs unrestricted, otherwise inexact and later, 4 to about 9
   minutes after the stop on the test phone, later in Doze. A stop the app resumes by itself, by
   the operating system or an update, it resumes where the app runs unrestricted and has
   Bluetooth; any other stop but Stop, and a resume that could not start, it says as "Recording
   stopped", why and when, with Resume for that recording. A resume is said once it has started.
   An end the app sees itself, other than Stop, is said at once. A force-stop cancels the alarm and
   is offered when the app is next opened. A restart of the device cancels every alarm; a
   recording it stopped, whose stop left no record of the process's exit, is resumed once the
   device is unlocked, and any other stop found then is said once. The notice has a channel of its
   own, heard, though Do Not Disturb holds it back. (Extended by 0.13 items 9 and 12 to 15. Until
   0.13 item 82, the notice's Resume could leave the recording stopped. Since 0.13 item 96 it pops
   up, with a sound of the app's own.)
8. **A stop is named as Android names it**: Force stop and removing the app from recent apps are
   one stop, "force-stopped or removed from recent apps", and the reason taken since 0.3 for the
   task manager is a device user being stopped, on a device with several (`ApplicationExitInfo`,
   SDK 37 source). Before Android 14 an update gave the same reason as Force stop, so there an
   update is offered rather than resumed.
9. **The battery suggestion says what running unrestricted buys**: "Running unrestricted also lets
   the app resume, by itself, more of the recordings that stop unexpectedly", as item 7's watchdog
   may resume only for an app running unrestricted. When it shows is as 0.11 item 5 has it.
10. **Notifications are asked for on their own, and Main says while they are off** (decision
    `0046`). Bluetooth is asked for alone. Before New recording or Resume starts a recording, while
    notifications are refused or either channel is turned off, a dialog says what is lost, with
    Allow, which opens Android's dialog while it still shows and the settings otherwise, and Not
    now; either starts the recording. Main shows "Notifications are off", in amber, with what is
    lost and Turn on, for as long as they are. (The dialog's words replaced by 0.14 item 36, and Main's
    panel until they are answered by item 35.)
11. **Main warns while battery settings restrict the app in the background** (decision `0047`), as
    One UI's Sleeping apps, Deep sleeping apps and a Restricted battery setting do, each of which
    ended a recording on the test phone: Restricted and deep sleep about a minute after the app left
    the screen or the screen went off, Sleeping apps within about 10 s, and deep sleep, when set
    during a recording, at once and without a word. For as long as the operating
    system says the app is restricted, recording or not, Main shows "Recordings stop when you leave
    the app", in amber, first among its warnings: what the restriction does, that running
    unrestricted or an Optimised battery setting lifts it, and Let it run unrestricted, the
    operating system's request, which on the test phone took the app out of deep sleep too, with no
    Not now. Meanwhile the battery suggestion (0.11 item 5) is not shown. A stop the operating
    system records as a change of the app's state, which deep sleep gives, is named "put to sleep or
    disabled", in place of "cause unknown", and offered rather than resumed by itself. Seen on the
    test phone on 2026-12-01: the warning under Restricted and under deep sleep and none under
    Optimised, gone once the request was allowed, and a deep-sleep stop named so in its notice, the
    offer and its row.
12. **Every beep sounds alike on Bluetooth headphones** (decision `0050`): the beep is written into
    one track kept playing while the beep is on, in place of 0.7's track started again at each
    beat, which made each beep a little louder or quieter than the last and crackle at its end on
    Bluetooth headphones. Writes keep 60 ms ahead of what plays. On Bluetooth headphones the beep
    still sounds after the heart's flash, by the link's own latency, about 350 ms on the test phone,
    left as it is for now. Heard on the test phone with a Sudio C8 on 2026-12-01: even and clean,
    following the media volume and the beep-volume slider; but lowered by the slider by 10 dB or
    more, uneven again, as a file at those levels was too, which lies after the app and is left as
    it is (`docs/wont-fix.md`).
13. **The picker lists only the sensors a scan hears** (decision `0051`), in place of every sensor
    Polar's search reported, which included the paired H10 at -100 dBm while it was asleep, so that
    "No H10 found" never showed. A sensor counts as heard from the second report of one of its
    addresses in a scan. Seen on the test phone on 2026-12-01: "No H10 found" with the sensor
    asleep, and the H10 listed with the strap on.

## 0.13: a recording that says what it is missing, every dropout counted, and notices that pop up

There are no items 71, 72, 75, 80, 81, 88, 89, 92 and 94: those numbers were never used.

Seen working on the test phone on 2026-12-08
(`docs/observations/the-0.13-build-on-the-test-phone.md`): a recording waiting for its sensor saying
so, and the notice that nothing is received coming after 5 minutes, then with a later build after a
minute, and going once frames came (items 1 and 54); Bluetooth turned off during a recording said on
the monitor, Main's card and the notification, counted as one dropout, its time not recorded said on
Main's row and drawn on the timeline (items 32, 47, 49 and 50); no skin contact shown as a dash and
said after a minute (item 55); ECG and motion at once in a recording started 10 s after another
(item 6); a recording an update had just stopped resumed by itself (item 11), and the beep heard in
the background after that update and after a restart, before the app was opened (item 16); a
recording whose service the operating system stopped offered on Main (item 13); One UI's uninstall
dialog with Keep app data unticked (item 17); scrubbing cut short by turning the device, or let go
in a dropout under way, playing on (item 18); a waveform row moving on through a gap (item 19); a
trace of five rows drawn within 0.5 s of the monitor opening (item 21); the monitor and the viewer
at text sizes 1.0 and 2.0, held either way, every control at least 48 by 48 dp and nothing cut off
(items 23 and 24); the clock following the 12- or 24-hour setting and the time zone at once, and a
stop question left unanswered not greeting the next recording (item 27); the monitor left to right
with the digits 0 to 9 in Arabic (item 28); the picker going on once Bluetooth was allowed in
Settings, and keeping its scan as the device turned (item 31); the REPLAY banner, with the top bar's
clock at the moment shown (item 46); and finer scrubbing, with its tip (item 48). On 2026-12-09: the
recording's notification never sounding or popping up, its heart kept in the status bar and on the
lock screen, and the notices heard beside it (item 95); and Back on Main moving the app to the back
where its icon opened it, and closing it where the recording's notification did (item 29). On
2026-12-10: a beep lowered by the slider heard even through the speaker, the hum unheard (item 76),
and the notices popping up with the app's chime (item 96). Seen only on an emulator, API 37 unless
named, many of them in tests alone: a restart of only the system process resuming a recording
(item 9) and not blamed on battery optimisation (item 90); the data kept on uninstalling coming back
(item 17); screens animated, and the back gesture showing the screen it goes back to (item 29); the
licences (item 30); the request to turn Bluetooth on, and the picker with Bluetooth off (item 32);
the beep's hint and the notice that a recording resumed saying nothing of a wait (item 56); the
notification's length and Mute beep (items 61 and 68); a recording a failed write ended waiting for
space (item 64); the notice of missing streams reworded, a stop said once, and the viewer's beep
(items 65 to 67); the time zone and the build in each header (item 73); the smaller gaps in
resuming, and the notice's Resume (items 79 and 82); the beep moved onto a new track, on the API
37.0 image (item 83); the gain's steps of about √2, a fixed gain's band, and every scale fitted when
the view's content is replaced (items 84 to 86); the capture service following a recording and
ending a segment off the main thread, on one core under load, and through a night's recording that
ran 4 h 57 min until the test's fake sensor, which keeps every frame it sends, filled the app's heap
(item 87); the monitor reading on a thread of its own, on one core (item 93); each notification in a
group of its own, on API 33 to 37, and a notice heard beside another on Android 16's first release,
API 36 (items 95 and 96); the launcher icon (item 97); and every dropout found from the file, and
the waveforms placed afresh after each (items 99 and 100). Items 8, 51, 53 and 74, which later
items replaced, are left out. Not seen on a device:

- the heart rate hidden on the lock screen (item 2);
- a restart of the device not blamed on battery optimisation, and a stop noticed before a later
  restart still followed by the suggestion to run unrestricted (items 3 and 91);
- the connection kept up on a phone that gives an attempt 30 s, ECG and motion found unavailable,
  and a missing stream got back by connecting again, its pause growing to a minute (items 4, 5, 63
  and 70): no stream has failed or fallen silent alone on the test phone;
- Stop ending a recording during a stream's setup (item 7);
- a stop over Android 17's memory limit resumed (item 10), an older stop offered rather than resumed
  after an update (item 11), a stop said at once when the service is started again (item 12), one
  the app cannot tell stopped announced after a restart (item 14), and a recording waiting for its
  sensor resumed after a restart (item 15);
- on the monitor, the past the same however reached (item 20), nothing read while it is not on
  screen (item 22), its contrast (item 26), the banner's two words and the timeline's grey gaps
  (items 57 and 58), "Interrupted" over an interruption (item 62), the gain by the moment shown
  (item 77) and the RR scale's five digits (item 78);
- a screen reader reaching every part of the monitor (item 25): on the test phone each part is named
  in the accessibility tree, but TalkBack could not be driven over adb;
- Main, its questions, a recording's page and the bin, as items 33 to 41 and 52 have them;
- the last RR interval held between beats (item 42), a finished recording played a second past its
  last line, its length counted to it (items 43 and 69), lines that could not be read (item 44), and
  "no contact" under the finger (item 45);
- a missing stream said and counted by name (item 59), and durations in three units (item 60);
- frames the sensor lost while connected counted as a dropout (item 98), tried only on the JVM, over
  every recording kept.

1. **A recording that receives nothing says so** (decision `0052`), where one waiting for its sensor
   looked almost like one that records. Until the first ECG, accelerometer or heart-rate frame since
   the recording started or resumed, whatever the connection's state, Main's card says in place of
   its readings, and the monitor across its chart, in amber, "Waiting for the sensor: put the strap
   on, electrodes moistened", and the notification says "Waiting for the sensor", "Put the strap on
   to start recording". After 5 minutes with nothing received, then or later in the recording, it is
   said once, heard, on the channel of the notices that a recording stopped: since when nothing has
   been recorded, whether the sensor is connected, and to put the strap on or stop the recording.
   The notice goes once something is received or the recording ends. The recording is never stopped
   by it. Seen on an emulator with a fake sensor on 2026-12-05, and on the test phone on 2026-12-08.
   (With the device's Bluetooth off, each says so instead since item 32; the notice comes after a
   minute, in place of 5 minutes, since item 54; a minute without skin contact is said too since
   item 55, since a sensor off the skin goes on sending; and a minute without any one stream since
   item 59, naming it. The notification's words replaced by 0.14 item 25.)
2. **The heart rate can be hidden on the lock screen**: with "Hide heart rate on the lock screen" on
   in the cog menu, off by default, the notification says only that a recording is running and for
   how long while the device is locked or its screen is off, or that it waits for its sensor, and
   shows everything again once unlocked. Off, it shows all of it there, as 0.1 item 4 has it. (How
   long, to the second while the screen is on and in whole minutes while it is off, since item 61.)
3. **A restart of the device is not blamed on battery optimisation**: the suggestion to run
   unrestricted (0.11 item 5) no longer follows a stop that left no record of the process's exit
   when the device has started up since. A stop of unknown cause is worded "cause unknown" in the
   offer to resume, as in its notice and on its row. (A start-up is told by Android's count of them
   since item 90, so a restart of only the system process counts too.)
4. **A recording keeps trying to connect for as long as it runs** (decision `0057`), in place of
   asking Polar's SDK once, which on some phones gave up for good on a sensor that took more than
   30 s to appear, and on any phone after a reconnection that failed at the edge of reach. Tested
   against the SDK's own connection handling; not yet seen on a phone that gives an attempt 30 s.
5. **ECG and motion that the SDK finds unavailable are recorded as failed, and the sensor is
   connected again to get them back** (decision `0057`), in place of a recording that went on with
   heart rate alone and no word of it. Not yet seen to happen. (The pauses before connecting again
   follow item 63's rule since that item.)
6. **A recording started right after another gets its ECG and motion at once**, in place of up to
   about 25 s late.
7. **Stop ends a recording at once**, even while the sensor has not answered a stream's setup, in
   place of taking up to 30 s.
8. **A stream that falls silent while the others deliver is started again after 20 s** (decision
   `0057`), in place of 0.9 item 8's note in the file alone. Not yet seen on the test phone. (Replaced
   by item 63: the sensor is connected again for it, as for any stream that goes missing.)
9. **A restart of only Android's system process resumes a recording, as a restart of the device
   does** (decision `0058`). Such a restart ends every app and cancels every alarm while the device
   runs on. The app tells start-ups apart by Android's count of them rather than by the device's
   uptime, so it no longer takes this one for no start-up at all. The boot broadcast that follows a
   force-stop is still left to the offer. Seen on an emulator only.
10. **A stop for going over Android 17's memory limit, or for breaking one of its resource rules,
    resumes by itself**, as a stop to free memory does (0.3 item 2). Before, it was offered as "cause
    unknown". Not produced on a device.
11. **After an update, only a recording the update has just stopped resumes by itself**, within an
    hour of the stop; any other is offered, as after any stop (decision `0058`). Before, one stopped
    days ago could go on by itself when the app was opened or updated.
12. **A stop found when the operating system starts the app's service again, as it does seconds
    after a crash, is announced at once**, with Resume, rather than by the watchdog 4 to 9 minutes
    later. (Said once, by whichever of the two finds it first, since item 66. A first crash resumes by
    itself since 0.14 item 19.)
13. **A recording that an error ended, or whose service the operating system stopped, can be
    resumed** (decision `0058`), as One UI's Restricted battery setting stops it. It is offered on
    Main and in its notice, with why and when, and never resumes by itself, and the offer does not
    put it down to battery optimisation. One in which nothing was recorded still goes to the bin.
    (One a failed write or sync ended waits for space to be freed before it can be resumed, and is
    said the same way on its row, since item 64.)
14. **After a restart, a recording of which the app cannot tell whether it stopped is announced
    once**, as the watchdog announces it, rather than taken for none having stopped.
15. **A recording waiting for its sensor resumes after a restart however long it waited** (decision
    `0058`). The app notes every minute that it is still capturing, beside what it remembers of the
    recording rather than in the raw file, and the notice and the offer give that as when it
    stopped.
16. **The beat beep goes on in the background after a recording resumed by itself, once the app has
    been opened** (decision `0056`). Android 17 silences what an app plays in the background unless
    its foreground service was started by the user or while the app was on screen. A recording
    resumed after an update, after the operating system ended the app, or by the watchdog was
    started in the background, so its beep was silent in the background until it stopped. Now the
    app starts the capture service again whenever it comes on screen during a recording, which
    changes nothing about the recording. Seen on an API 37 emulator, where Android stopped muting the
    beep's track once the app had been opened, so until then such a recording's beep was silent in
    the background. On the test phone (Android 17, One UI 9) on 2026-12-08 it was heard in the
    background at once after an update and after a restart, before the app was opened (item 56).
17. **Uninstalling the app offers to keep its data, from Android 15.** The operating system's
    uninstall dialog shows Keep app data, unticked, and the recordings kept are there when the app is
    installed again with the same key, which Android then counts as an update. On Android 13 and 14
    it is not offered: installing again there counts as a new install, and Android clears a new
    install's data before restoring its cloud backup (AOSP, android13-release and
    android14-release), and it stays so (decision `0088`). Seen on an API 37 emulator with a backup to
    restore. On the test phone on 2026-12-08, uninstalling the copy of the app in Dual Messenger
    showed One UI's own dialog, "Delete this app clone?", with "Keep app data" unticked; it was
    cancelled, so the data kept coming back has been seen on the emulator only.
18. **Scrubbing holds up when it is interrupted.** A drag on the timeline that is cut short by the
    monitor leaving the screen, as turning the device does, ends where the finger was. Playback then
    goes on from the moment shown, as letting go does. A moment dragged, jumped or let go to shows
    as soon as it has been read, even inside a dropout still going on, where nothing more arrives.
    Until then the screen keeps the moment it showed, held still, so one moment's readings are never
    drawn beside another's.
19. **A waveform row moves on through a gap** (decision `0053`). While nothing arrives, its cursor
    goes on at the pace of the device's clock, so a gap is drawn as blank as it is long, at live and
    in the past. A row that has had nothing for as long as it shows is empty. Seen on the test phone,
    at live and in the past.
20. **The past reads the same however the playhead got there.** The gap count, the connection and
    the sensor's battery are a segment's own, whether the playhead played into it from the segment
    before or jumped to it. (The gap count is the recording's dropouts up to the playhead, earlier
    segments included, since item 49.)
21. **Opening the monitor draws what the traces show first.** It then reads back as far as the
    slowest speed would show for the trace of the most rows, so slowing a trace or folding it across
    more rows fills it at once, at live, in the past and while dragging. On the test phone a trace of
    five rows drew in full within 0.5 s of the monitor opening.
22. **Nothing is read for the monitor while it is not on screen**, behind Main or with the app in
    the background: not the recording, and not the device's battery and clock for its top bar. The
    one exception is the running recording's past played at 2× or slower with the beep set to sound
    in the background, which the beep follows. (There is none since item 67: the past is heard only
    while it is on screen.)
23. **Every control on the monitor's bars takes at least 48 by 48 dp of its own**, on a phone held
    either way and at any text size. The playback bar takes two rows where its controls do not all
    fit on one, as on a phone held upright. Its timeline takes touches over 48 dp, 24 of them over
    the foot of the chart, so a touch there moves the timeline. On the top bar, icons too small for a
    target each share one with a neighbour, under one tip that names each on its own line: the
    sensor and its connection; the device's clock and battery; skin contact and the gap count; the
    sensor's battery and the last RR interval; heart rate and the beat heart (decision `0054`). The
    top bar takes as many rows as it needs, up to four. On the test phone every control on the live
    monitor's and the viewer's bars measured at least 48 by 48 dp, held upright and on its side, at
    text sizes 1.0 and 2.0 (uiautomator). (The device's clock and battery each have a target of their
    own since item 46, and the gap count is the recording's dropouts since item 49. The top bar takes
    up to six rows since 0.14: the sensor a row of its own where it has no room beside Stop and the
    lock (item 5), and the clock and the device's battery a row each where the two have no room beside
    each other (item 1); and the playback bar three, its time on a row of its own, where the time has
    no room beside the transport (item 4).)
24. **Nothing on the monitor is cut off or overlaps at any text size.**
    - A row's label keeps to one line, in smaller letters where the row is too narrow for it.
    - A heart-rate or RR row's scale stands in room of its own at its right, and shrinks its ends in
      a row too low for both.
    - The calibration pulse keeps under its label, and a row with no room under its label has none.
    - The clock breaks only between its date and its time, and the viewer's title takes a second
      line where it does not fit on one. (The viewer's day and time break only between them since
      0.14 item 2.)
    - On a screen lower than 480 dp, as a phone's on its side, the monitor's text grows no larger
      than 1.3 times the default (decision `0054`).
25. **A screen reader can reach and name every part of the monitor**:
    - the timeline, with where it is in words;
    - Stop, the lock, the speed, the time and LIVE, as buttons (LIVE is the time's at live since 0.14
      item 4, and the time no button there);
    - each chart, and each of its rows;
    - a shared target as each thing it holds, the clock and heart rate with their values.
26. **Every text and symbol on the monitor meets WCAG's contrast minimum**: 4.5:1 for text, and 3:1
    for large text and icons.
27. **The monitor's indicators follow their source while it is open.** Its clock follows the
    device's 12- or 24-hour setting and time zone within a second of a change. A stop question
    opened from the notification is asked only of the recording running then, so one left
    unanswered does not greet the next.
28. **The monitor runs from left to right and writes its numbers in the digits 0 to 9, in its own
    font, in every language** (decision `0054`), as its traces do. Its dates leave out the marks a
    right-to-left language puts around their parts. The cog menu follows the device's language.
29. **Moving between screens is animated, and a back gesture shows the screen it goes back to**
    (decision `0055`), where a screen replaced the one before it at once and the gesture showed
    nothing until it ended. A screen opens and closes along Material 3's shared axis, and the screen
    gone back to takes a tap at once. Sliding in from the edge draws the screen away to show the one
    under it, and letting go early puts it back. From Main, the gesture is the operating system's,
    which leaves the app. The locked monitor takes no back gesture, and while selecting, Back only
    ends the selection. A question a screen asked closes with it. Where the device is set to remove
    animations, screens change at once and still follow the finger. Main comes back where it was
    scrolled to. Seen on an emulator (API 37) on 2026-12-05; not on a device. (From Main, Back moves
    the app to the back only where the home screen opened it, by its icon, and was the last to bring
    it to the front, by the icon or Recents; otherwise, as when a notice opened it or brought it back,
    Back closes the screen, which the next opening builds afresh, a recording running on. That is the
    operating system's own Back from Android 14 on, kept so that the gesture still shows the home
    screen (decision `0121`). Seen on emulators, API 36 and 37, and on the test phone, on
    2026-12-09.)
30. **The app shows the licences of the software it includes**: "Third-party licences", at the end
    of the display settings, opens the notices each release carries. They are packaged into the app
    from the same file, so the two cannot differ (decision `0015`). Seen on an emulator (API 37) on
    2026-12-05; not on a device. (Moved to the settings page by 0.14 item 23.)
31. **The picker goes on by itself once Bluetooth is allowed in Settings, and keeps its scan as the
    device is turned**, where it still asked for Bluetooth until Allow was tapped, and each turn
    started the scan again. Seen on an emulator (API 37) on 2026-12-05, and on the test phone on
    2026-12-08.
32. **Bluetooth that is off is asked to be turned on, and said while a recording waits for it**
    (decision `0061`). New recording, and Resume on Main or in a notice, show the operating system's
    request to turn Bluetooth on, and the recording starts whatever is answered; a resume the app
    makes by itself asks nothing. While the device's Bluetooth is off during a recording, whatever was
    received before, Main's card and the monitor say in amber "Waiting for the sensor: Bluetooth is
    off on this device, turn it on", the notification says "Waiting for the sensor", "Turn on
    Bluetooth to record", and the notice after 5 minutes "Bluetooth is off on this device. Turn it on,
    or stop the recording." The picker says Bluetooth is off, with Turn on Bluetooth, in place of its
    scan, and scans once it is on. Seen on an emulator (API 37) on 2026-12-05, and on the test phone
    on 2026-12-08 but for the request and the picker. (The notice comes after a minute, in place of 5
    minutes, since item 54.)
33. **A recording asked for just before the device is turned still starts once its question is
    answered**, whether the operating system was asking for a permission or to turn Bluetooth on, or
    the app about notifications, where the answer reached a screen that had forgotten what was asked
    and nothing started.
34. **Main's days follow the date**: "Today" and "Yesterday" are looked at again whenever the app
    comes back and as each day starts while Main shows, where they kept the day Main was first shown
    until something else changed the screen.
35. **A recording's page brought back after the operating system ended the app shows the
    recording**, reading the list first, rather than saying the recording is no longer on the device.
36. **Main with nothing listed, and the cards that ask for Bluetooth, scroll when taller than the
    screen**, as with a first run's warnings in landscape or at a large text size, so New recording
    stays reachable; where they fit, the card stands in the middle of the screen as before.
37. **The question before deleting one recording permanently names it**, by when it started, with
    its date, and how long it is, its length heard in words; one that cannot be read is called so,
    and several are counted.
38. **While selecting, a screen reader hears each recording's panel as one checkbox** that names the
    recording and says whether it is chosen, on Main and in the bin, where it heard an unnamed
    checkbox and then a row that did not say.
39. **The battery suggestion's Not now stays whole at a large text size**, going under the request
    where both do not fit on one line.
40. **Right after Stop, Main leaves the recording just stopped out of its list until it has been read
    again**, rather than showing it for a moment as stopped with no record of how.
41. **With under an hour's recording of space left, Main's warning says less than 1h**, not about 0s,
    and a screen reader hears its length in words.
42. **The last RR interval holds between beats more than a second apart.** The sensor sends a
    heart-rate record about once a second, so below 60 bpm some bring no interval. The top bar and the
    notification keep the last one until 5 s after it was reported, or until a heart-rate gap or a
    disconnection, where they showed a dash every few seconds. (Or until a record without skin
    contact since item 55.)
43. **A finished recording plays to a second past its last line**, so the waveforms, drawn a second
    behind the playhead, show the last second it holds. Its timeline and its length run to there.
    (Its timeline and its length stop at its last line, as Main's length does, since item 69.)
44. **The viewer's bar and the heart-rate and RR rows say how many lines of a recording could not be
    read**, since storage could leave one damaged. They say it beside the parts that could not be
    read, so a blank such a line leaves never passes for samples the sensor did not send. Each such
    line is logged with its file and where it is in it.
45. **While the sensor reports no skin contact, the heart rate and the last RR interval are
    dimmed**, on the monitor and on Main's card, as the heart-rate and RR rows dim such values. A
    finger on a stretch the rows leave out for that reason reads "no contact". (The heart rate and
    the last RR interval are a dash in place of dimmed since item 55.)
46. **While the running recording's monitor shows the past, it says so** (decision `0062`). A banner
    across the top of the chart reads REPLAY, the playhead's time of day and how far behind live it
    is, and goes live when tapped. The traces, their labels and the reading under a finger take their
    own colours, muted. The top bar shows the moment shown: its clock gives the recording's date and
    time at the playhead, with a history icon, and its connection is the playhead's. At live there is
    no banner, the traces keep their full colours and the clock is the device's. Live or not, the
    device's battery stands at the bar's end with the beep's warning, Stop and the lock, apart from
    the rest. The viewer has no banner and keeps its colours, and its clock always gives the moment
    shown. (This replaces in part 0.2 item 3, which left the connection and the clock at now; 0.3
    item 8, which put the device's battery beside its clock; and item 23's shared target of the
    device's clock and battery, which now have a target each. The banner reads only REPLAY and Go to
    live since item 57, and over an interruption the connection is "Interrupted", in grey, since item
    62. The banner is across the very top of the monitor, above the top bar, since 0.14 item 2.)
47. **The timeline breaks at every gap** (decision `0063`): between segments, across a part that
    could not be read, and across every dropout, one still under way included, each break at least
    3 dp wide so that a dropout of seconds in a night still shows. The second a finished recording
    plays on past its last line (item 43) is not a gap. A screen reader hears "in a gap" after where
    the knob is, when it is in one. Seen on an emulator (API 37) on 2026-12-05, and on the test phone
    on 2026-12-08. (A gap is a thin dim grey stretch of the line, in place of a break, since item 58;
    and a wait for a stream's first frame of over a minute is a gap too since item 59.)
48. **Scrubbing is finer as the finger moves up from the timeline** (decision `0063`), as in Apple's
    iPod app on the iPhone: within 50 dp of the line the knob is under the finger, and in each 50 dp
    band above it moves a half, a quarter and an eighth as far as the finger. While dragging, a tip
    above the finger says the speed in words and, below the finest, that sliding up makes it finer.
    Coming back down brings the knob back under the finger without a jump, so a drag still reaches
    the end, and a key or a screen reader moves the knob to where it says, whatever height a drag
    ended at. Seen on an emulator (API 37) on 2026-12-05, and tried on the test phone with the 0.13
    build.
49. **The gap count is the recording's dropouts** (decision `0064`), in place of the number of gap
    records in the segment being written. A dropout is the connection lost or a stream failed while
    recording. Streams that go out together count once, a dropout is counted as it begins, one still
    going on is included, and every segment of a resumed recording counts. Interruptions are not in
    it. The monitor's top bar, its tip ("Dropouts in this recording: 2"), the notification and Main's
    card call it "Dropouts". In the past, the monitor shows the recording's dropouts up to the
    playhead, in place of item 20's "a segment's own" for this count. The gap count named in 0.1
    item 4, 0.2 item 3, 0.3 items 8 and 9, 0.10 item 11 and item 23 is this count. (A wait for a
    stream's first frame of over a minute is a dropout too since item 59.)
50. **A recording says what its dropouts lost** (decision `0064`), in amber beside its interruptions,
    on Main's rows, the running recording's card, the bin and its page: "dropped out 2 times, 4h00m
    not recorded". Before, only interruptions were said (0.8 items 4 and 6, 0.10 item 10, 0.12
    item 4). The time runs from the last frame before the dropout to the first after it, streams out
    together counted once. Each file is read once in the background to count them, and the count is
    kept. Until then a row says nothing of them and the page says "Being counted". A file that cannot
    be read, including an earlier segment of the running recording, makes them "dropouts not known".
    (They include a wait for a stream's first frame of over a minute since item 59, and are counted
    again once for it.)
51. **An interruption lasts until the resumed segment's first frame**, or to its end if it received
    none, in place of until its header (0.8 item 4), so the time spent connecting to the sensor again
    is said as not recorded. (Replaced by item 59: an interruption ends at the resumed segment's start
    again, and the wait for its first frames counts as a dropout once it has lasted a minute.)
52. **Restoring a recording whose files in the bin cannot be listed fails and deletes nothing**, and
    a recordings folder that cannot be listed is said as data that cannot be read, never as no
    recordings.
53. **The beep's setting and the notice that a recording resumed say that its beep waits for the app
    to be opened**, on Android 17 and later (decision `0067`). The hint under Keep beeping in the
    background says that after a recording resumes by itself its beep stays silent until the app has
    been opened, and the notice "Recording resumed" says the same while the beep is on in the
    background too. Before Android 17 neither says it. Seen in tests on an API 37 emulator. (Replaced
    by item 56: neither says it.)
54. **The notice that a recording receives nothing comes after a minute** (decision `0071`), in
    place of item 1's 5 minutes: once nothing has been received for a minute since the recording
    started or resumed, or since its last frame, and again only after another minute with nothing.
    It is the same for every recording, not a setting. A recording started before the strap is put
    on is said if the strap takes more than a minute, and the notice goes once the first frame
    arrives, as before. (A minute without skin contact is said too since item 55, and a minute
    without any one stream since item 59.)
55. **While the sensor reports no skin contact, no heart rate, RR interval or beat is shown, and a
    minute of it is said** (decision `0072`). An H10 taken off its strap goes on sending while the app
    holds its connection, and what it reports as heart rate then is not the heart's: on the test phone
    on 2026-12-08 it climbed from 81 to 169 bpm in two minutes, and no notice came, since frames kept
    arriving. Whether there is contact goes by the latest heart-rate record, the only kind that
    carries it.
    - The monitor's top bar shows a dash for the heart rate and the last RR interval, and Main's card
      for the heart rate, with OFF beside the contact's icon, in place of item 45's dimmed numbers.
      The notification shows "— bpm", leaves the RR interval out and says "Contact OFF", with no
      heart rate in its icon or chip.
    - The beat beep and the heart's flash stop, and come back with the first beat after contact
      returns.
    - A minute without contact is said, heard, as a minute with nothing received is (items 1 and 54):
      "No skin contact since 18:17", "The sensor reports no skin contact. Put the strap on, electrodes
      moistened, or stop the recording." It goes once contact returns, or the recording ends. Of the
      two notices, the one whose cause began first is said, and it keeps its words until neither
      holds. (It is said again in other words as the streams missing change since item 65.)
    - In the running recording's past and in the viewer, the monitor follows the contact of the
      moment shown.

    A sensor that does not report contact shows its values as before. The heart-rate and RR rows
    still leave out values sent without contact by default (0.7 item 5), and the raw file keeps
    every value as delivered.
56. **The beep's setting and the notice that a recording resumed say nothing of the beep waiting
    for the app to be opened** (decision `0074`), in place of item 53, on every version. On the test
    phone the beep of a recording that resumed by itself played in the background before the app was
    opened, so the words were untrue there (item 16). The hint under Keep beeping in the background
    reads "Go on beeping when the app is not on screen, with the screen off too, until the recording
    stops. Uses more battery.", and the notice "Recording resumed" says why and when the recording
    stopped and that it resumed. Seen in tests on an API 37 emulator.
57. **The banner while the monitor shows the past says only REPLAY and Go to live** (decision
    `0076`), in place of item 46's moment and how far behind live, which the top bar's clock and the
    playback bar's time already give. A tap anywhere on it still goes live, and a screen reader hears
    "Replay". (The banner is across the very top, above the top bar, and Go to live a button showing
    LIVE, since 0.14 item 2.)
58. **A gap on the timeline is a thin dim grey stretch of its line** (decision `0077`), in place of
    item 47's break, which at the start or the end of the line read as the line ending there. The
    stretch is the grey of the line ahead of the knob, a third as thick, so it shows behind the knob
    by its grey and ahead of it by its thinness. Where the gaps are, and the 3 dp they are at least,
    are as item 47 has them.
59. **Dropouts and notices look at each stream** (decision `0078`):
    - A minute without any one stream, ECG, motion or heart rate, counted from its last frame or the
      segment's start, is said in the heard notice, naming it: "No ECG since 18:55", "Still recording
      motion and heart rate. Check the sensor, or stop the recording." With all three, it is item 1's
      notice that nothing is received. One notice is said at a time, the one whose cause began first,
      and it keeps its words until none holds (item 55). (It is said again in other words as the
      streams missing change since item 65.)
    - While it lasts, the monitor at live says it across its chart, Main's card on its line of what
      the recording lost and the notification on its second line before its readings, each in the
      notice's words: "No ECG since 18:55", or "Nothing recorded since 18:55" for all three. Not while
      they say that the recording waits for its sensor or that Bluetooth is off, in place of the readings.
    - The wait for a stream's first frame in a segment, after Start or a resume, is a dropout of that
      stream from the segment's start once it has lasted a minute: counted then, though nothing may
      have been written since, on the monitor, the notification and Main's card, said with what it
      lost on Main's rows, the bin and the recording's page, and drawn on the timeline. A shorter
      wait counts for nothing. Streams waited for together are one dropout, as streams lost together
      are, so a sensor asleep for two minutes after Start is one dropout of two minutes, and ECG that
      never comes while heart rate does is one dropout of ECG, to the segment's end.
    - An interruption ends at the resumed segment's start again, in place of item 51, so a resume's
      wait counts as a start's does.
    - A silence that ends by itself is not counted as not recorded, nor drawn on the timeline; a
      minute of it is still said, since the notice goes by frames.
    - The screens keep the words "Dropouts" and "dropped out 2 times". Every finished segment's
      dropouts are counted again once, by these rules.

    The monitor in the past and the viewer show a missing stream by the count and the timeline only.
60. **Every duration is written in its three largest units**, in place of 0.9 item 11's two:
    "2h15m08s", "1d02h15m", "1m05s", "39s", and below a second "0.4s" as before. Units at the end are
    left out when zero, as "2h15m" and "1h", and a zero between two units is kept, as "1h00m08s". The
    running recording's length on Main's card, and what a dropout under way has lost there, which count
    up as they are watched, keep the zeros at their end too, "2h15m00s", so they do not shorten for a
    second at each whole minute. A screen reader hears each unit that is not zero: "2 hours 15 minutes
    8 seconds".
61. **The recording's notification says how long the recording has run** (decision `0085`), in its
    second line, after the space running out and a stream missing and before the dropouts: "2h15m08s ·
    Dropouts 2 · Battery 90% · Contact OK". It counts from the start of the recording's first segment,
    as Main's card does. While the device's screen is on it is to the second, its zeros kept as on Main's
    card; while the screen is off it is in whole minutes, "2h15m", and absent in the first minute, so the
    notification is posted at most once a minute then. The words a lock screen that hides the heart rate
    shows (item 2) follow the same rule: "Recording for 2h15m08s" with the screen on, "Recording for
    2h15m" with it off. It is not said while the notification says that the recording waits for its
    sensor or that Bluetooth is off. Written by the app, not the platform's chronometer, which One UI drew
    against the title. Seen in tests on an API 37 emulator.
62. **Over an interruption the monitor says so** (decision `0086`). While the moment shown, in the
    running recording's past or in the viewer, lies between one segment's last line and the start of the
    segment that continues it, the top bar's connection is "Interrupted", in its tip and to a screen
    reader, its icon the struck-through Bluetooth of Disconnected in grey rather than red, where it showed
    the earlier segment's last state; and the reading under a held finger says "interruption" with the
    time, on the waveform rows, which gave only the time, and on the heart-rate and RR rows, which said
    "gap". Between two segments of which the later does not continue the earlier, as either side of one
    that could not be read, is shown as before, and so is the stretch after a segment that stops being
    readable part-way, which holds recorded data that could not be read before the interruption.
63. **A stream that goes missing while the sensor is connected is got back by connecting the sensor
    again** (decision `0080`), in place of item 8's starting it again on the same connection, and of
    starting again on the same connection a stream that fails. A stream that fails or ends, or stays
    silent for 20 s while another delivers, is written as failed, and after a pause the sensor is
    disconnected, before any stream is ended, and connected again, which starts every stream; a stream
    is never started twice on one connection. The pause is 5 s, then twice the last each time, up to 10
    minutes, and 5 s again for a stream that goes missing a minute or more into a connection, as for ECG
    and motion found unavailable (item 5). A silent stream that delivers again during the pause keeps
    the connection. The missing stream and the disconnection that follows are one dropout. Tested
    against the SDK's own connection handling and with the fake sensor; not yet seen on a phone.
    (The pauses stop growing at a minute since item 70.)
64. **A recording that a failed write or sync ended is said the same way everywhere, and waits for
    space before it can be resumed** (decision `0081`). It is still offered and never resumes by itself
    (item 13), since a full device would fill again at once.
    - Where a full device kept its `end` record out of the file too, the app keeps why it ended it, so
      the recording's row, the bin and its page say "Stopped unexpectedly (an error)", as the offer and
      the notice do, where the row said "cause unknown".
    - While the device holds less than about an hour of recording, as Main's warning says "less than
      1h", the offer says "This device is too full to resume it. Free up space first." and its Resume
      is unavailable, saying so when tapped. The notice's Resume opens Main and leaves the notice, where
      it dismissed it.
    - Where the device is too full even to note how the recording ended, Main's card that the last
      recording could not be checked says to free up space, and Main looks again on coming back from
      freeing it.
    - Main looks at the space again each time it comes back to the front, so space freed in another
      app lets Resume be used, where it stayed unavailable as too full, and the card that the last
      recording could not be checked looks for it again then too. A tap on Resume looks at the space
      again before it resumes, so one shown available before Main's first look answers waits for space
      too (decision `0099`). Seen in tests on the JVM and on an API 37 emulator.

    Tested with the fake sensor, whose test makes every write of the raw file fail, and on the JVM; a
    write was never made to fail during a real recording.
65. **The notice of missing streams is said again in other words as they change** (decision `0095`),
    in place of items 55's and 59's notice, which kept its words until no cause held and could go on
    saying that a stream lost since was still recorded. Nothing received counts as every stream
    missing, and no skin contact as none.
    - A stream gone as well is heard: "No ECG or heart rate since 18:57" where it said "No ECG since
      18:55", or that a stream is missing where it said no skin contact. A notice the user swiped away
      comes back for it.
    - A stream back is said silently, and only while the notice still shows: "No ECG since 18:55" where
      it named heart rate too, or "No motion or heart rate since 18:55" where nothing was received.
    - Whether the sensor is connected, and whether Bluetooth is on, keep the words the notice was
      posted with, as before.

    Seen in tests on the JVM and on an API 37 emulator.
66. **A stop is said once** where the watchdog and the operating system starting the app's service
    again (item 12) could both find it, minutes apart, and each said it, heard each time: whichever
    finds it first says it, and the other says nothing of it. When the service started again then
    resumes a stop the watchdog has said, "Recording resumed" is said, as the watchdog's own resumes
    are, where the notice that it stopped went without a word. Seen in tests on the JVM and on an API
    37 emulator.
67. **The viewer beeps, and the running recording's beep waits while a past is in front** (decision
    `0096`), in place of 0.8 item 11's viewer without a beep and item 22's past heard in the background.
    - The viewer of a finished recording beeps as the running recording's past does: at the beats it
      plays, up to 2×, silent while paused or faster, by the same setting and volume, whose speaker and
      slider its playback bar now has, as the volume keys set it while it shows. Never in the
      background.
    - While the viewer, or the running recording's monitor in REPLAY, is in front, playing or paused,
      at any speed, the running recording's beep is silent. It comes back on going live or on leaving
      that screen, by its own rules: on its monitor, or anywhere with the beep set to go on in the
      background.
    - The running recording's past is no longer played behind Main or in the background for the beep,
      so nothing is read for the monitor while it is not on screen.
    - The beep's warning that it cannot play shows on the viewer too.

    Seen in tests on the JVM and on an API 37 emulator; not yet heard on a device.
68. **The recording's notification has Mute beep or Unmute beep beside Stop** (decision `0097`):
    Mute beep while the beep is on and Unmute beep while it is off, each setting the beep as its label
    says, as the monitor's speaker does, at once and without opening the app; unmuting a volume left
    near nothing brings it back to full. The label follows within a moment of the beep being set, from
    the notification or the monitor, and the notification is posted again without a sound. It stays a
    Live Update: on an API 37 emulator it was promoted with both actions. Unmuted from the notification
    with the beep not set to go on in the background, the beep is heard only once a monitor or the
    viewer is on screen, as when unmuted there. Seen in tests on the JVM and on an API 37 emulator; not
    yet on the test phone.
69. **A finished recording's length in the viewer counts to its last line, as Main's does**, in place
    of item 43's a second past it, where the viewer said a second more than the recording's row and page.
    The playback bar's line ends at the last line, and neither the playhead's time nor the length under
    it, written or heard, passes the recording's length. It still plays a second past its last line, so
    the waveforms show the last second it holds: for that second the knob stays at the line's end and
    the time at the length, and the line's very end, dragged or set by a screen reader, goes to where
    playing ends.
70. **The pause before connecting the sensor again for a missing stream grows to a minute at most**
    (decision `0098`), in place of item 63's 10 minutes: 5, 10, 20 and 40 s, then a minute each time.
    A stream that can come back is back within a minute of when it could; one that fails on every
    connection costs the others a few seconds a minute.
73. **Each segment's raw file names the device's time zone and the build that wrote it** (raw schema
    3.0, decisions `0079`, `0103` and `0104`). Its header holds the id of the zone the device was in
    when the segment started, such as `Asia/Bangkok`, and the commit the app was built from, with
    whether the tree it was built from had changes not committed; a build made outside a git checkout
    names no commit. Every time in the file stays UTC, the screens keep showing times in the device's
    current zone, and a change of zone during a segment is not recorded. A segment written by a build
    made between two releases no longer passes for the earlier release's. Seen in tests on the JVM and
    on an API 37 emulator with the fake sensor; not yet on the test phone.
74. **A dropout is written as a `dropout` record** (raw schema 3.0, decision `0079`), the screens' word,
    in place of the `gap` record and the `end` record's `open_gaps`, whose fields it keeps. Recordings
    made before keep their files as they are and are read as before. Seen in tests on the JVM, against
    the reference recordings of every schema, and on an API 37 emulator with the fake sensor. (No
    dropout is written at all since item 99, in schema 4.0.)
76. **Under and between beeps the beat beep plays a faint 50 Hz hum rather than digital silence, and
    the slider lowers the tone itself** (decision `0106`), so that a beep lowered by the slider sounds
    even (0.12 item 12). The hum is a sine at -60 dBFS, a peak of 33 steps of 16-bit full scale, at the
    same level at every setting of the slider, and runs on unbroken across beeps. Over it, files of the
    beep lowered by 20 and 30 dB were heard even on the test phone, where over silence, or over a
    constant of two steps, they were uneven; alone, at full media volume, it was not heard. The slider
    lowers the tone's samples by its value squared, in place of the track's gain, which would have
    lowered the hum too. The beep itself is as loud as before, at the same moment. Seen in tests on the
    JVM, and heard even, the hum unheard, through the test phone's speaker on 2026-12-10.
77. **A waveform's automatic gain follows from the samples received by the moment shown alone**
    (decision `0107`), in place of 0.1 item 2's last few seconds as the screen watched them: it steps
    down at once, and up only once a larger step has fitted the last 8 s as they stood at each of the
    last 8 seconds, by the sensor's clock, and no further than the standard step until a trace has
    that long behind it. A moment is drawn at the same gain at live, played back at any speed and
    jumped or dragged to (played on alone since item 86, where landing on it fits the screen), in rows
    of the same height, and a gap no longer changes it, where at live the
    test phone drew one again at twice the gain 7 s into it. Played back, a segment's waveforms start
    afresh at its start (decision `0114`), as at live, where the monitor reads only the running
    segment's file: the earlier segment's last seconds, which the sensor's clock running on across a
    short interruption had kept, are no longer drawn beside the next segment's nor judged with them,
    which for up to 16 s made the gain played back another than live's. Seen in tests on the JVM; not
    yet on the test phone.
78. **An RR scale end of five digits is written smaller to fit the room kept for the scale**, as item
    24's ends shrink in a row too low for both, in place of standing one digit into the trace. It takes
    an automatic range of 10,000 ms or more, as when the values fitted were sent without skin contact;
    ends of four digits or fewer are as before, and the trace keeps its width. Seen in tests on the JVM.
79. **Smaller gaps in resuming are closed**, each found by reading the code and seen first in a test on
    an API 37 emulator:
    - **A recording in which nothing was recorded is not offered on its way to the bin**: it was let go
      for the offer to resume just before it was moved there, so a look at that moment could offer it.
    - **A process killed while a recording starts or resumes, before its file holds its first line,
      leaves the recording before it offered** (decision `0111`), as a start that cannot make its file
      does. Nothing was offered, or, with the file made and still empty, that empty file was. Where it was
      that recording's resume, the capture service the operating system creates again, or the watchdog,
      says that it could not be resumed, with Resume, where it said nothing if that recording's stop had
      been said, as though it had resumed, and otherwise said that stop again as though new; and where a
      restart of the device or of its system process cut the resume short, which takes both, the
      broadcast after the restart says it, where it said nothing.
    - **A resume that cannot make its file is said as not resumed**: "It could not be resumed. Open the
      app to resume it.", with Resume, as a resume refused at its start is said, where the notice gave
      the earlier stop's why and when again.
    - **A stop said as the app ended the recording itself, after an error or with its service stopped,
      is not said again** by a start that finds the service gone: the one the app sends on coming on
      screen (item 16), or the operating system creating it again. Each said it again, heard, as item 66
      had the watchdog and the service do before.
    - **A stop remembered by 0.12 or earlier is not said again by the broadcast that comes as the app is
      opened after a force-stop**, once the app has found it: the offer says it then. It was taken for a
      stop new to the start-up, and said, heard, beside the offer.

    On a device too full to save the app's preferences, a stop from before a restart can still be said
    again each time the app is opened after a force-stop (`docs/wont-fix.md`).
82. **Resume in the notice that a recording stopped resumes it** (0.12 item 7). From 0.12 the app
    let go of the tap before looking for the recording again, and the screen's update that letting go
    caused cancelled the look under way: on an API 37 emulator, Resume opened Main with the offer still
    there and nothing recording. The tap is let go once it has been acted on, so an activity recreated
    meanwhile, as when the device is turned, acts on it instead. Seen in tests on an API 37 emulator
    with the fake sensor; not yet on the test phone. (A tap the app is closed on before acting, as by
    Back on Main, which closes the app the notice opened (decision `0121`), goes with it, where the app
    opened again later resumed the recording with no new tap; so does one taken by a screen the
    operating system then took down and put back, once the screen put back is closed.)
83. **The beat beep moves onto a new track when the app comes on screen, if its track was opened with the
    app off screen** (decision `0110`), once, so that a recording resumed by itself after a
    restart beeps in the background once the app has been opened, as item 16 has it after an update. On
    Google's API 37.0 emulator image the track opened in the background stayed silenced after a restart
    even with the app on screen. The app cannot tell whether it is silenced, so it moves either way: the
    new track is already playing the hum, the beep moves at a moment between beeps, the hum runs on
    unbroken on each track, and the old track plays out what it holds before it is released. The API 37.2
    image and the test phone never silenced the beep, the app holding Bluetooth
    (`docs/observations/the-beep-in-the-background-on-android-17.md`). Seen on an API 37.0 emulator, the
    new track unsilenced with no underrun, and in tests on the JVM.
84. **A waveform's gain goes up in steps of about √2** (decision `0117`), in place of 0.1 item 2's
    steps, which doubled: ECG ×0.25, ×0.35, ×0.5, ×0.71, ×1, ×1.4, ×2, ×2.8 and ×4 of 10 mm/mV, and
    the accelerometer 1.25, 1.8, 2.5, 3.5, 5, 7.1, 10, 14, 20, 28 and 40 mm/g, for automatic gain and
    the cog menu's fixed gain alike. In a short row, as on a phone held sideways with four rows, a
    trace one step too big for it now drops to about 70 % rather than half, so it seldom fills under
    half its row. A fixed gain kept by an earlier version keeps its gain, even one kept by an earlier
    version installed over this one with its data kept, once this one is installed again (decision
    `0128`). Seen in tests on the JVM, and on an API 37 emulator held sideways with four rows, with the
    fake sensor; not yet on the test phone.
85. **A fixed gain's band follows the trace, unless its baseline is set at zero** (decision `0117`),
    in place of a fixed gain's band always having its middle at zero. Beside a waveform's fixed gain,
    the cog menu sets its baseline: Follows trace, the default, moves the band as an automatic gain
    does, only once the trace has drifted past a tenth of its row, at the step set; At zero keeps the
    band's middle at zero, as before. An accelerometer axis carrying gravity now stays on its row at a
    fixed gain. An automatic gain always follows the trace, so the choice is greyed while the gain is
    automatic and says so when tapped. A trace kept by an earlier version with a fixed gain follows the
    trace until set at zero. Seen in tests on the JVM, and on an API 37 emulator with the fake sensor,
    whose X axis reads about -1 g: at 7.1 mm/g, following, it stays mid-row; at zero it lies along the
    row's edge; not yet on the test phone.
86. **Whenever the view's content is replaced all at once, every automatic scale fits what the screen
    shows; otherwise it follows its own rule from the scale it has** (decision `0118`), in place of
    item 77's same gain at a moment landed on as at live. The content is replaced all at once when a
    drag is let go, on a jump or a tap on the timeline, on going back to live, as a finished recording
    opens, and as the monitor opens or the app comes back to the front; not when playing on from a
    pause, when a recording resumed at live starts its next segment, whose trace starts empty, nor
    when playing faster than live catches up with it. A waveform's automatic gain then fits everything
    its row shows, nothing set aside, in 80 % of the row with the band about its middle, so a tall
    stretch at the left of the sweep is no longer clipped; from there it steps down at once and up
    only once a larger step has fitted for 8 s. While the timeline is dragged the gain stays as it is,
    and the band follows the trace. Heart-rate and RR rows let go of the scale they held and fit
    exactly the values in view. After a gap of more than 8 s at live, the gain carries on from the one
    it had, where item 77 drew it no larger than the standard step until 8 s of trace had come. A drag
    reads 9 s at least, where it read 17. Seen in tests on the JVM, and after a jump back and going
    back to live on an API 37 emulator with the fake sensor; not yet on the test phone.
87. **The capture service follows a recording and ends a segment off the main thread** (decision
    `0119`), the thread it shares with the screens. While a screen holds the main thread up, as a frozen
    one does, Main's card, the beep and the notification go on following the recording, where they
    stood still until the screen let go. When the operating system destroys the service mid-segment,
    the screens wait for the segment's ending half a second at most, where they froze for as long as the
    sensor took to disconnect and more: 2.4 to 4.1 s for a disconnect of 2 s on a constrained emulator.
    A recording started while that ending is under way still waits for it, and if the operating system
    destroys the service again before it starts, Main says "the operating system stopped the app's
    service before it could start". Seen in tests on an API 37 emulator with one core and about
    2 GB, under CPU and storage load, with the fake sensor; not yet on the test phone.
90. **A restart of only Android's system process is not blamed on battery optimisation** (decision
    `0120`), as a restart of the device is not (item 3). The suggestion to run unrestricted (0.11 item
    5) and the offer's line about battery optimisation tell a start-up by Android's count of them, as
    resuming does (item 9), where they told it by the device's uptime, which such a restart leaves
    running on, so that after one Main said that battery optimisation may have stopped the app. The app
    keeps the count for each segment as it starts and as its stop is noted, apart from the recording's
    files, until nothing will ask for it. A stop in a segment started before this item is told by the
    uptime, as before. Seen on an API 37 emulator after a restart of only the system process made with
    `am hang --allow-restart`, where a build with the uptime's rule made the suggestion and this one did
    not, and in tests on the JVM; not yet on the test phone.
91. **A stop noticed before a later restart of the device is still followed by the suggestion to run
    unrestricted** (decision `0120`), where the device's uptime took it for that restart's and nothing
    was suggested. Seen in tests on the JVM; not yet on a device.
93. **The monitor reads on a thread of its own, so on a slow device it opens and plays back sooner**
    (decision `0122`). Each line read was taken in on the thread that draws the screen, between its
    frames, and a copy of all the waveform kept made for it; where a frame takes long, as on a device
    of one slow core, that paced the reading to the frames. Now the monitor reads, takes its lines in
    and copies what it shows on a thread of its own, at the drawing thread's priority, and the past
    played back is copied at most once a frame, where at 8× it was copied at every line. On an API 37
    emulator of one core and about 2 GB, with the fake sensor, opening the monitor nearly 2 minutes
    into a recording showed the whole sweep after 9 s, where it took 47 to 49 s, and played back at 8×
    the past moved on screen 11 to 15 times a second, where it stood still; and the sensor's frames
    were stamped and written to the file sooner than before, and about as soon as with only Main on
    screen. What is shown is unchanged, but that the past played back can be a sixtieth of a second
    behind the playhead, which the sweep, drawn a second behind its newest sample, does not show. Not
    yet on the test phone.
95. **The recording's notification keeps its status-bar icon and its place on the lock screen where
    silent notifications are hidden** (decision `0105`). It is posted on a new channel,
    still named "Recording", of default importance but with no sound and no vibration, in place of
    item 4's silent one, which is deleted; whatever the user set on that one is not carried over. It
    still never sounds, vibrates or pops up, and the app's notices, such as that nothing is received,
    are still heard while it shows. On Android 16 before QPR2 it is drawn filled
    with a color, which keeps Android 16 from grouping the notices with it and silencing them. Before
    Android 16 QPR2 each of the app's notifications is posted in a group of its own (decision `0131`),
    so that the status bar keeps the heart beside the notices' icons while a notice shows, where on
    Android 14 and 15 it showed the notices' icon in place of the heart, and on Android 13 a heart whose
    number no longer changed. Seen on emulators (API 33 to 37) and on the test phone on 2026-12-09, and
    the groups on emulators (API 33 to 37) on 2026-12-10.
96. **The app's notices pop up, with a sound of their own** (decision `0123`). Every notice
    but the recording's own notification (that a recording stopped, could not be resumed or was
    resumed, that nothing is received, that the sensor reports no skin contact, or that streams are
    missing) goes on a new channel of high importance, still named "Recording stopped", with a short
    chime of the app's own in place of the device's notification sound. While the screen is on, locked or not,
    a notice pops up at the top of it as well as sounding; with the screen off it sounds and waits on
    the lock screen, as before, without lighting the screen; and Do Not Disturb still holds back its
    sound and its pop-up. The chime and the pop-up are the channel's defaults, which the user can
    change in the system's settings. The channel the notices were on is deleted once none of them
    shows on it, and whatever the user set on it is not carried over. For a while after the device
    starts, Android 17 holds back the sound and the pop-up of a notice, on this channel as on the one
    before. On Android 16's first release a notice posted while another shows is heard, where it was
    silent, as each notice is posted in a group of its own (decision `0131`, item 95). Seen on emulators
    (API 33 to 37) on 2026-12-09 and 2026-12-10, and on the test phone on 2026-12-10.
97. **The launcher icon is one ECG beat being written, ending at the live mark** (decision `0124`),
    in place of the placeholder since 0.10, a j drawn as a heartbeat. On black, a green line comes in
    from beyond the icon's left edge, draws one beat, its P wave, QRS and T wave, and ends at the red
    live mark, the pen at now. A themed launcher draws it in the theme's colours from a layer of its
    own, the same trace and mark in one colour, where the placeholder's themed layer was its
    foreground. The template's bitmap icons, packaged but never drawn, are gone. Seen on an API 37
    emulator's Pixel Launcher in colour and themed, light and dark, cut as a circle, a square and a
    4-sided cookie; not yet on the test phone.
98. **Frames the sensor lost while it stayed connected are a dropout** (decision `0126`), in place of
    item 49's dropouts lost only to the connection or a stream failing. The ECG and accelerometer
    streams sometimes lose whole frames while connected, with nothing in the file to say so; the app
    finds each such hole from the frame after it, whose samples the SDK spread back over it. Holes in
    either stream within 2 s of one another, or whose frames after them came within 2 s of each other,
    count as one dropout, its time, from the first hole's start to the last one's end, in "not
    recorded" (item 50) and drawn on the timeline. No dropout's time is counted twice where it meets
    the one before. The monitor draws the frame after a hole as its samples were taken, contiguous up
    to its own timestamp, and the hole as a break, where it drew that frame's samples stretched back
    across the hole. Capture writes nothing new, so recordings already made count them too, each
    counted again once. In the recordings kept, one dropout of 3.6 s on 28 November, one of 24.0 s on
    1 December, and eight on 30 November, 198 s in all, where none was counted. Seen in tests on the
    JVM, on a part of a real recording, and counted over every recording kept; not yet on the test
    phone.
99. **A dropout is no longer written; the app finds every dropout from the file's events and frames**
    (raw schema 4.0, decision `0127`), in place of item 74's `dropout` record and the `end` record's
    `open_dropouts`. The disconnections, stream failures and frames capture writes are as before, and
    say where each dropout was, as item 98's frames lost while connected already did. One part of the
    app finds every dropout from them, in recordings of every schema, passing over the records older
    ones hold, which said the same in every recording kept: the count on the monitor, in the
    notification and on Main's card, the time not recorded, the timeline, and the gaps the monitor
    draws in the waveforms and the heart-rate rows are as before. Each recording's dropouts are counted
    again once. `docs/raw-format.md` gives the rules. Seen in tests on the JVM, over every reference
    recording, and on an emulator with the fake sensor; not yet on the test phone.
100. **After every dropout the monitor places each waveform by the frames that came since**
     (decision `0130`), where it went on placing them by the delays measured before the dropout unless
     the sensor's times went back. A sensor that shut down during a dropout, having been on for less time
     than it then took to send again, starts its clock again later than it had got to, and was drawn
     with the sweep's cursor over a second ahead of the newest sample, the newest stretch short of it as
     if not yet received, for up to 30 s. The samples before the dropout stay drawn, as before. After a
     dropout the sensor stayed on through, the cursor can run a little further behind the newest sample
     for a while, as at a recording's start. Seen in tests on the JVM and on an emulator with the fake
     sensor; not yet on the test phone.

## 0.14: the next version

The current scope.

1. **Every date is the device's short form, with the weekday where it names a day** (decision
   `0132`): the date the monitor's clock already writes, Android's short form for the user's language
   and region, in place of the medium form ("28 Nov 2026") and Main's headings' full form. Main's day
   headings and the fast scroller's bubble read "Today", "Yesterday", or the day, "Tue, 08/12/2026";
   the viewer's bar, and a recording's page for when it started and its last moment, give the day and
   the time, "Sat, 28/11/2026 22:11"; the bin, the dialog before deleting permanently, the offer to
   resume, the suggestion after a stop and the notification of a stop give a date without a weekday,
   being moments, "28/11/2026 23:50" and "on 28/11/2026 at 23:50". The weekday and the date are put
   together as the language puts them: "Sat, 11/28/26" in US English, "เสาร์ 28/11/26" in Thai. A date,
   a day and a time are each one word, never broken inside and never cut: a line breaks between a date
   and its time or not at all, and where a window is too narrow for one of them whole, it is drawn
   smaller just enough to fit. A recording's page is named in Material's medium flexible top app bar,
   its day and time on a row of their own under Back and the page's actions, on two lines at most; its
   facts all go under their labels where a word of any of them does not fit whole beside its label; a
   recording's row puts the bin's buttons, or Main's ⋮, under it where beside them its date, times or
   length do not fit whole; and the monitor's top bar gives its clock a row of its own where beside the
   device's battery it would be squeezed. Seen in tests on an emulator; not yet on the test phone.
2. **A steel-blue bar across the very top says the past is shown** (decision `0133`): the viewer's
   bar, as before, and the running recording's REPLAY banner, which moves there from between the top
   bar and the chart, keeping its height, its colour and its tap anywhere that goes live. The banner
   says REPLAY after the history icon, which the top bar's clock shows in the past, and Go to live is a
   tonal button with the red live mark, LIVE, and a skip-to-end icon; a screen reader still hears the
   banner as one button, "Replay", that goes to live. The viewer's bar has Back, Android's back arrow,
   an icon button drawn as a top app bar's navigation icon, in its colour, as far from the bar's start
   and from what follows it as on a top app bar; then PLAYBACK, as REPLAY is written, after a filled page
   icon; then the day and time
   the recording started, "Sat, 28/11/2026 22:11", which break between the day and the time where they
   do not fit on one line, the time under the day, and go under PLAYBACK where even the day does not
   fit after it. "Viewing" goes. A screen reader hears "Playback" and the day and time in words. The
   monitor's three states are named live, replay and playback (`AGENTS.md`). Seen in tests and
   screenshots on an emulator; not yet on the test phone.
3. **The monitor can use the space around the camera** (decision `0134`). The cog menu's setting is
   now "Use the space around the camera", with the hint "The monitor fills the screen to every edge.
   Waveforms and graphs may pass behind the camera." On, the monitor and the viewer reach every edge of
   the screen, their top included, where the hidden status bar leaves the strip the camera sits in:
   held upright, the bar at the top, the top bar at live or the steel-blue bar in the past, goes either
   side of the camera, or starts past it where it is in a corner, wherever its parts fit there, and
   below it otherwise; on its side, the bars keep in from a side the camera overlaps, as before, and the
   traces pass behind it either way. No text, number or target is ever under the camera. On a waterfall
   screen, curved at its edges, the bars and what is written across the chart keep in from the curved
   sides and the chart's labels move clear of them, while the traces reach into them; on its side, the
   bar at the top starts below the curved top. Off, its default, the monitor keeps clear of the camera
   and its strip as before. Seen on an emulator shaped as the test phone, and in tests on an emulator
   with Android's emulated punch hole and waterfall screen; not yet on the test phone.
4. **The playback bar has no LIVE button** (decision `0133`). Going live from the past is the REPLAY
   banner's, or a drag of the timeline to its very end, which goes live whatever the monitor's
   once-a-second clock says. At live the playhead's time, above how long the recording has run, is the red live mark and LIVE,
   and takes no tap; in the past it is the time, and a tap switches it between behind live and from
   the start, as before. Where the controls take two rows, as on a phone held upright, the time
   stands at the end of the upper row, its digits ending over the cog's icon and under the
   timeline's live end, the transport at the row's start; on one row it stays beside the transport;
   and where the transport and the time do not fit side by side, as in a window 229 dp wide, the time
   takes a row of its own above the transport, still at the end (item 5). The rows, and where the
   steel-blue bar's parts go, follow the window's width alone, on a phone, a foldable's screens, a
   tablet, in split screen or in a window of any size. A screen reader hears it at live as "Live, in a
   recording of" its length. Seen in tests and screenshots on an emulator;
   not yet on the test phone.
5. **An identifier, an address, a timecode, or a number with its unit never breaks, and no title is cut
   short** (decision `0135`). Where one does not fit, what is around it gives way: the monitor's top bar
   puts the sensor on a row of its own, under Stop and the lock, where its id does not fit beside them,
   taking five rows in the narrowest windows, and six where the clock has a row of its own as well (item
   1); the playback bar gives its time a row of its own where it does not fit beside the transport (item
   4); Main's card for the running recording wraps its readings onto another line; a size keeps its number
   and its unit together, "249 kB"; and a recording's page puts every fact's value under its label,
   across the panel, where a word, a length or an address in any of them does not fit beside it, as it
   does for a date or a time (item 1). Each top bar but a recording page's (item 1) keeps one line, and
   every top bar its title whole, with a shorter title where the whole one does not fit, heard as the
   whole one: the count alone while selecting several, "1", and "Licences" for "Third-party licences".
   Main's version and "by benwrk" stand beside its title only where they fit whole. Seen in tests and
   screenshots on an emulator; not yet on the test phone.
6. **A Stop asked while the operating system's stop of a recording is still ending no longer ends a
   recording resumed after it**, where the resumed recording was ended as soon as it began and said
   to have been stopped by the operating system. Tapping Stop while that ending was under way, then
   Resume on the notice that the recording stopped before the ending was over, had both wait for it;
   the Stop, finding nothing running, stopped the service, and the resume began its segment in it.
   The Stop now stops the service only if nothing has been asked of it since. Seen in a test on an
   API 37 emulator with the fake sensor; not yet on the test phone.
7. **A start the operating system stops before it began no longer holds the screens for half a
   second** (decision `0119`). A start that came while the operating system's stop of a recording was
   still ending waits for that ending; destroyed meanwhile, its service has no segment to end, but it
   waited for one on the thread the screens draw on, as 0.13 item 87 has a destroyed service wait, and
   that wait could only run out: 501 ms on an emulator. It now does not wait. Seen in a test on an
   API 37 emulator with the fake sensor; not yet on the test phone.
8. **A window with room for two panes shows a recording's page beside Main's list** (decision `0136`):
   one at least 840 dp wide and 480 dp high, as a foldable's inner screen on its side, the Fold 8 Ultra's
   either way up, a tablet either way up or a large desktop window, by the window's size alone, never the
   device. The two panes fill the window: Main's list, 412 dp wide, at its start, and the page's pane the
   rest, the page at most 640 dp wide in its middle. A row's tap opens the recording in the monitor, over
   the whole window, as on a phone, and also puts its page beside the list, in place of any there, so Back
   from the monitor comes back to the list with that recording's details beside it. Details on a row puts
   its page beside the list without opening the monitor. The row whose page shows is edged in steel blue,
   and a screen reader hears it as selected. The page has no Back arrow; Back closes it, as moving its
   recording to the bin does, on the page, from its row or among those selected. Until one is chosen the
   pane says "A recording's details show here when you open it, or choose Details in the menu at the end
   of its row." Narrowed to one pane, the page covers the window, as Details always did. In such a window
   the bin, the picker and the licences keep to 640 dp in the middle. A phone, upright or on its side, and
   a foldable's inner screen upright are as before. Seen in tests and screenshots on an emulator; not yet
   on a large screen. (Every page in any window wider than 640 dp by item 37.)
9. **The monitor's text is larger in a large window** (decision `0136`): one at least 1200 dp wide and
   900 dp high, as a tablet either way up or a large desktop window. Its labels, numbers, scales and bars'
   words are 1.3 times the size the device's text size gives them, to Android's largest, 200%, and never
   smaller than the device's; the waveforms stay to scale, and the monitor's layout is as before. Text is
   the same size on every screen while the chart grows with the screen, so on a tablet the labels and
   numbers were a phone's beside a chart several times taller. Seen in tests and screenshots on an
   emulator; not yet on a large screen.
10. **In a window too short for the whole monitor, the ECG keeps a row and the rest gives way in turn**
    (decision `0137`). Every row of the chart is at least 48 dp tall. Where the chart has less for each
    row, its traces give way: heart rate and RR first, whose latest values the top bar gives, then the
    accelerometer's, then a second ECG, each from the bottom of the chart up; then the ECG folds onto
    fewer rows, down to one. They are only left out, not changed in the cog menu, and come back as the
    window grows. Where even one row of 48 dp is more than the bars leave, the top bar keeps only the
    sensor and its connection, heart rate, a warning, and Stop and the lock, wherever that makes it
    lower; and where even that is not enough, as in the smallest window Android allows, the chart keeps
    its 48 dp and the monitor scrolls, so that every control can be reached. Nothing scrolls otherwise.
    A heart-rate or RR row's label ends where its scale's ends begin, which it ran over in a window
    229 dp wide at a text size of 2.0; and a row's label too long for its row even at its smallest
    stands as a shorter one, heard as the whole: the ECG's without its gain as a multiple, which its
    mm/mV gives, then without "auto", and the accelerometer's without "auto". The rows are planned from
    the height the window leaves the chart, never from the device; on a phone, upright or on its side,
    nothing changes. Seen in tests and screenshots on an emulator; not yet on the test phone.
11. **Where the window's height is compact, a page's top bar scrolls away with its content** (decision
    `0137`): under 480 dp tall, as a phone held on its side or a window wide and short, the top bars of
    Main, the bin, the licences and the picker go as the content is pulled up and come back as soon as
    it is pulled down, wherever it is, in the same colour. While selecting, the bar stays, and where it
    was away as selecting starts, it comes back as the list moves on by as much, so nothing under the
    finger moves. A recording's page keeps its bar, and taller windows keep every bar as before. (A
    recording's page's bar collapses by item 37.)
    Seen in screenshots on an emulator; not yet on the test phone.
12. **The recording's notification and its notices that nothing is received go on after a failure.**
    Each is kept up by a loop that looks once a second; one failure, such as a notification the
    operating system would not take, ended its loop for the rest of the segment, so the notification
    stood still and a sensor gone quiet went unsaid. Now a failed look is logged, the first only, and
    the next goes on a second later. Seen in a unit test; not yet on the test phone.
13. **A recording whose later segments follow its first into the bin is kept 30 days from the later
    move.** A Move to bin cut short leaves the recording's first segments in the bin and the rest on
    Main, whose own Move to bin puts them with the first. They counted from the first move, so a
    recording finished moving a month later was deleted permanently as soon as it arrived. Each move
    now gives the bin's note the later of the two times. Seen in a unit test.
14. **A stream's failure is timed when the sensor's software reports it** (`docs/raw-format.md`,
    "Notes for a reader"). A `stream_error` was timed when it came to be written, after the frames
    before it, so a slow write made it late by as much. Seen in a unit test.
15. **Frames that arrived just before a disconnection are kept.** Frames taken from the sensor's
    software and waiting to be written when a disconnection was reported were thrown away with no
    trace in the file. They are now written, before the disconnection, so its dropout starts after
    them. Seen in a unit test; not yet with the sensor.
16. **Why the app ended a recording it could not write the end of is kept beside the recording**
    (decision `0140`). When a failed write or the operating system's stopping the service ended a
    recording and the device was too full for its end, the app kept why only in its own settings,
    which a transfer to another device leaves behind (0.13 item 64). It is now written in a file beside
    the recording's raw file, schema 4.1 (`docs/raw-format.md`), which goes with it to the bin and to
    another device; the app's settings hold it only while even that file cannot be written, and the
    app moves it, and any an earlier version kept, beside its recording when it next lists them. Seen
    in unit tests and in a test on an emulator with the fake sensor.
17. **A recording's end is always published when its service stops.** An unexpected failure after the
    recording had ended, such as a notice the operating system would not take, could leave the app
    showing the recording as running after its service had stopped. The app also finds the recording a
    segment belongs to from the segment's own file and the headers beside it, rather than reading the
    end of every recording, at every Stop and every resume, and moves one in which nothing was recorded
    to the bin on the one thread Main lists and moves recordings on. Seen in tests.
18. **A Stop is remembered before the recording's ending starts** (decision `0139`). Should the app's
    process end while a Stop is ending the recording, the recording is taken as stopped by the user:
    never resumed by itself and never offered. It was taken for a stop nobody chose, and one the
    operating system made resumed by itself, a recording the user had stopped going on alone. A
    recording whose Stop could not write its end, as on a full device, is still offered. Seen in tests
    on an emulator; not yet on the test phone.
19. **A crash or an ANR resumes the recording by itself, once** (decision `0139`). The capture service
    shares the app's process with the screens, so a crash of any of them, or an ANR closed through
    Android's dialog, ended the recording, which was then offered and stayed stopped until morning.
    Now the operating system's starting the service again, seconds later, or the watchdog, resumes it
    as after a stop to free memory, where the app may start in the background. A crash straight after
    another, of the segment that resumed after a crash, is offered as before, so a crash that comes
    back at each start does not loop all night; a later crash, after a segment that ended any other
    way, resumes again. To end a recording that resumed, tap Stop. After a restart of the device, after
    an update and on Main, crashes are said and offered as before (0.3 item 3, 0.13 item 12). Seen in
    tests on an emulator; not yet on the test phone.
20. **Only the app's own notifications can ask to stop a recording or resume one**: their Stop and Resume open
    the app through a name of it that other apps cannot open (decision `0144`), and the app takes neither
    from an intent to the name it is opened by from the launcher, which another app could send. Seen in tests
    on an emulator; not yet on the test phone.
21. **A recording resumed is said to be "Recording resumed"**, in place of 0.11 item 2's "Recording started"
    after Resume, which New recording keeps: by Resume in the offer or in a notice, or by the app itself after
    an update. Seen in tests and screenshots on an emulator; not yet on the test phone.
22. **Stop says so on Main**: once the recording the user stopped with Stop on the monitor is listed, Main
    says "Recording stopped · 2h15m08s", its length as every length is written, heard with the length in
    words, with Open, which opens it as a tap on its row does. A start said so and a stop said nothing. A
    recording in which nothing was recorded goes to the bin, which says so (0.8 item 8), and this is not said
    of it. Seen in tests and screenshots on an emulator; not yet on the test phone.
23. **A settings page reached from Main holds About** (decision `0141`): a cog on Main's top bar, beside the
    bin, opens Settings, whose About gives the app's name, the version running, the credit, "Made with ♥ in
    Bangkok by benwrk", and Third-party licences, which opens the licences. They are no longer at the end of
    the cog menu (0.13 item 30), where everything else stays. In a window too narrow for the name beside the
    bin and the cog, as one 229 dp wide, the name is drawn smaller, just enough to fit whole. Seen in tests
    and screenshots on an emulator; not yet on the test phone.
24. **The dropout count's icon is a trace broken by a gap**, drawn for the app, on the monitor's top bar and
    Main's card for the running recording, in place of Material's struck-through link, which beside the
    Bluetooth icon read as the connection lost. A screen reader hears the count as before. Seen in screenshots
    on an emulator; not yet on the test phone.
25. **The notification says what Main's card and the monitor say while a recording waits for its sensor**:
    "Waiting for the sensor" over "Put the strap on, electrodes moistened", and with Bluetooth off over
    "Bluetooth is off on this device, turn it on", where it said "Put the strap on to start recording" and
    "Turn on Bluetooth to record". Seen in tests and screenshots on an emulator; not yet on the test phone.
26. **A recording's page no longer gives when it started among its facts**: its title says it (0.14 item 1),
    and the fact repeated it. Seen in tests and screenshots on an emulator; not yet on the test phone.
27. **Move to bin is drawn in the controls' own colours**, in a row's ⋮ menu, on the top bar while selecting
    and on a recording's page, where it was red: it can be undone. Red stays for Delete permanently and Empty
    the bin, which cannot. Seen in tests and screenshots on an emulator; not yet on the test phone.
28. **Every row that opens and closes with a tap has Material's expand icon at its end and is heard as open or
    closed**, as a recording's files on its page were: Main's row of data that cannot be read and the cog
    menu's traces, which had "▸" and "▾" before them. Seen in tests and screenshots on an emulator; not yet on
    the test phone.
29. **In the bin, when a recording was moved there stands in line with its row**, while selecting too, where it
    stayed at the panel's edge under the checkbox. Seen in tests and screenshots on an emulator; not yet on the
    test phone.
30. **The picker's card says which sensor New recording uses now**, "New recording uses ⦿ A1B2C3D4", heard
    with the sensor's whole name, where New recording has one to start with: the one chosen, or else the
    newest recording's. Seen in tests and screenshots on an emulator; not yet on the test phone.
31. **Every question before what cannot be undone has Cancel and the action as a verb** (`docs/rules/ui.md`):
    Stop on the monitor, "Stop recording?", has Cancel and Stop, where it had Keep recording, its buttons the
    app's own text buttons; Restore defaults has Cancel and Restore, where it had Keep my settings; the bin's
    already had Cancel. The monitor's Stop and the bin's Delete permanently and Empty the bin keep their
    question as the device is turned, where it was gone. Seen in tests and screenshots on an emulator; not yet
    on the test phone.
32. **The cog menu's settings stand in groups under headings**, after the traces: Chart, the calibration pulse
    and how the heart-rate and RR rows scale; Screen, the space around the camera and keeping the screen on;
    Lock, what locking also does; and Beep and notification, the beep in the background and the heart rate
    hidden on the lock screen. Playing back a finished recording leaves that last group out, since neither
    touches playback. Restore defaults still puts every setting back. Seen in tests and screenshots on an
    emulator; not yet on the test phone.
33. **Where the device has no settings screen a button asks for, the screen that asked says so**: "The
    settings for this could not be opened on this device.", on Main, for battery optimisation, notifications
    and freeing space, and in the picker, for the app's own page, where the tap did nothing. Seen in tests on
    an emulator; not yet on the test phone.
34. **Where the bin cannot be read, Main shows its icon with an amber mark**, heard as "Bin, could not be
    read", so its page, which says why, can be reached; Main hid it, as for an empty bin. Seen in tests and
    screenshots on an emulator; not yet on the test phone.
35. **A new install asks for notifications as a neutral step** (decision `0142`): until they have been
    answered, refused or seen given, with no channel turned off, Main's panel is "Allow notifications", what
    they are for and Allow, in place of 0.12 item 10's warning titled in amber, which follows once they are
    answered. Seen in tests and screenshots on an emulator; not yet on the test phone.
36. **The question before a recording while notifications are off says the recording starts either way**
    (decision `0142`): after what is lost, "The recording starts either way.", and its buttons say what each
    does, Start without and Allow and start, where they said Not now and Allow, which read as declining the
    recording too. Each does as before; Back or a tap outside it closes it with nothing started, as before
    (decision `0046`). Seen in tests and screenshots on an emulator; not yet on the test phone.
37. **Every page but the monitor keeps to 640 dp in any window wider than that, and a recording's page's bar
    collapses where the height is compact** (decision `0143`), in place of item 8's 640 dp only where there
    is room for two panes, and item 11's recording page keeping its bar. Main on one pane, a recording's page,
    the bin, the picker, the settings and the licences stand in the middle of a phone on its side or a
    foldable's inner screen. Where two panes show, those that kept to 640 dp stood at the window's start,
    and now stand in its middle. Under 480 dp tall, a recording's page's medium bar collapses to its first
    row as the page is pulled up, its title there on one line, drawn smaller where it would not fit whole,
    and opens out again at the page's top. Seen in tests and screenshots on an emulator; not yet on a large
    screen.
