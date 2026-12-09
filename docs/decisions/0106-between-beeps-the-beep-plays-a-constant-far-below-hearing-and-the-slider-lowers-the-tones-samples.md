---
number: 0106
title: "Between beeps the beep's track plays a constant far below hearing, and the slider lowers the tone's samples"
status: Proposed
component: app
area: ui
date: 2026-12-09
---

# 0106 — Between beeps the beep's track plays a constant far below hearing, and the slider lowers the tone's samples

Amends: `0050`

## Context

With the beep slider below full, every few beats a beep sounds a little louder or quieter; at full
level it is even. It was heard so on the test phone through its speaker and two different Bluetooth
headphones, from the app and from WAV files alike (`docs/backlog.md`, "Find why a beep lowered by
the slider sounds uneven"). Mechanism unconfirmed.

The lead tried here: the beep's track plays digital silence between beeps (decision `0050`), and an
output path can take exact zeros for nothing playing and turn its gain or power down and up around
each beep, which a quiet beep would show most. Something far below hearing in place of the zeros
would keep the path running.

Where the beep was lowered: only in the track's gain. The tone's samples are always at half of full
scale, and the slider's value squared went to `AudioTrack.setVolume`, which "Sets the specified
output gain value on all channels of this track" (developer.android.com/reference/android/media/
AudioTrack, `setVolume`, read 2026-12-09). So anything written between beeps is lowered with the
beep. Where the platform applies that gain, and in what format the samples go on from there, its
documentation does not say, and the test phone's outputs were not read for this. If any stage after
the gain holds 16-bit samples, it rounds whatever is under half a step to zero: a keep-alive of two
steps under a gain below a quarter, 12 dB down, would be zeros again there, as at most of the levels
the beep was heard uneven at, 10 to 31 dB down.

## Decision

Taken by an agent, to be heard on the test phone before it is accepted; so proposed, not accepted.

- **Between beeps the track plays a constant two steps of 16-bit full scale, -84 dBFS**, in place of
  zeros (`ToneStream.KEEP_ALIVE`), and after a tone's end within its last chunk too. The tone's own
  samples are written as they are, its zeros too; the keep-alive only takes digital silence's place.
- **The slider's gain scales the tone's samples as they are written**, rounded to the nearest step,
  and the track's gain stays at its default, 1, so that the keep-alive is never lowered with the
  beep. The tone reaches the output at the level it did, to within half a step, and when it did.
- **The media volume still applies after the app.** Where the phone applies it is not known here; if
  it lowers the samples before a 16-bit stage, two steps survive it only within about 12 dB of full.
  So the trial is to listen at full media volume with the beep lowered by the slider alone, the
  lowering the unevenness follows.

## Why it is inaudible

A constant moves no air, so the keep-alive itself is not heard at any volume. What can be heard is
only where it meets a beep: a step of two steps from it to the tone's first sample, which is zero,
and back from the tone's last, at each beep. Estimated, not measured: taking a full-scale tone at full
volume as 110 dB SPL in the ear, a generous assumption, the step's energy in each one-third octave is
10 to 13 dB below that of a tone at the threshold of hearing lasting 0.1 to 0.2 s in the same band,
the least margin at 3150 Hz, where the threshold is -6.0 dB SPL (ISO 226:2003, Table 1, read
2026-12-09 from the standard's preview at standards.iteh.ai). At 100 dB SPL the margin is 10 dB more.
It also sits against the beep itself.

## Rejected

**A keep-alive under the track's gain.** Lowered with the beep, it rounds to zero at any 16-bit stage
after the gain, as above.

**A keep-alive raised by the inverse of the track's gain.** The track is written 60 ms ahead of what
plays, so a slider moved while it plays would play what was written for the old gain at the new one:
from a gain of 0.01 to 1, 200 steps, -44 dBFS, for up to 60 ms.

**A second track at full gain for the keep-alive**, keeping the slider on the beep's track. Two tracks
to open, write and close in step, for what scaling the tone's samples does in one.

**Dither.** Noise of one step's RMS, or half a step's as TPDF dither on silence gives, puts 7 to 14 dB
over the threshold into the one-third octave at 3150 Hz at the same assumption.

**A faint low tone**, such as 50 Hz at one or two steps. The tone itself is 18 to 23 dB below its
threshold of 44.0 dB SPL, but rounded to 16-bit steps its harmonics come within 2.4 dB of the
threshold between 350 and 550 Hz at one step, and 3.7 dB over it at two. Written as float samples it
would be clean until a 16-bit stage rounds it the same way, and the track's format would change as
well, another difference to hear through.

**One step instead of two.** Its steps at the beep are 6 dB further below hearing, but it survives no
more than 6 dB of gain after the app, such as an effect's headroom, and the trial would then say
nothing. Four steps would survive 18 dB, with the steps only 3 to 7 dB below the threshold.

## Open

- **Whether it makes a lowered beep even.** The owner listens on the test phone at full media volume
  with the slider lowered (`docs/backlog.md`). If it is even, the lead is the likely cause; if not,
  and it is reverted, the lead is weakened but not ruled out: a high-pass filter or DC blocker before
  whatever takes zeros for nothing playing would remove a constant, which a 50 Hz tone would pass, at
  the cost above.
- **The test phone's output formats and where it applies the media volume**, not read for this.
