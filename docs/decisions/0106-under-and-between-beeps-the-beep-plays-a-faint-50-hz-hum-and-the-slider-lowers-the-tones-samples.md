---
number: 0106
title: "Under and between beeps the beep plays a faint 50 Hz hum, and the slider lowers the tone's samples"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0106 — Under and between beeps the beep plays a faint 50 Hz hum, and the slider lowers the tone's samples

Amends: `0050`

## Context

With the beep slider below full, every few beats a beep sounds a little louder or quieter; at full
level it is even. It was heard so on the test phone through its speaker and two different Bluetooth
headphones, from the app and from WAV files alike (`docs/backlog.md`, "Find why a beep lowered by
the slider sounds uneven"). Mechanism unconfirmed.

The lead first tried here: the beep's track played digital silence between beeps (decision `0050`),
and an output path can take exact zeros for nothing playing and turn its gain or power down and up
around each beep, which a quiet beep would show most. So this entry first proposed a constant of two
steps of 16-bit full scale, -84 dBFS, between beeps in place of the zeros: inaudible, since a
constant moves no air, and enough to keep such a path running. Built, it left a lowered beep uneven,
and so did a file with the same constant between the beeps. Files with other things between the
beeps then found what does keep it even: a 50 Hz sine at -60 dBFS, or white noise at -80 dBFS RMS or
more; and lowering the media volume instead of the tone's samples did not show it at all (Evidence).
So something in the phone's output path acts on a quiet signal that falls to near-silence between
beeps, and a bed in the audible band above some level keeps it steady. What it is, unconfirmed.

Where the beep is lowered matters for the same reason. Until this entry, only in the track's gain:
the tone's samples were always at half of full scale, and the slider's value squared went to
`AudioTrack.setVolume`, which "Sets the specified output gain value on all channels of this track"
(developer.android.com/reference/android/media/AudioTrack, `setVolume`, read 2026-12-09). Anything
written under or between beeps would be lowered with the beep, and the hum 10 dB lower no longer
kept the beep even. Where the platform applies that gain, and in what format the samples go on from
there, its documentation does not say, and the test phone's outputs were not read for this.

## Decision

Taken by an agent, to be heard in the app on the test phone before it is accepted; so proposed, not
accepted.

- **Under and between beeps the track plays a 50 Hz sine at -60 dBFS**, a peak of 33 steps of
  16-bit full scale (`ToneStream.hum`), in place of digital silence. It starts at zero with the track
  and runs on unbroken, across every 10 ms chunk and under and between beeps, so it never jumps: one
  period is exactly 960 samples at 48 kHz, played over and over. The tone's samples are added to it.
  A sum past full scale would be held at full scale, but none comes near: the tone peaks at half of
  it.
- **The slider's gain scales the tone's samples as they are written**, rounded to the nearest step,
  and the track's gain stays at its default, 1, so that the hum is at the same level at every
  setting of the slider. The tone reaches the output at the level it did, to within half a step, and
  when it did.
- **The media volume still applies after the app**, to the hum too. So the trial is to listen at
  full media volume with the beep lowered by the slider alone, as the files were heard.

## Why this hum

**A bed in the audible band, not a constant**: over the constant the beep was uneven, over the hum
and over noise even (Evidence).

**At -60 dBFS**: the level of the hum that kept a beep 30 dB down even. At -70 dBFS it did not, and
no level between was tried, so it has no known margin.

**50 Hz rather than noise.** Noise kept the beep even at a lower level, -80 dBFS RMS against the
hum's -63, but spreads its level across the band where hearing is keenest, and alone at -70 dBFS RMS
it was heard a little, where the hum alone was not. A 50 Hz tone puts its level where hearing is least keen: the
threshold of hearing is 44.0 dB SPL at 50 Hz, against -6.0 dB SPL at 3150 Hz (ISO 226:2003, Table 1,
read 2026-12-09 from the standard's preview at standards.iteh.ai).

## Its costs

- **It plays whenever the beep is on.** The track already plays for as long as the beep is wanted
  (decision `0050`), with no beat to beep at and while a replay is paused too; all that time it now
  plays the hum rather than silence.
- **It may be heard through another output.** Through the one output used, at full media volume, the
  hum alone was not heard. One that plays 50 Hz well and loud may let it be: taking a full-scale tone
  at full volume as 110 dB SPL in the ear, a generous assumption, the hum would be 50 dB SPL, 6 dB
  over the threshold at 50 Hz. Rounded to 16-bit steps it also carries odd harmonics of 50 Hz, the
  strongest at -112 dBFS, which in every one-third octave they fall in are 24 dB or more below the
  white noise at -70 dBFS RMS that was heard a little through the same output (worked out from the
  rounded samples). Not yet listened for through the speaker and the two headphones.
- **Power.** Whatever in the output path the hum keeps from settling between beeps runs for as long
  as the beep is on, all night where the beep goes on in the background. Not measured.
- **Perhaps a click when the beep is turned off.** Closing the beeper stops the track, which in
  streaming mode means "audio will stop playing after the last buffer that was written has been
  played" (`AudioTrack.stop`, SDK 37 source, read 2026-12-09), and each 10 ms chunk written, half the
  hum's period, ends where the hum crosses zero. But the beeper releases the track straight after
  stopping it, and whether the release lets what was written play out first, the documentation does
  not say; cut short mid-period, the hum would step by up to 33 steps to silence. By the estimate
  below for the constant's step of two steps, that is 11 to 14 dB over the threshold of hearing at
  the generous assumption. Not listened for.

## Rejected

**The constant of two steps, -84 dBFS, this entry first proposed.** All there was to hear of it was
its step of two steps to and from the tone's zero at each beep, estimated 10 to 13 dB below the
threshold of hearing in each one-third octave at the generous assumption above. But the beep was as
uneven over it, in the app and from a file. Either keeping the zeros away is not what keeps the path
steady, or what acts on the signal never sees a constant, as behind a high-pass filter or DC
blocker; which, unconfirmed.

**The hum at -70 or -80 dBFS**, a peak of 10 or 3 steps: uneven at 30 dB down.

**White noise, or dither.** At -80 dBFS RMS noise kept the beep even, but is heard at a lower level
than the hum, as above; at -90 dBFS RMS, about a step, as dither of one step's RMS would be, it did
not.

**Lowering the beep by the media volume, its samples at full level.** Even, but the media volume is
not the beep's own: the slider sets the beep's own volume under the media volume, which it follows
(`docs/spec.md`, 0.3 item 7).

**A hum under the track's gain.** Lowered with the beep, it falls with every step of the slider, and
the hum 10 dB lower left the beep uneven.

**A hum raised by the inverse of the track's gain.** The track is written 60 ms ahead of what plays,
so a slider moved while it plays would play what was written for the old gain at the new one: from a
gain of 0.01 to 1, a hum 40 dB too loud, -20 dBFS, for up to 60 ms.

**A second track at full gain for the hum**, keeping the slider on the beep's track. Two tracks to
open, write and close in step, for what scaling the tone's samples does in one.

**The hum written as float samples**, to spare it rounding's harmonics. They are far below what was
heard, as above; a 16-bit stage after the app would round it the same way; and the track's format
would change as well, another difference to hear through.

## Evidence

All on the test phone (Samsung SM-S931B, a Galaxy S25, One UI 9, Android 17), heard by the owner on
2026-12-09.

- **The app as this entry first built it**, the constant between beeps and the slider lowering the
  tone's samples: a lowered beep still uneven.
- **WAV files**, at full media volume, through one output, which was not noted, played by Files by
  Google. Each is 48 kHz 16-bit mono, 30 s long, and holds the app's beep, 880 Hz for 80 ms with a
  5 ms attack and a 15 ms release, peaking at half of full scale before it was lowered, every 857 ms
  (70 a minute) from 0.5 s in, 35 beeps; lowered by a fixed gain and added to a bed, the sum rounded
  once to 16-bit steps. The noise was Gaussian, from a seeded generator. The peaks and levels in
  steps were read back from the files.
- **Round 1, the beep 20 dB down**, a peak of 1,638 steps:
  - over digital silence: uneven;
  - over a constant of two steps: uneven;
  - over 50 Hz at -60 dBFS, a peak of 33 steps: even;
  - over white noise at -70 dBFS RMS, 10 steps RMS: even;
  - the beep at full level, a peak of 16,384 steps, over digital silence, with the media volume
    lowered by the volume buttons to about the same loudness instead: even.
- **Round 2, the beep 30 dB down**, a peak of 518 steps, about the lowest it had been heard uneven
  at (31 dB, on 2026-12-01):
  - over digital silence: uneven;
  - over 50 Hz at -60 dBFS: even;
  - over 50 Hz at -70 dBFS, a peak of 10 steps, and at -80 dBFS, 3 steps: uneven;
  - over white noise at -80 dBFS RMS, 3.3 steps RMS: even;
  - over white noise at -90 dBFS RMS, 1.1 steps RMS: uneven.
- **The beds alone, no beeps**: 50 Hz at -60 dBFS, not heard; white noise at -70 dBFS RMS, heard a
  little.

Ruled out by these: that a beep lowered in its samples is uneven whatever plays around it, since
over the hum or the noise it was even; that a quiet beep is uneven however it is made quiet, since
lowered by the media volume to about the same loudness it was even; and that keeping exact zeros
away is enough, since over the constant, with not one zero between beeps, it was uneven.

## Open

- **Whether the beep is even, and the hum unheard, through headphones.** Through the test phone's
  speaker it is: on 2026-12-10, with the build of commit `215a5a03`, the owner heard the beep even
  with the slider low and did not hear the hum at all. Accepted on that, without the Sudio C8 or the
  Shokz OpenRun Pro 2 tried; heard uneven through either, or a hum or a click when the beep is
  turned off, reopens this.
- **What in the output path acts on a quiet signal**, and so whether the hum's level has any margin:
  at 30 dB down -60 dBFS worked and -70 did not, and nothing between, nor any beep lowered further,
  was tried.
- **The test phone's output formats and where it applies the media volume**, not read for this.
