# The 0.13 build on the test phone

What the backlog's checks on the test phone showed on 2026-12-08, 17:45 to 19:00, on the Galaxy S25
(Android 17, One UI 9) with the H10 worn: the debug build of commit `19d26b7`, installed at 17:31,
from 18:16 that of `03f0c7c`, whose notice that nothing is received comes after a minute, and from
18:53 that of `bb7a5e1`, below. The
phone was driven over adb (`input`, `uiautomator dump`, `settings`, `cmd`) and read from screenshots,
which are not kept in the repository, and from the raw files written. Every setting changed was put
back afterwards.

## What held

- **The viewer and the live monitor at font scale 1.0 and 2.0**, portrait and landscape, in British
  and US English: nothing cut off, and Stop and the lock whole in every view. The viewer's title
  wraps, the clock wraps date over time, the heart-rate axis reads upright (190 over 150, 100 over
  60), and at 2.0 in portrait the bottom bar keeps the volume slider, 1× and the cog, all of which
  failed on 2026-12-01 (`the-monitor-at-larger-text-sizes.md`). The traces still cross their labels
  where they are tall; that is left as it is (`docs/wont-fix.md`).
- **The picker**: Bluetooth denied at the operating system's request and then allowed in Settings,
  the picker read "Scanning…" on return, with the H10 at −42 dBm; turned to portrait with the H10
  listed, it kept scanning and the list, the signal updating.
- **The monitor's indicators** without the screen rebuilt, unlike on 2026-12-01
  (`the-monitors-indicators-on-the-test-phone.md`): set to 12-hour, the clock read "5:52:56 PM" at
  once, and "17:53:02" when set back; set to Asia/Tokyo (`cmd alarm set-timezone`, automatic time
  zone off), it read 19:53:59, and 17:54:08 back in Asia/Bangkok.
- **Arabic (Egypt) for the app alone** (`cmd locale set-app-locales`): the live monitor's top bar,
  playback bar, timeline and heart-rate label ran left to right, with the digits 0 to 9.
- **An update during a recording, the app not in front**: `adb install -r` finished at 17:54:42,
  and a segment continuing the recording started at 17:54:43 in a new process; the old one got its
  ending note, `PACKAGE_UPDATED`. Main's row counted the interruption as 8 s not recorded, the wait
  for the first frame included. The timeline broke there.
- **A restart during a recording**: the previous segment's last line was at 18:04:55, with no `end`
  record and an ending note with no exit record. Once the phone was unlocked, a segment continuing
  it started at 18:05:52, and the notice read "The device restarted during the recording today at
  18:04, and it resumed once the device was unlocked." Wireless debugging stayed on through the
  restart.
- **Bluetooth off**, `cmd bluetooth_manager disable` at 17:57:22:
  - the monitor's Bluetooth icon turned red, and it read "Waiting for the sensor: Bluetooth is off
    on this device, turn it on", one dropout, no heart rate;
  - Main's card said the same, its row "dropped out 1 time, 2 minutes 28 seconds not recorded" at
    17:59:50;
  - the notification read "Waiting for the sensor", "Turn on Bluetooth to record", still a promoted
    Live Update;
  - the timeline's break grew at its right end;
  - the notice "Nothing recorded since 17:57" came at 18:02:27, 5 minutes on, as built then.
    Bluetooth back on at 18:02:36, the sensor was connected by 18:02:42, sent 79 bpm by 18:02:49,
    and the notice was gone.
- **Scrubbing**, the cases of `scrubbing-the-monitor-on-the-test-phone.md`: let go inside the
  dropout under way, it played on 4 s behind live; a quick drag from live landed 4 min 16 s back
  and played on; scrubbing near now with Bluetooth off played on 18 s behind live; a drag cut short
  by turning the device landed on 17:57:37 and played on. None stuck or showed another moment.
- **A stop question left unanswered**: the notification's Stop opened "Stop recording?", Home left
  it, and the operating system stopped the service with the app restricted in the background
  (`appops RUN_ANY_IN_BACKGROUND ignore`, off the battery exemption list) at 18:09:43, writing `end`
  `service_destroyed` with the process still running. Main then offered to resume, with no question;
  dismissed, New recording's monitor showed none either.
- **Stop, then New recording within 10 s**: the new segment's header came 4.3 s after the `end`; it
  was connected at 1.8 s, and its first heart rate, accelerometer and ECG frames came at 4.6, 5.4
  and 6.0 s, as for any fresh start.
- **The H10 asleep when a recording starts**, with the notice after a minute: started at 18:25:50,
  the card read "Waiting for the sensor: put the strap on, electrodes moistened", and "Nothing
  recorded since 18:25" came at 18:26:53. The strap put on after that, the sensor was streaming by
  18:27:58, more than 2 minutes after the start, the notice went at 18:27:59, and 89 bpm came at
  18:28:04.
- **The beat beep in the background**: heard by the owner with the app off screen after a start from
  the app, after the update before the app was opened, and after the restart before the app was
  opened, through the speaker and through Shokz OpenRun Pro 2 headphones. The beep's track read
  `mutedState:none` each time (`dumpsys audio`), while the audio service logged "AudioHardening
  background playback muted for com.benwrk.jabjotjai … level: partial" at the update and "would be
  muted … level: full" after it and after the restart. Full is a foreground service without the
  while-in-use capabilities, partial none at all, and "would be" a silencing an exemption bypassed;
  Android's source exempts an app holding Bluetooth from the full level, and Google's API 37.2 image
  logged these same lines on 2026-12-09, with reason 2 for that exemption
  (`the-beep-in-the-background-on-android-17.md`). The reason was not noted here.

## What did not

- **With the H10 off the strap but still connected, nothing noticed.** From 18:17:17 every `hr`
  record had `contact` false, while ECG, accelerometer and heart-rate frames kept coming, the heart
  rate climbing from 81 to 169 bpm in two minutes with irregular RR: noise, shown as readings on
  the monitor, Main's card and the notification, and beeped. Since frames kept coming, the notice
  that nothing is received never came. An H10 shuts down only once off the strap and without a
  connection (`docs/raw-format.md`, "Three clocks"), so while the app holds it, it never does.
  Decision `0072` followed, tried below.
- **"Its beep stays silent until the app has been opened"**, in the "Recording resumed" notice
  (decision `0067`), was not true here: the beep played at once.
- **A beep lowered by the slider sounded uneven** through the speaker and the Shokz alike, every few
  beats louder or quieter; at full level it was even. On 2026-12-01 only the Sudio C8 had been
  tried (`docs/wont-fix.md` until now).

## The strap off again, with the build that goes by skin contact

With the build of `bb7a5e1` (decision `0072`), installed at 18:53:40, a recording from 18:54:02,
segment `20261208T115402Z-9553`, the H10 unclipped at about 18:55:01 and clipped back on at about
18:59:22:

- **The H10 reported the loss of contact about 10 s late.** From 18:55:01 to 18:55:10 every ECG
  sample was 19,597 µV, pinned there, while its `hr` records still said contact, repeating 79 bpm.
  From 18:55:11 they said no contact, and the ECG fell from that value into noise of 8 to 15 mV peak
  to peak, 6 to 10 times the ECG's own, from 18:55:17: the jump the owner saw on the monitor, scaled
  by its automatic gain.
- **The screens went by the contact reported**: from 18:55:17 the monitor read "No skin contact" and
  "No heart rate", and the notification "— bpm · Connected"; "No skin contact since 18:55" came at
  18:56:17 and went when contact returned, at 18:59:29.
- **The H10 also took time to recover.** Contact was reported again at 18:59:23. The ECG swung
  between both ends of its range until 18:59:25 and was clean from 18:59:26, but the H10's heart rate
  stayed at 148 bpm, its intervals giving about 80, until 18:59:36, and was 87 by 18:59:41, so the
  monitor showed 148 for 13 s; its first intervals were 270, 2144, 1541 and 4739 ms, until 18:59:32.
- **Once, at 18:57:03, the monitor read "Skin contact" and "Heart rate 79"** while the file had no
  contact and 133 bpm at that second; one reading of the accessibility tree, not explained.

## Not done

- **TalkBack**: Google's TalkBack, turned on over adb, did not take `input swipe` as its gestures,
  at 60 to 400 ms, nor Alt or Search with an arrow; an arrow key alone moved its focus by position,
  which is not its reading order. Every control on the live monitor has a name in the accessibility
  tree (`uiautomator dump`), so it is named when reached; whether a swipe reaches each is still to
  try by hand.
- **The beep failing** cannot be made to happen from outside the app.

Do Not Disturb was on throughout, so the notices were most likely silent; decision `0044` expects
that. Main showed no battery suggestion with the app taken off the exemption list, since the owner
had answered it on 2026-12-07.
