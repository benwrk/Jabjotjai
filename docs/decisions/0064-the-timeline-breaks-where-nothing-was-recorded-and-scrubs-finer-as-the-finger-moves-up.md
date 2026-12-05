---
number: 0064
title: 'The timeline breaks where nothing was recorded, and scrubs finer as the finger moves up'
status: Proposed
component: app
area: ui
date: 2026-12-05
---

# 0064 — The timeline breaks where nothing was recorded, and scrubs finer as the finger moves up

## Context

The monitor's timeline runs across the screen's width from the recording's start to its end or
now, so the longer the recording, the more time each pixel of a drag covers. On the test phone on
its side the timeline is about 2,200 px across, so a three-hour recording is about 5 s a pixel. The
owner's idea (2026-11-28, `docs/backlog.md`, "Make scrubbing finer as the finger moves up from the
timeline"): while dragging, moving the finger up away from the timeline makes each pixel of
sideways movement cover less time, so a moment can be found to the second without zooming. It left
open how far up gives which fineness, and how the drag shows the fineness in use.

A review of the app found that the timeline was one unbroken line, though a recording can be
interrupted between segments and can drop out within one: a night interrupted for three hours
looked whole, and finding a dropout meant dragging through the night watching the heart-rate row.

The owner asked that a backlog question be settled without them where best practice, a clear
winner or a strongly suggested option settles it, and noted down for them to review. Both are
settled here by an agent while the owner was away, so this is proposed, not accepted.

## Decision

### Scrubbing finer

The established pattern is the variable-speed scrubbing of Apple's iPod app on the iPhone, later its
Music app, which OBSlider copies for other iOS apps (see Evidence; whether today's Music app still has
it was not checked). It is followed here, turned upside down, since the timeline is at the bottom of
the screen rather than the top:

- **Four speeds, by bands of 50 dp up from the timeline's line**: full under 50 dp, half to 100,
  quarter to 150, and fine above that, an eighth, as in the example of fine scrubbing in Apple's
  patent application. The bands are OBSlider's, which counts them in iOS points from its track, as
  here from the line; 50 dp is about 8 mm (a dp is about a pixel at 160 dpi). The timeline's touch
  target reaches 36 dp above its line (decision `0054`), so a drag always starts at full speed.
- **At full speed the knob is under the finger**, as before. Above, it moves by the speed's share of
  the finger's sideways movement. **Coming back down draws the knob back toward the finger**, in step
  with the height lost, so it is under the finger again as the finger comes into the full-speed
  band: nothing jumps, and a drag along to the end still reaches the end, which is live.
- **8 dp of play** before a band changes, either way, so the wobble of a finger moving sideways
  neither flickers between two speeds nor draws the knob back.
- **While dragging, the speed is said in words** in a tip above the finger, where the finger does
  not hide it: "Full-speed scrubbing", "Half-speed scrubbing", "Quarter-speed scrubbing" or "Fine
  scrubbing", Apple's words with "full" for its "hi-speed", and under each but the finest "Slide up
  for finer scrubbing", since nothing else shows that sliding up does anything.
- A tap on the timeline, and a drag along it, do what they did. A key or a screen reader moves the
  knob to where it says, whatever height the last drag ended at.

At fine speed the backlog's example, three hours on the test phone on its side, is about 0.6 s a
pixel. Held upright the timeline is about 365 dp, against about 810 dp on its side, so about 1,000 px:
an eight-hour night there is about 29 s a pixel at full speed and about 3.6 s at fine.

### The timeline's gaps

- **The line breaks at every gap**, as `AGENTS.md` defines one: between segments, across a part that
  could not be read and so shows nothing when played, and across every dropout within a segment,
  whichever stream it lost. A dropout is its gap record, from the stream's last frame to its first
  after. A dropout under way, which has no gap record until its stream resumes, is read as the writer
  opens one: from each lost stream's last frame, to now. Not every stretch with nothing in it is a
  gap, so not every one breaks the line (see Open).
- **A break is at least 3 dp wide**, about its middle, so a dropout of seconds in a night still shows.
- **A screen reader hears "in a gap"** after where the knob is, when it is in one.
- No colour: a break is drawn by leaving the line out.

## Rejected

**Zooming the timeline**, by pinching or a control. The owner asked for a moment found without it.

**A fineness that changes smoothly with height.** There would be no words for the speed in use, and
holding one fineness would mean holding one height exactly. The pattern this follows names a few.

**Steeper speeds, such as 1, ¼, 1/16 and 1/64**, which would bring a night held upright to about a
second a pixel. The first step would already cut the speed to a quarter, and the speeds would need
numbers rather than words. Worth trying if fine is not fine enough on the test phone (see Open).

**Sliding down, as on iOS.** Below the timeline are the playback controls and then the screen's edge.
YouTube's precise seeking on Android also starts by sliding up from the scrubber (see Evidence).

**A row of thumbnails, as YouTube's precise seeking shows.** The monitor already shows the moment
under the knob, whole, and thumbnails of a waveform would be too small to read.

**The knob jumping back under the finger on coming into the full-speed band**, rather than drawn back
on the way down: a jump of up to the whole drift. **Keeping the drift at full speed**: the knob could
then be short of the end with the finger at the screen's edge, so live could not be dragged to.

**Bands counted from where the touch began.** A touch at the top of the timeline's target would get
finer 36 dp lower on the screen than one on its line; counted from the line, each band is a place on
the screen. OBSlider counts from its track too.

**The speed written as a number, such as "⅛×"**, which reads as a playback speed, as on the speed
button.

**The gaps in a colour of their own.** Amber is for warnings and technical faults (decision `0043`),
and an interruption is not always one: an update makes one. Leaving the line out says that nothing is
there, as a waveform row leaves a gap blank (decision `0053`), and no new colour needs explaining.

**Marking interruptions only, and dropouts later**, as the review suggested, since dropouts needed
state the timeline did not keep. Every segment's map is built by one reader (`SegmentIndex`), so they
cost one list in it.

**Each gap drawn as wide as it is, however short.** A dropout of 6 s in an eight-hour night is a
fifth of a pixel and would not show.

## Undoing it

- Scrubbing: give every `ScrubSpeed` in `ui/monitor/Scrubbing.kt` a rate of 1, or have `Timeline` in
  `PlaybackBar.kt` pass the slider's value straight on instead of through `FineScrub`, and leave out
  its tip. Nothing is stored, so nothing needs moving.
- Gaps: pass no `gaps` to `PlaybackBar` from `MonitorScreen.kt`. The dropouts `SegmentIndex` notes in
  `CaptureTimeline` are read by nothing else.

## Open

- **Whether fine is fine enough** for a night on the phone held upright, about 3.6 s a pixel. Done when
  it has been tried on the test phone.
- **Whether the tip above the finger hides what is looked for**, on the phone on its side, where the
  fine band is high on the chart. On an emulator on its side, viewing a recording, the fine band's
  tip stood over the top bar, between the clock and the contact icon.
- **Whether stretches with nothing in them that are not gaps should break the line too.** A segment
  waiting for its sensor before any stream has delivered (decision `0052`), at a recording's start or
  after it resumes, has no gap record, since a stream that never delivered gets none
  (`SegmentCapture.openGap`); nor has a stream written silent while connected (decision `0028`). The
  line runs on unbroken over both.

## Evidence

All read on 2026-12-05.

- Apple, iPhone OS 3.1 User Guide, the page on podcast and audiobook controls (p. 76, a copy at
  manualsdir.com/manuals/41264/apple-iphone-os-31.html?page=76): "Drag the playhead along the scrubber
  bar. Slide your finger down to adjust the scrub rate. The scrub rate becomes slower the farther down
  you slide your finger."
- Apple's patent application US 2010/0231534 A1, "Device, Method, and Graphical User Interface for
  Moving a Current Position in Content at a Variable Scrubbing Rate", filed 2009-09-25
  (patents.google.com/patent/US20100231534A1): a first to a fourth predefined area with the rates
  "'hi-speed scrubbing,' 'half speed scrubbing,' 'quarter speed scrubbing,' 'fine scrubbing'"; "an
  indicator of the scrubbing rate (e.g., 'half-speed scrubbing' 5040-3 in FIG. 5M)"; and "the
  scrubbing rate decreases as the current offset distance increases". Its examples give the rates as
  fractions of the finger's movement only for the slower two: at "quarter speed scrubbing" the progress
  icon "moves a distance across the display that is approximately one quarter of the magnitude of the
  first component of motion of the contact" (FIG. 5N), and at "fine scrubbing" "approximately one
  eighth" (FIG. 5O).
- OBSlider (github.com/ole/OBSlider, MIT licence): "A `UISlider` subclass that adds variable scrubbing
  speeds (as seen in the iPod app on iOS)". Its defaults, in `OBSlider.m`: speeds 1.0, 0.5, 0.25 and
  0.1 at vertical offsets of 0, 50, 100 and 150. The offset is measured from the centre of the knob as
  it stood when the touch began, which is on the track (`beginTrackingWithTouch`: "Set the beginning
  tracking location to the centre of the current position of the thumb"). Only while the touch moves
  back toward the track, the knob is moved part of the way toward the finger's own place, a smaller
  part the further the touch is from the track.
- Android's documentation on screen densities (developer.android.com/training/multiscreen/
  screendensities): "One dp is a virtual pixel unit that's roughly equal to one pixel on a
  medium-density screen (160 dpi, or the "baseline" density)."
- YouTube Help, "Use chapters, mentioned people and places, & seeking features", its "Android phone &
  tablet" page (support.google.com/youtube/answer/12825599?co=GENIE.Platform%3DAndroid), precise
  seeking: "Slide up from the scrubber (the red dot). You will see a row of thumbnails below the
  progress bar." Its page for a computer says "Drag the scrubber (the red dot) up."
- Media3's guide to scrubbing (developer.android.com/media/media3/exoplayer/scrubbing): "On touch
  screens, a user's finger can't reliably distinguish 1dp or 2dp of movement along a scrubber bar";
  it describes making seeks during a drag fast, and nothing that changes how far the knob moves.
- The test phone's playback bar is 403 dp wide held upright and 847 dp on its side, at the default text
  size (`PlaybackBarTest`); the timeline is that less 24 dp of margin and the knob.
- Seen on an emulator (API 37, 1080 by 2400 at 420 dpi) on 2026-12-05, viewing two reference
  recordings: the resumed one in `raw-reference/1.2`, "interrupted 1 time, 2m53s not recorded" on
  Main, showed one break across most of its line; the one in `raw-reference/2.1` showed a break for
  the dropout in its middle and one for the dropout still open at its end. On the line the tip said
  "Full-speed scrubbing" and "Slide up for finer scrubbing". With the finger 220 dp up, 200 px
  sideways moved the knob about 25 px, an eighth, and the playhead from 0:00:23 to 0:00:25, under
  "Fine scrubbing"; brought down to 84 dp, the tip said "Half-speed scrubbing" and the knob had come
  back toward the finger. Not yet tried on a phone.
